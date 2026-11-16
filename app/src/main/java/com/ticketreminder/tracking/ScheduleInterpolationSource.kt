package com.ticketreminder.tracking

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Live tracking source using schedule-based interpolation.
 *
 * Estimates the train's current position based on:
 * 1. The train's schedule (station arrival/departure times)
 * 2. The current time
 * 3. Interpolation between consecutive stations
 *
 * This is the fallback when no live data is available (offline mode).
 * The position is an estimate, not real-time.
 *
 * Inspired by Railly's approach: "India publishes no open live-position
 * feed, so Railly projects each train along its real route from the
 * published timetable and models delays the way they accumulate."
 */
class ScheduleInterpolationSource(
    private val stations: List<TrackingStation>,
    private val schedule: List<ScheduleStop>,
) : LiveTrackingSource {

    override val sourceName: String = "Schedule Estimate"

    data class ScheduleStop(
        val stationCode: String,
        val stationName: String,
        val lat: Double,
        val lng: Double,
        val arrivalTime: LocalTime?,
        val departureTime: LocalTime?,
        val dayOffset: Int = 0,
    )

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
        val now = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
        val journeyLocalDate = LocalDate.parse(journeyDate)

        if (schedule.isEmpty()) {
            return TrackingResult.NoData
        }

        // Find current position based on schedule
        val position = interpolatePosition(now, journeyLocalDate, schedule)
            ?: return TrackingResult.NoData

        // Build station timeline with estimated statuses
        val stationsWithStatus = buildStationTimeline(now, journeyLocalDate, schedule)

        return TrackingResult.Success(position, stationsWithStatus)
    }

    private fun interpolatePosition(
        now: ZonedDateTime,
        journeyDate: LocalDate,
        schedule: List<ScheduleStop>,
    ): LiveTrainPosition? {
        if (schedule.size < 2) return null

        // Convert schedule times to ZonedDateTime for comparison
        val scheduleWithTimes = schedule.map { stop ->
            val baseDate = journeyDate.plusDays(stop.dayOffset.toLong())
            val depTime = stop.departureTime ?: stop.arrivalTime ?: return@map null
            val arrTime = stop.arrivalTime ?: stop.departureTime ?: return@map null
            Triple(stop, baseDate.atTime(depTime).atZone(ZoneId.of("Asia/Kolkata")), baseDate.atTime(arrTime).atZone(ZoneId.of("Asia/Kolkata")))
        }.filterNotNull()

        if (scheduleWithTimes.isEmpty()) return null

        // Check if before first departure
        val firstDep = scheduleWithTimes.first().second
        if (now.isBefore(firstDep)) {
            val firstStop = scheduleWithTimes.first().first
            return LiveTrainPosition(
                trainNumber = "",
                currentStationCode = firstStop.stationCode,
                currentStationName = firstStop.stationName,
                currentLat = firstStop.lat,
                currentLng = firstStop.lng,
                speedKmh = 0,
                delayMinutes = 0,
                lastUpdated = java.time.Instant.now(),
                nextStationCode = scheduleWithTimes.getOrNull(1)?.first?.stationCode ?: "",
                nextStationName = scheduleWithTimes.getOrNull(1)?.first?.stationName ?: "",
                estimatedArrivalNext = scheduleWithTimes.getOrNull(1)?.third,
                progressPercent = 0f,
            )
        }

        // Check if after last arrival
        val lastArr = scheduleWithTimes.last().third
        if (now.isAfter(lastArr)) {
            val lastStop = scheduleWithTimes.last().first
            return LiveTrainPosition(
                trainNumber = "",
                currentStationCode = lastStop.stationCode,
                currentStationName = lastStop.stationName,
                currentLat = lastStop.lat,
                currentLng = lastStop.lng,
                speedKmh = 0,
                delayMinutes = 0,
                lastUpdated = java.time.Instant.now(),
                nextStationCode = "",
                nextStationName = "",
                estimatedArrivalNext = null,
                progressPercent = 1f,
            )
        }

        // Find the segment the train is currently on
        for (i in 0 until scheduleWithTimes.size - 1) {
            val (stop1, dep1, _) = scheduleWithTimes[i]
            val (stop2, _, arr2) = scheduleWithTimes[i + 1]

            if (now.isAfter(dep1) && now.isBefore(arr2)) {
                // Train is between stop1 and stop2
                val segmentDuration = java.time.Duration.between(dep1, arr2).toMillis().toFloat()
                val elapsed = java.time.Duration.between(dep1, now).toMillis().toFloat()
                val fraction = if (segmentDuration > 0) elapsed / segmentDuration else 0f

                val lat = stop1.lat + (stop2.lat - stop1.lat) * fraction
                val lng = stop1.lng + (stop2.lng - stop1.lng) * fraction

                return LiveTrainPosition(
                    trainNumber = "",
                    currentStationCode = stop1.stationCode,
                    currentStationName = stop1.stationName,
                    currentLat = lat,
                    currentLng = lng,
                    speedKmh = 0,
                    delayMinutes = 0,
                    lastUpdated = java.time.Instant.now(),
                    nextStationCode = stop2.stationCode,
                    nextStationName = stop2.stationName,
                    estimatedArrivalNext = arr2,
                    progressPercent = (i + fraction) / (scheduleWithTimes.size - 1),
                )
            }
        }

        return null
    }

    private fun buildStationTimeline(
        now: ZonedDateTime,
        journeyDate: LocalDate,
        schedule: List<ScheduleStop>,
    ): List<TrackingStation> {
        return schedule.map { stop ->
            val baseDate = journeyDate.plusDays(stop.dayOffset.toLong())
            val arrTime = stop.arrivalTime ?: stop.departureTime
            val depTime = stop.departureTime ?: stop.arrivalTime
            val arrZdt = arrTime?.let { baseDate.atTime(it).atZone(ZoneId.of("Asia/Kolkata")) }
            val depZdt = depTime?.let { baseDate.atTime(it).atZone(ZoneId.of("Asia/Kolkata")) }

            val status = when {
                depZdt != null && now.isAfter(depZdt) -> StationStatus.PASSED
                arrZdt != null && now.isAfter(arrZdt) && (depZdt == null || now.isBefore(depZdt)) -> StationStatus.CURRENT
                else -> StationStatus.UPCOMING
            }

            TrackingStation(
                code = stop.stationCode,
                name = stop.stationName,
                lat = stop.lat,
                lng = stop.lng,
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