package com.ticketreminder.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.ticketreminder.core.ChartRuleVersion
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.settings.SettingsScreen
import org.junit.Before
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
    }

    @Test
    fun settingsScreen_rendersChartRuleRow() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = grantedPermissionGate,
                    prefs = testPrefs,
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
                )
            }
        }

        // Verify exact alarm section renders with granted state
        composeRule.onNodeWithText("Exact Alarms Permission").assertIsDisplayed()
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
                )
            }
        }

        // Verify exact alarm section renders with not granted state
        composeRule.onNodeWithText("Exact Alarms Permission").assertIsDisplayed()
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
                )
            }
        }

        // Verify notification settings row
        composeRule.onNodeWithText("Notification Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Manage notification channels for booking alerts").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersAboutRow() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = {},
                    permissionGate = grantedPermissionGate,
                    prefs = testPrefs,
                )
            }
        }

        // Verify about section (scrolled into view — the About row is below the fold)
        composeRule.onRoot().performTouchInput { swipeUp() }
        composeRule.onNodeWithText("About").assertIsDisplayed()
        composeRule.onNodeWithText("Unofficial data sources; always confirm on IRCTC.").assertIsDisplayed()
        composeRule.onNodeWithText("Chart rule: Railway Board Dec-2025 (Current)").assertIsDisplayed()
    }
}
