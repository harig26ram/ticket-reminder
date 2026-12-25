package com.ticketreminder.tracking

import com.ticketreminder.core.IST
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingSourcesTest {

    private fun railRadar(
        status: Int,
        body: String = "",
        lookup: (suspend (String) -> Pair<Double, Double>?)? = null,
    ): RailRadarTrackingSource {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("/v1/trains/00123/live", request.url.encodedPath)
            assertEquals("2026-12-25", request.url.queryParameter("date"))
            assertEquals("true", request.url.queryParameter("includeCoordinates"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("").body(body.toResponseBody()).build()
        }.build()
        return RailRadarTrackingSource(client, Json, stationLookup = lookup)
    }

    // --- RailRadarTrackingSource tests ---

    @Test
    fun `RailRadar resolves missing coordinates and next overnight halt in IST`() = runBlocking {
        val source = railRadar(200, """
            {"success":true,"data":{"route":[
                {"code":"MMCT","status":"departed","lat":18.97,"lng":72.82},
                {"code":"BVI","name":"Borivali","status":"arrived","delayArrival":15},
                {"code":"DRD","status":"upcoming","lat":19.99,"lng":72.74,"isHalt":false},
                {"code":"VAPI","name":"Vapi","lat":20.37,"lng":72.91,"scheduledArrival":"00:12","arrivalDay":2}
            ]}}
        """) { code ->
            assertEquals("BVI", code)
            19.229 to 72.857
        }
        val result = source.track("00123", "2026-12-25") as TrackingResult.Success
        assertEquals("RailRadar", result.sourceName)
        assertEquals("00123", result.position.trainNumber)
        assertEquals("BVI", result.position.currentStationCode)
        assertEquals(19.229, result.position.currentLat, 0.0001)
        assertEquals(72.857, result.position.currentLng, 0.0001)
        assertEquals(15, result.position.delayMinutes)
        assertEquals("VAPI", result.position.nextStationCode)
        assertEquals(
            LocalDate.of(2026, 12, 26).atTime(0, 12).atZone(IST),
            result.position.estimatedArrivalNext,
        )
    }

    @Test
    fun `RailRadar source returns error on HTTP 500`() = runBlocking {
        val error = railRadar(500).track("00123", "2026-12-25") as TrackingResult.Error
        assertTrue(error.message.contains("500"))
    }

    @Test
    fun `RailRadar returns NoData for empty or unavailable runs`() = runBlocking {
        for (status in listOf(200, 404, 422)) {
            assertEquals(TrackingResult.NoData, railRadar(status).track("00123", "2026-12-25"))
        }
    }

    // --- CompositeTrackingSource tests ---

    @Test
    fun `CompositeTrackingSource returns first success`() = runBlocking {
        val source1 = object : LiveTrackingSource {
            override val sourceName = "Source1"
            override suspend fun track(trainNumber: String, journeyDate: String) =
                TrackingResult.Success(
                    LiveTrainPosition(
                        trainNumber = trainNumber,
                        currentStationCode = "BVI",
                        currentStationName = "Borivali",
                        currentLat = 19.229,
                        currentLng = 72.857,
                        speedKmh = 72,
                        delayMinutes = 15,
                        lastUpdated = java.time.Instant.now(),
                        nextStationCode = "VAPI",
                        nextStationName = "Vapi",
                        estimatedArrivalNext = null,
                        progressPercent = 0.35f,
                    ),
                    emptyList(),
                )
        }
        val source2 = object : LiveTrackingSource {
            override val sourceName = "Source2"
            override suspend fun track(trainNumber: String, journeyDate: String) =
                TrackingResult.NoData
        }

        val composite = CompositeTrackingSource(listOf(source1, source2))
        val result = composite.track("12009", "2026-12-25")

        assertTrue(result is TrackingResult.Success)
        val success = result as TrackingResult.Success
        assertEquals("BVI", success.position.currentStationCode)
        assertEquals("Composite", composite.sourceName) // Composite name
    }

    @Test
    fun `CompositeTrackingSource falls back on NoData`() = runBlocking {
        val source1 = object : LiveTrackingSource {
            override val sourceName = "Source1"
            override suspend fun track(trainNumber: String, journeyDate: String) =
                TrackingResult.NoData
        }
        val source2 = object : LiveTrackingSource {
            override val sourceName = "Source2"
            override suspend fun track(trainNumber: String, journeyDate: String) =
                TrackingResult.Success(
                    LiveTrainPosition(
                        trainNumber = trainNumber,
                        currentStationCode = "VAPI",
                        currentStationName = "Vapi",
                        currentLat = 20.37,
                        currentLng = 72.91,
                        speedKmh = 60,
                        delayMinutes = 0,
                        lastUpdated = java.time.Instant.now(),
                        nextStationCode = "ST",
                        nextStationName = "Surat",
                        estimatedArrivalNext = null,
                        progressPercent = 0.5f,
                    ),
                    emptyList(),
                )
        }

        val composite = CompositeTrackingSource(listOf(source1, source2))
        val result = composite.track("12009", "2026-12-25")

        assertTrue(result is TrackingResult.Success)
        val success = result as TrackingResult.Success
        assertEquals("VAPI", success.position.currentStationCode)
    }

    @Test
    fun `CompositeTrackingSource returns NoData when all sources fail`() = runBlocking {
        val source1 = object : LiveTrackingSource {
            override val sourceName = "Source1"
            override suspend fun track(trainNumber: String, journeyDate: String) =
                TrackingResult.Error("Network error")
        }
        val source2 = object : LiveTrackingSource {
            override val sourceName = "Source2"
            override suspend fun track(trainNumber: String, journeyDate: String) =
                TrackingResult.NoData
        }

        val composite = CompositeTrackingSource(listOf(source1, source2))
        val result = composite.track("12009", "2026-12-25")

        assertTrue(result is TrackingResult.NoData)
    }

    @Test
    fun `CompositeTrackingSource tries all sources in order`() = runBlocking {
        val callOrder = mutableListOf<String>()
        val source1 = object : LiveTrackingSource {
            override val sourceName = "Source1"
            override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
                callOrder.add("Source1")
                return TrackingResult.NoData
            }
        }
        val source2 = object : LiveTrackingSource {
            override val sourceName = "Source2"
            override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
                callOrder.add("Source2")
                return TrackingResult.NoData
            }
        }
        val source3 = object : LiveTrackingSource {
            override val sourceName = "Source3"
            override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
                callOrder.add("Source3")
                return TrackingResult.NoData
            }
        }

        val composite = CompositeTrackingSource(listOf(source1, source2, source3))
        composite.track("12009", "2026-12-25")

        assertEquals(listOf("Source1", "Source2", "Source3"), callOrder)
    }

    @Test
    fun `CompositeTrackingSource stops at first success`() = runBlocking {
        val callOrder = mutableListOf<String>()
        val source1 = object : LiveTrackingSource {
            override val sourceName = "Source1"
            override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
                callOrder.add("Source1")
                return TrackingResult.Success(
                    LiveTrainPosition(
                        trainNumber = trainNumber,
                        currentStationCode = "ST1",
                        currentStationName = "Station 1",
                        currentLat = 0.0,
                        currentLng = 0.0,
                        speedKmh = 0,
                        delayMinutes = 0,
                        lastUpdated = java.time.Instant.now(),
                        nextStationCode = "",
                        nextStationName = "",
                        estimatedArrivalNext = null,
                        progressPercent = 0f,
                    ),
                    emptyList(),
                )
            }
        }
        val source2 = object : LiveTrackingSource {
            override val sourceName = "Source2"
            override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult {
                callOrder.add("Source2")
                return TrackingResult.NoData
            }
        }

        val composite = CompositeTrackingSource(listOf(source1, source2))
        composite.track("12009", "2026-12-25")

        assertEquals(listOf("Source1"), callOrder) // Source2 should NOT be called
    }

    // --- ScheduleInterpolationSource tests ---

    @Test
    fun `ScheduleInterpolation returns NoData on empty schedule`() = runBlocking {
        val source = ScheduleInterpolationSource(
            stations = emptyList(),
            schedule = emptyList(),
        )
        val result = source.track("12009", "2026-12-25")
        assertTrue(result is TrackingResult.NoData)
    }

    @Test
    fun `ScheduleInterpolation returns position before first departure`() = runBlocking {
        val schedule = listOf(
            ScheduleInterpolationSource.ScheduleStop(
                stationCode = "MMCT",
                stationName = "Mumbai Central",
                lat = 18.97,
                lng = 72.82,
                arrivalTime = null,
                departureTime = java.time.LocalTime.of(6, 20),
                dayOffset = 0,
            ),
            ScheduleInterpolationSource.ScheduleStop(
                stationCode = "BVI",
                stationName = "Borivali",
                lat = 19.229,
                lng = 72.857,
                arrivalTime = java.time.LocalTime.of(6, 43),
                departureTime = java.time.LocalTime.of(6, 45),
                dayOffset = 0,
            ),
        )
        val source = ScheduleInterpolationSource(
            stations = emptyList(),
            schedule = schedule,
        )
        // Journey date in the future so "now" is before first departure
        val futureDate = LocalDate.now(IST).plusDays(30)
        val result = source.track("12009", futureDate.toString()) as TrackingResult.Success
        assertEquals("MMCT", result.position.currentStationCode)
        assertEquals("BVI", result.position.nextStationCode)
        assertEquals(0f, result.position.progressPercent, 0f)
        assertEquals(futureDate.atTime(6, 43).atZone(IST), result.position.estimatedArrivalNext)
        assertEquals(listOf(StationStatus.UPCOMING, StationStatus.UPCOMING), result.stations.map { it.status })
    }
}
