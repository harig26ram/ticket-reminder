package com.ticketreminder.tracking

import com.ticketreminder.data.StationSummary
import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class LokoTrackingSourceTest {
    private val fixture = """
        {"start_date":"25-12-2026","running_status":"running","curStn":"SRC",
         "lastUpdateIsoDate":"2026-12-25T15:36:00+05:30","lat":22.58,"lng":88.29,"delay":5,"distance":100,
         "days_schedule":[
           {"station_code":"HWH","sno":0,"stops":true,"departed":true,"actual_departure_tm":1798191600},
           {"station_code":"SRC","sno":6,"stops":true,"departed":false,"distance":25,
            "actual_arrival_tm":1798193117,"actual_departure_tm":1798193370},
           {"station_code":"B","sno":7,"stops":false,"departed":false,"distance":100,
            "sch_arrival_tm":1798193400,"actual_arrival_tm":1798193700}]}
    """.trimIndent()

    private fun track(
        body: String,
        number: String = "01234",
        date: String = "2026-12-25",
        status: Int = 200,
        catalogUnavailable: Boolean = false,
    ): TrackingResult = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("POST", request.method)
            assertEquals("https://harig26ram.github.io", request.header("Origin"))
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            assertEquals("""{"train_number":"$number","date":"$date"}""", buffer.readUtf8())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("OK").body(body.toResponseBody()).build()
        }.build()
        val loko = LokoTrackingSource(client, Json) { code ->
            if (catalogUnavailable) error("Catalog unavailable")
            StationSummary(code, "Station $code", "", lat = 22.5, lng = 88.3)
        }
        val fallback = object : LiveTrackingSource {
            override val sourceName = "Unavailable"
            override suspend fun track(trainNumber: String, journeyDate: String) = TrackingResult.NoData
        }
        CompositeTrackingSource(listOf(loko, fallback)).track(number, date)
    }

    @Test fun overnightRunUsesOriginDateAndMatchesNextStopBySequence() {
        // Synthetic route with a pass-through between the reported station and the next halt.
        val report = """
            {"train_number":"20602","start_date":"29-12-2026","running_status":"running",
             "curStn":"KRR","departedCurStn":true,"delay":-7,"lat":10.97,"lng":78.11,
             "lastUpdateIsoDate":"2026-12-30T00:39:56+05:30",
             "pitstop_next_to_curstn":{"code":"NMKL","sno":28},
             "days_schedule":[
               {"station_code":"A","sno":0},{"station_code":"B","sno":3},
               {"station_code":"C","sno":8},{"station_code":"D","sno":10},
               {"station_code":"E","sno":14},{"station_code":"F","sno":18},
               {"station_code":" krr ","sno":22,"actual_departure_tm":1798571000},
               {"station_code":"G","sno":24,"stops":false},
               {"station_code":"NMKL","sno":28,"actual_arrival_tm":1798573200},
               {"station_code":"H","sno":30},{"station_code":"I","sno":32},{"station_code":"J","sno":36}]}
        """.trimIndent()
        val result = track(report, "20602", "2026-12-29") as TrackingResult.Success
        assertEquals(StationStatus.CURRENT, result.stations[6].status)
        assertNotNull(result.stations[6].actualDeparture)
        assertEquals("KRR", result.position.currentStationCode)
        assertEquals("NMKL", result.position.nextStationCode)
        assertEquals(-7, result.position.delayMinutes)
        assertEquals(Instant.parse("2026-12-29T19:09:56Z"), result.position.lastUpdated)
        assertEquals(1798573200L, result.position.estimatedArrivalNext!!.toEpochSecond())
    }

    @Test fun ignoresHintForAlreadyPassedStation() {
        val report = fixture.replaceFirst("{", """{"pitstop_next_to_curstn":{"code":"HWH","sno":0},""")
        val result = track(report) as TrackingResult.Success
        assertEquals("B", result.position.nextStationCode)
    }

    @Test fun distinguishesForecastsFromReportedEvents() {
        val result = track(fixture) as TrackingResult.Success
        assertEquals("Loko", result.sourceName)
        assertEquals(Instant.parse("2026-12-25T10:06:00Z"), result.position.lastUpdated)
        assertEquals("Station SRC", result.position.currentStationName)
        assertEquals(22.58, result.position.currentLat, 0.0)
        assertEquals(.25f, result.position.progressPercent, 0f)
        assertEquals(15, result.stations.first().actualDeparture!!.hour)
        assertEquals(StationStatus.CURRENT, result.stations[1].status)
        assertNotNull(result.stations[1].actualArrival)
        assertNull(result.stations[1].actualDeparture)
        assertFalse(result.stations.last().isHalt)
        assertNull(result.stations.last().actualArrival)
        assertEquals(1798193700L, result.position.estimatedArrivalNext!!.toEpochSecond())
    }

    @Test fun ignoresInvalidAndUnrelatedReports() {
        for (body in listOf(
            fixture.replace("25-12", "24-12"),
            fixture.replace("running\"", "cancelled\""), fixture.replace("running\"", "not_started\""),
        )) assertSame(TrackingResult.NoData, track(body))
    }

    @Test fun lookupFailureKeepsProviderCoordinatesAndStationCode() {
        val result = track(fixture, catalogUnavailable = true) as TrackingResult.Success
        assertEquals("SRC", result.position.currentStationName)
        assertEquals(22.58, result.position.currentLat, 0.0)
    }

    @Test fun preservesProviderErrorsWhenFallbackHasNoData() {
        assertTrue((track("Have a nice day!\nContact Loko for help.") as TrackingResult.Error).message.contains("declined"))
        assertTrue((track("", status = 429) as TrackingResult.Error).message.contains("limit"))
        assertTrue((track("", status = 503) as TrackingResult.Error).message.contains("503"))
        assertTrue(track(fixture.replace("lastUpdateIsoDate", "missing")) is TrackingResult.Error)
        assertSame(TrackingResult.NoData, track("", status = 404))
    }

    @Test fun completedRunHasNoUpcomingStop() {
        val result = track(fixture.replace("running\"", "end\"").replace("curStn\":\"SRC", "curStn\":\"B"))
            as TrackingResult.Success
        assertEquals(1f, result.position.progressPercent, 0f)
        assertTrue(result.position.nextStationCode.isEmpty())
        assertNull(result.position.estimatedArrivalNext)
    }
}
