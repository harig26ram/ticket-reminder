package com.ticketreminder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderEngineTest {
    private val ist = ZoneId.of("Asia/Kolkata")

    private fun clockAt(date: String, time: String) = fixedClock(date, time, ist)

    private fun draft(trainNumber: String, dep: String, arr: String, cls: TravelClass, tatkal: Boolean) =
        RouteDraft(trainNumber, "Test $trainNumber", "", "", LocalTime.parse(dep), LocalTime.parse(arr), cls, tatkal)

    @Test
    fun `arp alert fires at 09_00 on D-61`() {
        // Journey 2026-03-21: ARP booking opens 60 days before the journey, excluding
        // the journey date, i.e. 2026-01-20 at 08:00 IST. The "tomorrow" alert fires
        // at 09:00 on D-61 = 2026-01-19, and is PENDING relative to the 2026-01-01 clock.
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 3, 21), clockAt("2026-01-01", "10:00"))
        val arp = rems.first { it.type == ReminderType.ARP }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 9, 0, 0, 0, ist), arp.fireAt)
        assertEquals(AlertState.PENDING, arp.state)
    }

    @Test
    fun `booking alert fires at 07_55 on D-60`() {
        // Booking morning: booking opens 2026-01-20 at 08:00 IST (D-60 of the
        // 2026-03-21 journey); the alert fires 5 minutes earlier at 07:55, PENDING.
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 3, 21), clockAt("2026-01-01", "10:00"))
        val booking = rems.first { it.type == ReminderType.BOOKING }
        assertEquals(ZonedDateTime.of(2026, 1, 20, 7, 55, 0, 0, ist), booking.fireAt)
        assertEquals(AlertState.PENDING, booking.state)
    }

    @Test
    fun `tatkal AC alert 09_00 on D-1`() {
        // AC tatkal opens 1 day before journey at 10:00 AM; alert 1 hour before → 09:00 on D-1.
        val route = draft("12009", "06:10", "08:35", TravelClass.THREE_TIER, tatkal = true)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
        val tatkal = rems.first { it.type == ReminderType.TATKAL }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 9, 0, 0, 0, ist), tatkal.fireAt)
        assertEquals(AlertState.PENDING, tatkal.state)
    }

    @Test
    fun `tatkal non-AC alert 10_00 on D-1`() {
        // Non-AC tatkal opens 1 day before journey at 11:00 AM; alert 1 hour before → 10:00 on D-1.
        val route = draft("12009", "06:10", "08:35", TravelClass.SLEEPER, tatkal = true)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
        val tatkal = rems.first { it.type == ReminderType.TATKAL }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 10, 0, 0, 0, ist), tatkal.fireAt)
        assertEquals(AlertState.PENDING, tatkal.state)
    }

    @Test
    fun `tatkal omitted when disabled`() {
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
        assertEquals(listOf(ReminderType.ARP, ReminderType.BOOKING, ReminderType.CHART), rems.map { it.type })
    }

    @Test
    fun `chart 10h before for 15_00 departure`() {
        // Departures >= 14:00 prepare the chart 10 h before: 15:00 dep → 05:00 same day.
        val route = draft("12009", "15:00", "05:00", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
        val chart = rems.first { it.type == ReminderType.CHART }
        assertEquals(ZonedDateTime.of(2026, 1, 20, 5, 0, 0, 0, ist), chart.fireAt)
    }

    @Test
    fun `chart 10h before for 04_30 departure`() {
        // Departures < 05:00 also use the 10 h rule: 04:30 dep → 18:30 the previous day.
        val route = draft("12009", "04:30", "18:30", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
        val chart = rems.first { it.type == ReminderType.CHART }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 18, 30, 0, 0, ist), chart.fireAt)
    }

    @Test
    fun `chart 20_00 previous night for 09_00 departure`() {
        // Departures in [05:00, 14:00) prepare the chart the previous night at 20:00.
        val route = draft("12009", "09:00", "20:00", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
        val chart = rems.first { it.type == ReminderType.CHART }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 20, 0, 0, 0, ist), chart.fireAt)
    }

    @Test
    fun `leap year D-61`() {
        // Verified arithmetic: 2028-03-01 minus 61 days = 2027-12-31 (the 61-day
        // span crosses leap day, 2028-02-29); booking morning (D-60) is 2028-01-01.
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2028, 3, 1), clockAt("2027-12-01", "10:00"))
        val arp = rems.first { it.type == ReminderType.ARP }
        assertEquals(ZonedDateTime.of(2027, 12, 31, 9, 0, 0, 0, ist), arp.fireAt)
        assertEquals(AlertState.PENDING, arp.state)
        val booking = rems.first { it.type == ReminderType.BOOKING }
        assertEquals(ZonedDateTime.of(2028, 1, 1, 7, 55, 0, 0, ist), booking.fireAt)
    }

    @Test
    fun `past reminders returned with state SKIPPED`() {
        // Clock 2026-01-21 09:00 is after every fire time of a 2026-01-20 journey
        // (ARP 2025-11-20, booking 2025-11-21, tatkal 2026-01-19, chart 2026-01-19
        // 20:00) — all four are emitted with SKIPPED, never fired late.
        val route = draft("12009", "06:10", "08:35", TravelClass.SLEEPER, tatkal = true)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-21", "09:00"))
        assertEquals(4, rems.size)
        assertTrue(rems.all { it.state == AlertState.SKIPPED })
    }

    @Test
    fun `all times pinned to IST regardless of clock zone`() {
        // A clock in Europe/Paris must not shift any fire time: every fireAt stays
        // an Asia/Kolkata ZonedDateTime and tatkal remains PENDING (2026-01-19 is
        // after 2026-01-01 in any zone).
        val paris = ZoneId.of("Europe/Paris")
        val route = draft("12009", "06:10", "08:35", TravelClass.THREE_TIER, tatkal = true)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), fixedClock("2026-01-01", "10:00", paris))
        assertTrue(rems.all { it.fireAt.zone == ist })
        val tatkal = rems.first { it.type == ReminderType.TATKAL }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 9, 0, 0, 0, ist), tatkal.fireAt)
        assertEquals(AlertState.PENDING, tatkal.state)
    }

    @Test
    fun `reminder titles and bodies interpolate train and date`() {
        val route = draft("12009", "06:10", "08:35", TravelClass.THREE_TIER, tatkal = true)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2025-06-01", "10:00"))

        val arp = rems.first { it.type == ReminderType.ARP }
        assertEquals("Booking opens tomorrow", arp.title)
        assertTrue("ARP body must contain train number", arp.body.contains("12009"))
        assertTrue("ARP body must contain journey date", arp.body.contains("20/01/2026"))

        val booking = rems.first { it.type == ReminderType.BOOKING }
        assertEquals("Booking opens in 5 min", booking.title)
        assertTrue(booking.body.contains("12009"))
        assertTrue(booking.body.contains("8:00 AM IST"))

        val tatkal = rems.first { it.type == ReminderType.TATKAL }
        assertEquals("Tatkal opens in 1 hour", tatkal.title)
        assertTrue("AC tatkal body must name the 10:00 AM opening", tatkal.body.contains("10:00 AM"))
        assertTrue(tatkal.body.contains("12009"))

        val chart = rems.first { it.type == ReminderType.CHART }
        assertEquals("Chart prepares soon", chart.title)
        assertTrue(chart.body.contains("12009"))
    }

    // --- Extra edge-case tests (beyond the required 12) ---

    @Test
    fun `schedulerTestCase_pastJourney_nonAcNoTatkal_allSkipped`() {
        // Mirrors SchedulerTest.schedule_skippedReminders_neverAlarmed_stateStaysSkipped
        // Journey: 2026-01-20, Clock: 2026-01-21 10:00, Departure: 06:10, Class: CHAIR_CAR, Tatkal: false
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-21", "10:00"))
        assertEquals(3, rems.size)
        assertTrue(rems.all { it.state == AlertState.SKIPPED })
    }

    @Test
    fun `schedulerTestCase_mixedPastFuture_chartPending`() {
        // Mirrors SchedulerTest.schedule_mixedPendingAndSkipped_onlyPendingAlarmed
        // Journey: 2026-01-20, Clock: 2026-01-19 10:00, Departure: 06:10, Class: CHAIR_CAR, Tatkal: false
        // ARP and BOOKING are past (Nov 2025), CHART is future (2026-01-19 20:00)
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-19", "10:00"))
        assertEquals(3, rems.size)
        val arp = rems.first { it.type == ReminderType.ARP }
        val booking = rems.first { it.type == ReminderType.BOOKING }
        val chart = rems.first { it.type == ReminderType.CHART }
        assertEquals(AlertState.SKIPPED, arp.state)
        assertEquals(AlertState.SKIPPED, booking.state)
        assertEquals(AlertState.PENDING, chart.state)
    }

    @Test
    fun `reminder exactly at clock now is PENDING not SKIPPED`() {
        // Skip rule is strict: fireAt < now → SKIPPED; fireAt == now → still PENDING.
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val rems = ReminderEngine.compute(route, LocalDate.of(2026, 3, 21), clockAt("2026-01-19", "09:00"))
        val arp = rems.first { it.type == ReminderType.ARP }
        assertEquals(ZonedDateTime.of(2026, 1, 19, 9, 0, 0, 0, ist), arp.fireAt)
        assertEquals(AlertState.PENDING, arp.state)
    }

    @Test
    fun `travelClass isAc mapping covers all classes`() {
        assertTrue(TravelClass.ANUBHOG.isAc)
        assertTrue(TravelClass.FIRST.isAc)
        assertTrue(TravelClass.TWO_TIER.isAc)
        assertTrue(TravelClass.THREE_TIER.isAc)
        assertTrue(TravelClass.EXEC_CHAIR.isAc)
        assertFalse(TravelClass.SLEEPER.isAc)
        assertFalse(TravelClass.SECOND_SITTING.isAc)
        assertTrue(TravelClass.CHAIR_CAR.isAc)
    }

    @Test fun chairCarGetsTheAcTatkalAlert() {
        val route = draft("12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = true)
        val alert = ReminderEngine.compute(route, LocalDate.of(2026, 3, 21), clockAt("2026-01-01", "10:00"))
            .single { it.type == ReminderType.TATKAL }
        assertEquals(ZonedDateTime.of(2026, 3, 20, 9, 0, 0, 0, ist), alert.fireAt)
    }
}
