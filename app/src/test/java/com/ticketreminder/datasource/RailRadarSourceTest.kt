package com.ticketreminder.datasource

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import com.ticketreminder.data.Stop
import com.ticketreminder.data.TrainSchedule
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contract tests for [RailRadarFallbackSource] (Task 10).
 * Uses MockWebServer to simulate the RailRadar API v1/trains/{number} endpoint.
 *
 * Fixture A (valid): real RailRadar response for train 12919 (captured from docs).
 * Fixture B (malformed): missing route array → failure, no crash.
 * Fixture C (HTTP 500): server error → failure.
 *
 * Base URL is injected so tests point at MockWebServer; prod uses api.railradar.in.
 * API key is passed via Authorization header (test uses dummy key).
 */
class RailRadarSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var source: RailRadarFallbackSource
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(10_000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(10_000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
        source = RailRadarFallbackSource(client, json, server.url("/").toString(), "test-api-key")
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test fun missingApiKeyDoesNotSendUnauthorizedTimetableRequest() = runBlocking {
        val noKey = RailRadarFallbackSource(okhttp3.OkHttpClient(), json, server.url("/").toString(), "")
        server.enqueue(MockResponse().setResponseCode(401))
        assertTrue(noKey.getSchedule("20602").isFailure)
        assertEquals(0, server.requestCount)
    }

    // --- Fixture A: valid RailRadar response for 12919 (from API docs) ---
    // Route contains halts with arrival/departure times, day offsets, distance, platform.
    @Test
    fun getSchedule_validResponse_returnsTrainScheduleWithStops() = runBlocking {
        val responseBody = """
            {
              "success": true,
              "data": {
                "train": {
                  "number": "12919",
                  "name": "Malwa SF Express",
                  "type": "Superfast Express",
                  "category": "Express",
                  "source": {"code": "DADN", "name": "Dr. Ambedkar Nagar", "lat": 22.55514, "lng": 75.77084},
                  "destination": {"code": "SVDK", "name": "Shri Mata Vaishno Devi Katra", "lat": 32.98204, "lng": 74.93541},
                  "runDays": ["mon","tue","wed","thu","fri","sat","sun"],
                  "distance": 1639.3,
                  "duration": 1720,
                  "avgSpeed": 57.2,
                  "maxSpeed": 105.2,
                  "totalHalts": 49,
                  "returnTrain": "12920",
                  "coachPosition": "ENG-SLRD-GEN-GEN-S6-S5-S4-S3-S2-S1-PC-M2-M1-B4-B3-B2-B1-A2-A1-H1-GEN-GEN-LPR",
                  "classes": ["1A","2A","3A","3E","SL"],
                  "availableClasses": ["1A","2A","3A","3E","SL"],
                  "hasReversal": true,
                  "reversalStations": ["UJN"],
                  "isPrsBookable": true
                },
                "route": [
                  {
                    "sequence": 1,
                    "station": {"code": "DADN", "name": "Dr. Ambedkar Nagar", "lat": 22.55514, "lng": 75.77084},
                    "isHalt": true,
                    "platform": "3",
                    "speedToNextStationKmph": 84.4,
                    "departure": "11:50",
                    "departureDay": 1,
                    "distance": 0,
                    "isReversal": false,
                    "isReversed": false,
                    "legIndex": 0,
                    "coachPosition": "ENG-SLRD-GEN-GEN-S6-S5-S4-S3-S2-S1-PC-M2-M1-B4-B3-B2-B1-A2-A1-H1-GEN-GEN-LPR"
                  },
                  {
                    "sequence": 7,
                    "station": {"code": "INDB", "name": "Indore Jn", "lat": 22.717285, "lng": 75.867913},
                    "isHalt": true,
                    "platform": "4",
                    "speedToNextStationKmph": 64.7,
                    "arrival": "12:05",
                    "arrivalDay": 1,
                    "departure": "12:15",
                    "departureDay": 1,
                    "distance": 21.1,
                    "isReversal": false,
                    "isReversed": false,
                    "legIndex": 0,
                    "coachPosition": "ENG-SLRD-GEN-GEN-S6-S5-S4-S3-S2-S1-PC-M2-M1-B4-B3-B2-B1-A2-A1-H1-GEN-GEN-LPR"
                  },
                  {
                    "sequence": 15,
                    "station": {"code": "UJN", "name": "Ujjain Jn", "lat": 23.1765, "lng": 75.7885},
                    "isHalt": true,
                    "platform": "2",
                    "speedToNextStationKmph": 72.1,
                    "arrival": "14:30",
                    "arrivalDay": 1,
                    "departure": "14:35",
                    "departureDay": 1,
                    "distance": 165.4,
                    "isReversal": true,
                    "isReversed": false,
                    "legIndex": 0,
                    "coachPosition": "ENG-SLRD-GEN-GEN-S6-S5-S4-S3-S2-S1-PC-M2-M1-B4-B3-B2-B1-A2-A1-H1-GEN-GEN-LPR"
                  }
                ]
              },
              "meta": {"traceId": "test", "timestamp": "2026-11-15T00:00:00+05:30", "executionTime": 4, "source": "database"}
            }
        """.trimIndent()

        server.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody(responseBody)
            .addHeader("Content-Type", "application/json"))

        val result = source.getSchedule("12919")

        assertTrue("Expected success, got ${result.exceptionOrNull()?.message}", result.isSuccess)
        val schedule = result.getOrThrow()
        assertEquals("12919", schedule.trainNumber)
        assertTrue("Expected ≥1 stop, got ${schedule.stops.size}", schedule.stops.size >= 1)

        // Verify first stop (origin): departure=11:50, arr=null, dayOffset=0 (departureDay=1 → 0), haltMin=0
        val first = schedule.stops[0]
        assertEquals("DADN", first.code)
        assertEquals("Dr. Ambedkar Nagar", first.name)
        assertEquals(0, first.dayOffset)
        assertEquals(0, first.haltMin)
        assertEquals(java.time.LocalTime.of(11, 50), first.dep)
        assertTrue(first.arr == null)

        // Verify intermediate stop (INDB): arrival=12:05, departure=12:15, dayOffset=0, haltMin=10
        val indb = schedule.stops.find { it.code == "INDB" } ?: error("INDB not found")
        assertEquals(java.time.LocalTime.of(12, 5), indb.arr)
        assertEquals(java.time.LocalTime.of(12, 15), indb.dep)
        assertEquals(0, indb.dayOffset)
        assertEquals(10, indb.haltMin)

        // Verify reversal stop (UJN): arrival=14:30, departure=14:35, dayOffset=0, haltMin=5
        val ujn = schedule.stops.find { it.code == "UJN" } ?: error("UJN not found")
        assertEquals(java.time.LocalTime.of(14, 30), ujn.arr)
        assertEquals(java.time.LocalTime.of(14, 35), ujn.dep)
        assertEquals(0, ujn.dayOffset)
        assertEquals(5, ujn.haltMin)
    }

    // --- Fixture B: malformed response (missing route array) ---
    @Test
    fun getSchedule_malformedResponse_returnsFailure() = runBlocking {
        val responseBody = """
            {
              "success": true,
              "data": {
                "train": {"number": "12919", "name": "Test"},
                "route": []
              },
              "meta": {"traceId": "test", "timestamp": "2026-11-15T00:00:00+05:30", "executionTime": 4, "source": "database"}
            }
        """.trimIndent()

        server.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody(responseBody)
            .addHeader("Content-Type", "application/json"))

        val result = source.getSchedule("12919")
        assertTrue("Expected failure for empty route", result.isFailure)
        assertEquals(TimetableProblem.INVALID.userMessage, result.exceptionOrNull()?.timetableMessage())
    }

    @Test
    fun getSchedule_classifiesProviderFailuresWithoutRetrying() = runBlocking {
        val failures = mapOf(
            401 to TimetableProblem.ACCESS_DENIED,
            404 to TimetableProblem.MISSING,
            429 to TimetableProblem.RATE_LIMITED,
        )
        failures.forEach { (code, problem) ->
            server.enqueue(MockResponse().setResponseCode(code))
            val result = source.getSchedule("20602")
            assertEquals(problem.userMessage, result.exceptionOrNull()?.timetableMessage())
        }
        assertEquals(failures.size, server.requestCount)
    }

    @Test
    fun getSchedule_distinguishesOfflineFromTimeout() = runBlocking {
        val failures = listOf(
            java.net.UnknownHostException() to TimetableProblem.OFFLINE,
            java.net.SocketTimeoutException() to TimetableProblem.TIMED_OUT,
        )
        for ((error, problem) in failures) {
            val client = okhttp3.OkHttpClient.Builder().addInterceptor { throw error }.build()
            val unreachable = RailRadarFallbackSource(client, json, server.url("/").toString(), "test-api-key")
            val result = unreachable.getSchedule("20602")
            assertEquals(problem.userMessage, result.exceptionOrNull()?.timetableMessage())
        }
        assertEquals(0, server.requestCount)
    }

    // --- Fixture C: HTTP 500 ---
    @Test
    fun getSchedule_http500_returnsFailure() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))

        val result = source.getSchedule("12919")
        assertTrue("Expected failure for HTTP 500", result.isFailure)
    }
}
