package com.ticketreminder.ui

import android.app.AlarmManager
import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.work.testing.WorkManagerTestInitHelper
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingConfirmationParser
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.data.recordBooking
import com.ticketreminder.core.IST
import com.ticketreminder.core.TravelClass
import com.ticketreminder.core.fixedClock
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.Route
import com.ticketreminder.data.Stop
import com.ticketreminder.data.TrainSchedule
import com.ticketreminder.data.TrainSummary
import com.ticketreminder.data.Trip
import com.ticketreminder.datasource.BundledCatalogSource
import com.ticketreminder.ui.editor.RouteEditorScreen
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.newtrip.NewTripScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JourneyReminderTest {
    @get:Rule val ui = createComposeRule()
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDatabase
    private lateinit var scheduler: ExactAlarmScheduler
    private val clock = fixedClock("2027-01-01", "10:00", IST)
    private val route = Route(
        id = 42, name = "BDNK MAS SF EXP", trainNumber = "20602", fromStationCode = "BDNK",
        toStationCode = "MAS", departureTime = LocalTime.of(20, 55), arrivalTime = LocalTime.of(7, 55),
        travelClass = TravelClass.SLEEPER, createdAt = Instant.EPOCH,
    )

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val gate = object : PermissionGate {
            override fun canScheduleExact(context: Context) = true
        }
        scheduler = ExactAlarmScheduler(context, db.appDao(), db, gate, clock)
        runBlocking { db.appDao().upsertRoute(route) }
    }

    @After fun close() = db.close()

    private fun chooseDate(month: Int, day: Int) {
        ui.onNodeWithText("Choose journey date").performScrollTo().performClick()
        ui.runOnIdle {
            val picker = ShadowDialog.getLatestDialog() as DatePickerDialog
            picker.updateDate(2027, month - 1, day)
            picker.getButton(DatePickerDialog.BUTTON_POSITIVE).performClick()
        }
    }

    private fun testCatalog(): BundledCatalogSource {
        val catalog = BundledCatalogSource(db.catalogDao(), db.scheduleDao())
        runBlocking {
            db.catalogDao().insertTrains(listOf(
                TrainSummary("20602", "BDNK MAS SF EXP", "BDNK", "Bodinayakkanur", "MAS", "Chennai", emptyList()),
            ))
            db.scheduleDao().upsertSchedule(TrainSchedule("20602", listOf(
                Stop("BDNK", "Bodinayakkanur", null, route.departureTime, 0, 0),
                Stop("MAS", "Chennai", route.arrivalTime, null, 1, 0),
            )))
        }
        return catalog
    }

    @Test fun newRouteAndJourneyAreSavedTogetherWithTheGeneratedId() {
        val catalog = testCatalog()
        var savedId: Long? = null
        ui.setContent {
            RouteEditorScreen(
                routeId = null, onSaved = { savedId = it }, clock = clock, scheduler = scheduler,
                onBack = {}, catalogSource = catalog, appDao = db.appDao(), scheduleSource = catalog,
            )
        }
        ui.onNodeWithText("Train number or name").performTextInput("20602")
        ui.mainClock.advanceTimeBy(600)
        chooseDate(3, 21)
        ui.onNodeWithText("Save & set reminders").performScrollTo().performClick()
        ui.waitUntil(10000) { savedId != null }
        val trip = runBlocking { db.appDao().observeTrip(savedId!!).first()!! }
        assertNotEquals(route.id, trip.routeId)
        assertEquals("20602", runBlocking { db.appDao().routeById(trip.routeId)!!.trainNumber })
        assertEquals(LocalDate.of(2027, 3, 21), trip.journeyDate)
        assertEquals(AlertState.SCHEDULED, trip.bookingState)
    }

    @Test fun sharedTextFillsAnUnseenRouteWithItsDateAndStatusWithoutAddingAlarms() {
        val catalog = testCatalog()
        val details = requireNotNull(BookingConfirmationParser.parse("Trn:20602,DOJ:21-03-27,Class:SL,P1-RAC/3"))
        var savedId: Long? = null
        ui.setContent {
            RouteEditorScreen(
                routeId = null, onSaved = { savedId = it }, clock = clock, scheduler = scheduler,
                onBack = {}, catalogSource = catalog, appDao = db.appDao(), scheduleSource = catalog,
                booking = details, recordBooking = { route, date, status ->
                    db.recordBooking(route, date, status, Instant.EPOCH)
                },
            )
        }
        ui.mainClock.advanceTimeBy(600)
        ui.onNodeWithText("RAC").assertIsSelected()
        ui.onNodeWithText("Save booking").performScrollTo().performClick()
        ui.waitUntil(10000) { savedId != null }
        val saved = runBlocking { db.appDao().observeTrip(savedId!!).first()!! }
        assertEquals(BookingStatus.RAC, saved.bookingStatus)
        assertEquals(LocalDate.of(2027, 3, 21), saved.journeyDate)
        assertEquals("20602", runBlocking { db.appDao().routeById(saved.routeId)!!.trainNumber })
        assertTrue(shadowOf(context.getSystemService(AlarmManager::class.java)!!).scheduledAlarms.isEmpty())
    }

    @Test fun repeatedSaveKeepsOneJourneyAndOneSetOfAlarms() = runBlocking {
        val date = LocalDate.of(2027, 3, 21)
        val firstId = scheduler.saveJourney(route, date)
        assertEquals(firstId, scheduler.saveJourney(route, date))
        assertEquals(1, db.appDao().observeTrips().first().size)
        assertEquals(4, shadowOf(context.getSystemService(AlarmManager::class.java)!!).scheduledAlarms.size)
    }

    @Test fun settingRemainingRemindersPreservesDeliveredAlertsEvenAfterReboot() = runBlocking {
        val date = LocalDate.of(2027, 1, 12)
        val dao = db.appDao()
        val id = dao.insertTrip(Trip(
            routeId = route.id, journeyDate = date, createdAt = Instant.EPOCH,
            arpState = AlertState.FIRED, bookingState = AlertState.FIRED,
        ))
        assertEquals(id, scheduler.saveJourney(route, date))
        assertEquals(AlertState.FIRED, dao.observeTrip(id).first()!!.bookingState)
        scheduler.rescheduleAllPending()
        val trip = dao.observeTrip(id).first()!!
        assertEquals(AlertState.FIRED, trip.arpState)
        assertEquals(AlertState.FIRED, trip.bookingState)
        assertEquals(AlertState.SCHEDULED, trip.chartState)
    }

    @Test fun dateSelectionSchedulesCorrectTripAndOpeningDayAlarm() {
        var savedId = 0L
        ui.setContent {
            NewTripScreen(42L, { savedId = it }, listOf(route), scheduler, clock, {})
        }
        ui.onNodeWithText("Set reminders").assertIsNotEnabled()
        chooseDate(3, 21)
        ui.onNodeWithText("20 Jan 2027 · 08:00 IST").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Set reminders").performClick()
        ui.waitUntil(10000) { savedId > 0 }
        val trip = runBlocking { db.appDao().observeTrip(savedId).first()!! }
        assertEquals(42L, trip.routeId)
        assertEquals(LocalDate.of(2027, 3, 21), trip.journeyDate)
        assertEquals(AlertState.SCHEDULED, trip.bookingState)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java)!!).scheduledAlarms
        assertTrue(alarms.any { it.triggerAtMs == Instant.parse("2027-01-20T02:25:00Z").toEpochMilli() })
    }

    @Test fun alreadyOpenBookingIsClearlyDistinguishedFromPendingAlerts() {
        ui.setContent {
            NewTripScreen(42L, {}, listOf(route), scheduler, clock, {})
        }
        chooseDate(1, 12)
        ui.onNodeWithText("General booking has opened", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun noRoutesDoesNotCrashOrCreateATrip() {
        ui.setContent {
            NewTripScreen(0L, {}, emptyList(), scheduler, clock, {})
        }
        ui.onNodeWithText("Add a route first", substring = true).assertIsDisplayed()
        assertTrue(runBlocking { db.appDao().observeTrips().first().isEmpty() })
    }
}
