package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId

/**
 * Live tracking source using NTES (National Train Enquiry System).
 *
 * NTES is the official Indian Railways tracking system.
 * This source scrapes the NTES website for live train position.
 *
 * NTES provides:
 * - Live train running status
 * - Current station and next station
 * - Delay information
 * - Station-wise arrival/departure times
 *
 * Source URL: https://enquiry.indianrail.gov.in/
 *
 * Note: NTES may require captcha for some endpoints. This implementation
 * attempts to fetch from the NTES JSON API endpoint which may work without
 * captcha for basic tracking info.
 */
class NtesTrackingSource(
    private val client: OkHttpClient,
) : LiveTrackingSource {

    override val sourceName: String = "NTES"

    companion object {
        private const val NTES_BASE = "https://enquiry.indianrail.gov.in"
        private const val NTES_RUNNING_STATUS = "$NTES_BASE/ntes/TrainRunningStatus"
    }

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            try {
                // NTES endpoint for live train running status
                val url = "$NTES_RUNNING_STATUS?trainNo=$trainNumber&journeyDate=$journeyDate"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                    .header("Accept", "application/json, text/html, */*")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    return@withContext TrackingResult.Error("NTES returned HTTP ${response.code}")
                }

                val body = response.body?.string() ?: ""
                response.close()

                if (body.isBlank()) {
                    return@withContext TrackingResult.NoData
                }

                // Try to parse as JSON first
                parseNtesResponse(trainNumber, body)
            } catch (e: Exception) {
                TrackingResult.Error("NTES tracking failed: ${e.message}", e)
            }
        }
    }

    private fun parseNtesResponse(trainNumber: String, body: String): TrackingResult {
        // Try JSON parsing first
        return try {
            val json = JSONObject(body)
            parseNtesJson(trainNumber, json)
        } catch (e: Exception) {
            // Fall back to HTML parsing
            parseNtesHtml(trainNumber, body)
        }
    }

    private fun parseNtesJson(trainNumber: String, json: JSONObject): TrackingResult {
        // NTES JSON response structure (may vary)
        val currentStation = json.optString("currentStation", "")
        val currentStationName = json.optString("currentStationName", "")
        val currentLat = json.optDouble("currentLat", 0.0)
        val currentLng = json.optDouble("currentLng", 0.0)
        val speed = json.optInt("speed", 0)
        val delay = json.optInt("delay", 0)

        val nextStation = json.optString("nextStation", "")
        val nextStationName = json.optString("nextStationName", "")

        if (currentStation.isBlank() && currentStationName.isBlank()) {
            return TrackingResult.NoData
        }

        val position = LiveTrainPosition(
            trainNumber = trainNumber,
            currentStationCode = currentStation,
            currentStationName = currentStationName,
            currentLat = currentLat,
            currentLng = currentLng,
            speedKmh = speed,
            delayMinutes = delay,
            lastUpdated = Instant.now(),
            nextStationCode = nextStation,
            nextStationName = nextStationName,
            estimatedArrivalNext = null,
            progressPercent = 0f,
        )

        // Parse station timeline
        val stations = mutableListOf<TrackingStation>()
        val stationsArray = json.optJSONArray("stations")
        if (stationsArray != null) {
            for (i in 0 until stationsArray.length()) {
                val stationJson = stationsArray.getJSONObject(i)
                val code = stationJson.optString("code", "")
                val name = stationJson.optString("name", "")
                val lat = stationJson.optDouble("lat", 0.0)
                val lng = stationJson.optDouble("lng", 0.0)
                val statusStr = stationJson.optString("status", "upcoming")
                val status = when (statusStr.lowercase()) {
                    "passed", "departed", "left" -> StationStatus.PASSED
                    "current", "arrived", "at" -> StationStatus.CURRENT
                    "skipped" -> StationStatus.SKIPPED
                    else -> StationStatus.UPCOMING
                }
                val delayMin = stationJson.optInt("delay", 0)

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
                        isHalt = stationJson.optBoolean("isHalt", stationJson.optInt("isHalt", 1) != 0),
                    )
                )
            }
        }

        // Calculate progress
        val passedCount = stations.count { it.status == StationStatus.PASSED }
        val progress = if (stations.isNotEmpty()) passedCount.toFloat() / stations.size else 0f
        val positionWithProgress = position.copy(progressPercent = progress)

        return TrackingResult.Success(positionWithProgress, stations, sourceName = sourceName)
    }

    private fun parseNtesHtml(trainNumber: String, html: String): TrackingResult {
        // NTES returns HTML with embedded data
        // Look for train running status information in the HTML

        // Check if train not found
        if (html.contains("No data", ignoreCase = true) ||
            html.contains("not found", ignoreCase = true) ||
            html.contains("invalid train", ignoreCase = true)) {
            return TrackingResult.NoData
        }

        // Try to extract station information from HTML tables
        // NTES typically uses tables with station, arrival, departure, delay columns
        val stations = mutableListOf<TrackingStation>()

        // Simple regex-based extraction for station rows
        // Pattern: station code, name, arrival, departure, delay
        val stationPattern = Regex("""<tr[^>]*>.*?<td[^>]*>([^<]+)</td>.*?<td[^>]*>([^<]+)</td>.*?</tr>""", RegexOption.DOT_MATCHES_ALL)
        val matches = stationPattern.findAll(html)

        for (match in matches) {
            val code = match.groupValues.getOrNull(1)?.trim() ?: continue
            val name = match.groupValues.getOrNull(2)?.trim() ?: continue

            // Skip header rows
            if (code.equals("Station", ignoreCase = true) ||
                code.equals("Code", ignoreCase = true) ||
                code.length > 5) continue

            stations.add(
                TrackingStation(
                    code = code,
                    name = name,
                    lat = 0.0,
                    lng = 0.0,
                    scheduledArrival = null,
                    scheduledDeparture = null,
                    actualArrival = null,
                    actualDeparture = null,
                    delayMinutes = 0,
                    status = StationStatus.UPCOMING,
                )
            )
        }

        if (stations.isEmpty()) {
            return TrackingResult.NoData
        }

        // Determine current station based on time
        // For now, mark the first station as current
        val updatedStations = stations.mapIndexed { index, station ->
            if (index == 0) station.copy(status = StationStatus.CURRENT) else station
        }

        val position = LiveTrainPosition(
            trainNumber = trainNumber,
            currentStationCode = updatedStations.firstOrNull()?.code ?: "",
            currentStationName = updatedStations.firstOrNull()?.name ?: "",
            currentLat = updatedStations.firstOrNull()?.lat ?: 0.0,
            currentLng = updatedStations.firstOrNull()?.lng ?: 0.0,
            speedKmh = 0,
            delayMinutes = 0,
            lastUpdated = Instant.now(),
            nextStationCode = updatedStations.getOrNull(1)?.code ?: "",
            nextStationName = updatedStations.getOrNull(1)?.name ?: "",
            estimatedArrivalNext = null,
            progressPercent = 0f,
        )

        return TrackingResult.Success(position, updatedStations, sourceName = sourceName)
    }
}
