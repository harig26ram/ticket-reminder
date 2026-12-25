package com.ticketreminder.tracking

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Use Android's org.json parser for NTES, with both HTTP responses supplied in memory. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackingFallbackTest {
    @Test
    fun malformedRailRadarDataFallsBackToNtesForTheSameRun() = runBlocking {
        val hosts = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            hosts.add(request.url.host)
            val body = when (request.url.host) {
                "api.railradar.in" -> "{"
                "enquiry.indianrail.gov.in" -> {
                    assertEquals("00123", request.url.queryParameter("trainNo"))
                    assertEquals("2026-12-25", request.url.queryParameter("journeyDate"))
                    """{"currentStation":"ST","currentStationName":"Surat","delay":12,"nextStation":"BH",
                        "stations":[{"code":"VAPI","status":"departed"},{"code":"ST","status":"arrived"},
                                    {"code":"BH","status":"upcoming"}]}"""
                }
                else -> error("Unexpected provider")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val composite = CompositeTrackingSource(
            listOf(RailRadarTrackingSource(client, Json), NtesTrackingSource(client)),
        )
        val result = composite.track("00123", "2026-12-25") as TrackingResult.Success
        assertEquals(listOf("api.railradar.in", "enquiry.indianrail.gov.in"), hosts)
        assertEquals("NTES", result.sourceName)
        assertEquals("ST", result.position.currentStationCode)
        assertEquals("BH", result.position.nextStationCode)
        assertEquals(12, result.position.delayMinutes)
        assertEquals(
            listOf(StationStatus.PASSED, StationStatus.CURRENT, StationStatus.UPCOMING),
            result.stations.map { it.status },
        )
    }
}
