package com.ticketreminder.core

import java.time.DateTimeException
import java.time.LocalDate
import java.time.Month

/** Only trip-matching hints. Passenger details and the PNR stay out of the result. */
data class BookingConfirmation(
    val trainNumber: String?,
    val journeyDate: LocalDate?,
    val status: BookingStatus?,
    val classCode: String? = null,
    val boardingDate: LocalDate? = null,
    val boardingStationCode: String? = null,
    val destinationStationCode: String? = null,
)

object BookingConfirmationParser {
    private val whitespace = Regex("""[\s\p{Zs}|]+""")
    private val verification = Regex("""\b(?:OTP|ONE[ -]TIME (?:PASSWORD|CODE)|VERIFICATION CODE)\b""")
    private const val PNR_LABEL = """PNR(?: *(?:NO\.?|NUMBER))?"""
    private const val TRAIN_LABEL = """(?:TRN|TRAIN)(?: *(?:NO\.?|NUMBER)(?: */ *NAME)?)?"""
    private val pnr = Regex("""\b$PNR_LABEL *[:#=-]? *(\d{10})\b""")
    private val train = Regex("""\b$TRAIN_LABEL *[:#=-]? *(\d+)\b""")
    private val classCodes = buildMap {
        for (type in TravelClass.entries) {
            put(type.code, type.code)
            put(type.displayName.uppercase(), type.code)
        }
        put("AC FIRST CLASS", "1A")
        put("AC 2 TIER", "2A")
        put("AC 3 TIER", "3A")
        put("EXECUTIVE CLASS", "EC")
    }
    private val classValue = """(${classCodes.keys.joinToString("|") { Regex.escape(it) }})\b(?! ECONOMY)"""
    private val travelClass = Regex("""\b(?:CLASS(?: OF TRAVEL)?|CLS) *[:=-]? *\(?$classValue""")
    // A reservation slip often lists the headings first, then the values in the same order.
    private val ticketRow = Regex(
        """\b(?:$PNR_LABEL +)?$TRAIN_LABEL +CLASS +(?:(\d{10}) +)?(\d+)\b(?:.{0,72}? +\(?$classValue)?""",
    )
    // Keep the PNR enquiry table tied to its headings so other numbers cannot become train hints.
    private val enquiryRow = Regex(
        """\bTRAIN (?:NO\.?|NUMBER) TRAIN NAME BOARDING DATE(?: ?\(DD-MM-YYYY\))? """ +
            """FROM TO RESERVED UP ?TO BOARDING POINT CLASS """ +
            """(\d+) [A-Z0-9 ./-]{1,72}? (\d{1,2}[-/.]\d{1,2}[-/.]\d+) (?:[A-Z]{1,5} ){4}([A-Z0-9]{2})\b""",
    )
    private const val DATE = """(\d{1,2})[-/. ](\d{1,2}|[A-Z]{3,9}),?[-/. ](\d+)\b"""
    private val start = Regex("""\bSTART DATE\*? *(?:DEPARTURE\*? ARRIVAL\*? *)?[:=-]? *$DATE""")
    private val journey = Regex("""\b(?:DOJ|DATE OF JOURNEY|JOURNEY DATE|BOARDING DATE|DATE OF BOARDING) *[:=-]? *$DATE""")

    private val station = Regex("""\b(?:FROM|TO|BOARDING(?: AT| POINT)?|BRDPT) *[:=-]? *(?:WL|CAN)\b|\( *(?:WL|CAN) *\)""")
    private val confirmed = Regex("""\b(?:CNF|CONFIRMED)\b""")
    private val assignedSeat = Regex("""\bP\d+ *[:-] *(?:[ABCDEFHMSV]|HA|SE|BE)\d{1,2}[ ,/-]+\d{1,3}\b""")
    private val rac = Regex("""\bRAC\d*\b""")
    private val waitlisted = Regex("""\b(?:(?:GN|RL|PQ|TQ|CK|RQ|RS)?W/?L\d*|WAIT[ -]?LIST(?:ED)?)\b""")
    private val cancelled = Regex("""\bCANCELLED\b|\bCANCELED\b|(?:^|[,:\-] *)CAN\b""")
    private val booked = Regex("""\bBOOKED\b(?! FROM)""")
    private val uncertain = Regex("""\b(?:NOT|IF|MAY BE|WILL BE) (?:YET )?(?:CONFIRMED|CANCELLED|BOOKED)\b""")
    private val current = Regex("""\bCURRENT STATUS\b *[:=-]? *""")
    private val statusColumns = Regex("""\bBOOKING\s+STATUS(?:\s*\([^)]{1,64}\))?\s+CURRENT\s+STATUS\b""")
    private val afterPassengers = Regex("""\b(?:PAYMENT DETAILS|FARE DETAILS|CHARTING STATUS|IMPORTANT INFORMATION)\b""")
    private val passengerRow = Regex("""^\s*\d{1,2}\b""")
    private val statusCell = Regex("""$confirmed|$rac|$waitlisted|\b(?:CANCELLED|CANCELED|CAN|BOOKED)\b""")

    fun parse(text: String): BookingConfirmation? {
        if (text.length !in 1..16_384) return null
        val original = text.uppercase()
        val normalized = whitespace.replace(original, " ")
        if (verification.containsMatchIn(normalized)) return null
        val message = enquiryRow.replace(normalized, "TRAIN: $1 BOARDING DATE: $2 CLASS: $3")

        val rows = ticketRow.findAll(message).toList()
        val pnrs = pnr.valuesIn(message) + rows.mapNotNull { it.groups[1]?.value }
        val trains = train.valuesIn(message) + rows.map { it.groupValues[2] }
        val classes = (travelClass.valuesIn(message) + rows.mapNotNull { it.groups[3]?.value })
            .mapNotNull { classCodes[it] }.toSet()
        val starts = mutableSetOf<LocalDate>()
        for (match in start.findAll(message)) starts += parseDate(match) ?: return null
        val dates = mutableSetOf<LocalDate>()
        for (match in journey.findAll(message)) dates += parseDate(match) ?: return null
        if (pnrs.size > 1 || trains.size > 1 || classes.size > 1 || starts.size > 1 || dates.size > 1) return null

        val number = trains.singleOrNull()
        if (number != null && (number.length != 5 || number == "00000")) return null
        if (number == null && pnrs.isEmpty()) return null
        // Boarding may be a day later than departure from the originating station.
        val date = starts.singleOrNull() ?: dates.singleOrNull()
        val status = ticketStatus(original, message)
        if (status == null && (number == null || date == null)) return null
        return BookingConfirmation(number, date, status, classes.singleOrNull())
    }

    private fun Regex.valuesIn(message: String) = findAll(message).map { it.groupValues[1] }.toSet()

    private fun parseDate(match: MatchResult): LocalDate? {
        val (day, month, year) = match.destructured
        val monthNumber = month.toIntOrNull()
            ?: Month.entries.firstOrNull { it.name == month || it.name.take(3) == month }?.value
            ?: return null
        val fullYear = when (year.length) {
            2 -> 2000 + year.toInt()
            4 -> year.toInt().takeIf { it in 2000..2099 } ?: return null
            else -> return null
        }
        return try {
            LocalDate.of(fullYear, monthNumber, day.toInt())
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun ticketStatus(original: String, message: String): BookingStatus? {
        val statuses = mutableSetOf<BookingStatus>()
        val header = statusColumns.find(original)
        if (header != null) {
            // Only pair cells on the same passenger row. OCR can lose the column order.
            for (line in original.substring(header.range.last + 1).lineSequence()) {
                if (afterPassengers.containsMatchIn(line)) break
                if (!passengerRow.containsMatchIn(line)) continue
                val cells = statusCell.findAll(line).toList()
                if (cells.size != 2) return null
                statuses += parseStatus(cells.last().value) ?: return null
            }
            return statuses.singleOrNull()
        }
        for (label in current.findAll(message)) {
            val cell = statusCell.matchAt(message, label.range.last + 1) ?: return null
            statuses += parseStatus(cell.value) ?: return null
        }
        if (statuses.isNotEmpty()) return statuses.singleOrNull()
        // Warangal (WL) and Kannur (CAN) use the same codes as ticket statuses.
        return parseStatus(station.replace(message, " "))
    }

    private fun parseStatus(message: String): BookingStatus? {
        if (uncertain.containsMatchIn(message)) return null
        val statuses = buildList {
            if (confirmed.containsMatchIn(message) || assignedSeat.containsMatchIn(message)) add(BookingStatus.CONFIRMED)
            if (rac.containsMatchIn(message)) add(BookingStatus.RAC)
            if (waitlisted.containsMatchIn(message)) add(BookingStatus.WAITLISTED)
            if (cancelled.containsMatchIn(message)) add(BookingStatus.CANCELLED)
        }
        // A generic "booked" can accompany a waitlist. Multiple specific states need review.
        if (statuses.isEmpty() && booked.containsMatchIn(message)) return BookingStatus.BOOKED
        return statuses.singleOrNull()
    }
}
