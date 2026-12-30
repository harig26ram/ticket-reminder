package com.ticketreminder.tracking

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Composite tracking source that tries multiple sources in priority order.
 * Falls back to the next source if the previous one fails or returns no data.
 */
class CompositeTrackingSource(
    private val sources: List<LiveTrackingSource>,
) : LiveTrackingSource {

    override val sourceName: String = "Composite"

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            var failure: TrackingResult.Error? = null
            for (source in sources) {
                val result = source.track(trainNumber, journeyDate)
                when (result) {
                    is TrackingResult.Success -> return@withContext result
                    is TrackingResult.NoData -> continue // Try next source
                    is TrackingResult.Error -> if (result.userFacing && failure == null) failure = result
                    is TrackingResult.Loading -> continue // Try next source
                }
            }
            failure ?: TrackingResult.NoData
        }
    }
}
