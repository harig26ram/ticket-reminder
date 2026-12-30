package com.ticketreminder.datasource

import com.ticketreminder.BuildConfig
import java.io.IOException
import java.time.DayOfWeek
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LokoRunDaysSourceTest {
    @Test
    fun decodesSundayFirstWeeklyAndDailyMasks() {
        val everyDay = DayOfWeek.entries.toSet()
        assertEquals(everyDay - DayOfWeek.SATURDAY, lookup(fixture))
        assertEquals(everyDay, lookup(fixture.replace("1111110", "1111111")))
        assertEquals(setOf(DayOfWeek.SUNDAY), lookup(fixture.replace("1111110", "1000000")))
    }

    @Test
    fun treatsMissingMalformedAndEmptyMasksAsUnknown() {
        assertNull(lookup("""{"train_no":"20602"}"""))
        assertNull(lookup(fixture.replace("1111110", "0000000")))
        assertNull(lookup(fixture.replace("1111110", "111110")))
        assertNull(lookup(fixture.replace("1111110", "1111112")))
        assertNull(lookup(fixture.replace("\"1111110\"", "1111110")))
    }

    @Test
    fun requiresTheRequestedTrainIdentity() {
        assertNull(lookup(fixture.replace("20602", "20601")))
        assertNull(lookup("""{"runs_on":"1111111"}"""))
    }

    @Test
    fun treatsAccessDenialsAndNetworkFailuresAsUnknown() {
        assertNull(lookup(fixture, status = 403))
        assertNull(lookup("Have a nice day!"))
        val offlineClient = OkHttpClient.Builder().addInterceptor {
            throw IOException("Offline")
        }.build()
        assertNull(runBlocking { LokoRunDaysSource(offlineClient).weekdays("20602") })
    }

    @Test
    fun rejectsInvalidTrainNumbersBeforeMakingARequest() {
        val unusedClient = OkHttpClient.Builder().addInterceptor {
            throw AssertionError("Invalid train number must not reach Loko")
        }.build()
        val source = LokoRunDaysSource(unusedClient)
        runBlocking {
            assertNull(source.weekdays("20/602"))
            assertNull(source.weekdays("１２３４５"))
            assertNull(source.weekdays("123"))
            assertNull(source.weekdays("1234567"))
        }
    }

    private fun lookup(payload: String, status: Int = 200): Set<DayOfWeek>? = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            assertEquals("https://lokox.devh.in/api/v1/train/20602/facts", request.url.toString())
            assertEquals("https://harig26ram.github.io", request.header("Origin"))
            assertEquals("TicketReminder/${BuildConfig.VERSION_NAME} (Android)", request.header("User-Agent"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("Fixture").body(payload.toResponseBody()).build()
        }.build()
        LokoRunDaysSource(client).weekdays("20602")
    }

    private val fixture = """{"train_no":"20602","runs_on":"1111110","next_run":"2026-12-30"}"""
}
