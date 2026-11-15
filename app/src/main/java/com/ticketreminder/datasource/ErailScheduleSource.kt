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
 * [TrainDataSource] implementation that fetches live timetables from erail.in.
 *
 * Two-step flow (mirrors Railly's parser):
 * 1. GET https://erail.in/rail/getTrains.aspx?TrainNo={num}&DataSource=0&Language=0&Cache=true
 *    → extract trainId from field index 35 (T.trainId in Railly's docs says 33,
 *      but the live response has two extra fields)
 * 2. GET https://erail.in/data.aspx?Action=TRAINROUTE&Password=2012&Data1={trainId}&Data2=0&Cache=true
 *    → parse ^-delimited rows, ~-delimited fields using Railly's TR indices:
 *      code=1, name=2, distance=6, platform=8, lat=14, lng=15, arrMin=16, depMin=17
 *
 * Parsing is regex/index-based (no Jsoup) per lightweight budget.
 * Returns [Result] success with [TrainSchedule] or failure with cause.
 */
class ErailScheduleSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val getTrainsBaseUrl: String = "https://erail.in/rail/getTrains.aspx",
    private val trainRouteBaseUrl: String = "https://erail.in/data.aspx",
) : TrainDataSource {

    companion object {
        // Field indices for getTrains.aspx response (T_* in erail's JS).
        // NOTE: Railly's docs say T.trainId=33, but the live response (captured
        // 2026-11-14) has two extra fields before trainId → actual index 35
        // (index 33 holds "Last" in the captured row).
        private const val T_TRAIN_ID = 35

        // Field indices for TRAINROUTE response (TR_* in erail's JS)
        private const val TR_CODE = 1
        private const val TR_NAME = 2
        private const val TR_DISTANCE = 6
        private const val TR_PLATFORM = 8
        private const val TR_LAT = 14
        private const val TR_LNG = 15
        private const val TR_ARR_MIN = 16
        private const val TR_DEP_MIN = 17

        private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"
        private const val PASSWORD = "2012"
    }

    override suspend fun searchTrains(query: String): Result<List<com.ticketreminder.data.TrainSummary>> {
        // Not implemented — this source is schedule-only. BundledCatalogSource handles search.
        return runCatching { emptyList() }
    }

    override suspend fun getSchedule(trainNumber: String): Result<TrainSchedule> = withContext(Dispatchers.IO) {
        runCatching {
            // Step 1: Get trainId from getTrains.aspx
            val trainId = fetchTrainId(trainNumber)
                ?: throw IllegalStateException("No trainId found for $trainNumber")

            // Step 2: Fetch TRAINROUTE and parse stops
            val stops = fetchRoute(trainId)
                .filter { it.arr != null || it.dep != null } // keep only halting stops
                .also { if (it.size < 2) throw IllegalStateException("Too few stops for $trainNumber") }

            TrainSchedule(trainNumber = trainNumber, stops = stops)
        }
    }

    override suspend fun getStation(code: String): Result<com.ticketreminder.data.StationSummary> {
        // Not implemented — BundledCatalogSource handles station lookup.
        return runCatching { throw UnsupportedOperationException("Use BundledCatalogSource for stations") }
    }

    /** Calls getTrains.aspx and extracts the internal trainId (field index 35). */
    private suspend fun fetchTrainId(trainNumber: String): Int? = withContext(Dispatchers.IO) {
        val url = getTrainsBaseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("TrainNo", trainNumber)
            .addQueryParameter("DataSource", "0")
            .addQueryParameter("Language", "0")
            .addQueryParameter("Cache", "true")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val body = response.body?.string() ?: return@withContext null
            parseTrainId(body)
        }
    }

    /** Parses getTrains.aspx response (^-rows, ~-fields) and returns trainId from field 35. */
    private fun parseTrainId(body: String): Int? {
        // Response is a single ^-delimited row (or multiple, take first matching trainNumber)
        val rows = body.split("^")
        for (row in rows) {
            val fields = row.split("~")
            if (fields.size > T_TRAIN_ID) {
                val idStr = fields[T_TRAIN_ID].trim()
                if (idStr.matches(Regex("^\\d+$"))) {
                    return idStr.toIntOrNull()
                }
            }
        }
        return null
    }

    /** Calls data.aspx?Action=TRAINROUTE and parses stops using TR_* field indices. */
    private suspend fun fetchRoute(trainId: Int): List<Stop> = withContext(Dispatchers.IO) {
        val url = trainRouteBaseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("Action", "TRAINROUTE")
            .addQueryParameter("Password", PASSWORD)
            .addQueryParameter("Data1", trainId.toString())
            .addQueryParameter("Data2", "0")
            .addQueryParameter("Cache", "true")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("TRAINROUTE HTTP ${response.code}")
            val body = response.body?.string() ?: throw IllegalStateException("Empty TRAINROUTE body")
            parseRoute(body)
        }
    }

    /**
     * Parses TRAINROUTE response (^-delimited rows, ~-delimited fields).
     * Live response format (captured 2026-11-14):
     *   f1=code, f2=name, f3=arrival "HH.MM" ("First" at origin),
     *   f4=departure "HH.MM" ("Last" at destination), f8=platform,
     *   f16=arrMin, f17=depMin (minute offsets from origin departure).
     *
     * Converts to Stop:
     *   arr/dep from the HH.MM strings ("First"/"Last" → null),
     *   dayOffset from (originDeparture + arrMin) / 1440,
     *   haltMin = depMin - arrMin (0 at origin/destination).
     * Origin stop: arr=null, dep=origin departure time.
     */
    private fun parseRoute(body: String): List<Stop> {
        val rows = body.split("^")
        val stops = mutableListOf<Stop>()
        var originDepartureMinutes: Int? = null

        for (row in rows) {
            if (row.isBlank()) continue
            val fields = row.split("~")
            if (fields.size <= TR_DEP_MIN) continue

            val code = fields[TR_CODE].trim()
            // Schema canary: station codes look like IR codes (2-5 uppercase letters)
            if (!code.matches(Regex("^[A-Z]{2,5}$"))) continue

            val name = fields[TR_NAME].trim()
            val arrMin = fields[TR_ARR_MIN].trim().toIntOrNull() ?: continue
            val depMin = fields[TR_DEP_MIN].trim().toIntOrNull() ?: continue

            // Arrival/departure strings: "First"/"Last" (or anything non HH.MM) → null
            val arr = parseHmString(fields.getOrNull(3)?.trim())
            val dep = parseHmString(fields.getOrNull(4)?.trim())

            // First parsed row is the origin; its departure time is the offset base
            if (stops.isEmpty()) {
                originDepartureMinutes = dep?.let { it.hour * 60 + it.minute }
            }

            // Day offset: how many midnights are crossed by origin-dep + arrival offset
            val dayOffset = ((originDepartureMinutes ?: 0) + arrMin) / 1440

            // Halt minutes from offsets (0 at origin/destination where depMin == arrMin)
            val haltMin = if (stops.isEmpty() || depMin == arrMin) 0 else (depMin - arrMin)

            // Platform (field 8, empty or "0" → null)
            val platform = fields.getOrNull(TR_PLATFORM)?.trim()?.takeIf { it.isNotBlank() && it != "0" }

            stops.add(Stop(
                code = code,
                name = name,
                arr = arr,
                dep = dep,
                dayOffset = dayOffset,
                haltMin = haltMin,
                platform = platform,
            ))
        }

        return stops
    }

    /** Converts "HH:MM"/"HH.MM" to LocalTime, or null if invalid/absent. */
    private fun parseHmString(value: String?): LocalTime? {
        if (value == null) return null
        val minutes = hmToMinutes(value.replace('.', ':')) ?: return null
        return LocalTime.of(minutes / 60, minutes % 60)
    }

    /** Converts "HH:MM" to minutes-of-day (0-1439), or null if invalid. */
    private fun hmToMinutes(hm: String): Int? {
        val parts = hm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val mins = h * 60 + m
        return if (mins in 0..1439) mins else null
    }
}