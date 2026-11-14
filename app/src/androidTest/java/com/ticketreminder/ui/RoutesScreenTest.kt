package com.ticketreminder.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ticketreminder.data.Route
import com.ticketreminder.core.TravelClass
import com.ticketreminder.ui.routes.RoutesScreen
import java.time.LocalTime
import java.time.Instant
import org.junit.Rule
import org.junit.Test

/**
 * RoutesScreenTest — Compose UI test for RoutesScreen.
 * Uses createComposeRule (Robolectric-compatible).
 * Injects 2 fake Route rows and verifies:
 * - Both cards visible with correct train numbers
 */
class RoutesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val fakeRoutes = listOf(
        Route(
            id = 1,
            name = "Mumbai Rajdhani",
            trainNumber = "12951",
            fromStationCode = "BCT",
            toStationCode = "NDLS",
            departureTime = LocalTime.of(17, 0),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = TravelClass.THREE_TIER,
            tatkalEnabled = true,
            scheduleCached = false,
            createdAt = Instant.now(),
        ),
        Route(
            id = 2,
            name = "Chennai Express",
            trainNumber = "12679",
            fromStationCode = "MAS",
            toStationCode = "CBE",
            departureTime = LocalTime.of(20, 30),
            arrivalTime = LocalTime.of(8, 0),
            travelClass = TravelClass.SLEEPER,
            tatkalEnabled = false,
            scheduleCached = false,
            createdAt = Instant.now(),
        ),
    )

    @Test
    fun routesScreen_showsBothRoutes() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                RoutesScreen(
                    routes = fakeRoutes,
                    onAddRoute = {},
                    onEditRoute = {},
                    onNewTrip = {},
                    onDeleteRoute = {},
                )
            }
        }

        // Disable animations for reliable test
        composeRule.mainClock.autoAdvance = true

        // Verify both route cards are visible with correct train numbers
        composeRule.onNodeWithText("12951").assertExists()
        composeRule.onNodeWithText("12679").assertExists()

        // Verify route names are also visible
        composeRule.onNodeWithText("Mumbai Rajdhani").assertExists()
        composeRule.onNodeWithText("Chennai Express").assertExists()

        // Verify FROM -> TO codes are visible
        composeRule.onNodeWithText("BCT").assertExists()
        composeRule.onNodeWithText("NDLS").assertExists()
        composeRule.onNodeWithText("MAS").assertExists()
        composeRule.onNodeWithText("CBE").assertExists()
    }
}