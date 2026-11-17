package com.ticketreminder.tracking

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Robust tests for PositionInterpolator.
 */
class PositionInterpolatorTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val journeyDate = LocalDate.of(2026, 12, 25)

    private fun schedule(vararg stops: PositionInterpolator.ScheduleEntry) = stops.toList()

    private fun entry(
        code: String,
        name: String,
        lat: Double,
        lng: Double,
        arr: String?,
        dep: String?,
        dayOffset: Int = 0,
    ) = PositionInterpolator.ScheduleEntry(
        stationCode = code,
        stationName = name,
        lat = lat,
        lng = lng,
        arrivalTime = arr?.let { LocalTime.parse(it) },
        departureTime = dep?.let { LocalTime.parse(it) },
        dayOffset = dayOffset,
    )

    @Test
    fun `calculateDistance returns correct distance between Mumbai and Delhi`() {
        // Mumbai (19.076, 72.877) to Delhi (28.614, 77.209) ≈ 1150 km
        val distance = PositionInterpolator.calculateDistance(19.076, 72.877, 28.614, 77.209)
        assertTrue("Expected ~1150 km, got $distance", distance in 1100.0..1200.0)
    }

    @Test
    fun `calculateDistance returns 0 for same point`() {
        val distance = PositionInterpolator.calculateDistance(19.076, 72.877, 19.076, 72.877)
        assertEquals(0.0, distance, 0.001)
    }

    @Test
    fun `calculateDistance returns small distance for nearby points`() {
        // ~1 km apart
        val distance = PositionInterpolator.calculateDistance(19.076, 72.877, 19.085, 72.877)
        assertTrue("Expected ~1 km, got $distance", distance in 0.5..1.5)
    }

    @Test
    fun `interpolate returns null for empty schedule`() {
        val result = PositionInterpolator.interpolate(emptyList(), ZonedDateTime.now(zone), journeyDate)
        assertNull(result)
    }

    @Test
    fun `interpolate returns null for single stop`() {
        val schedule = listOf(entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"))
        val result = PositionInterpolator.interpolate(schedule, ZonedDateTime.now(zone), journeyDate)
        assertNull(result)
    }

    @Test
    fun `interpolate returns first station before first departure`() {
        val schedule = listOf(
            entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"),
            entry("BVI", "Borivali", 19.229, 72.857, "06:43", "06:45"),
        )
        val now = journeyDate.atTime(5, 0).atZone(zone) // 5 AM, before 6:20 departure
        val result = PositionInterpolator.interpolate(schedule, now, journeyDate)
        assertNotNull(result)
        assertEquals("MMCT", result!!.currentStationCode)
        assertEquals(0f, result.progressPercent, 0.001f)
        assertEquals(StationStatus.UPCOMING, result.status)
    }

    @Test
    fun `interpolate returns last station after last arrival`() {
        val schedule = listOf(
            entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"),
            entry("BVI", "Borivali", 19.229, 72.857, "06:43", "06:45"),
        )
        val now = journeyDate.atTime(12, 0).atZone(zone) // Noon, after last arrival
        val result = PositionInterpolator.interpolate(schedule, now, journeyDate)
        assertNotNull(result)
        assertEquals("BVI", result!!.currentStationCode)
        assertEquals(1f, result.progressPercent, 0.001f)
        assertEquals(StationStatus.PASSED, result.status)
    }

    @Test
    fun `interpolate returns intermediate position between stations`() {
        val schedule = listOf(
            entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"),
            entry("BVI", "Borivali", 19.229, 72.857, "06:43", "06:45"),
        )
        // 6:33 AM — halfway between 6:20 and 6:43
        val now = journeyDate.atTime(6, 33).atZone(zone)
        val result = PositionInterpolator.interpolate(schedule, now, journeyDate)
        assertNotNull(result)
        assertEquals("MMCT", result!!.currentStationCode)
        assertEquals("BVI", result.nextStationCode)
        // Should be roughly halfway
        assertTrue("Progress should be between 0 and 1", result.progressPercent > 0f && result.progressPercent < 1f)
        // Lat should be between Mumbai and Borivali
        assertTrue("Lat should be between stations", result.lat in 18.97..19.229)
        assertTrue("Lng should be between stations", result.lng in 72.82..72.857)
    }

    @Test
    fun `interpolate returns at-station position during halt`() {
        val schedule = listOf(
            entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"),
            entry("BVI", "Borivali", 19.229, 72.857, "06:43", "06:45"),
            entry("ST", "Surat", 21.20, 72.84, "09:21", "09:24"),
        )
        // 6:44 AM — during Borivali halt (6:43-6:45)
        val now = journeyDate.atTime(6, 44).atZone(zone)
        val result = PositionInterpolator.interpolate(schedule, now, journeyDate)
        assertNotNull(result)
        assertEquals("BVI", result!!.currentStationCode)
        assertEquals(StationStatus.CURRENT, result.status)
        assertEquals(0, result.speedKmh) // Stationary during halt
    }

    @Test
    fun `buildTimeline marks passed stations correctly`() {
        val schedule = listOf(
            entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"),
            entry("BVI", "Borivali", 19.229, 72.857, "06:43", "06:45"),
            entry("ST", "Surat", 21.20, 72.84, "09:21", "09:24"),
        )
        val now = journeyDate.atTime(7, 0).atZone(zone) // After Borivali departure
        val timeline = PositionInterpolator.buildTimeline(schedule, now, journeyDate)
        assertEquals(3, timeline.size)
        assertEquals(StationStatus.PASSED, timeline[0].status) // MMCT passed
        assertEquals(StationStatus.PASSED, timeline[1].status) // BVI passed
        assertEquals(StationStatus.UPCOMING, timeline[2].status) // ST upcoming
    }

    @Test
    fun `buildTimeline marks current station correctly`() {
        val schedule = listOf(
            entry("MMCT", "Mumbai Central", 18.97, 72.82, null, "06:20"),
            entry("BVI", "Borivali", 19.229, 72.857, "06:43", "06:45"),
            entry("ST", "Surat", 21.20, 72.84, "09:21", "09:24"),
        )
        val now = journeyDate.atTime(6, 44).atZone(zone) // During Borivali halt
        val timeline = PositionInterpolator.buildTimeline(schedule, now, journeyDate)
        assertEquals(StationStatus.PASSED, timeline[0].status)
        assertEquals(StationStatus.CURRENT, timeline[1].status)
        assertEquals(StationStatus.UPCOMING, timeline[2].status)
    }

    @Test
    fun `buildTimeline handles day offset for overnight trains`() {
        val schedule = listOf(
            entry("NDLS", "New Delhi", 28.61, 77.21, null, "21:00", dayOffset = 0),
            entry("BCT", "Mumbai Central", 18.97, 72.82, "08:30", null, dayOffset = 1),
        )
        val now = journeyDate.plusDays(1).atTime(5, 0).atZone(zone)
        val timeline = PositionInterpolator.buildTimeline(schedule, now, journeyDate)
        assertEquals(2, timeline.size)
        assertEquals(StationStatus.PASSED, timeline[0].status) // NDLS passed
        assertEquals(StationStatus.UPCOMING, timeline[1].status) // BCT upcoming
    }

    @Test
    fun `interpolate handles multi-day journey`() {
        val schedule = listOf(
            entry("NDLS", "New Delhi", 28.61, 77.21, null, "21:00", dayOffset = 0),
            entry("BCT", "Mumbai Central", 18.97, 72.82, "08:30", null, dayOffset = 1),
        )
        val now = journeyDate.plusDays(1).atTime(0, 0).atZone(zone) // Midnight between days
        val result = PositionInterpolator.interpolate(schedule, now, journeyDate)
        assertNotNull(result)
        assertEquals("NDLS", result!!.currentStationCode)
        assertEquals("BCT", result.nextStationCode)
    }
}