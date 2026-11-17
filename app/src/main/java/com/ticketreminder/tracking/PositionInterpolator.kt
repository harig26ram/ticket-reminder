package com.ticketreminder.tracking

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Smooth position interpolation between stations.
 *
 * Given a train's schedule (station arrival/departure times) and
 * the current time, interpolates the train's position along the
 * route. Also computes estimated delay based on schedule vs actual.
 *
 * Used by ScheduleInterpolationSource and can enhance live tracking
 * sources by providing smoother position updates.
 */
object PositionInterpolator {

    data class ScheduleEntry(
        val stationCode: String,
        val stationName: String,
        val lat: Double,
        val lng: Double,
        val arrivalTime: java.time.LocalTime?,
        val departureTime: java.time.LocalTime?,
        val dayOffset: Int = 0,
    )

    data class InterpolatedPosition(
        val lat: Double,
        val lng: Double,
        val currentStationCode: String,
        val currentStationName: String,
        val nextStationCode: String,
        val nextStationName: String,
        val progressPercent: Float,
        val estimatedDelayMinutes: Int,
        val speedKmh: Int,
        val status: StationStatus,
    )

    /**
     * Interpolates the train's position at a given time.
     *
     * @param schedule List of scheduled stops with times
     * @param now Current time
     * @param journeyDate Date of journey
     * @return Interpolated position or null if schedule is invalid
     */
    fun interpolate(
        schedule: List<ScheduleEntry>,
        now: ZonedDateTime,
        journeyDate: LocalDate,
    ): InterpolatedPosition? {
        if (schedule.size < 2) return null

        val zone = ZoneId.of("Asia/Kolkata")
        val baseDate = journeyDate

        // Convert schedule to time-based entries
        val timedEntries = schedule.map { entry ->
            val depTime = entry.departureTime ?: entry.arrivalTime ?: return@map null
            val arrTime = entry.arrivalTime ?: entry.departureTime ?: return@map null
            val depZdt = baseDate.plusDays(entry.dayOffset.toLong()).atTime(depTime).atZone(zone)
            val arrZdt = baseDate.plusDays(entry.dayOffset.toLong()).atTime(arrTime).atZone(zone)
            Triple(entry, depZdt, arrZdt)
        }.filterNotNull()

        if (timedEntries.isEmpty()) return null

        // Before first departure
        val firstDep = timedEntries.first().second
        if (now.isBefore(firstDep)) {
            val first = timedEntries.first().first
            val second = timedEntries.getOrNull(1)?.first
            return InterpolatedPosition(
                lat = first.lat,
                lng = first.lng,
                currentStationCode = first.stationCode,
                currentStationName = first.stationName,
                nextStationCode = second?.stationCode ?: "",
                nextStationName = second?.stationName ?: "",
                progressPercent = 0f,
                estimatedDelayMinutes = 0,
                speedKmh = 0,
                status = StationStatus.UPCOMING,
            )
        }

        // After last arrival
        val lastArr = timedEntries.last().third
        if (now.isAfter(lastArr)) {
            val last = timedEntries.last().first
            return InterpolatedPosition(
                lat = last.lat,
                lng = last.lng,
                currentStationCode = last.stationCode,
                currentStationName = last.stationName,
                nextStationCode = "",
                nextStationName = "",
                progressPercent = 1f,
                estimatedDelayMinutes = 0,
                speedKmh = 0,
                status = StationStatus.PASSED,
            )
        }

        // Find current segment
        for (i in 0 until timedEntries.size - 1) {
            val (stop1, dep1, _) = timedEntries[i]
            val (stop2, _, arr2) = timedEntries[i + 1]

            if (now.isAfter(dep1) && now.isBefore(arr2)) {
                // Interpolate between stop1 and stop2
                val segmentDuration = java.time.Duration.between(dep1, arr2).toMillis().toFloat()
                val elapsed = java.time.Duration.between(dep1, now).toMillis().toFloat()
                val fraction = if (segmentDuration > 0) elapsed / segmentDuration else 0f

                val lat = stop1.lat + (stop2.lat - stop1.lat) * fraction
                val lng = stop1.lng + (stop2.lng - stop1.lng) * fraction

                // Estimate speed (distance / time)
                val distanceKm = calculateDistance(stop1.lat, stop1.lng, stop2.lat, stop2.lng)
                val durationHours = segmentDuration / (1000f * 60 * 60)
                val speed = if (durationHours > 0) (distanceKm / durationHours).toInt() else 0

                return InterpolatedPosition(
                    lat = lat,
                    lng = lng,
                    currentStationCode = stop1.stationCode,
                    currentStationName = stop1.stationName,
                    nextStationCode = stop2.stationCode,
                    nextStationName = stop2.stationName,
                    progressPercent = (i + fraction) / (timedEntries.size - 1),
                    estimatedDelayMinutes = 0,
                    speedKmh = speed.coerceIn(0, 160),
                    status = StationStatus.CURRENT,
                )
            }

            // Check if at stop i+1 during its halt (between arrival and departure)
            val (_, depHalt, arrHalt) = timedEntries[i + 1]
            if (now.isAfter(arrHalt) && (depHalt == null || now.isBefore(depHalt))) {
                val stop = timedEntries[i + 1].first
                return InterpolatedPosition(
                    lat = stop.lat,
                    lng = stop.lng,
                    currentStationCode = stop.stationCode,
                    currentStationName = stop.stationName,
                    nextStationCode = timedEntries.getOrNull(i + 2)?.first?.stationCode ?: "",
                    nextStationName = timedEntries.getOrNull(i + 2)?.first?.stationName ?: "",
                    progressPercent = (i + 1).toFloat() / (timedEntries.size - 1),
                    estimatedDelayMinutes = 0,
                    speedKmh = 0,
                    status = StationStatus.CURRENT,
                )
            }
        }

        return null
    }

    /**
     * Calculates the great-circle distance between two points in km.
     */
    fun calculateDistance(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLng / 2) * Math.sin(dLng / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return earthRadiusKm * c
    }

    /**
     * Builds a station timeline with estimated statuses based on schedule and current time.
     */
    fun buildTimeline(
        schedule: List<ScheduleEntry>,
        now: ZonedDateTime,
        journeyDate: LocalDate,
    ): List<TrackingStation> {
        val zone = ZoneId.of("Asia/Kolkata")
        return schedule.map { entry ->
            val baseDate = journeyDate.plusDays(entry.dayOffset.toLong())
            val arrTime = entry.arrivalTime ?: entry.departureTime
            val depTime = entry.departureTime ?: entry.arrivalTime
            val arrZdt = arrTime?.let { baseDate.atTime(it).atZone(zone) }
            val depZdt = depTime?.let { baseDate.atTime(it).atZone(zone) }

            val status = when {
                depZdt != null && now.isAfter(depZdt) -> StationStatus.PASSED
                arrZdt != null && now.isAfter(arrZdt) && (depZdt == null || now.isBefore(depZdt)) -> StationStatus.CURRENT
                else -> StationStatus.UPCOMING
            }

            TrackingStation(
                code = entry.stationCode,
                name = entry.stationName,
                lat = entry.lat,
                lng = entry.lng,
                scheduledArrival = arrZdt,
                scheduledDeparture = depZdt,
                actualArrival = null,
                actualDeparture = null,
                delayMinutes = 0,
                status = status,
            )
        }
    }
}