package com.ticketreminder.tracking

import com.ticketreminder.ui.tracking.*
import java.time.Instant
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class TrainRadarTest {
    private fun loadResponse(code: Int, body: String): RadarSnapshot = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("").body(body.toResponseBody()).build()
        }.build()
        loadRadarSnapshot(client)
    }

    @Test fun plainTextDenialIsHandledLikeForbidden() {
        val blocked = assertThrows(RadarException::class.java) { loadResponse(200, "Have a nice day!\n") }
        val forbidden = assertThrows(RadarException::class.java) { loadResponse(403, "") }
        assertEquals(RadarException.Reason.ACCESS_DENIED, blocked.reason)
        assertEquals(RadarException.Reason.ACCESS_DENIED, forbidden.reason)
    }

    @Test fun emptyUpdateIsValidButCorruptDataIsNot() {
        val empty = """{"success":true,"meta":{"timestamp":"2026-12-24T00:05:49+05:30"},"data":[]}"""
        assertTrue(loadResponse(200, empty).trains.isEmpty())
        val error = assertThrows(RadarException::class.java) { loadResponse(200, empty.replace("[]", "[null]")) }
        assertEquals(RadarException.Reason.INVALID_RESPONSE, error.reason)
    }

    @Test fun rateLimitIsDistinctFromServerFailure() {
        val limited = assertThrows(RadarException::class.java) { loadResponse(429, "") }
        val unavailable = assertThrows(RadarException::class.java) { loadResponse(503, "") }
        assertEquals(RadarException.Reason.RATE_LIMITED, limited.reason)
        assertEquals(RadarException.Reason.UNAVAILABLE, unavailable.reason)
    }

    @Test fun overnightRunsRetainLeadingZerosAndDistinctDates() {
        val snapshot = parseRadarSnapshot(
            """{"success":true,"meta":{"timestamp":"2026-12-24T00:05:49+05:30","observedAtMs":[1798050840000,null]},
                "data":[["00123",8,1,26.45,80.33,94.1,105,1,1,"GOY",216.5,"GMC",219.3,99.1],
                        ["00123",8,0,18,72,12,-4,0,0,"ABC",2,"XYZ",4,0],
                        ["12345",1,0,0,0],["10000",1,0,98,73],null]}""",
        )
        assertEquals(listOf("00123@2026-12-23", "00123@2026-12-24"), snapshot.trains.map { it.id })
        val train = snapshot.trains.first()
        assertTrue(train.live)
        assertEquals(Instant.ofEpochMilli(1798050840000), train.observed)
        assertEquals("GMC", train.next)
        assertEquals(99.1, train.speed!!, 0.01)
        assertFalse(snapshot.trains.last().live)
    }

    @Test fun stopsRemainInOrderAndPassThroughsExpand() {
        fun station(code: String, halt: Boolean, status: StationStatus) =
            TrackingStation(code, code, 20.0, 80.0, null, null, null, null, 0, status, halt)
        val stations = listOf(
            station("A", true, StationStatus.PASSED),
            station("B", false, StationStatus.CURRENT),
            station("C", false, StationStatus.UPCOMING),
            station("D", true, StationStatus.SKIPPED),
            station("A", true, StationStatus.UPCOMING),
        )
        assertEquals(listOf(0, 3, 4), stations.visibleStations(false).map { it.index })
        assertEquals(stations, stations.visibleStations(true).map { it.value })
        val result = TrackingResult.Success(
            LiveTrainPosition("12345", "B", "B", 20.0, 80.0, 0, 0, Instant.EPOCH, "C", "C", null, .25f),
            stations,
        )
        assertEquals("Between stops", result.stopSummary(false).currentStationName)
        assertEquals("A", result.stopSummary(false).nextStationCode)
        assertEquals("B", result.stopSummary(true).currentStationName)
    }

    @Test fun trainNamesMatchCatalogAbbreviations() {
        assertEquals(TrainLivery.VANDE_BHARAT, trainLivery("MYS VANDEBHARAT"))
        assertEquals(TrainLivery.VANDE_BHARAT, trainLivery("NDLS VB EXP"))
        assertEquals(TrainLivery.TEJAS, trainLivery("Tejas Express"))
        assertEquals(TrainLivery.RAJDHANI, trainLivery("Rajdhani Express"))
        assertEquals(TrainLivery.EXPRESS, trainLivery("Train 12345"))
    }
}
