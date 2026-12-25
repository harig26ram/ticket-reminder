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
)

object BookingConfirmationParser {
    private val whitespace = Regex("""[\s\p{Zs}]+""")
    private val verification = Regex("""\b(?:OTP|ONE[ -]TIME (?:PASSWORD|CODE)|VERIFICATION CODE)\b""")
    private val pnr = Regex("""\bPNR(?: *(?:NO\.?|NUMBER))? *[:#=-]? *(\d{10})\b""")
    private val train = Regex("""\b(?:TRN|TRAIN)(?: *(?:NO\.?|NUMBER)(?: */ *NAME)?)? *[:#=-]? *(\d+)\b""")
    private val travelClass = Regex("""\b(?:CLASS|CLS) *[:=-]? *([A-Z0-9]{2})\b""")
    private val journey = Regex(
        """\b(?:DOJ|DATE OF JOURNEY|JOURNEY DATE) *[:=-]? *([0-9]{1,2})[-/. ]([0-9]{1,2}|[A-Z]{3,9})[-/. ]([0-9]+)\b""",
    )

    private val station = Regex("""\b(?:FROM|TO|BOARDING(?: AT| POINT)?|BRDPT) *[:=-]? *(?:WL|CAN)\b""")
    private val confirmed = Regex("""\b(?:CNF|CONFIRMED)\b""")
    private val assignedSeat = Regex("""\bP\d+ *[:-] *(?:[ABCDEFHMSV]|HA|SE|BE)\d{1,2}[ ,/-]+\d{1,3}\b""")
    private val rac = Regex("""\bRAC\d*\b""")
    private val waitlisted = Regex("""\b(?:(?:GN|RL|PQ|TQ|CK|RQ|RS)?W/?L\d*|WAIT[ -]?LIST(?:ED)?)\b""")
    private val cancelled = Regex("""\bCANCELLED\b|\bCANCELED\b|(?:^|[,:\-] *)CAN\b""")
    private val booked = Regex("""\bBOOKED\b""")
    private val uncertain = Regex("""\b(?:NOT|IF|MAY BE|WILL BE) (?:YET )?(?:CONFIRMED|CANCELLED|BOOKED)\b""")

    fun parse(text: String): BookingConfirmation? {
        if (text.length !in 1..16_384) return null
        val message = whitespace.replace(text.uppercase(), " ")
        if (verification.containsMatchIn(message)) return null

        val pnrs = pnr.valuesIn(message)
        val trains = train.valuesIn(message)
        val classes = travelClass.valuesIn(message)
        val dates = mutableSetOf<LocalDate>()
        for (match in journey.findAll(message)) dates += parseDate(match) ?: return null
        if (pnrs.size > 1 || trains.size > 1 || classes.size > 1 || dates.size > 1) return null

        val number = trains.singleOrNull()
        if (number != null && (number.length != 5 || number == "00000")) return null
        if (number == null && pnrs.isEmpty()) return null
        val date = dates.singleOrNull()
        // Warangal (WL) and Kannur (CAN) use the same codes as ticket statuses.
        val status = parseStatus(station.replace(message, " "))
        if (status == null && (number == null || date == null)) return null
        val code = classes.singleOrNull()?.takeIf { code -> TravelClass.entries.any { it.code == code } }
        return BookingConfirmation(number, date, status, code)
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
