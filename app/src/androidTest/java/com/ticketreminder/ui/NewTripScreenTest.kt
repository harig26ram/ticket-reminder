package com.ticketreminder.ui

import android.widget.DatePicker
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.platform.app.InstrumentationRegistry
import com.ticketreminder.core.IST
import com.ticketreminder.core.TravelClass
import com.ticketreminder.core.fixedClock
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.Route
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.newtrip.NewTripScreen
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

class NewTripScreenTest {
    @get:Rule val ui = createComposeRule()
    private lateinit var db: AppDatabase

    @Before fun showSavedRoute() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val clock = fixedClock("2027-01-01", "10:00", IST)
        val scheduler = ExactAlarmScheduler(context, db.appDao(), db, PermissionGate.DEFAULT, clock)
        val route = Route(
            id = 1L, name = "BDNK MAS SF EXP", trainNumber = "20602",
            fromStationCode = "BDNK", toStationCode = "MAS",
            departureTime = LocalTime.of(20, 55), arrivalTime = LocalTime.of(7, 55),
            travelClass = TravelClass.SLEEPER, tatkalEnabled = true, createdAt = Instant.EPOCH,
        )
        ui.setContent {
            NewTripScreen(route.id, {}, listOf(route), scheduler, clock, {})
        }
    }

    @After fun close() = db.close()

    private fun chooseDate(month: Int, day: Int) {
        ui.onNodeWithText("Choose journey date").performScrollTo().performClick()
        onView(isAssignableFrom(DatePicker::class.java)).inRoot(isDialog()).check { view, error ->
            if (error != null) throw error
            (view as DatePicker).updateDate(2027, month - 1, day)
        }
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
    }

    @Test fun previewSeparatesBookingTimeFromAlertTime() {
        ui.onNodeWithText("Set reminders").assertIsNotEnabled()
        chooseDate(3, 21)
        ui.onNodeWithText("20 Jan 2027 · 08:00 IST").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("20 Jan 2027 · 07:55 IST").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Set reminders").assertIsEnabled()
    }

    @Test fun openingThatAlreadyPassedIsExplained() {
        chooseDate(1, 12)
        ui.onNodeWithText("General booking has opened").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Set reminders").assertIsEnabled()
    }
}
