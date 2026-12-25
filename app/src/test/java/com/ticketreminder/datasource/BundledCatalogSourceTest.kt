package com.ticketreminder.datasource

import androidx.room.Room
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.StationSummary
import com.ticketreminder.data.Stop
import com.ticketreminder.data.TrainSchedule
import com.ticketreminder.data.TrainSummary
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Contract tests for [BundledCatalogSource] (Task 4). Runs on Robolectric
 * against an in-memory database with [allowMainThreadQueries] for determinism.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BundledCatalogSourceTest {

    private lateinit var db: AppDatabase
    private lateinit var source: BundledCatalogSource

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication().applicationContext,
            AppDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        source = BundledCatalogSource(db.catalogDao(), db.scheduleDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedCatalog() {
        db.catalogDao().insertTrains(
            listOf(
                TrainSummary("12009", "SHATABDI EXP", "CBE", "Coimbatore", "MAS", "MGR Chennai Central", listOf("Mon")),
                TrainSummary("12621", "TAMIL NADU EXP", "MAS", "MGR Chennai Central", "NDLS", "New Delhi", listOf("Tue")),
                TrainSummary("22691", "RAJDHANI EXP", "SBC", "KSR Bengaluru", "NDLS", "New Delhi", emptyList()),
            ),
        )
    }

    @Test
    fun searchTrains_numberPrefixMatches() = runBlocking {
        seedCatalog()
        val result = source.searchTrains("12")
        assertTrue(result.isSuccess)
        val nums = result.getOrThrow().map { it.num }
        // Number-prefix contract: 12009 and 12621 match "12"; 22691 does not.
        assertEquals(listOf("12009", "12621"), nums)
    }

    @Test
    fun searchTrains_nameContainsIsCaseInsensitive() = runBlocking {
        seedCatalog()
        val result = source.searchTrains("shata")
        assertTrue(result.isSuccess)
        assertEquals(listOf("12009"), result.getOrThrow().map { it.num })
    }

    @Test
    fun searchTrains_treatsLikeWildcardsAndEscapeAsLiteralCharacters() = runBlocking {
        seedCatalog()
        val special = TrainSummary("00123", "A_B 100% C\\D", "MAS", "Chennai", "NDLS", "Delhi", emptyList())
        db.catalogDao().insertTrains(listOf(special))
        for (query in listOf("_", "%", "\\")) {
            assertEquals(listOf(special), source.searchTrains(query).getOrThrow())
        }
    }

    @Test
    fun searchTrains_noMatchReturnsEmptySuccess() = runBlocking {
        seedCatalog()
        val result = source.searchTrains("zzz")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun searchTrains_emptyQueryReturnsEmptySuccess() = runBlocking {
        seedCatalog()
        val result = source.searchTrains("")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun searchTrains_capsAtEightOrderedByNumber() = runBlocking {
        // 10 rows whose names share a token and whose numbers share a prefix.
        db.catalogDao().insertTrains(
            (0 until 10).map { i ->
                TrainSummary(
                    num = "5%03d".format(i),
                    name = "SUPERFAST EXP",
                    fromCode = "MAS",
                    fromName = "MGR Chennai Central",
                    toCode = "NDLS",
                    toName = "New Delhi",
                    runDays = emptyList(),
                )
            },
        )
        val hits = source.searchTrains("superfast").getOrThrow()
        assertEquals(8, hits.size)
        assertEquals(hits.map { it.num }, hits.map { it.num }.sorted())
    }

    @Test
    fun timetableFallbackKeepsLastGoodRouteAndChecksBothSourcesBeforeUsingIt() = runBlocking {
        val schedule = TrainSchedule("20602", listOf(
            Stop("BDNK", "Bodinayakkanur", null, LocalTime.of(20, 55), 0, 0),
            Stop("MAS", "Chennai", LocalTime.of(7, 55), null, 1, 0),
        ))
        val calls = mutableListOf<String>()
        var online = "Erail"
        fun fake(name: String) = object : TrainDataSource by source {
            override suspend fun getSchedule(trainNumber: String): Result<TrainSchedule> {
                calls += name
                return if (online == name) Result.success(schedule)
                    else Result.failure(java.io.IOException("Offline"))
            }
        }
        val timetable = TimetableSource(fake("Erail"), fake("RailRadar"), source)
        assertEquals(schedule, timetable.getSchedule("20602").getOrThrow())
        assertEquals(listOf("Erail"), calls)
        assertEquals(schedule, db.scheduleDao().scheduleByTrain("20602"))
        online = "RailRadar"
        calls.clear()
        assertEquals(schedule, timetable.getSchedule("20602").getOrThrow())
        assertEquals(listOf("Erail", "RailRadar"), calls)
        online = ""
        calls.clear()
        val cached = timetable.getSchedule("20602").getOrThrow()
        assertEquals(schedule, cached)
        assertTrue(cached.fromCache)
        assertEquals(listOf("Erail", "RailRadar"), calls)
        assertTrue(timetable.getSchedule("20601").isFailure)
    }

    @Test
    fun getSchedule_cacheHitReturnsSuccess() = runBlocking {
        seedCatalog()
        db.scheduleDao().upsertSchedule(
            TrainSchedule(
                trainNumber = "12009",
                stops = listOf(
                    Stop("CBE", "Coimbatore", null, LocalTime.of(6, 15), 0, 0, "1"),
                    Stop("MAS", "MGR Chennai Central", LocalTime.of(13, 45), null, 0, 5, "3"),
                ),
            ),
        )
        val result = source.getSchedule("12009")
        assertTrue(result.isSuccess)
        assertEquals("12009", result.getOrThrow().trainNumber)
        assertEquals(2, result.getOrThrow().stops.size)
    }

    @Test
    fun getSchedule_cacheMissReturnsFailure() = runBlocking {
        seedCatalog()
        val result = source.getSchedule("12009")
        assertTrue(result.isFailure)
    }

    @Test
    fun getStation_returnsRow() = runBlocking {
        db.catalogDao().insertStations(
            listOf(
                StationSummary("MAS", "MGR Chennai Central", "SR"),
                StationSummary("NDLS", "New Delhi", "NR"),
            ),
        )
        val result = source.getStation("MAS")
        assertTrue(result.isSuccess)
        assertEquals("MGR Chennai Central", result.getOrThrow().name)
    }

    @Test
    fun getStation_resolvesMixedCaseCodeWithCoordinates() = runBlocking {
        val station = StationSummary("NDLS", "New Delhi", "NR", "Delhi", 28.6431, 77.2197)
        db.catalogDao().insertStations(listOf(station))
        assertEquals(station, source.getStation("NdLs").getOrThrow())
    }

    @Test
    fun getStation_missingCodeReturnsFailure() = runBlocking {
        val result = source.getStation("XXX")
        assertTrue(result.isFailure)
    }
}
