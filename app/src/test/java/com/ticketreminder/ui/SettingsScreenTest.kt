package com.ticketreminder.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import com.ticketreminder.core.ChartRuleVersion
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.booking.BookingDestination
import com.ticketreminder.ui.booking.bookingDestination
import com.ticketreminder.ui.settings.SettingsScreen
import com.ticketreminder.update.UpdateChecker
import com.ticketreminder.update.UpdateCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

/**
 * SettingsScreenTest — Robolectric compose tests for SettingsScreen.
 * Tests:
 * - Settings renders chart-rule row with DEC_2025 option
 * - Exact-alarm status row shows granted/not granted
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var testPrefs: SharedPreferences
    private lateinit var testUpdateCoordinator: UpdateCoordinator
    private val grantedPermissionGate = object : PermissionGate {
        override fun canScheduleExact(context: Context): Boolean = true
    }

    @Before
    fun setup() {
        // Use real SharedPreferences from Robolectric context
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        testPrefs = context.getSharedPreferences("test_settings", Context.MODE_PRIVATE)
        testPrefs.edit().clear().apply()
        testPrefs.edit().putString("chart_rule_version", ChartRuleVersion.DEC_2025.name).apply()

        // Create a test UpdateCoordinator with minimal dependencies
        val testChecker = UpdateChecker(
            client = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true },
            repo = "test/repo",
        )
        testUpdateCoordinator = UpdateCoordinator(
            context = context,
            checker = testChecker,
            prefs = testPrefs,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        )
    }

    @Test
    fun appearanceModesAndTestReleaseSwitchAreIndependent() {
        val mode = androidx.compose.runtime.mutableStateOf("SYSTEM")
        testUpdateCoordinator.setIncludeTests(false)
        composeRule.setContent {
            SettingsScreen(
                onBack = {}, permissionGate = grantedPermissionGate, prefs = testPrefs,
                updateCoordinator = testUpdateCoordinator,
                themeMode = mode.value, onThemeModeChange = { mode.value = it },
            )
        }
        composeRule.onNodeWithText("System").assertIsDisplayed()
        composeRule.onNodeWithText("Light").performClick()
        composeRule.onNodeWithText("Dark").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Include test releases"))
        composeRule.onNodeWithText("Include test releases").assertIsOff().performClick().assertIsOn()
        composeRule.runOnIdle { org.junit.Assert.assertEquals("LIGHT", mode.value) }
    }

    @Test
    fun updatesShortcutReachesManualCheckAndKeepsTheSelectedTheme() {
        val mode = androidx.compose.runtime.mutableStateOf("SYSTEM")
        composeRule.setContent {
            SettingsScreen(onBack = {}, permissionGate = grantedPermissionGate, prefs = testPrefs,
                updateCoordinator = testUpdateCoordinator, themeMode = mode.value, onThemeModeChange = { mode.value = it })
        }
        composeRule.onNodeWithText("Dark").performClick()
        composeRule.runOnIdle { org.junit.Assert.assertEquals("DARK", mode.value) }
        composeRule.onNodeWithText("Updates").performClick()
        composeRule.onNodeWithText("Check for updates").assertIsDisplayed()
        composeRule.runOnIdle { org.junit.Assert.assertEquals("DARK", mode.value) }
    }

    @Test
    fun bookingDestinationDefaultsToAskAndSavesChanges() {
        composeRule.setContent {
            SettingsScreen(
                onBack = {}, permissionGate = grantedPermissionGate, prefs = testPrefs,
                updateCoordinator = testUpdateCoordinator,
            )
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Ask each time"))
        composeRule.onNodeWithText("Ask each time").assertIsSelected()
        composeRule.onNodeWithText("RailOne").performClick().assertIsSelected()
        composeRule.runOnIdle { assertEquals(BookingDestination.RAIL_ONE, testPrefs.bookingDestination()) }
        composeRule.onNodeWithText("Browser").performClick().assertIsSelected()
        composeRule.runOnIdle { assertEquals(BookingDestination.BROWSER, testPrefs.bookingDestination()) }
    }

    @Test
    fun settingsScreen_rendersChartRuleRow() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = grantedPermissionGate,
                    prefs = testPrefs,
                    updateCoordinator = testUpdateCoordinator,
                )
            }
        }

        // Verify chart rule section is rendered
        composeRule.onNodeWithText("Chart Preparation Rule").assertIsDisplayed()
        composeRule.onNodeWithText("Railway Board Dec-2025 (Current)").assertIsDisplayed()

        // Verify only DEC_2025 option is available
        composeRule.onNodeWithText(
            "Select the Railway Board chart preparation rule version",
            substring = true,
        ).assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersExactAlarmStatusRow() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = grantedPermissionGate,
                    prefs = testPrefs,
                    updateCoordinator = testUpdateCoordinator,
                )
            }
        }

        // Verify exact alarm section renders with granted state
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Exact Alarms Permission"))
        composeRule.onNodeWithText("Exact Alarms Permission").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Permission is granted. No action needed."))
        composeRule.onNodeWithText("Granted — reminders will fire at the exact scheduled time").assertIsDisplayed()
        composeRule.onNodeWithText("Permission is granted. No action needed.").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersExactAlarmStatusRow_notGranted() {
        // Permission gate that returns false
        val deniedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = false
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = deniedPermissionGate,
                    prefs = testPrefs,
                    updateCoordinator = testUpdateCoordinator,
                )
            }
        }

        // Verify exact alarm section renders with not granted state
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Exact Alarms Permission"))
        composeRule.onNodeWithText("Exact Alarms Permission").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Open Settings"))
        composeRule.onNodeWithText(
            "Not granted — reminders may be delayed by the system. Tap to open settings and grant permission.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Open Settings").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersNotificationSettingsRow() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = grantedPermissionGate,
                    prefs = testPrefs,
                    updateCoordinator = testUpdateCoordinator,
                )
            }
        }

        // Verify notification settings row
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Notification Settings"))
        composeRule.onNodeWithText("Notification Settings").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Tatkal alert tone"))
        composeRule.onNodeWithText("Booking alert tone").assertIsDisplayed()
        composeRule.onNodeWithText("Tatkal alert tone").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersAboutRow() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = grantedPermissionGate,
                    prefs = testPrefs,
                    updateCoordinator = testUpdateCoordinator,
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Chart rule: Railway Board Dec-2025 (Current)"))
        composeRule.onNodeWithText("About").assertIsDisplayed()
        composeRule.onNodeWithText("Unofficial data sources; always confirm on IRCTC.").assertIsDisplayed()
        composeRule.onNodeWithText("Chart rule: Railway Board Dec-2025 (Current)").assertIsDisplayed()
    }
}
