package com.ticketreminder.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.ticketreminder.ui.onboarding.OnboardingScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

/**
 * OnboardingScreenTest — Robolectric compose tests for OnboardingScreen.
 * Tests:
 * - Page 2 (ExactAlarmPermissionPage) shows the permission card and granted state
 * - Page 3 (WidgetSetupPage) shows the "Get Started" button
 *
 * Pager pages are navigated with touch swipes on the root (HorizontalPager only
 * composes the visible page, so off-screen text nodes cannot be scrolled to).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class OnboardingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun tatkalHelpRemainsVisibleAndOpensAtLargeFontScale() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                Box(Modifier.widthIn(max = 360.dp)) { OnboardingScreen(onDone = {}) }
            }
        }
        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription("Tatkal help", useUnmergedTree = true)
            .assertWidthIsAtLeast(24.dp)
        composeRule.onNodeWithContentDescription("Tatkal help").performClick()
        composeRule.onNodeWithText("Tatkal Booking").assertIsDisplayed()
    }

    @Test
    fun onboardingPage2_showsPermissionCardWhenExactAlarmNotGranted() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                OnboardingScreen(onDone = {})
            }
        }

        // Swipe from page 1 (Welcome) to page 2 (Exact alarm permission)
        composeRule.onRoot().performTouchInput { swipeLeft() }

        // Verify the permission card content renders
        composeRule.onNodeWithText("Exact Alarms Permission").assertIsDisplayed()
        composeRule.onNodeWithText("Alarms & reminders").assertIsDisplayed()
        composeRule.onNodeWithText("To deliver reminders at the exact minute", substring = true).assertIsDisplayed()
    }

    @Test
    fun onboardingPage2_showsGrantButtonWhenPermissionNotGranted() {
        // PermissionGate.DEFAULT delegates to AlarmManager.canScheduleExactAlarms() on
        // API 31+; Robolectric's shadow denies it by default, so page 2 shows the
        // "Open Settings to Grant" button.
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                OnboardingScreen(onDone = {})
            }
        }

        composeRule.onRoot().performTouchInput { swipeLeft() }

        composeRule.onNodeWithText("Open Settings to Grant").assertIsDisplayed()
    }

    @Test
    fun onboardingPage3_widgetSetupHint_showsGetStartedButton() {
        composeRule.setContent {
            androidx.compose.material3.MaterialTheme {
                OnboardingScreen(onDone = {})
            }
        }

        // Swipe from page 1 to page 3 (Widget setup)
        composeRule.onRoot().performTouchInput { swipeLeft() }
        composeRule.onRoot().performTouchInput { swipeLeft() }

        // Verify widget setup page content
        composeRule.onNodeWithText("Add the Widget").assertIsDisplayed()
        composeRule.onNodeWithText("Add the Booking Reminder widget to your home screen", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Get Started").assertIsDisplayed()
    }
}
