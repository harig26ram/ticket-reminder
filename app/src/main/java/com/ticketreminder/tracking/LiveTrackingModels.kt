package com.ticketreminder.tracking

import java.time.Instant
import java.time.ZonedDateTime

/**
 * Live tracking data models.
 */

/** Live position of a train at a given moment. */
data class LiveTrainPosition(
    val trainNumber: String,
    val currentStationCode: String,
    val currentStationName: String,
    val currentLat: Double,
    val currentLng: Double,
    val speedKmh: Int,
    val delayMinutes: Int,
    val lastUpdated: Instant,
    val nextStationCode: String,
    val nextStationName: String,
    val estimatedArrivalNext: ZonedDateTime?,
    val progressPercent: Float, // 0.0 to 1.0
)

/** A station in the live tracking timeline. */
data class TrackingStation(
    val code: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val scheduledArrival: ZonedDateTime?,
    val scheduledDeparture: ZonedDateTime?,
    val actualArrival: ZonedDateTime?,
    val actualDeparture: ZonedDateTime?,
    val delayMinutes: Int,
    val status: StationStatus,
    val isHalt: Boolean = true,
)

enum class StationStatus {
    PASSED,     // Train has left this station
    CURRENT,    // Train is currently at/near this station
    UPCOMING,   // Train hasn't reached yet
    SKIPPED,    // Train skipped this stop
}

/** Live tracking result from a data source. */
sealed class TrackingResult {
    object Loading : TrackingResult()
    data class Success(
        val position: LiveTrainPosition,
        val stations: List<TrackingStation>,
        val sourceName: String = "Unknown",
    ) : TrackingResult()
    data class Error(
        val message: String,
        val cause: Throwable? = null,
        /** Only retain messages safe to display, never raw provider or exception text. */
        val userFacing: Boolean = false,
    ) : TrackingResult()
    object NoData : TrackingResult()
}

/** Interface for live tracking data sources. */
interface LiveTrackingSource {
    /** Source name for display (e.g., "NTES", "RailRadar"). */
    val sourceName: String

    /** Fetch live position and station timeline for a train on a given date. */
    suspend fun track(trainNumber: String, journeyDate: String): TrackingResult
}
