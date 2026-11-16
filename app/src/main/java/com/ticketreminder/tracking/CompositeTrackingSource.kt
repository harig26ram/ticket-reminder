package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Composite tracking source that tries multiple sources in priority order.
 * Falls back to the next source if the previous one fails or returns no data.
 *
 * Source priority:
 * 1. RailRadar (structured API, more reliable)
 * 2. NTES (official but requires scraping)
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