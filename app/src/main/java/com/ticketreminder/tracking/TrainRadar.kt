package com.ticketreminder.tracking

import com.ticketreminder.BuildConfig
import com.ticketreminder.core.IST
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request

internal data class RadarTrain(
    val number: String,
    val originDate: LocalDate,
    val latitude: Double,
    val longitude: Double,
    val bearing: Double,
    val delayMinutes: Int?,
    val live: Boolean,
    val station: String?,
    val next: String?,
    val speed: Double?,
    val observed: Instant?,
) {
    val id = "$number@$originDate"
}

internal data class RadarSnapshot(val timestamp: Instant, val trains: List<RadarTrain>)

internal class RadarException(val reason: Reason, cause: Throwable? = null) :
    IOException(reason.name, cause) {
    enum class Reason { ACCESS_DENIED, RATE_LIMITED, UNAVAILABLE, INVALID_RESPONSE, OUTDATED }
}

// Loko documents the compact row order at https://loko.devh.in/docs (Live train map).
internal fun parseRadarSnapshot(body: String): RadarSnapshot {
    val root = Json.parseToJsonElement(body).jsonObject
    require(root["success"]?.jsonPrimitive?.booleanOrNull == true)
    val meta = root.getValue("meta").jsonObject
    val timestamp = OffsetDateTime.parse(meta.getValue("timestamp").jsonPrimitive.content).toInstant()
    val date = timestamp.atZone(IST).toLocalDate()
    val observations = meta["observedAtMs"] as? JsonArray
    val trains = root.getValue("data").jsonArray.mapIndexedNotNull { index, element ->
        val row = element as? JsonArray ?: return@mapIndexedNotNull null
        fun field(i: Int) = row.getOrNull(i) as? JsonPrimitive
        val number = field(0)?.contentOrNull?.takeIf { it.length in 4..6 && it.all(Char::isDigit) }
            ?: return@mapIndexedNotNull null
        val days = field(2)?.intOrNull?.takeIf { it in 0..14 } ?: return@mapIndexedNotNull null
        val lat = field(3)?.doubleOrNull?.takeIf { it in -90.0..90.0 } ?: return@mapIndexedNotNull null
        val lng = field(4)?.doubleOrNull?.takeIf { it in -180.0..180.0 } ?: return@mapIndexedNotNull null
        if (lat == 0.0 && lng == 0.0) return@mapIndexedNotNull null
        RadarTrain(
            number, date.minusDays(days.toLong()), lat, lng,
            field(5)?.doubleOrNull?.takeIf { it.isFinite() } ?: 0.0,
            field(6)?.intOrNull,
            field(8)?.intOrNull == 1 || field(8)?.booleanOrNull == true,
            field(9)?.contentOrNull?.ifBlank { null },
            field(11)?.contentOrNull?.ifBlank { null },
            field(13)?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 },
            (observations?.getOrNull(index) as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 }
                ?.let(Instant::ofEpochMilli),
        )
    }.distinctBy { it.id }
    require(trains.isNotEmpty() || root.getValue("data").jsonArray.isEmpty())
    return RadarSnapshot(timestamp, trains)
}

internal suspend fun loadRadarSnapshot(
    client: OkHttpClient,
    onParsed: (RadarSnapshot, String) -> Unit = { _, _ -> },
): RadarSnapshot = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url("https://lokox.devh.in/api/v1/live/map")
        .header("Origin", "https://harig26ram.github.io")
        .header("User-Agent", "TicketReminder/${BuildConfig.VERSION_NAME} (Android)")
        .header("Accept", "application/json")
        .build()
    client.newCall(request).execute().use { response ->
        when (response.code) {
            403 -> throw RadarException(RadarException.Reason.ACCESS_DENIED)
            429 -> throw RadarException(RadarException.Reason.RATE_LIMITED)
        }
        if (!response.isSuccessful) throw RadarException(RadarException.Reason.UNAVAILABLE)
        val body = response.body?.string().orEmpty()
        // Loko can also decline a request with plain text and HTTP 200.
        if (body.trim() == "Have a nice day!") throw RadarException(RadarException.Reason.ACCESS_DENIED)
        val snapshot = try {
            parseRadarSnapshot(body)
        } catch (invalid: RuntimeException) {
            throw RadarException(RadarException.Reason.INVALID_RESPONSE, invalid)
        }
        onParsed(snapshot, body)
        snapshot
    }
}
