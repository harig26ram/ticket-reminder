package com.ticketreminder.datasource

import com.ticketreminder.BuildConfig
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingConfirmationParser
import com.ticketreminder.core.TravelClass
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private val pnrPattern = Regex("[0-9]{10}")
private val trainPattern = Regex("[0-9]{5}")
private val stationPattern = Regex("[A-Z0-9]{1,5}")
private val bookingDate = DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

internal fun isPnrNumber(value: String): Boolean = pnrPattern.matches(value)

internal sealed interface PnrLookup {
    data class Success(val details: PnrDetails) : PnrLookup
    enum class Failure : PnrLookup {
        INVALID_NUMBER, ACCESS_DENIED, NOT_FOUND, RATE_LIMITED, UNAVAILABLE, INCOMPLETE
    }
}

internal data class PnrDetails(
    val trainNumber: String,
    val trainName: String?,
    val boardingDate: LocalDate,
    val classCode: String?,
    val boardingStation: PnrStation?,
    val destinationStation: PnrStation?,
    val chartPrepared: Boolean?,
    val passengers: List<PnrPassenger>,
) {
    fun toBookingConfirmation(): BookingConfirmation {
        val currentStatuses = passengers.map { passenger ->
            passenger.currentStatus?.let {
                BookingConfirmationParser.parse("Train: $trainNumber Current Status: $it")?.status
            }
        }
        return BookingConfirmation(
            trainNumber = trainNumber,
            journeyDate = null,
            status = currentStatuses.distinct().singleOrNull(),
            classCode = classCode?.takeIf { code -> TravelClass.entries.any { it.code == code } },
            boardingDate = boardingDate,
            boardingStationCode = boardingStation?.code,
            destinationStationCode = destinationStation?.code,
        )
    }
}

internal data class PnrStation(val code: String?, val name: String?) {
    val label: String
        get() = when {
            code == null -> name.orEmpty()
            name == null || name.equals(code, ignoreCase = true) -> code
            else -> "$name ($code)"
        }
}

internal data class PnrPassenger(
    val number: Int,
    val bookingStatus: String?,
    val currentStatus: String?,
    val coach: String?,
    val berth: String?,
    val berthType: String?,
)

/** The mobile API accepts the app's own Origin and requires no credential. */
internal object LokoPnrSource {
    private val client = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()

    suspend fun lookup(pnr: String): PnrLookup = withContext(Dispatchers.IO) {
        if (!isPnrNumber(pnr)) return@withContext PnrLookup.Failure.INVALID_NUMBER
        val body = buildJsonObject { put("pnr", pnr) }
        val request = Request.Builder()
            .url("https://lokox.devh.in/api/v1/pnr-details")
            .header("Origin", "https://harig26ram.github.io")
            .header("User-Agent", "TicketReminder/${BuildConfig.VERSION_NAME} (Android)")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> parsePnrResponse(response.body?.string().orEmpty(), pnr)
                    response.code in setOf(401, 403) -> PnrLookup.Failure.ACCESS_DENIED
                    response.code == 404 -> PnrLookup.Failure.NOT_FOUND
                    response.code == 429 -> PnrLookup.Failure.RATE_LIMITED
                    else -> PnrLookup.Failure.UNAVAILABLE
                }
            }
        } catch (_: IOException) {
            PnrLookup.Failure.UNAVAILABLE
        }
    }
}

internal fun parsePnrResponse(payload: String, requestedPnr: String): PnrLookup {
    if (payload.trimStart().startsWith("Have a nice day!", ignoreCase = true)) return PnrLookup.Failure.ACCESS_DENIED
    val data = try {
        Json.parseToJsonElement(payload) as? JsonObject
    } catch (_: SerializationException) {
        null
    } ?: return PnrLookup.Failure.INCOMPLETE

    val responsePnr = data.text("pnr")
    if (responsePnr != null && responsePnr != requestedPnr) return PnrLookup.Failure.INCOMPLETE
    val train = data.text("train_number")?.takeIf { trainPattern.matches(it) && it != "00000" }
        ?: return PnrLookup.Failure.INCOMPLETE
    val date = data.text("doj")?.let {
        try {
            LocalDate.parse(it, bookingDate)
        } catch (_: DateTimeParseException) {
            null
        }
    } ?: return PnrLookup.Failure.INCOMPLETE

    val passengers = (data["passengers"] as? JsonArray).orEmpty().mapIndexedNotNull { index, item ->
        val row = item as? JsonObject ?: return@mapIndexedNotNull null
        PnrPassenger(
            number = (row["number"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: index + 1,
            bookingStatus = row.text("booking_status"),
            currentStatus = row.text("current_status"),
            coach = row.text("coach"),
            berth = row.text("berth"),
            berthType = row.text("berth_type"),
        )
    }
    return PnrLookup.Success(
        PnrDetails(
            trainNumber = train,
            trainName = data.text("train_name"),
            boardingDate = date,
            classCode = data.text("class")?.uppercase(Locale.ROOT),
            boardingStation = (data["boarding_station"] as? JsonObject)?.toStation(),
            destinationStation = (data["destination_station"] as? JsonObject)?.toStation(),
            chartPrepared = (data["chart_prepared"] as? JsonPrimitive)?.booleanOrNull,
            passengers = passengers,
        ),
    )
}

private fun JsonObject.text(key: String): String? =
    (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonObject.toStation(): PnrStation? {
    val code = text("code")?.uppercase(Locale.ROOT)?.takeIf(stationPattern::matches)
    val name = text("name")
    return if (code == null && name == null) null else PnrStation(code, name)
}
