package com.ticketreminder.data

import android.content.Context
import androidx.room.Room
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.core.TravelClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookingStorageTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val dbName = "booking-migration.db"

    @Test
    fun versionTwoJourneyStartsPlannedAndKeepsAllReminderStates() = runBlocking {
        createVersionTwoDatabase()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_2_3)
            .build()
        try {
            val dao = db.appDao()
            assertEquals("12951", dao.routeById(7)?.trainNumber)
            val trip = dao.pendingTrips().single()
            assertEquals(14L, trip.id)
            assertEquals(7L, trip.routeId)
            assertEquals(LocalDate.parse("2027-01-10"), trip.journeyDate)
            assertEquals(Instant.ofEpochMilli(1_700_000_000_000), trip.createdAt)
            assertEquals(AlertState.FIRED, trip.arpState)
            assertEquals(AlertState.SCHEDULED, trip.bookingState)
            assertEquals(AlertState.SKIPPED, trip.tatkalState)
            assertEquals(AlertState.PENDING, trip.chartState)
            assertEquals(BookingStatus.PLANNED, trip.bookingStatus)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun changingBookingStatusOnlyUpdatesTheSelectedJourney() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.appDao()
            val createdAt = Instant.ofEpochMilli(1_700_000_000_000)
            val route = Route(
                name = "Mumbai to Delhi",
                trainNumber = "12951",
                fromStationCode = "MMCT",
                toStationCode = "NDLS",
                departureTime = LocalTime.of(17, 0),
                arrivalTime = LocalTime.of(8, 30),
                travelClass = TravelClass.THREE_TIER,
                createdAt = createdAt,
            )
            val routeId = dao.upsertRoute(route)
            val date = LocalDate.parse("2027-01-10")
            val journey = Trip(
                routeId = routeId,
                journeyDate = date,
                bookingState = AlertState.FIRED,
                chartState = AlertState.SCHEDULED,
                createdAt = createdAt,
            )
            val id = dao.insertTrip(journey)
            val otherId = dao.insertTrip(journey.copy(journeyDate = date.plusDays(1)))
            assertEquals(id, dao.tripForRoute(routeId, date)?.id)
            assertEquals(otherId, dao.tripForRoute(routeId, date.plusDays(1))?.id)
            assertNull(dao.tripForRoute(routeId + 1, date))
            assertNull(dao.tripForRoute(routeId, date.plusDays(2)))
            assertEquals(0, dao.updateBookingStatus(999, BookingStatus.CONFIRMED))
            for (status in BookingStatus.entries) {
                assertEquals(1, dao.updateBookingStatus(id, status))
                assertEquals(journey.copy(id = id, bookingStatus = status), dao.observeTrip(id).first())
            }
            assertEquals(BookingStatus.PLANNED, dao.observeTrip(otherId).first()?.bookingStatus)
        } finally {
            db.close()
        }
    }

    private fun createVersionTwoDatabase() {
        // Robolectric's local test APK doesn't package the exported schemas as assets.
        val file = File("schemas/${AppDatabase::class.java.name}/2.json")
        val schema = JSONObject(file.readText()).getJSONObject("database")
        context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                fun create(item: JSONObject) {
                    db.execSQL(item.getString("createSql").replace("\${TABLE_NAME}", table))
                }
                create(entity)
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) create(indices.getJSONObject(j))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = 2
            db.execSQL(
                """INSERT INTO routes VALUES
                   (7, 'Mumbai to Delhi', '12951', 'MMCT', 'NDLS', 61200, 30600,
                    'THREE_TIER', 0, 0, 1700000000000)""",
            )
            db.execSQL(
                """INSERT INTO trips VALUES
                   (14, 7, '2027-01-10', 'FIRED', 'SCHEDULED', 'SKIPPED', 'PENDING', 1700000000000)""",
            )
        }
    }
}
