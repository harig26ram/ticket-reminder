package com.ticketreminder.tracking

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RadarFeedTest {
    @get:Rule val directory = TemporaryFolder()
    private val now = Instant.parse("2026-12-24T02:00:00Z")
    private var response = """{"success":true,"meta":{"timestamp":"$now"},"data":[["00123",1,0,22,79]]}"""
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").body(response.toResponseBody()).build()
    }.build()

    private fun feed() = RadarFeed(client, directory.root)

    @Test fun reopenedRadarRetainsLastGoodUpdateThroughDeniedAndBrokenResponses() {
        runBlocking { feed().refresh(now) }
        for (bad in listOf("Have a nice day!", "{")) {
            response = bad
            assertThrows(IOException::class.java) { runBlocking { feed().refresh(now) } }
        }
        val cached = runBlocking { feed().cached(now.plusSeconds(1200)) }
        assertEquals("00123", cached?.trains?.single()?.number)
        assertEquals(now, cached?.timestamp)
    }

    @Test fun expiredOrFutureReportsAreNeverRestored() = runBlocking {
        feed().refresh(now)
        assertNull(feed().cached(now.plusSeconds(1801)))
        assertNull(feed().cached(now.minusSeconds(300)))
    }

    @Test fun delayedResponseCannotOverwriteNewerPositions() = runBlocking {
        val radar = feed()
        radar.refresh(now)
        response = response.replace(now.toString(), now.minusSeconds(300).toString())
        val next = runCatching { radar.refresh(now) }.getOrNull()
        assertEquals(now, (next ?: radar.cached(now))?.timestamp)
    }

    @Test fun retryTransientOutagesSoonButRespectDenialsAndRateLimits() {
        assertTrue(radarDelayMs(IOException(), 1) in 10000L..30000L)
        assertTrue(radarDelayMs(IOException(), 2) > radarDelayMs(IOException(), 1))
        assertEquals(300000L, radarDelayMs(RadarException(RadarException.Reason.ACCESS_DENIED), 1))
        assertEquals(300000L, radarDelayMs(RadarException(RadarException.Reason.RATE_LIMITED), 1))
    }
}
