package com.ticketreminder.data

import androidx.room.Room
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.TravelClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * DAO-level contract tests for the Room layer (Task 3). Runs on Robolectric
 * against an in-memory database with [allowMainThreadQueries] for determinism.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DaoTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication().applicationContext,
            AppDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun route(id: Long = 0L) = Route(
        id = id,
        name = "Rajdhani to Delhi",
        trainNumber = "12951",
        fromStationCode = "MMCT",
        toStationCode = "NDLS",
        departureTime = LocalTime.of(17, 0),
        arrivalTime = LocalTime.of(8, 30),
        travelClass = TravelClass.THREE_TIER,
        createdAt = Instant.ofEpochMilli(1_700_000_000_000),
    )

    @Test
    fun newRouteReturnsIdForItsJourney() = runBlocking {
        val dao = db.appDao()
        val inserted = dao.upsertRoute(route())
        assertEquals(dao.observeRoutes().first().single().id, inserted)
    }

    @Test
    fun upsertRoute_isEmittedByObserveRoutes() = runBlocking {
        val dao = db.appDao()
        dao.upsertRoute(route())
        val routes = dao.observeRoutes().first()
        assertEquals(1, routes.size)
        assertEquals("12951", routes[0].trainNumber)
        assertEquals(LocalTime.of(17, 0), routes[0].departureTime)
        assertEquals(TravelClass.THREE_TIER, routes[0].travelClass)
        assertTrue(routes[0].tatkalEnabled)
    }

    @Test
    fun insertTrip_pendingTripsReturnsIt() = runBlocking {
        val dao = db.appDao()
        val routeId = route().let { dao.upsertRoute(it); dao.observeRoutes().first()[0].id }
        val trip = Trip(
            routeId = routeId,
            journeyDate = LocalDate.parse("2026-12-01"),
            createdAt = Instant.ofEpochMilli(1_700_000_000_000),
        )
        dao.insertTrip(trip)
        val pending = dao.pendingTrips()
        assertEquals(1, pending.size)
        assertEquals(routeId, pending[0].routeId)
        // Defaults: every alert starts PENDING.
        assertEquals(AlertState.PENDING, pending[0].arpState)
        assertEquals(AlertState.PENDING, pending[0].bookingState)
        assertEquals(AlertState.PENDING, pending[0].tatkalState)
        assertEquals(AlertState.PENDING, pending[0].chartState)
        assertEquals(LocalDate.parse("2026-12-01"), pending[0].journeyDate)
    }

    @Test
    fun searchTrains_matchesQuery() = runBlocking {
        db.catalogDao().insertTrains(
            listOf(
                TrainSummary("12951", "MMCT NDLS TEJAS RAJ", "MMCT", "Mumbai Central", "NDLS", "New Delhi", listOf("Mon")),
                TrainSummary("12309", "RJPB TEJAS RAJ", "RJPB", "Rajendra Nagar", "NDLS", "New Delhi", listOf("Mon")),
                TrainSummary("12627", "SBC NDLS KARNATAKA EXP", "SBC", "KSR Bengaluru", "NDLS", "New Delhi", emptyList()),
            ),
        )
        val hits = db.catalogDao().searchTrains("TEJAS")
        assertEquals(2, hits.size)
        assertTrue(hits.all { it.name.contains("TEJAS") })
    }

    @Test
    fun stationByCode_returnsRow() = runBlocking {
        db.catalogDao().insertStations(
            listOf(
                StationSummary("MAS", "MGR Chennai Central", ""),
                StationSummary("NDLS", "New Delhi", ""),
            ),
        )
        val mas = db.catalogDao().stationByCode("MAS")
        assertNotNull(mas)
        assertEquals("MGR Chennai Central", mas!!.name)
        assertNull(db.catalogDao().stationByCode("XXX"))
    }

    @Test
    fun stationSearchMatchesRegionAndTreatsWildcardsAsText() = runBlocking {
        val dao = db.catalogDao()
        dao.insertStations(
            listOf(
                StationSummary("MDU", "Madurai Jn", "SR", "Tamil Nadu"),
                StationSummary("MAS", "Mgr Chennai Ctr", "SR", "Tamil Nadu"),
                StationSummary("NDLS", "New Delhi", "NR", "Delhi"),
            ),
        )

        assertEquals(setOf("MAS", "MDU"), dao.searchStations("Tamil Nadu").map { it.code }.toSet())
        assertEquals(listOf("MDU"), dao.searchStations("mdu").map { it.code })
        assertTrue(dao.searchStations("%").isEmpty())
    }

    @Test
    fun stationCoordinateQueries_splitStationsAndCountWithCoordinates() = runBlocking {
        val dao = db.catalogDao()
        dao.insertStations(
            listOf(
                StationSummary("NDLS", "New Delhi", "NR", "Delhi", 28.6431, 77.2197),
                StationSummary("MAS", "MGR Chennai Central", "SR", "Tamil Nadu", 13.0827, 80.2707),
                StationSummary("XYZ", "No Coords Halt", "", "", 0.0, 0.0),
            ),
        )

        assertEquals(2, dao.countStationsWithCoordinates())
        assertEquals(
            listOf("MGR Chennai Central", "New Delhi"),
            dao.allStationsWithCoordinates().map { it.name },
        )
        assertEquals(listOf("No Coords Halt"), dao.allStationsWithoutCoordinates().map { it.name })
        assertEquals(
            listOf("MGR Chennai Central", "New Delhi"),
            dao.listStationsWithCoordinates(limit = 10).map { it.name },
        )
        assertEquals(
            listOf("No Coords Halt"),
            dao.listStationsWithoutCoordinates(limit = 10).map { it.name },
        )

        val chennai = dao.stationByCode("MAS")!!
        assertEquals("Tamil Nadu", chennai.state)
        assertEquals(13.0827, chennai.lat, 0.0)
        assertEquals(80.2707, chennai.lng, 0.0)
        assertTrue(chennai.hasCoordinates)
        assertTrue(!dao.stationByCode("XYZ")!!.hasCoordinates)
    }

    @Test
    fun stationSummary_hasCoordinatesRejectsZeroOutOfRangeAndNonFinite() {
        assertTrue(StationSummary("A", "A", "", "", 13.08, 80.27).hasCoordinates)
        assertTrue(!StationSummary("Z", "Z", "", "", 0.0, 0.0).hasCoordinates)
        assertTrue(!StationSummary("N", "N", "", "", 13.08, Double.NaN).hasCoordinates)
        assertTrue(!StationSummary("I", "I", "", "", Double.POSITIVE_INFINITY, 80.27).hasCoordinates)
        assertTrue(!StationSummary("L", "L", "", "", 95.0, 80.27).hasCoordinates)
        assertTrue(!StationSummary("G", "G", "", "", 13.08, 200.0).hasCoordinates)
    }

    @Test
    fun upsertSchedule_roundTrips() = runBlocking {
        val dao = db.scheduleDao()
        val schedule = TrainSchedule(
            trainNumber = "12951",
            stops = listOf(
                Stop("MMCT", "Mumbai Central", null, LocalTime.of(17, 0), 0, 0, "2"),
                Stop("NDLS", "New Delhi", LocalTime.of(8, 30), null, 0, 5, "3"),
            ),
        )
        dao.upsertSchedule(schedule)
        val loaded = dao.scheduleByTrain("12951")
        assertNotNull(loaded)
        assertEquals(2, loaded!!.stops.size)
        assertEquals("MMCT", loaded.stops[0].code)
        assertEquals(LocalTime.of(17, 0), loaded.stops[0].dep)
        assertEquals(Stop("MMCT", "Mumbai Central", null, LocalTime.of(17, 0), 0, 0, "2"), loaded.stops[0])
        dao.upsertSchedule(schedule.copy(stops = emptyList()))
        assertEquals(0, dao.scheduleByTrain("12951")!!.stops.size)
    }
}
