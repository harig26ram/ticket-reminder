package com.ticketreminder.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertExists
import com.ticketreminder.core.ChartRuleVersion
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.settings.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * SettingsScreenTest — Robolectric compose tests for SettingsScreen.
 * Tests:
 * - Settings renders chart-rule row with DEC_2025 option
 * - Exact-alarm status row shows granted/not granted
 */
@OptIn(ExperimentalMaterial3Api::class)
class SettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var mockPrefs: SharedPreferences
    private lateinit var mockEditor: SharedPreferences.Editor
    private lateinit var mockContext: Context
    private val mockPermissionGate = object : PermissionGate {
        override fun canScheduleExact(context: Context): Boolean = true
    }

    @Before
    fun setup() {
        mockContext = mock(Context::class.java)
        mockPrefs = mock(SharedPreferences::class.java)
        mockEditor = mock(SharedPreferences.Editor::class.java)
        `when`(mockPrefs.getString("chart_rule_version", ChartRuleVersion.DEC_2025.name))
            .thenReturn(ChartRuleVersion.DEC_2025.name)
        `when`(mockPrefs.edit()).thenReturn(mockEditor)
        `when`(mockEditor.putString("chart_rule_version", ChartRuleVersion.DEC_2025.name)).thenReturn(mockEditor)
        `when`(mockEditor.apply()).thenReturn(Unit)
    }

    @Test
    fun settingsScreen_rendersChartRuleRow() {
        var onBackCalled = false

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = { onBackCalled = true },
                    permissionGate = mockPermissionGate,
                    prefs = mockPrefs,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Verify chart rule section is rendered
        composeRule.onNodeWithText("Chart Preparation Rule").assertExists()
        composeRule.onNodeWithText("Railway Board Dec-2025 (Current)").assertExists()

        // Verify only DEC_2025 option is available
        composeRule.onNodeWithText("Select the Railway Board chart preparation rule version").assertExists()
    }

    @Test
    fun settingsScreen_rendersExactAlarmStatusRow() {
        var onBackCalled = false

        // Test with permission granted
        val grantedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = true
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = { onBackCalled = true },
                    permissionGate = grantedPermissionGate,
                    prefs = mockPrefs,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Verify exact alarm section renders with granted state
        composeRule.onNodeWithText("Exact Alarms Permission").assertExists()
        composeRule.onNodeWithText("Granted — reminders will fire at the exact scheduled time").assertExists()
        composeRule.onNodeWithText("Permission is granted. No action needed.").assertExists()
    }

    @Test
    fun settingsScreen_rendersExactAlarmStatusRow_notGranted() {
        var onBackCalled = false

        // Test with permission NOT granted
        val deniedPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = false
        }

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = { onBackCalled = true },
                    permissionGate = deniedPermissionGate,
                    prefs = mockPrefs,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Verify exact alarm section renders with not granted state
        composeRule.onNodeWithText("Exact Alarms Permission").assertExists()
        composeRule.onNodeWithText("Not granted — reminders may be delayed by the system").assertExists()
        composeRule.onNodeWithText("Open Settings").assertExists()
    }

    @Test
    fun settingsScreen_rendersNotificationSettingsRow() {
        var onBackCalled = false

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = { onBackCalled = true },
                    permissionGate = mockPermissionGate,
                    prefs = mockPrefs,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Verify notification settings row
        composeRule.onNodeWithText("Notification Settings").assertExists()
        composeRule.onNodeWithText("Manage notification channels for booking alerts").assertExists()
    }

    @Test
    fun settingsScreen_rendersAboutRow() {
        var onBackCalled = false

        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                SettingsScreen(
                    onBack = { onBackCalled = true },
                    permissionGate = mockPermissionGate,
                    prefs = mockPrefs,
                )
            }
        }

        composeRule.mainClock.autoAdvance = true

        // Verify about section
        composeRule.onNodeWithText("About").assertExists()
        composeRule.onNodeWithText("Unofficial data sources; always confirm on IRCTC.").assertExists()
        composeRule.onNodeWithText("Chart rule: Railway Board Dec-2025 (Current)").assertExists()
    }
}