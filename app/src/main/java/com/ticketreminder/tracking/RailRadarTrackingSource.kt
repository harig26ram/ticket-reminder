package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId

/**
 * Live tracking source using RailRadar API.
 *
 * RailRadar provides live train running status, position, and station timeline.
 * Uses the RailRadar REST API which aggregates data from Indian Railways.
 *
 * API: https://railradar.in/api/
 * Free tier available with rate limits.
 */
class RailRadarTrackingSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val apiKey: String = "", // Optional API key for higher rate limits
) : LiveTrackingSource {

    override val sourceName: String = "RailRadar"

    companion object {
        private const val RAILRADAR_BASE = "https://railradar.in/api"
    }

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            try {
                val url = buildString {
                    append("$RAILRADAR_BASE/train/$trainNumber/running-status")
                    append("?date=$journeyDate")
                    if (apiKey.isNotBlank()) {
                        append("&key=$apiKey")
                    }
                }

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "IRCTC-Booking-Reminder/1.0")
                    .header("Accept", "application/json")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    return@withContext TrackingResult.Error("RailRadar returned HTTP ${response.code}")
                }

                val body = response.body?.string() ?: ""
                response.close()

                if (body.isBlank()) {
                    return@withContext TrackingResult.NoData
                }

                // Parse RailRadar JSON response
                val jsonObj = json.parseToJsonElement(body).jsonObject

                // Extract current position
                val currentStation = jsonObj["currentStation"]?.jsonObject
                val currentCode = currentStation?.get("code")?.jsonPrimitive?.content ?: ""
                val currentName = currentStation?.get("name")?.jsonPrimitive?.content ?: ""
                val currentLat = currentStation?.get("lat")?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                val currentLng = currentStation?.get("lng")?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0

                val speed = jsonObj["speed"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val delay = jsonObj["delay"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0

                val nextStation = jsonObj["nextStation"]?.jsonObject
                val nextCode = nextStation?.get("code")?.jsonPrimitive?.content ?: ""
                val nextName = nextStation?.get("name")?.jsonPrimitive?.content ?: ""

                val position = LiveTrainPosition(
                    trainNumber = trainNumber,
                    currentStationCode = currentCode,
                    currentStationName = currentName,
                    currentLat = currentLat,
                    currentLng = currentLng,
                    speedKmh = speed,
                    delayMinutes = delay,
                    lastUpdated = Instant.now(),
                    nextStationCode = nextCode,
                    nextStationName = nextName,
                    estimatedArrivalNext = null,
                    progressPercent = 0f,
                )

                // Parse station timeline
                val stations = mutableListOf<TrackingStation>()
                jsonObj["stations"]?.jsonArray?.forEach { stationEl ->
                    val s = stationEl.jsonObject
                    val code = s["code"]?.jsonPrimitive?.content ?: ""
                    val name = s["name"]?.jsonPrimitive?.content ?: ""
                    val lat = s["lat"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                    val lng = s["lng"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                    val statusStr = s["status"]?.jsonPrimitive?.content ?: "upcoming"
                    val status = when (statusStr.lowercase()) {
                        "passed", "departed" -> StationStatus.PASSED
                        "current", "arrived" -> StationStatus.CURRENT
                        "skipped" -> StationStatus.SKIPPED
                        else -> StationStatus.UPCOMING
                    }
                    val delayMin = s["delay"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0

                    stations.add(
                        TrackingStation(
                            code = code,
                            name = name,
                            lat = lat,
                            lng = lng,
                            scheduledArrival = null,
                            scheduledDeparture = null,
                            actualArrival = null,
                            actualDeparture = null,
                            delayMinutes = delayMin,
                            status = status,
                        )
                    )
                }

                // Calculate progress
                val passedCount = stations.count { it.status == StationStatus.PASSED }
                val progress = if (stations.isNotEmpty()) passedCount.toFloat() / stations.size else 0f
                val positionWithProgress = position.copy(progressPercent = progress)

                TrackingResult.Success(positionWithProgress, stations)
            } catch (e: Exception) {
                TrackingResult.Error("RailRadar tracking failed: ${e.message}", e)
            }
        }
    }
}