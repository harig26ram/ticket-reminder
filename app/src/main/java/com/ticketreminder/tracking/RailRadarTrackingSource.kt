package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Live tracking source using RailRadar v1 API (documented).
 *
 * Endpoint: GET https://api.railradar.in/v1/trains/{number}/live?date=YYYY-MM-DD
 * Auth: Authorization: Bearer <apiKey>
 *
 * Docs: https://railradar.in/docs/live-train-status
 */
class RailRadarTrackingSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val apiKey: String = "",
    private val baseUrl: String = "https://api.railradar.in/v1/trains",
    /** Optional fallback: station code → (lat, lng) from the bundled catalog. */
    private val stationLookup: (suspend (String) -> Pair<Double, Double>?)? = null,
) : LiveTrackingSource {

    override val sourceName: String = "RailRadar"

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            try {
                val safeTrain = trainNumber.trim()
                val url = buildString {
                    append("$baseUrl/$safeTrain/live")
                    append("?date=${journeyDate.trim()}")
                    append("&includeCoordinates=true")
                }

                val requestBuilder = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "TicketReminder/1.1")

                if (apiKey.isNotBlank() && apiKey != "TEST_KEY_REPLACE_ME") {
                    requestBuilder.header("Authorization", "Bearer $apiKey")
                }

                val response = client.newCall(requestBuilder.build()).execute()
                val body = response.body?.string().orEmpty()
                response.close()

                if (!response.isSuccessful) {
                    return@withContext when (response.code) {
                        401, 403 -> TrackingResult.Error("RailRadar auth failed (HTTP ${response.code}). Set a valid API key.")
                        404 -> TrackingResult.NoData
                        422 -> TrackingResult.NoData
                        429 -> TrackingResult.Error("RailRadar rate limit reached (HTTP 429). Try again shortly.")
                        else -> TrackingResult.Error("RailRadar returned HTTP ${response.code}")
                    }
                }

                if (body.isBlank()) return@withContext TrackingResult.NoData

                val root = json.parseToJsonElement(body).jsonObject
                val success = root["success"]?.jsonPrimitive?.booleanOrNull ?: false
                val data = root["data"]?.jsonObject
                if (!success || data == null) {
                    val msg = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                        ?: "RailRadar returned no data"
                    return@withContext TrackingResult.Error(msg)
                }

                parseLiveData(safeTrain, journeyDate, data)
            } catch (e: Exception) {
                TrackingResult.Error("RailRadar tracking failed: ${e.message}", e)
            }
        }
    }

    private suspend fun parseLiveData(trainNumber: String, journeyDate: String, data: JsonObject): TrackingResult {
        val route = data["route"]?.jsonArray?.mapNotNull { it as? JsonObject } ?: emptyList()
        val stations = route.map { parseStation(it, journeyDate) }.map { station ->
            if (station.code.isNotBlank() && !hasValidCoordinate(station.lat, station.lng)) {
                lookupCoordinates(station.code)?.let { (lat, lng) ->
                    station.copy(lat = lat, lng = lng)
                } ?: station
            } else {
                station
            }
        }

        if (stations.isEmpty() && data["currentLocation"] == null) {
            return TrackingResult.NoData
        }

        val currentLocation = data["currentLocation"] as? JsonObject
        val nextHalt = data["nextHalt"] as? JsonObject
        val previousHalt = data["previousHalt"] as? JsonObject

        val currentCode = currentLocation?.string("stationCode")
            ?: stations.firstOrNull { it.status == StationStatus.CURRENT }?.code
            ?: previousHalt?.string("stationCode")
            ?: stations.lastOrNull { it.status == StationStatus.PASSED }?.code
            ?: ""

        val currentName = currentLocation?.string("stationName")
            ?: stations.firstOrNull { it.status == StationStatus.CURRENT }?.name
            ?: previousHalt?.string("stationName")
            ?: stations.lastOrNull { it.status == StationStatus.PASSED }?.name
            ?: ""

        val nextCode = nextHalt?.string("stationCode")
            ?: stations.firstOrNull { it.isHalt && it.status == StationStatus.UPCOMING }?.code
            ?: ""
        val nextName = nextHalt?.string("stationName")
            ?: stations.firstOrNull { it.isHalt && it.status == StationStatus.UPCOMING }?.name
            ?: ""

        val currentStationFromTimeline = stations.firstOrNull { it.code == currentCode && currentCode.isNotBlank() }
        val resolvedCurrent = currentStationFromTimeline?.takeIf { hasValidCoordinate(it.lat, it.lng) }
            ?: currentCode.takeIf { it.isNotBlank() }?.let { code ->
                lookupCoordinates(code)?.let { (lat, lng) ->
                    currentStationFromTimeline?.copy(lat = lat, lng = lng)
                        ?: TrackingStation(
                            code = code,
                            name = currentName,
                            lat = lat,
                            lng = lng,
                            scheduledArrival = null,
                            scheduledDeparture = null,
                            actualArrival = null,
                            actualDeparture = null,
                            delayMinutes = 0,
                            status = StationStatus.CURRENT,
                        )
                }
            }
        val locLat = currentLocation?.double("lat") ?: currentLocation?.double("latitude")
        val locLng = currentLocation?.double("lng") ?: currentLocation?.double("longitude")
        val hasLocCoords = locLat != null && locLng != null && hasValidCoordinate(locLat, locLng)
        val currentLat = if (hasLocCoords) locLat else resolvedCurrent?.lat ?: 0.0
        val currentLng = if (hasLocCoords) locLng else resolvedCurrent?.lng ?: 0.0

        val delayMinutes = data["delayMinutes"]?.jsonPrimitive?.intOrNull
            ?: currentLocation?.int("delayMinutes")
            ?: stations.firstOrNull { it.status == StationStatus.CURRENT }?.delayMinutes
            ?: 0

        val speedKmh = currentLocation?.int("speedKmh") ?: 0
        val lastUpdated = parseInstant(data.string("lastUpdatedAt")) ?: Instant.now()

        val etaNext = nextHalt?.string("eta")?.let { parseInstant(it)?.atZone(IST) }
            ?: stations.firstOrNull { it.code == nextCode }?.actualArrival
            ?: stations.firstOrNull { it.code == nextCode }?.scheduledArrival

        val progress = computeProgress(stations, currentCode)

        val position = LiveTrainPosition(
            trainNumber = trainNumber,
            currentStationCode = currentCode,
            currentStationName = currentName,
            currentLat = currentLat,
            currentLng = currentLng,
            speedKmh = speedKmh,
            delayMinutes = delayMinutes,
            lastUpdated = lastUpdated,
            nextStationCode = nextCode,
            nextStationName = nextName,
            estimatedArrivalNext = etaNext,
            progressPercent = progress,
        )

        return TrackingResult.Success(position, stations, sourceName = sourceName)
    }

    private fun parseStation(obj: JsonObject, journeyDate: String): TrackingStation {
        val code = obj.string("stationCode") ?: obj.string("code").orEmpty()
        val name = obj.string("stationName") ?: obj.string("name").orEmpty()
        val nestedStation = obj["station"]?.let { runCatching { it.jsonObject }.getOrNull() }
        val coordsObj = obj["coordinates"]?.let { runCatching { it.jsonObject }.getOrNull() }
            ?: nestedStation?.get("coordinates")?.let { runCatching { it.jsonObject }.getOrNull() }
        val lat = obj.double("lat") ?: obj.double("latitude")
            ?: nestedStation?.double("lat") ?: nestedStation?.double("latitude")
            ?: coordsObj?.double("lat") ?: coordsObj?.double("latitude")
            ?: 0.0
        val lng = obj.double("lng") ?: obj.double("longitude")
            ?: nestedStation?.double("lng") ?: nestedStation?.double("longitude")
            ?: coordsObj?.double("lng") ?: coordsObj?.double("longitude")
            ?: 0.0

        val status = when ((obj.string("status") ?: "").lowercase()) {
            "departed", "passed", "left" -> StationStatus.PASSED
            "current", "arrived", "at-station", "at_station", "at station" -> StationStatus.CURRENT
            "skipped" -> StationStatus.SKIPPED
            else -> StationStatus.UPCOMING
        }

        val isHalt = obj.bool("isHalt") ?: obj.bool("halt") ?: obj.int("isHalt")?.let { it != 0 } ?: true

        val delayMinutes = obj.int("delayDeparture")
            ?: obj.int("delayArrival")
            ?: obj.int("delay")
            ?: 0

        val scheduledArrival = parseDateTime(obj.string("scheduledArrival"), journeyDate, obj.int("arrivalDay"))
        val scheduledDeparture = parseDateTime(obj.string("scheduledDeparture"), journeyDate, obj.int("departureDay"))
        val actualArrival = parseDateTime(obj.string("actualArrival"), journeyDate, obj.int("arrivalDay"))
        val actualDeparture = parseDateTime(obj.string("actualDeparture"), journeyDate, obj.int("departureDay"))

        return TrackingStation(
            code = code,
            name = name,
            lat = lat,
            lng = lng,
            scheduledArrival = scheduledArrival,
            scheduledDeparture = scheduledDeparture,
            actualArrival = actualArrival,
            actualDeparture = actualDeparture,
            delayMinutes = delayMinutes,
            status = status,
            isHalt = isHalt,
        )
    }

    private fun computeProgress(stations: List<TrackingStation>, currentCode: String): Float {
        if (stations.isEmpty()) return 0f
        val currentIndex = stations.indexOfFirst { it.code == currentCode && currentCode.isNotBlank() }
        if (currentIndex >= 0) {
            return currentIndex.toFloat() / (stations.size - 1).coerceAtLeast(1)
        }
        val passed = stations.count { it.status == StationStatus.PASSED }
        return (passed.toFloat() / stations.size.toFloat()).coerceIn(0f, 1f)
    }

    private fun parseInstant(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return try {
            Instant.parse(value)
        } catch (_: Exception) {
            try {
                ZonedDateTime.parse(value).toInstant()
            } catch (_: Exception) {
                try {
                    LocalDateTime.parse(value, DateTimeFormatter.ISO_DATE_TIME).atZone(IST).toInstant()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private fun parseDateTime(value: String?, journeyDate: String, dayOffset: Int?): ZonedDateTime? {
        if (value.isNullOrBlank()) return null

        // ISO datetime from RailRadar (e.g. 2026-11-02T11:50:00+05:30)
        parseInstant(value)?.let { return it.atZone(IST) }

        // HH:mm or HH:mm:ss
        val time = try {
            LocalTime.parse(value.take(8))
        } catch (_: Exception) {
            try {
                LocalTime.parse(value, DateTimeFormatter.ofPattern("H:mm"))
            } catch (_: Exception) {
                return null
            }
        }

        val baseDate = try {
            LocalDate.parse(journeyDate)
        } catch (_: Exception) {
            return null
        }
        val offsetDays = ((dayOffset ?: 1) - 1).coerceAtLeast(0)
        return baseDate.plusDays(offsetDays.toLong()).atTime(time).atZone(IST)
    }

    private suspend fun lookupCoordinates(code: String): Pair<Double, Double>? {
        val fromCatalog = stationLookup?.invoke(code)?.takeIf { hasValidCoordinate(it.first, it.second) }
        return fromCatalog
    }

    private fun hasValidCoordinate(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() &&
            (kotlin.math.abs(lat) > 0.0001 || kotlin.math.abs(lng) > 0.0001) &&
            lat in -90.0..90.0 && lng in -180.0..180.0

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.intOrNull

    private fun JsonObject.double(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        this[key]?.jsonPrimitive?.booleanOrNull

    companion object {
        private val IST: ZoneId = ZoneId.of("Asia/Kolkata")
    }
}

