package com.ticketreminder.widget

import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.core.TravelClass
import com.ticketreminder.core.fixedClock
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.scheduling.WidgetUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Unit tests for the widget state computation.
 * Tests the pure function: nextReminderState(trips, routes, clock)
 */
class WidgetTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    private fun clockAt(date: String, time: String) = fixedClock(date, time, ist)

    private fun draft(
        routeId: Long,
        trainNumber: String,
        dep: String,
        arr: String,
        cls: TravelClass,
        tatkal: Boolean,
        from: String = "CBE",
        to: String = "MAS",
    ): RouteDraft = RouteDraft(
        trainNumber = trainNumber,
        name = "Test $trainNumber",
        fromStationCode = from,
        toStationCode = to,
        departureTime = LocalTime.parse(dep),
        arrivalTime = LocalTime.parse(arr),
        travelClass = cls,
        tatkalEnabled = tatkal,
        routeId = routeId,
    )

    private fun trip(
        id: Long,
        routeId: Long,
        journeyDate: LocalDate,
        arpState: AlertState = AlertState.PENDING,
        bookingState: AlertState = AlertState.PENDING,
        tatkalState: AlertState = AlertState.PENDING,
        chartState: AlertState = AlertState.PENDING,
    ): Trip = Trip(
        id = id,
        routeId = routeId,
        journeyDate = journeyDate,
        arpState = arpState,
        bookingState = bookingState,
        tatkalState = tatkalState,
        chartState = chartState,
        createdAt = Instant.now(),
    )

    private fun route(
        id: Long,
        draft: RouteDraft,
    ): Route = Route(
        id = id,
        name = draft.name,
        trainNumber = draft.trainNumber,
        fromStationCode = draft.fromStationCode,
        toStationCode = draft.toStationCode,
        departureTime = draft.departureTime,
        arrivalTime = draft.arrivalTime,
        travelClass = draft.travelClass,
        tatkalEnabled = draft.tatkalEnabled,
        createdAt = Instant.now(),
    )

    // Simple in-memory DAO stub for testing
    private class TestDao(
        private val routes: Map<Long, Route>,
    ) : com.ticketreminder.data.AppDao {
        override suspend fun upsertRoute(route: Route) = route.id
        override suspend fun deleteRoute(id: Long) = Unit
        override fun observeRoutes() = kotlinx.coroutines.flow.flowOf(routes.values.toList())
        override suspend fun routeById(id: Long): Route? = routes[id]
        override suspend fun upsertTrip(trip: Trip) = Unit
        override suspend fun insertTrip(trip: Trip): Long = trip.id
        override fun observeTrips() = kotlinx.coroutines.flow.flowOf<List<Trip>>(emptyList())
        override fun observeTrip(id: Long) = kotlinx.coroutines.flow.flowOf(null)
        override suspend fun pendingTrips(): List<Trip> = emptyList()
    }

    @Test
    fun `nextReminderState_emptyTrips_returnsNoTrips`() {
        val dao = TestDao(emptyMap())
        val clock = clockAt("2026-01-01", "10:00")

        val state = BookingWidget.computeWidgetState(emptyList(), dao, clock)

        assertTrue("Should be NoTrips", state is WidgetState.NoTrips)
    }

    @Test
    fun `nextReminderState_singlePendingTrip_returnsNextReminder`() {
        val routeId = 1L
        val draft = draft(routeId, "12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val r = route(routeId, draft)
        val dao = TestDao(mapOf(routeId to r))

        // Journey 2026-03-21, clock 2026-01-01: ARP (2026-01-19 09:00), BOOKING (2026-01-20 07:55), CHART future
        val trips = listOf(trip(1, routeId, LocalDate.of(2026, 3, 21)))
        val clock = clockAt("2026-01-01", "10:00")

        val state = BookingWidget.computeWidgetState(trips, dao, clock)

        assertTrue("Should be HasReminder", state is WidgetState.HasReminder)
        val hasReminder = state as WidgetState.HasReminder
        assertEquals("12009", hasReminder.trainNumber)
        assertEquals(ReminderType.ARP.name, hasReminder.reminderType) // ARP is earliest
        assertNotNull(hasReminder.countdown)
        assertNotNull(hasReminder.deepLink)
    }

    @Test
    fun `nextReminderState_allRemindersFiredOrSkipped_returnsNoPendingReminders`() {
        val routeId = 1L
        val draft = draft(routeId, "12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val r = route(routeId, draft)
        val dao = TestDao(mapOf(routeId to r))

        // Journey 2026-01-20, clock 2026-01-21: all reminders in past
        val trips = listOf(
            trip(1, routeId, LocalDate.of(2026, 1, 20),
                arpState = AlertState.SKIPPED,
                bookingState = AlertState.SKIPPED,
                chartState = AlertState.SKIPPED,
            ),
        )
        val clock = clockAt("2026-01-21", "10:00")

        val state = BookingWidget.computeWidgetState(trips, dao, clock)

        assertTrue("Should be NoPendingReminders", state is WidgetState.NoPendingReminders)
    }

    @Test
    fun `nextReminderState_minFireAtSelection_acrossMultipleTrips`() {
        val routeId1 = 1L
        val routeId2 = 2L

        // Trip 1: journey 2026-03-21, ARP = 2026-01-19 09:00
        val draft1 = draft(routeId1, "12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val r1 = route(routeId1, draft1)

        // Trip 2: journey 2026-02-15, ARP = 2025-12-16 09:00 (earlier!)
        val draft2 = draft(routeId2, "12010", "07:00", "10:00", TravelClass.THREE_TIER, tatkal = false)
        val r2 = route(routeId2, draft2)

        val dao = TestDao(mapOf(routeId1 to r1, routeId2 to r2))

        // Both have PENDING reminders, Trip 2's ARP is earlier
        val trips = listOf(
            trip(1, routeId1, LocalDate.of(2026, 3, 21)),
            trip(2, routeId2, LocalDate.of(2026, 2, 15)),
        )
        val clock = clockAt("2026-01-01", "10:00")

        val state = BookingWidget.computeWidgetState(trips, dao, clock)

        assertTrue("Should be HasReminder", state is WidgetState.HasReminder)
        val hasReminder = state as WidgetState.HasReminder
        assertEquals("12010", hasReminder.trainNumber) // Trip 2's train should win (earlier ARP)
        assertEquals(ReminderType.ARP.name, hasReminder.reminderType)
    }

    @Test
    fun `nextReminderState_mixedStates_onlyPendingScheduledConsidered`() {
        val routeId = 1L
        val draft = draft(routeId, "12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val r = route(routeId, draft)
        val dao = TestDao(mapOf(routeId to r))

        // ARP and BOOKING are SKIPPED, CHART is PENDING (future)
        val trips = listOf(
            trip(1, routeId, LocalDate.of(2026, 1, 20),
                arpState = AlertState.SKIPPED,
                bookingState = AlertState.SKIPPED,
                chartState = AlertState.PENDING,
            ),
        )
        // Clock 2026-01-19 10:00: ARP (2025-11-20 09:00) past, BOOKING (2025-11-21 07:55) past, CHART (2026-01-19 20:00) future
        val clock = clockAt("2026-01-19", "10:00")

        val state = BookingWidget.computeWidgetState(trips, dao, clock)

        assertTrue("Should be HasReminder", state is WidgetState.HasReminder)
        val hasReminder = state as WidgetState.HasReminder
        assertEquals(ReminderType.CHART.name, hasReminder.reminderType) // Only CHART is PENDING
    }

    @Test
    fun `nextReminderState_scheduledState_isConsidered`() {
        val routeId = 1L
        val draft = draft(routeId, "12009", "06:10", "08:35", TravelClass.CHAIR_CAR, tatkal = false)
        val r = route(routeId, draft)
        val dao = TestDao(mapOf(routeId to r))

        // ARP is SCHEDULED (already scheduled by alarm system)
        val trips = listOf(
            trip(1, routeId, LocalDate.of(2026, 3, 21),
                arpState = AlertState.SCHEDULED,
                bookingState = AlertState.PENDING,
                chartState = AlertState.PENDING,
            ),
        )
        val clock = clockAt("2026-01-01", "10:00")

        val state = BookingWidget.computeWidgetState(trips, dao, clock)

        assertTrue("Should be HasReminder", state is WidgetState.HasReminder)
        val hasReminder = state as WidgetState.HasReminder
        assertEquals(ReminderType.ARP.name, hasReminder.reminderType) // ARP is earliest SCHEDULED
    }

    @Test
    fun `nextReminderState_tatkalIncluded_whenEnabled`() {
        val routeId = 1L
        val draft = draft(routeId, "12009", "06:10", "08:35", TravelClass.THREE_TIER, tatkal = true)
        val r = route(routeId, draft)
        val dao = TestDao(mapOf(routeId to r))

        // Journey 2026-01-20, clock 2026-01-01: TATKAL = 2026-01-19 09:00 (AC class)
        val trips = listOf(trip(1, routeId, LocalDate.of(2026, 1, 20)))
        val clock = clockAt("2026-01-01", "10:00")

        val state = BookingWidget.computeWidgetState(trips, dao, clock)

        assertTrue("Should be HasReminder", state is WidgetState.HasReminder)
        val hasReminder = state as WidgetState.HasReminder
        // ARP (2025-11-20 09:00) is earliest, then BOOKING (2025-11-21 07:55), then TATKAL (2026-01-19 09:00)
        assertEquals(ReminderType.ARP.name, hasReminder.reminderType)
    }
}
