package com.ticketreminder.ui.reminders

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.IST
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.nav.BottomNavBar
import com.ticketreminder.ui.theme.AppTheme
import com.ticketreminder.ui.theme.ThemeMode
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
    private val trip = Trip(9L, 1L, today.plusDays(61), createdAt = Instant.EPOCH)
    private val alert = AgendaEntry(route, trip, ReminderType.BOOKING,
        today.plusDays(1).atTime(7, 55).atZone(IST), AlertState.SCHEDULED)
    private val list = hasScrollAction() and hasScrollToIndexAction()

    @Test fun selectingLeapDayFiltersTheAgendaAndOpensTheTrip() {
        var opened = 0L
        val other = alert.copy(type = ReminderType.TATKAL, at = alert.at.plusMonths(2), state = AlertState.PENDING)
        ui.setContent {
            AppTheme(themeMode = ThemeMode.LIGHT) {
                ReminderCalendarScreen(listOf(alert, other), today, { opened = it }, {})
            }
        }
        ui.onNodeWithText("All upcoming · 2").assertExists()
        ui.onNodeWithContentDescription("29 February 2028, 1 reminder").performClick()
        ui.onNodeWithText("Show all").assertExists()
        ui.onNode(list).performScrollToNode(hasText("Opening day alert"))
        ui.onNodeWithText("7:55 AM").assertIsDisplayed()
        ui.onNodeWithText("Opening day alert").performClick()
        assertEquals(9L, opened)
        ui.onNodeWithText("Show all").performClick()
        ui.onNode(list).performScrollToNode(hasText("Pending"))
        ui.onNodeWithText("Tatkal alert").assertIsDisplayed()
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
