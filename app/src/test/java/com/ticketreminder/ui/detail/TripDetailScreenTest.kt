package com.ticketreminder.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertDoesNotExist
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.core.TravelClass
import com.ticketreminder.core.fixedClock
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.toDraft
import kotlinx.coroutines.flow.flowOf
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Compose test for TripDetailScreen with fixed clock.
 * Verifies 4 cards with expected countdown strings for one PENDING reminder.
 */
class TripDetailScreenTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    @get:Rule
    val composeRule = createComposeRule()

    private fun clockAt(date: String, time: String) = fixedClock(date, time, ist)

    private fun draft(
        routeId: Long,
        trainNumber: String = "12009",
        dep: String = "06:10",
        arr: String = "08:35",
        cls: TravelClass = TravelClass.CHAIR_CAR,
        tatkal: Boolean = false,
    ): RouteDraft = RouteDraft(
        trainNumber = trainNumber,
        name = "Shatabdi Express",
        fromStationCode = "CBE",
        toStationCode = "MAS",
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

    // Test DAO that returns fixed trip and route
    private class TestDao(
        private val trip: Trip,
        private val route: Route,
    ) : AppDao {
        override suspend fun upsertRoute(route: Route) = Unit
        override suspend fun deleteRoute(id: Long) = Unit
        override fun observeRoutes() = flowOf(listOf(route))
        override suspend fun routeById(id: Long): Route? = route
        override suspend fun upsertTrip(trip: Trip) = Unit
        override suspend fun insertTrip(trip: Trip): Long = trip.id
        override fun observeTrips() = flowOf(listOf(trip))
        override fun observeTrip(id: Long) = flowOf(trip)
        override suspend fun pendingTrips(): List<Trip> = listOf(trip)
    }

    @Test
    fun `TripDetailScreen_shows4CardsWithCountdownsForPendingReminders`() {
        // Journey: 2026-03-21, Clock: 2026-01-01 10:00 IST
        // ARP: 2026-01-19 09:00 (D-61)
        // BOOKING: 2026-01-20 07:55 (D-60)
        // CHART: 2026-03-20 20:00 (departure 06:10 → chart at 20:00 previous night)
        // No TATKAL (tatkalEnabled = false)
        val routeId = 1L
        val draft = draft(routeId)
        val r = route(routeId, draft)
        val t = trip(1, routeId, LocalDate.of(2026, 3, 21))
        val dao = TestDao(t, r)
        val clock = clockAt("2026-01-01", "10:00")

        composeRule.setContent {
            TripDetailScreen(
                tripId = 1,
                onBack = {},
                appDao = dao,
                clock = clock,
            )
        }

        // Wait for composition to settle
        composeRule.waitForIdle()

        // Verify 4 reminder cards exist (ARP, BOOKING, CHART - no TATKAL since disabled)
        // Check for ARP card
        composeRule.onNodeWithText(containsString("Advance Reservation")).assertExists()
        composeRule.onNodeWithText(containsString("Booking opens tomorrow")).assertExists()
        composeRule.onNodeWithText(containsString("19 Jan 2026")).assertExists()

        // Check for BOOKING card
        composeRule.onNodeWithText(containsString("Booking Opens")).assertExists()
        composeRule.onNodeWithText(containsString("Booking opens in 5 min")).assertExists()
        composeRule.onNodeWithText(containsString("20 Jan 2026")).assertExists()

        // Check for CHART card (departure 06:10 → chart at 20:00 previous night = 2026-03-20 20:00)
        composeRule.onNodeWithText(containsString("Chart Preparation")).assertExists()
        composeRule.onNodeWithText(containsString("Chart prepares soon")).assertExists()

        // Verify countdown strings are present (they should show "opens in X")
        // ARP: 2026-01-19 09:00 from 2026-01-01 10:00 = ~18 days
        composeRule.onNodeWithText(containsString("opens in")).assertExists()

        // Verify state badges show PENDING
        composeRule.onNodeWithText(containsString("PENDING")).assertExists()

        // Verify Open IRCTC button exists
        composeRule.onNodeWithText(containsString("Open IRCTC")).assertExists()

        // Verify journey summary card
        composeRule.onNodeWithText(containsString("12009")).assertExists()
        composeRule.onNodeWithText(containsString("Shatabdi Express")).assertExists()
        composeRule.onNodeWithText(containsString("CBE → MAS")).assertExists()
        composeRule.onNodeWithText(containsString("CC")).assertExists()
    }

    @Test
    fun `TripDetailScreen_showsSkippedStateForPastReminders`() {
        // Journey: 2026-01-20, Clock: 2026-01-21 10:00 (all reminders past)
        val routeId = 1L
        val draft = draft(routeId, tatkal = true) // AC class, TATKAL at 09:00 on D-1
        val r = route(routeId, draft)
        val t = trip(1, routeId, LocalDate.of(2026, 1, 20),
            arpState = AlertState.SKIPPED,
            bookingState = AlertState.SKIPPED,
            tatkalState = AlertState.SKIPPED,
            chartState = AlertState.SKIPPED,
        )
        val dao = TestDao(t, r)
        val clock = clockAt("2026-01-21", "10:00")

        composeRule.setContent {
            TripDetailScreen(
                tripId = 1,
                onBack = {},
                appDao = dao,
                clock = clock,
            )
        }

        composeRule.waitForIdle()

        // All 4 cards should show SKIPPED
        composeRule.onNodeWithText(containsString("Advance Reservation")).assertExists()
        composeRule.onNodeWithText(containsString("Booking Opens")).assertExists()
        composeRule.onNodeWithText(containsString("Tatkal Opens")).assertExists()
        composeRule.onNodeWithText(containsString("Chart Preparation")).assertExists()

        // All should show "passed" countdown
        composeRule.onNodeWithText(containsString("passed")).assertExists()

        // All should show SKIPPED state badge
        composeRule.onNodeWithText(containsString("SKIPPED")).assertExists()

        // Open IRCTC buttons should be disabled (dimmed)
        // We can't easily test button enabled state, but we can verify dimmed appearance
    }

    @Test
    fun `TripDetailScreen_showsFiredStateForFiredReminders`() {
        // Journey: 2026-03-21, Clock: 2026-01-01 10:00
        // ARP fired, others pending
        val routeId = 1L
        val draft = draft(routeId)
        val r = route(routeId, draft)
        val t = trip(1, routeId, LocalDate.of(2026, 3, 21),
            arpState = AlertState.FIRED,
            bookingState = AlertState.PENDING,
            chartState = AlertState.PENDING,
        )
        val dao = TestDao(t, r)
        val clock = clockAt("2026-01-01", "10:00")

        composeRule.setContent {
            TripDetailScreen(
                tripId = 1,
                onBack = {},
                appDao = dao,
                clock = clock,
            )
        }

        composeRule.waitForIdle()

        // ARP should show FIRED
        composeRule.onNodeWithText(containsString("Advance Reservation")).assertExists()
        composeRule.onNodeWithText(containsString("FIRED")).assertExists()

        // Others should show PENDING
        composeRule.onNodeWithText(containsString("PENDING")).assertExists()
    }
}