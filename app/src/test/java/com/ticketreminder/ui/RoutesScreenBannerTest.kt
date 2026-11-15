package com.ticketreminder.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.routes.RoutesScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

/**
 * RoutesScreenBannerTest — Robolectric compose tests for RoutesScreen degraded-mode banner.
 * Tests:
 * - Banner visible when exactAlarmGranted=false and gate denies
 * - Banner hidden when exactAlarmGranted=true (node not composed → assertDoesNotExist)
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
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

        // Banner should be visible
        composeRule.onNodeWithText("Exact alarms not granted — reminders may be delayed. Tap to fix.").assertIsDisplayed()
        composeRule.onNodeWithText("Fix").assertIsDisplayed()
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

        // Banner should NOT be composed at all
        composeRule.onNodeWithText("Exact alarms not granted — reminders may be delayed. Tap to fix.").assertDoesNotExist()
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

        // Banner should NOT be composed because exactAlarmGranted=true param takes precedence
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

        // Verify empty state
        composeRule.onNodeWithText("No routes yet — add one").assertIsDisplayed()
    }
}
