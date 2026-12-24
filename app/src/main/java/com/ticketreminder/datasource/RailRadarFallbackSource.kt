package com.ticketreminder.datasource

import com.ticketreminder.data.Stop
import com.ticketreminder.data.TrainSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.time.LocalTime
import kotlin.Result
import kotlin.runCatching
import kotlin.math.max

/**
 * [TrainDataSource] fallback implementation that fetches timetables from RailRadar API.
 *
 * Endpoint: GET https://api.railradar.in/v1/trains/{number}?haltsOnly=true
 * Auth: Authorization: Bearer <apiKey> (or X-Api-Key header)
 * Response: JSON with data.route array containing halts with arrival/departure,
 * day offsets (1-based), distance, platform.
 *
 * Returns [Result] success with [TrainSchedule] or failure with cause.
 */
class RailRadarFallbackSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = "https://api.railradar.in/v1/trains",
    private val apiKey: String,
) : TrainDataSource {

    companion object {
        private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"
    }

    override suspend fun searchTrains(query: String): Result<List<com.ticketreminder.data.TrainSummary>> {
        // Not implemented — this source is schedule-only. BundledCatalogSource handles search.
        return runCatching { emptyList() }
    }

    override suspend fun getSchedule(trainNumber: String): Result<TrainSchedule> = withContext(Dispatchers.IO) {
        runCatching {
            check(apiKey.isNotBlank()) { "Timetable unavailable. Check your connection and retry." }
            val url = baseUrl.toHttpUrl().newBuilder()
                .addPathSegment(trainNumber)
                .addQueryParameter("haltsOnly", "true")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Authorization", "Bearer $apiKey")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("RailRadar HTTP ${response.code}")
                }
                val body = response.body?.string()
                    ?: throw IllegalStateException("Empty RailRadar response body")
                parseSchedule(trainNumber, body)
            }
        }
    }

    override suspend fun getStation(code: String): Result<com.ticketreminder.data.StationSummary> {
        // Not implemented — BundledCatalogSource handles station lookup.
        return runCatching { throw UnsupportedOperationException("Use BundledCatalogSource for stations") }
    }

    /**
     * Parses RailRadar JSON response into TrainSchedule.
     *
     * Route item fields used:
     * - station.code, station.name
     * - arrival (HH:MM), arrivalDay (1-based)
     * - departure (HH:MM), departureDay (1-based)
     * - distance (km, cumulative from origin)
     * - platform (string, nullable)
     * - isHalt (boolean)
     *
     * Converts to Stop:
     * - arr/dep: LocalTime from HH:MM strings
     * - dayOffset: arrivalDay - 1 (so origin day 1 → offset 0)
     * - haltMin: (depMinutes - arrMinutes) for halts; 0 otherwise
     * - platform: as-is
     */
    private fun parseSchedule(trainNumber: String, jsonBody: String): TrainSchedule {
        val obj = json.decodeFromString<RailRadarResponse>(jsonBody)

        if (!obj.success) {
            throw IllegalStateException("RailRadar API error: success=false")
        }

        val route = obj.data?.route
            ?: throw IllegalStateException("Missing route in RailRadar response")

        val stops = route
            .filter { it.isHalt }
            .map { halt ->
                val arr = halt.arrival?.let { parseHm(it) }
                val dep = halt.departure?.let { parseHm(it) }
                val dayOffset = (halt.arrivalDay ?: halt.departureDay ?: 1) - 1
                val haltMin = when {
                    arr != null && dep != null -> (dep.hour * 60 + dep.minute) - (arr.hour * 60 + arr.minute)
                    else -> 0
                }
                Stop(
                    code = halt.station.code,
                    name = halt.station.name,
                    arr = arr,
                    dep = dep,
                    dayOffset = max(0, dayOffset),
                    haltMin = max(0, haltMin),
                    platform = halt.platform?.takeIf { it.isNotBlank() },
                )
            }
            .also { if (it.size < 2) throw IllegalStateException("Too few halts for $trainNumber") }

        return TrainSchedule(trainNumber = trainNumber, stops = stops)
    }

    private fun parseHm(hm: String): LocalTime {
        val parts = hm.split(":")
        val h = parts[0].toIntOrNull() ?: throw IllegalArgumentException("Invalid hour in $hm")
        val m = parts[1].toIntOrNull() ?: throw IllegalArgumentException("Invalid minute in $hm")
        return LocalTime.of(h, m)
    }

    // --- JSON response models ---
    @kotlinx.serialization.Serializable
    private data class RailRadarResponse(
        val success: Boolean,
        val data: RailRadarData?,
        val meta: kotlinx.serialization.json.JsonElement?, // ignore, use JsonElement for flexibility
    )

    @kotlinx.serialization.Serializable
    private data class RailRadarData(
        val train: kotlinx.serialization.json.JsonElement?, // ignore most train fields
        val route: List<RailRadarHalt>?,
    )

    @kotlinx.serialization.Serializable
    private data class RailRadarHalt(
        val sequence: Int,
        val station: RailRadarStation,
        val isHalt: Boolean,
        val platform: String? = null,
        // Origin halts omit arrival, destination halts omit departure —
        // defaults make them optional so both parse.
        val arrival: String? = null,
        val arrivalDay: Int? = null,
        val departure: String? = null,
        val departureDay: Int? = null,
        val distance: Double,
        // ignore other fields
    )

    @kotlinx.serialization.Serializable
    private data class RailRadarStation(
        val code: String,
        val name: String,
        val lat: Double,
        val lng: Double,
    )
}
