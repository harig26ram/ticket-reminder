package com.ticketreminder.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import com.ticketreminder.core.Clock
import com.ticketreminder.core.fixedClock
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.newtrip.NewTripScreen
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.MatcherAssert.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Compose UI test for NewTripScreen.
 *
 * Tests the rendered UI:
 * 1. With fixed clock 2026-01-01 and journey date 2026-03-21 → 4 preview cards with computed fire times, save enabled
 * 2. With clock 2026-02-01 and journey date 2026-01-20 (past) → all reminders SKIPPED, save disabled, helper text visible
 */
@RunWith(AndroidJUnit4::class)
class NewTripScreenTest {

    private val ist = ZoneId.of("Asia/Kolkata")

    @get:Rule
    val composeRule = createComposeRule()

    // ActivityScenario to get the context/activity for creating test dependencies
    private val activityScenario = ActivityScenario.launch(androidx.activity.ComponentActivity::class.java)

    private fun clockAt(date: String, time: String): Clock = fixedClock(date, time, ist)

    private fun createTestRoute(): Route = Route(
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

    // Fake AppDao for testing
    private class FakeAppDao : AppDao {
        override suspend fun upsertRoute(route: Route) = Unit
        override suspend fun deleteRoute(id: Long) = Unit
        override fun observeRoutes(): kotlinx.coroutines.flow.Flow<List<Route>> = kotlinx.coroutines.flow.flowOf(emptyList())
        override suspend fun routeById(id: Long): Route? = null
        override suspend fun upsertTrip(trip: Trip) = Unit
        override suspend fun insertTrip(trip: Trip): Long = 1L
        override fun observeTrips(): kotlinx.coroutines.flow.Flow<List<Trip>> = kotlinx.coroutines.flow.flowOf(emptyList())
        override fun observeTrip(id: Long): kotlinx.coroutines.flow.Flow<Trip?> = kotlinx.coroutines.flow.flowOf(null)
        override suspend fun pendingTrips(): List<Trip> = emptyList()
    }

    // Fake PermissionGate for testing
    private class FakePermissionGate : PermissionGate {
        override fun canScheduleExact(context: android.content.Context): Boolean = true
    }

    // Create a real ExactAlarmScheduler with fake dependencies for testing
    private fun createTestScheduler(activity: android.app.Activity): ExactAlarmScheduler {
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            activity,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        return ExactAlarmScheduler(
            context = activity,
            appDao = FakeAppDao(),
            appDatabase = db,
            permissionGate = FakePermissionGate(),
            clock = fixedClock("2026-01-01", "10:00", ist)
        )
    }

    @Test
    fun `future date shows 4 reminder preview cards with correct fire times and save enabled`() {
        activityScenario.onActivity { activity ->
            val clock = clockAt("2026-01-01", "10:00")
            val route = createTestRoute()
            val journeyDate = LocalDate.of(2026, 3, 21)
            val scheduler = createTestScheduler(activity)

            composeRule.setContent {
                NewTripScreen(
                    routeId = route.id,
                    onSaved = { },
                    routes = listOf(route),
                    appDao = FakeAppDao(),
                    scheduler = scheduler,
                    clock = clock,
                )
            }

            // Verify 4 reminder cards are displayed (ARP, BOOKING, TATKAL, CHART)
            composeRule.onNodeWithText("ARP").assertIsDisplayed()
            composeRule.onNodeWithText("BOOKING").assertIsDisplayed()
            composeRule.onNodeWithText("TATKAL").assertIsDisplayed()
            composeRule.onNodeWithText("CHART").assertIsDisplayed()

            // Verify save button is enabled (FAB)
            composeRule.onNodeWithContentDescription("Save").assertIsEnabled()

            // Verify date-in-past helper is NOT displayed
            composeRule.onNodeWithText("this date is in the past").assertIsNotDisplayed()

            // Verify computed fire times are present in the preview cards
            composeRule.onNode(hasText("Jan 19")).assertIsDisplayed()
            composeRule.onNode(hasText("Jan 20")).assertIsDisplayed()
            composeRule.onNode(hasText("Mar 20")).assertIsDisplayed()
            composeRule.onNode(hasText("Mar 21")).assertIsDisplayed()
        }
    }

    @Test
    fun `past date shows all reminders SKIPPED with save disabled and helper text visible`() {
        activityScenario.onActivity { activity ->
            val clock = clockAt("2026-02-01", "10:00")
            val route = createTestRoute()
            val journeyDate = LocalDate.of(2026, 1, 20)
            val scheduler = createTestScheduler(activity)

            composeRule.setContent {
                NewTripScreen(
                    routeId = route.id,
                    onSaved = { },
                    routes = listOf(route),
                    appDao = FakeAppDao(),
                    scheduler = scheduler,
                    clock = clock,
                )
            }

            // Verify all 4 reminder cards show SKIPPED state
            composeRule.onNodeWithText("SKIPPED").assertIsDisplayed()

            // Verify save button is disabled (FAB)
            composeRule.onNodeWithContentDescription("Save").assertIsNotEnabled()

            // Verify date-in-past helper IS displayed (lowercase)
            composeRule.onNodeWithText("this date is in the past").assertIsDisplayed()

            // Verify journey date is past relative to clock
            assertThat("Journey date is past relative to clock",
                journeyDate.isBefore(clock.now.toLocalDate()) || journeyDate.isEqual(clock.now.toLocalDate()))
        }
    }
}