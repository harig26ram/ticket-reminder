package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Composite tracking source that tries multiple sources in priority order.
 * Falls back to the next source if the previous one fails or returns no data.
 *
 * Source priority (most accurate first):
 * 1. GPS (if user is on the train — most accurate)
 * 2. Cell Tower (if user is on the train — battery efficient)
 * 3. RailRadar (structured API, more reliable)
 * 4. NTES (official but requires scraping)
 * 5. Schedule Estimate (offline fallback — least accurate)
 */
class CompositeTrackingSource(
    private val sources: List<LiveTrackingSource>,
) : LiveTrackingSource {

    override val sourceName: String = "Composite"

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            for (source in sources) {
                val result = source.track(trainNumber, journeyDate)
                when (result) {
                    is TrackingResult.Success -> return@withContext result
                    is TrackingResult.NoData -> continue // Try next source
                    is TrackingResult.Error -> continue // Try next source
                    is TrackingResult.Loading -> continue // Try next source
                }
            }
            // All sources failed
            TrackingResult.NoData
        }
    }
}