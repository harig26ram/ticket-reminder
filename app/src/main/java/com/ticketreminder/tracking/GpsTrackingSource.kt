package com.ticketreminder.tracking

import android.content.Context
import android.location.Location
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Live tracking source using device GPS.
 *
 * If the user is on the train, their phone's GPS can determine
 * the train's current position. This source:
 * 1. Gets the device's current GPS location
 * 2. Finds the nearest station on the train's route
 * 3. Determines train position based on nearest station
 *
 * Requires ACCESS_FINE_LOCATION permission.
 *
 * Best for: When user is traveling on the train and wants
 * to share/track their position.
 */
class GpsTrackingSource(
    private val context: Context,
    private val stations: List<TrackingStation> = emptyList(),
) : LiveTrackingSource {

    override val sourceName: String = "GPS"

    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            try {
                val location = getCurrentLocation() ?: return@withContext TrackingResult.NoData

                // Find nearest station on the route
                val nearestStation = findNearestStation(location, stations)
                    ?: return@withContext TrackingResult.NoData

                // Determine if train is approaching or has passed
                val position = LiveTrainPosition(
                    trainNumber = trainNumber,
                    currentStationCode = nearestStation.code,
                    currentStationName = nearestStation.name,
                    currentLat = location.latitude,
                    currentLng = location.longitude,
                    speedKmh = location.speed.toInt().coerceAtLeast(0),
                    delayMinutes = 0, // GPS can't determine delay
                    lastUpdated = java.time.Instant.now(),
                    nextStationCode = "",
                    nextStationName = "",
                    estimatedArrivalNext = null,
                    progressPercent = 0f,
                )

                TrackingResult.Success(position, stations)
            } catch (e: SecurityException) {
                TrackingResult.Error("GPS permission not granted: ${e.message}", e)
            } catch (e: Exception) {
                TrackingResult.Error("GPS tracking failed: ${e.message}", e)
            }
        }
    }

    private suspend fun getCurrentLocation(): Location? {
        return suspendCancellableCoroutine { continuation ->
            val cancellationToken = CancellationTokenSource()
            try {
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationToken.token,
                ).addOnSuccessListener { location ->
                    continuation.resume(location)
                }.addOnFailureListener {
                    continuation.resume(null)
                }
            } catch (e: SecurityException) {
                continuation.resume(null)
            }
        }
    }

    private fun findNearestStation(location: Location, stations: List<TrackingStation>): TrackingStation? {
        if (stations.isEmpty()) return null
        return stations.minByOrNull { station ->
            val results = FloatArray(1)
            Location.distanceBetween(
                location.latitude, location.longitude,
                station.lat, station.lng,
                results,
            )
            results[0]
        }
    }
}