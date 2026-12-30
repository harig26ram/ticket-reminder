package com.ticketreminder.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Compose test for TripDetailScreen with fixed clock.
 * Verifies 4 cards with expected countdown strings for one PENDING reminder.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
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
        override suspend fun upsertRoute(route: Route) = route.id
        override suspend fun deleteRoute(id: Long) = Unit
        override fun observeRoutes() = flowOf(listOf(route))
        override suspend fun routeById(id: Long): Route? = route
        override suspend fun upsertTrip(trip: Trip) = Unit
        override suspend fun insertTrip(trip: Trip): Long = trip.id
        override suspend fun updateBookingStatus(id: Long, status: com.ticketreminder.core.BookingStatus) = 0
        override suspend fun tripForRoute(routeId: Long, date: LocalDate) =
            trip.takeIf { it.routeId == routeId && it.journeyDate == date }
        override fun observeTrips() = flowOf(listOf(trip))
        override fun observeTrip(id: Long) = flowOf(trip)
        override suspend fun pendingTrips(): List<Trip> = listOf(trip)
    }

    @Test
    fun firstLoadFromDatabaseShowsReminderCountdown() {
        val r = route(1L, draft(1L))
        val t = trip(1, 1L, LocalDate.of(2026, 3, 21))
        composeRule.setContent {
            TripDetailScreen(1L, {}, appDao = TestDao(t, r), clock = clockAt("2026-01-01", "10:00"))
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("19 Jan 2026", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("Check PNR")).assertIsDisplayed()
    }

    @Test
    fun bookNowOffersTheWebsiteAndPlayStoreWhenRailOneIsUnavailable() {
        val r = route(1L, draft(1L))
        val t = trip(1, 1L, LocalDate.of(2026, 3, 21))
        composeRule.setContent {
            TripDetailScreen(1L, {}, appDao = TestDao(t, r), clock = clockAt("2026-01-01", "10:00"))
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Book now"))
        composeRule.onAllNodes(hasText("Book now"))[0].performClick()

        composeRule.onNodeWithText("RailOne is unavailable", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Get RailOne").assertIsDisplayed()
        composeRule.onNodeWithText("Open website").assertIsDisplayed()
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
                initialTrip = t,
                initialRoute = r,
            )
        }

        // Wait for composition to settle and data to load
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Day before booking", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

        // Verify reminder cards (ARP, BOOKING, CHART - no TATKAL since disabled).
        // The LazyColumn only composes visible cards, so the first two are on screen.
        // Check for ARP card (fireAt 2026-01-19 09:00 IST, countdown "17 d 23h ...")
        composeRule.onNode(hasText("Day before booking", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("19 Jan 2026", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("Alert in 17 d", substring = true)).assertIsDisplayed()

        // Check for BOOKING card (fireAt 2026-01-20 07:55 IST, countdown "18 d 21h ...")
        composeRule.onNode(hasText("Opening day alert", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("20 Jan 2026", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("Alert in 18 d", substring = true)).assertIsDisplayed()

        // Verify state badges show PENDING (one per composed card)
        composeRule.onAllNodes(hasText("PENDING", substring = true))[0].assertIsDisplayed()

        composeRule.onAllNodes(hasText("Book now"))[0].assertIsDisplayed()

        // Scroll down so the CHART card and journey summary card compose into view
        composeRule.onRoot().performTouchInput { swipeUp() }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("12009", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

        // CHART card (departure 06:10 → chart at 20:00 previous night = 2026-03-20 20:00)
        composeRule.onNode(hasText("Chart Preparation", substring = true)).assertExists()

        // Verify journey summary card
        composeRule.onNode(hasText("12009", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("Shatabdi Express", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("CBE", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("MAS", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("CC", substring = true)).assertIsDisplayed()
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
                initialTrip = t,
                initialRoute = r,
            )
        }

        composeRule.waitForIdle()

        // First two cards are on screen
        composeRule.onNode(hasText("Day before booking", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("Opening day alert", substring = true)).assertIsDisplayed()

        // Scroll the LazyColumn so the TATKAL and CHART cards compose into view.
        // Use the semantic scroll API (reliable, no fling overshoot) instead of
        // touch swipes: a fast swipeUp() flings past the Tatkal card (disposing
        // it at rest), and a slow drag was ignored by the gesture pipeline.
        // performScrollToNode scrolls minimally, so scrolling to the LAST card
        // (Chart) keeps the Tatkal card directly above it composed; scrolling
        // fully to the bottom (past the summary card) would dispose Tatkal.
        composeRule.onNode(hasScrollAction())
            .performScrollToNode(hasText("Chart Preparation", substring = true))
        composeRule.waitForIdle()

        // All 4 cards exist with SKIPPED state
        composeRule.onNode(hasText("Tatkal alert", substring = true)).assertExists()
        composeRule.onNode(hasText("Chart Preparation", substring = true)).assertExists()

        // Countdown lines show "passed" and badges show SKIPPED
        composeRule.onAllNodes(hasText("passed", substring = true))[0].assertExists()
        composeRule.onAllNodes(hasText("SKIPPED", substring = true))[0].assertExists()

        // Even when reminders have passed, the booking site remains accessible.
        composeRule.onAllNodes(hasText("Book now"))[0].assertExists()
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
                initialTrip = t,
                initialRoute = r,
            )
        }

        composeRule.waitForIdle()

        // ARP should show FIRED
        composeRule.onNode(hasText("Day before booking", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("FIRED", substring = true)).assertIsDisplayed()

        // Others should show PENDING
        composeRule.onNode(hasText("PENDING", substring = true)).assertIsDisplayed()
    }
}
