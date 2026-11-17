package com.ticketreminder.tracking

import android.content.Context
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Live tracking source using mobile network cell tower data.
 *
 * Inspired by "Where is my train" app approach:
 * - Uses TelephonyManager to get current cell tower info
 * - Maps cell tower IDs to known locations along the train route
 * - Determines train position based on which cell tower the phone is connected to
 *
 * This works because trains follow fixed routes and cell towers
 * are at known locations. When a train passes near a tower, the
 * phone connects to it, revealing the train's approximate position.
 *
 * Requires ACCESS_FINE_LOCATION or ACCESS_COARSE_LOCATION permission
 * (for cell info access on Android 10+).
 *
 * Best for: When user is traveling on the train and doesn't want
 * to use GPS (battery saving).
 */
class CellTowerTrackingSource(
    private val context: Context,
    private val stations: List<TrackingStation> = emptyList(),
    private val cellTowerLocations: Map<String, Pair<Double, Double>> = emptyMap(),
) : LiveTrackingSource {

    override val sourceName: String = "Cell Tower"

    private val telephonyManager: TelephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        return withContext(Dispatchers.IO) {
            try {
                val cellInfo = getCellInfo() ?: return@withContext TrackingResult.NoData

                // Get the serving cell tower ID
                val cellId = getCellId(cellInfo) ?: return@withContext TrackingResult.NoData

                // Look up tower location
                val towerLocation = cellTowerLocations[cellId]
                    ?: return@withContext TrackingResult.NoData

                // Find nearest station to this tower
                val nearestStation = findNearestStation(towerLocation.first, towerLocation.second, stations)
                    ?: return@withContext TrackingResult.NoData

                val position = LiveTrainPosition(
                    trainNumber = trainNumber,
                    currentStationCode = nearestStation.code,
                    currentStationName = nearestStation.name,
                    currentLat = towerLocation.first,
                    currentLng = towerLocation.second,
                    speedKmh = 0, // Cell tower can't determine speed
                    delayMinutes = 0, // Cell tower can't determine delay
                    lastUpdated = java.time.Instant.now(),
                    nextStationCode = "",
                    nextStationName = "",
                    estimatedArrivalNext = null,
                    progressPercent = 0f,
                )

                TrackingResult.Success(position, stations)
            } catch (e: SecurityException) {
                TrackingResult.Error("Cell tower permission not granted: ${e.message}", e)
            } catch (e: Exception) {
                TrackingResult.Error("Cell tower tracking failed: ${e.message}", e)
            }
        }
    }

    private fun getCellInfo(): CellInfo? {
        return try {
            val cellInfoList = telephonyManager.allCellInfo
            cellInfoList?.firstOrNull { it.isRegistered }
        } catch (e: SecurityException) {
            null
        }
    }

    @android.annotation.TargetApi(android.os.Build.VERSION_CODES.Q)
    private fun getCellId(cellInfo: CellInfo): String? {
        return when (cellInfo) {
            is CellInfoGsm -> cellInfo.cellIdentity.cid.toString()
            is CellInfoLte -> cellInfo.cellIdentity.ci.toString()
            is CellInfoWcdma -> cellInfo.cellIdentity.cid.toString()
            is CellInfoNr -> {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    (cellInfo.cellIdentity as android.telephony.CellIdentityNr).nci.toString()
                } else {
                    "unknown"
                }
            }
            else -> null
        }
    }

    private fun findNearestStation(lat: Double, lng: Double, stations: List<TrackingStation>): TrackingStation? {
        if (stations.isEmpty()) return null
        return stations.minByOrNull { station ->
            val results = FloatArray(1)
            android.location.Location.distanceBetween(
                lat, lng,
                station.lat, station.lng,
                results,
            )
            results[0]
        }
    }
}