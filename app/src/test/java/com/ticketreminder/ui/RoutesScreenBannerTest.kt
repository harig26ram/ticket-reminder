package com.ticketreminder.ui

import android.content.Context
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertDoesNotExist
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.routes.RoutesScreen
import org.junit.Rule
import org.junit.Test

/**
 * RoutesScreenBannerTest — Robolectric compose tests for RoutesScreen degraded-mode banner.
 * Tests:
 * - Banner visible when exactAlarmGranted=false
 * - Banner hidden when exactAlarmGranted=true
 */
@OptIn(ExperimentalMaterial3Api::class)
class RoutesScreenBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun routesScreen_bannerVisibleWhenExactAlarmNotGranted() {
        // Permission gate that returns false (exact alarms not granted)
        val deniedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = false
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                RoutesScreen(
                    routes = emptyList(),
                    onAddRoute = {},
                    onEditRoute = {},
                    onNewTrip = {},
                    onDeleteRoute = {},
                    exactAlarmGranted = false,
                    permissionGate = deniedPermissionGate,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Banner should be visible
        composeRule.onNodeWithText("Exact alarms not granted — reminders may be delayed. Tap to fix.").assertExists()
        composeRule.onNodeWithText("Fix").assertExists()
    }

    @Test
    fun routesScreen_bannerHiddenWhenExactAlarmGranted() {
        // Permission gate that returns true (exact alarms granted)
        val grantedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = true
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                RoutesScreen(
                    routes = emptyList(),
                    onAddRoute = {},
                    onEditRoute = {},
                    onNewTrip = {},
                    onDeleteRoute = {},
                    exactAlarmGranted = true,
                    permissionGate = grantedPermissionGate,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Banner should NOT be visible
        composeRule.onNodeWithText("Exact alarms not granted — reminders may be delayed. Tap to fix.").assertDoesNotExist()
        composeRule.onNodeWithText("Fix").assertDoesNotExist()
    }

    @Test
    fun routesScreen_bannerHiddenWhenExactAlarmGranted_paramOverridesGate() {
        // Permission gate that returns false, but exactAlarmGranted param is true (test seam)
        val deniedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = false
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                RoutesScreen(
                    routes = emptyList(),
                    onAddRoute = {},
                    onEditRoute = {},
                    onNewTrip = {},
                    onDeleteRoute = {},
                    exactAlarmGranted = true, // Test seam overrides
                    permissionGate = deniedPermissionGate,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Banner should NOT be visible because exactAlarmGranted=true param takes precedence
        composeRule.onNodeWithText("Exact alarms not granted — reminders may be delayed. Tap to fix.").assertDoesNotExist()
    }

    @Test
    fun routesScreen_showsEmptyStateWhenNoRoutes() {
        val grantedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = true
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                RoutesScreen(
                    routes = emptyList(),
                    onAddRoute = {},
                    onEditRoute = {},
                    onNewTrip = {},
                    onDeleteRoute = {},
                    exactAlarmGranted = true,
                    permissionGate = grantedPermissionGate,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Verify empty state
        composeRule.onNodeWithText("No routes yet — add one").assertExists()
    }
}