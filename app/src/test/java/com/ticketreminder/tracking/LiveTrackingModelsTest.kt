package com.ticketreminder.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/**
 * Unit tests for live tracking data models and composite source.
 */
class LiveTrackingModelsTest {

    @Test
    fun `LiveTrainPosition holds all fields correctly`() {
        val position = LiveTrainPosition(
            trainNumber = "12009",
            currentStationCode = "BVI",
            currentStationName = "Borivali",
            currentLat = 19.229,
            currentLng = 72.857,
            speedKmh = 72,
            delayMinutes = 15,
            lastUpdated = java.time.Instant.now(),
            nextStationCode = "VAPI",
            nextStationName = "Vapi",
            estimatedArrivalNext = null,
            progressPercent = 0.35f,
        )
        assertEquals("12009", position.trainNumber)
        assertEquals("BVI", position.currentStationCode)
        assertEquals(72, position.speedKmh)
        assertEquals(15, position.delayMinutes)
        assertEquals(0.35f, position.progressPercent, 0.001f)
    }

    @Test
    fun `TrackingStation status enum has all values`() {
        val statuses = StationStatus.values()
        assertEquals(4, statuses.size)
        assertTrue(statuses.contains(StationStatus.PASSED))
        assertTrue(statuses.contains(StationStatus.CURRENT))
        assertTrue(statuses.contains(StationStatus.UPCOMING))
        assertTrue(statuses.contains(StationStatus.SKIPPED))
    }

    @Test
    fun `TrackingResult sealed class has all variants`() {
        val success = TrackingResult.Success(
            LiveTrainPosition(
                trainNumber = "12009",
                currentStationCode = "BVI",
                currentStationName = "Borivali",
                currentLat = 19.229,
                currentLng = 72.857,
                speedKmh = 72,
                delayMinutes = 0,
                lastUpdated = java.time.Instant.now(),
                nextStationCode = "VAPI",
                nextStationName = "Vapi",
                estimatedArrivalNext = null,
                progressPercent = 0.35f,
            ),
            emptyList(),
        )
        assertTrue(success is TrackingResult.Success)
        assertTrue(TrackingResult.NoData is TrackingResult)
        assertTrue(TrackingResult.Loading is TrackingResult)
        assertTrue(TrackingResult.Error("test") is TrackingResult)
    }

    @Test
    fun `TrackingStation holds all fields correctly`() {
        val station = TrackingStation(
            code = "BVI",
            name = "Borivali",
            lat = 19.229,
            lng = 72.857,
            scheduledArrival = null,
            scheduledDeparture = null,
            actualArrival = null,
            actualDeparture = null,
            delayMinutes = 0,
            status = StationStatus.CURRENT,
        )
        assertEquals("BVI", station.code)
        assertEquals("Borivali", station.name)
        assertEquals(StationStatus.CURRENT, station.status)
        assertEquals(0, station.delayMinutes)
    }
}