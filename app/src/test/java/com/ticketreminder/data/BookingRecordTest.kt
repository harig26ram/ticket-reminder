package com.ticketreminder.data

import androidx.room.Room
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.core.TravelClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookingRecordTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java).build()
    private val dao = db.appDao()
    private val date = LocalDate.of(2027, 3, 21)
    private val route = Route(name = "BDNK MAS SF EXP", trainNumber = "20602", fromStationCode = "BDNK",
        toStationCode = "MAS", departureTime = LocalTime.of(20, 55), arrivalTime = LocalTime.of(7, 55),
        travelClass = TravelClass.SLEEPER, createdAt = Instant.EPOCH)

    @After fun close() = db.close()

    @Test fun importingTheSameJourneyTwicePreservesExistingAlarmsAndOtherDates() = runBlocking {
        val saved = route.copy(id = dao.upsertRoute(route))
        val original = Trip(routeId = saved.id, journeyDate = date, createdAt = Instant.EPOCH,
            arpState = AlertState.FIRED, bookingState = AlertState.SCHEDULED, tatkalState = AlertState.SKIPPED)
        val id = dao.insertTrip(original)
        val other = dao.insertTrip(original.copy(journeyDate = date.plusDays(1)))
        repeat(2) {
            assertEquals(id, db.recordBooking(saved, date, BookingStatus.RAC, Instant.now()))
        }
        assertEquals(original.copy(id = id, bookingStatus = BookingStatus.RAC), dao.observeTrip(id).first())
        assertEquals(BookingStatus.PLANNED, dao.observeTrip(other).first()!!.bookingStatus)
        assertEquals(2, dao.observeTrips().first().size)
    }

    @Test fun newBookingCreatesRouteAndJourneyWithoutUnexpectedAlarms() = runBlocking {
        val id = db.recordBooking(route, date, BookingStatus.CONFIRMED, Instant.EPOCH)
        val saved = dao.observeTrip(id).first()
        assertNotNull(saved)
        assertEquals(BookingStatus.CONFIRMED, saved!!.bookingStatus)
        assertEquals(date, saved.journeyDate)
        assertTrue(dao.pendingTrips().isEmpty())
        assertEquals("20602", dao.routeById(saved.routeId)?.trainNumber)
    }

    @Test fun aDeletedOrChangedRouteCannotReceiveTheImport() = runBlocking {
        val saved = route.copy(id = dao.upsertRoute(route))
        dao.upsertRoute(saved.copy(trainNumber = "12345"))
        assertTrue(runCatching { db.recordBooking(saved, date, BookingStatus.RAC, Instant.EPOCH) }.isFailure)
        dao.deleteRoute(saved.id)
        assertTrue(runCatching { db.recordBooking(saved, date, BookingStatus.RAC, Instant.EPOCH) }.isFailure)
        assertTrue(dao.observeTrips().first().isEmpty())
    }
}
