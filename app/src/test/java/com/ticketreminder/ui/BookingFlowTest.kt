package com.ticketreminder.ui

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room.Room
import com.ticketreminder.core.*
import com.ticketreminder.data.*
import com.ticketreminder.takeBookingShare
import com.ticketreminder.ui.booking.BookingReview
import com.ticketreminder.ui.detail.TripDetailScreen
import com.ticketreminder.ui.tracking.TrackingListScreen
import com.ticketreminder.ui.tracking.trackingDateLabel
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
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookingFlowTest {
    // Queue composition work so a Room callback cannot recompose views on arch_disk_io.
    @get:Rule val ui = createComposeRule()
    private lateinit var db: AppDatabase
    private val route = Route(
        id = 42, name = "BDNK MAS SF EXP", trainNumber = "20602", fromStationCode = "BDNK",
        toStationCode = "MAS", departureTime = LocalTime.of(20, 55), arrivalTime = LocalTime.of(7, 55),
        travelClass = TravelClass.SLEEPER, createdAt = Instant.EPOCH,
    )
    private val date = LocalDate.of(2027, 3, 21)
    private val trip = Trip(id = 14, routeId = 42, journeyDate = date, createdAt = Instant.EPOCH,
        bookingState = AlertState.SCHEDULED)
    private val clock = fixedClock("2027-01-01", "10:00", IST)

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
        runBlocking {
            db.appDao().upsertRoute(route)
            db.appDao().insertTrip(trip)
        }
    }
    @After fun close() = db.close()

    private fun currentTrip() = runBlocking { db.appDao().observeTrip(14).first() }

    @Test fun manualStatusRequiresSaveAndDoesNotChangeAnyAlarm() {
        ui.setContent { TripDetailScreen(14, {}, appDao = db.appDao(), clock = clock) }
        ui.waitUntil(10000) { ui.onAllNodesWithText("Planned").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Planned").performClick()
        ui.onNodeWithText("RAC").performScrollTo().performClick()
        assertEquals(trip, currentTrip())
        ui.onNodeWithText("Save status").performClick()
        ui.waitUntil(10000) { currentTrip()?.bookingStatus == BookingStatus.RAC }
        assertEquals(trip.copy(bookingStatus = BookingStatus.RAC), currentTrip())
        ui.waitUntil(10000) { ui.onAllNodesWithText("Save status").fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText("RAC").assertIsDisplayed()
    }

    @Test fun shareReceiptOnlyAppliesAfterReviewAndNeverPrintsThePnr() {
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "PNR:1234567890,Trn:20602,DOJ:21-03-27,Class:SL,P1-CNF")
        }
        val details = requireNotNull(takeBookingShare(share)?.details)
        ui.setContent {
            BookingReview(details, listOf(route), listOf(trip), clock.now.toLocalDate(),
                onSave = { saved, day, status -> db.recordBooking(saved, day, status, Instant.EPOCH) },
                onNewRoute = {}, onDismiss = {})
        }
        ui.onNodeWithText("1234567890", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Confirmed").assertExists()
        assertEquals(trip, currentTrip())
        ui.onNodeWithText("Save booking").performClick()
        ui.waitUntil(10000) { currentTrip()?.bookingStatus == BookingStatus.CONFIRMED }
        assertEquals(trip.copy(bookingStatus = BookingStatus.CONFIRMED), currentTrip())
        assertEquals(1, runBlocking { db.appDao().observeTrips().first().size })
    }

    @Test fun conflictingTrainOffersANewRouteAndCannotChangeAnUnrelatedTrip() {
        var dismissed = false
        ui.setContent {
            BookingReview(BookingConfirmation("12625", date, null), listOf(route), listOf(trip),
                clock.now.toLocalDate(), onSave = { _, _, _ -> fail("Cannot silently assign another train") },
                onNewRoute = {}, onDismiss = { dismissed = true })
        }
        ui.onNodeWithText("Save booking").assertDoesNotExist()
        ui.onNodeWithText("Add a new route").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        assertTrue(dismissed)
        assertEquals(trip, currentTrip())
    }

    @Test fun mixedStatusesHaveToBeChosenManually() {
        ui.setContent {
            BookingReview(BookingConfirmation("20602", date, null), listOf(route), listOf(trip),
                clock.now.toLocalDate(), onSave = { _, _, _ -> fail("No user confirmation") },
                onNewRoute = {}, onDismiss = {})
        }
        ui.onNodeWithText("Save booking").assertIsNotEnabled()
        ui.onNodeWithText("Waitlisted").performScrollTo().performClick()
        ui.onNodeWithText("Save booking").assertIsEnabled()
        assertEquals(trip, currentTrip())
    }

    @Test fun currentAndPastTripsKeepTheirOwnStatusAndOpenTheRightJourney() {
        var viewed = 0L
        var importOpened = false
        val older = trip.copy(id = 15, journeyDate = date.minusDays(30), bookingStatus = BookingStatus.COMPLETED)
        ui.setContent {
            TrackingListScreen(
                today = date, routes = listOf(route), trips = listOf(older, trip), appDao = db.appDao(),
                onAddBooking = {}, onImportBooking = { importOpened = true },
                onOpenRadar = {}, onViewTrip = { viewed = it },
                onTrackTrip = {}, onTrackTrain = { _, _ -> }, onAddTrip = {},
            )
        }
        val list = ui.onNode(hasScrollAction() and hasScrollToIndexAction())
        list.performScrollToNode(hasText("Import PDF or screenshot"))
        ui.onNodeWithText("Import PDF or screenshot").performClick()
        assertTrue(importOpened)
        list.performScrollToNode(hasText("Planned"))
        ui.onNodeWithText("Planned").assertIsDisplayed()
        list.performScrollToNode(hasText("Past trips"))
        ui.onNodeWithText("Past trips").performClick()
        list.performScrollToNode(hasText("Completed"))
        ui.onNodeWithText("Completed").assertIsDisplayed()
        list.performScrollToNode(hasText("View reminders"))
        ui.onNodeWithText("View reminders").performClick()
        assertEquals(15L, viewed)
    }

    @Test fun quickTrackOnlyOffersPastAndCurrentScheduledDepartures() {
        val today = LocalDate.of(2026, 12, 30)
        val departure = today.minusDays(1)
        var tracked: Pair<String, String>? = null
        ui.setContent {
            TrackingListScreen(
                today = today, routes = emptyList(), trips = emptyList(), appDao = db.appDao(),
                onAddBooking = {}, onImportBooking = {}, onOpenRadar = {},
                onViewTrip = {}, onTrackTrip = {}, onAddTrip = {},
                onTrackTrain = { number, startDate -> tracked = number to startDate },
                loadRunDays = { number ->
                    assertEquals("20602", number)
                    setOf(DayOfWeek.TUESDAY)
                },
            )
        }
        ui.onNodeWithText("Track live").assertIsNotEnabled()
        ui.onNodeWithText("Train number").performTextInput("20602")
        ui.onNodeWithText("Choose train start date").performClick()
        ui.onNodeWithText(today.format(trackingDateLabel)).assertDoesNotExist()
        ui.onNodeWithText(departure.format(trackingDateLabel)).performClick()
        ui.onNodeWithText("Track live").performClick()
        ui.runOnIdle { assertEquals("20602" to "2026-12-29", tracked) }
        ui.onNodeWithText("Train number").performTextReplacement("12625")
        ui.onNodeWithText("Track live").assertIsNotEnabled()
    }
}
