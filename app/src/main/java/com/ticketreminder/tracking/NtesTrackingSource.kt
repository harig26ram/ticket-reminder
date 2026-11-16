package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.ZonedDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Live tracking source using NTES (National Train Enquiry System).
 *
 * NTES is the official Indian Railways tracking system.
 * This source scrapes the NTES website for live train position.
 *
 * Note: NTES requires captcha for some endpoints. This implementation
 * attempts to fetch data from the NTES API endpoint which may return
 * JSON data without captcha for basic tracking info.
 *
 * Source URL: https://enquiry.indianrail.gov.in/
 */
class NtesTrackingSource(
    private val client: OkHttpClient,
) : LiveTrackingSource {

    override val sourceName: String = "NTES"

    companion object {
        private const val NTES_BASE = "https://enquiry.indianrail.gov.in"
        private const val NTES_API = "$NTES_BASE/ntes"
    }

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            try {
                // Attempt to fetch live position from NTES
                // NTES endpoint for live train running status
                val url = "$NTES_API/TrainRunningStatus?trainNo=$trainNumber&journeyDate=$journeyDate"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .header("Accept", "application/json, text/html")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    return@withContext TrackingResult.Error("NTES returned HTTP ${response.code}")
                }

                val body = response.body?.string() ?: ""
                response.close()

                // Parse NTES response
                // NTES typically returns HTML or JSON depending on endpoint
                if (body.isBlank()) {
                    return@withContext TrackingResult.NoData
                }

                // For now, return NoData as NTES scraping requires
                // more complex parsing. This is a placeholder that
                // will be enhanced with proper NTES response parsing.
                TrackingResult.NoData
            } catch (e: Exception) {
                TrackingResult.Error("NTES tracking failed: ${e.message}", e)
            }
        }
    }
}