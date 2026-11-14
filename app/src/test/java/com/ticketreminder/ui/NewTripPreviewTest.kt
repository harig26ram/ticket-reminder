package com.ticketreminder.ui

import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.core.TravelClass
import com.ticketreminder.core.fixedClock
import com.ticketreminder.data.Route
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Unit test for NewTripScreen preview functionality.
 *
 * Tests the ReminderEngine.compute logic that powers the preview:
 * 1. With fixed clock 2026-01-01 and journey date 2026-01-20 → 4 preview cards with computed fire times
 * 2. With clock 2026-02-01 and journey date 2026-01-20 (past) → all reminders SKIPPED
 */
class NewTripPreviewTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    private fun clockAt(date: String, time: String) = fixedClock(date, time, ist)

    @Test
    fun `preview shows 4 reminder cards with correct fire times for future date`() {
        // Given: a route and clock at 2026-01-01
        // Using journey date 2026-03-21 so all reminders are PENDING (after clock)
        val clock = clockAt("2026-01-01", "10:00")

        val route = Route(
            id = 1L,
            name = "NDLS-BCT Rajdhani",
            trainNumber = "12951",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(16, 55),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = TravelClass.THREE_TIER,
            tatkalEnabled = true,
            scheduleCached = false,
            createdAt = Instant.now(),
        )

        val journeyDate = LocalDate.of(2026, 3, 21)

        // When: compute reminders via ReminderEngine
        val routeDraft = route.toDraft()
        val reminders = ReminderEngine.compute(routeDraft, journeyDate, clock)

        // Then: verify 4 reminder cards with correct fire times
        assertThat("Should have 4 reminders", reminders.size == 4)

        // Verify each reminder type and fire time
        val arp = reminders.first { it.type == ReminderType.ARP }
        val booking = reminders.first { it.type == ReminderType.BOOKING }
        val tatkal = reminders.first { it.type == ReminderType.TATKAL }
        val chart = reminders.first { it.type == ReminderType.CHART }

        // ARP: D-61 @09:00 = 2026-01-19 09:00
        assertThat("ARP fireAt", arp.fireAt.toString(), containsString("2026-01-19T09:00"))
        assertThat("ARP state PENDING", arp.state == AlertState.PENDING)

        // BOOKING: D-60 @07:55 = 2026-01-20 07:55
        assertThat("BOOKING fireAt", booking.fireAt.toString(), containsString("2026-01-20T07:55"))
        assertThat("BOOKING state PENDING", booking.state == AlertState.PENDING)

        // TATKAL: AC class, D-1 @09:00 = 2026-03-20 09:00
        assertThat("TATKAL fireAt", tatkal.fireAt.toString(), containsString("2026-03-20T09:00"))
        assertThat("TATKAL state PENDING", tatkal.state == AlertState.PENDING)

        // CHART: departure 16:55 >= 14:00, so 10h before = 2026-03-21 06:55
        assertThat("CHART fireAt", chart.fireAt.toString(), containsString("2026-03-21T06:55"))
        assertThat("CHART state PENDING", chart.state == AlertState.PENDING)

        // Verify all reminders are PENDING (not SKIPPED)
        assertThat("All reminders PENDING", reminders.all { it.state == AlertState.PENDING })
    }

    @Test
    fun `all reminders SKIPPED when journey date is in past`() {
        // Given: clock at 2026-02-01, journey date 2026-01-20 (past)
        val clock = clockAt("2026-02-01", "10:00")

        val route = Route(
            id = 1L,
            name = "NDLS-BCT Rajdhani",
            trainNumber = "12951",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(16, 55),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = TravelClass.THREE_TIER,
            tatkalEnabled = true,
            scheduleCached = false,
            createdAt = Instant.now(),
        )

        val journeyDate = LocalDate.of(2026, 1, 20)

        // When: compute reminders via ReminderEngine
        val routeDraft = route.toDraft()
        val reminders = ReminderEngine.compute(routeDraft, journeyDate, clock)

        // Then: verify all reminders are SKIPPED
        assertThat("Should have 4 reminders", reminders.size == 4)
        assertThat("All reminders SKIPPED", reminders.all { it.state == AlertState.SKIPPED })

        // Journey date is past relative to clock
        assertThat("Journey date is past relative to clock", journeyDate.isBefore(clock.now.toLocalDate()) || journeyDate.isEqual(clock.now.toLocalDate()))
    }

    @Test
    fun `reminder titles and bodies contain train info`() {
        val clock = clockAt("2026-01-01", "10:00")

        val route = Route(
            id = 1L,
            name = "NDLS-BCT Rajdhani",
            trainNumber = "12951",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(16, 55),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = TravelClass.THREE_TIER,
            tatkalEnabled = true,
            scheduleCached = false,
            createdAt = Instant.now(),
        )

        val journeyDate = LocalDate.of(2026, 1, 20)
        val routeDraft = route.toDraft()
        val reminders = ReminderEngine.compute(routeDraft, journeyDate, clock)

        // ARP body contains train number and date
        val arp = reminders.first { it.type == ReminderType.ARP }
        assertThat("ARP body has train number", arp.body, containsString("12951"))
        assertThat("ARP body has date", arp.body, containsString("20/01/2026"))

        // BOOKING body
        val booking = reminders.first { it.type == ReminderType.BOOKING }
        assertThat("BOOKING body has train number", booking.body, containsString("12951"))

        // TATKAL body - AC class should mention 10:00 AM
        val tatkal = reminders.first { it.type == ReminderType.TATKAL }
        assertThat("TATKAL body has 10:00 AM", tatkal.body, containsString("10:00 AM"))
        assertThat("TATKAL body has train number", tatkal.body, containsString("12951"))

        // CHART body
        val chart = reminders.first { it.type == ReminderType.CHART }
        assertThat("CHART body has train number", chart.body, containsString("12951"))
    }
}