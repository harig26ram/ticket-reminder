package com.ticketreminder.ui.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.provider.Settings
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.IST
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.scheduling.Notifications
import com.ticketreminder.ui.nav.BottomNavBar
import com.ticketreminder.ui.theme.AppTheme
import com.ticketreminder.ui.theme.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class ReminderCalendarTest {
    @get:Rule val ui = createComposeRule()
    private val today = LocalDate.of(2028, 2, 28)
    private val route = Route(1L, "Express", "20602", "BDNK", "MAS",
        LocalTime.NOON, LocalTime.of(22, 0), TravelClass.SLEEPER, createdAt = Instant.EPOCH)
    private val trip = Trip(9L, 1L, today.plusDays(5), createdAt = Instant.EPOCH)
    private val alert = AgendaEntry(route, trip, ReminderType.BOOKING,
        today.plusDays(1).atTime(7, 55).atZone(IST), AlertState.SCHEDULED)
    private val list = hasScrollAction() and hasScrollToIndexAction()

    @Test fun alertDayShowsOneExpandableCardForAllAlertsOnTheSameJourneyDate() {
        var opened = 0L
        val other = alert.copy(trip = trip.copy(id = 10L), type = ReminderType.TATKAL,
            at = alert.at.plusDays(3), state = AlertState.PENDING)
        ui.setContent {
            AppTheme(themeMode = ThemeMode.LIGHT) {
                ReminderCalendarScreen(listOf(alert, other), today, { opened = it }, {})
            }
        }
        ui.onNodeWithText("All upcoming · 2").assertExists()
        ui.onNodeWithContentDescription("29 February 2028, 1 reminder").performClick()
        ui.onNodeWithText("Show all").assertExists()
        val group = "Journey Sat, 4 Mar 2028"
        ui.onNode(list).performScrollToNode(hasText(group))
        ui.onNodeWithText("2 reminders").assertIsDisplayed()
        ui.onNodeWithText("Opening day alert").assertDoesNotExist()
        ui.onNodeWithText(group).performClick()
        ui.onNode(list).performScrollToNode(hasText("Opening day alert"))
        ui.onNodeWithText("Tue, 29 Feb 2028 · 7:55 AM").assertIsDisplayed()
        ui.onNodeWithText("Tatkal alert").performClick()
        assertEquals(10L, opened)
        ui.onNodeWithText(group).performClick()
        ui.onNodeWithText("Tatkal alert").assertDoesNotExist()
    }

    @Test fun selectingAMarkedJourneyDateFiltersTheJourneyCards() {
        val other = alert.copy(trip = trip.copy(id = 10L, journeyDate = trip.journeyDate.plusDays(1)))
        ui.setContent { AppTheme { ReminderCalendarScreen(listOf(alert, other), today, {}, {}) } }
        ui.onNodeWithContentDescription("Next month").performClick()
        val journey = ui.onNodeWithContentDescription("4 March 2028, journey date, 0 reminders")
        journey.performClick().assertIsSelected()
        ui.onNode(list).performScrollToNode(hasText("Journey Sat, 4 Mar 2028"))
        ui.onNodeWithText("Journey Sun, 5 Mar 2028").assertDoesNotExist()
        ui.onNode(list).performScrollToNode(hasText("Show all"))
        ui.onNodeWithText("Show all").performClick()
        ui.onNode(list).performScrollToNode(hasText("Journey Sun, 5 Mar 2028"))
        ui.onNodeWithText("Journey Sun, 5 Mar 2028").assertIsDisplayed()
    }

    @Test fun alarmToneMenuOpensSoundSettingsForEachAlertChannel() {
        val app = RuntimeEnvironment.getApplication()
        val manager = app.getSystemService(NotificationManager::class.java)
        shadowOf(manager).setNotificationsEnabled(true)
        ui.setContent { AppTheme { ReminderCalendarScreen(emptyList(), today, {}, {}) } }
        ui.onNodeWithContentDescription("Alarm tones").performClick()
        for ((label, channel) in listOf(
            "Booking alert tone" to Notifications.CHANNEL_BOOKING_CRITICAL,
            "Tatkal alert tone" to Notifications.CHANNEL_TATKAL_CRITICAL,
        )) {
            ui.onNodeWithText(label).performClick()
            val intent = shadowOf(app).nextStartedActivity
            assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, intent.action)
            assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
            assertEquals(channel, intent.getStringExtra(Settings.EXTRA_CHANNEL_ID))
            assertEquals(listOf(NotificationChannel.EDIT_SOUND),
                intent.getStringArrayListExtra(Settings.EXTRA_CHANNEL_FILTER_LIST))
        }
    }

    @Test fun emptyMonthsAllowNavigationAndAddingAReminder() {
        var added = false
        ui.setContent {
            AppTheme(themeMode = ThemeMode.DARK) {
                ReminderCalendarScreen(emptyList(), LocalDate.of(2027, 12, 31), {}, { added = true })
            }
        }
        ui.onNodeWithContentDescription("Next month").performClick()
        ui.onNodeWithText("January 2028").assertIsDisplayed()
        ui.onNodeWithContentDescription("Previous month").performClick()
        ui.onNodeWithText("December 2027").assertIsDisplayed()
        ui.onNode(list).performScrollToNode(hasText("No upcoming reminders"))
        ui.onNode(list).performScrollToIndex(0)
        ui.onNodeWithContentDescription("Add reminder").performClick()
        assertTrue(added)
    }

    @Test fun bottomTabOpensRemindersAndKeepsOtherDestinations() {
        var tapped = ""
        ui.setContent { AppTheme { BottomNavBar("tracking", { tapped = it }) } }
        for (name in listOf("Map", "Routes", "Stations", "Track")) ui.onNodeWithText(name).assertIsDisplayed()
        ui.onNodeWithText("Reminders").performClick()
        assertEquals("reminders", tapped)
    }
}
