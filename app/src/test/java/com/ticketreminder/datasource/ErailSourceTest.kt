package com.ticketreminder.datasource

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import com.ticketreminder.data.Stop
import com.ticketreminder.data.TrainSchedule
import com.ticketreminder.ui.editor.toTimetableRouteInfo
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Contract tests for [ErailScheduleSource] (Task 10).
 * Uses MockWebServer to simulate the two-step erail.in flow:
 * 1) getTrains.aspx → extract trainId
 * 2) data.aspx?Action=TRAINROUTE → parse stops
 *
 * Fixture A (valid): real TRAINROUTE response for train 12009 (Shatabdi) captured 2026-11-14.
 * Fixture B (malformed): empty TRAINROUTE body → failure, no crash.
 * Fixture C (HTTP 500): server error on TRAINROUTE → failure.
 *
 * Base URLs are injected so tests point at MockWebServer; prod uses erail.in.
 */
class ErailSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var source: ErailScheduleSource
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(10_000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(10_000, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
        // Base URLs injected for test: getTrains and TRAINROUTE both point at MockWebServer
        source = ErailScheduleSource(client, json, server.url("/").toString(), server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val currentRow = "20602~BDNK MAS SF EXP~Bodinayakkanur~BDNK~Mgr Chennai Ctr~MAS~" +
        "Bodinayakkanur~BDNK~Mgr Chennai Ctr~MAS~20.55~07.55~11.00~1111101~~~~~~~~" +
        "111001001000000~0~0~1~1~20.55~07.55~12~1111101~First~Last~SUPERFAST~10869~2~0~DATASOURCE_IR"

    @Test fun overnight20602UsesTheMatchingTrainIdAndNextDayArrival() = runBlocking {
        val other = currentRow.replaceFirst("20602", "20601").replace("10869", "10868")
        server.enqueue(MockResponse().setBody("~~~~~~2026-12-24~~~^$other^$currentRow"))
        server.enqueue(MockResponse().setBody(
            "^1~BDNK~Bodinayakkanur~First~20.55~0~0~1~2~~SR~MDU~~~10.02~77.34~0~0~" +
                "^12~MAS~Mgr Chennai Ctr~07.55~Last~0~648~2~2~~SR~MAS~~~13.08~80.27~660~660~"
        ))
        val info = source.getSchedule("20602").getOrThrow().toTimetableRouteInfo()!!
        server.takeRequest()
        assertEquals("10869", server.takeRequest().requestUrl?.queryParameter("Data1"))
        assertEquals("BDNK", info.fromCode)
        assertEquals("MAS", info.toCode)
        assertEquals(LocalTime.of(20, 55), info.departureTime)
        assertEquals(LocalTime.of(7, 55), info.arrivalTime)
        assertEquals(1, info.arrivalDayOffset)
        assertEquals(660, info.durationMinutes)
    }

    @Test fun rejectsZeroIdBeforeRequestingARoute() = runBlocking {
        server.enqueue(MockResponse().setBody(currentRow.replace("10869", "0")))
        server.enqueue(MockResponse().setResponseCode(400))
        assertTrue(source.getSchedule("20602").isFailure)
        assertEquals(1, server.requestCount)
    }

    @Test fun missingMarkerDoesNotFallBackToAnUnrelatedNumericField() = runBlocking {
        server.enqueue(MockResponse().setBody(currentRow.replace("~0~DATASOURCE_IR", "~42~unknown")))
        server.enqueue(MockResponse().setResponseCode(400))
        assertTrue(source.getSchedule("20602").isFailure)
        assertEquals(1, server.requestCount)
    }

    // --- Fixture A: valid TRAINROUTE response for 12009 (captured live 2026-11-14) ---
    // getTrains.aspx returns trainId=1450; TRAINROUTE returns 9 stops with arrMin/depMin/dayOffset/haltMin/distance.
    // Parser uses Railly's TR field indices: code=1, name=2, distance=6, platform=8, lat=14, lng=15, arrMin=16, depMin=17.
    @Test
    fun getSchedule_validResponse_returnsTrainScheduleWithStops() = runBlocking {
        // Older layout with two extra columns before the ID.
        server.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""~~~~~~2026-11-14-19-33-47~~~^12009~ADI SHATABDI EXP~Mumbai Central~MMCT~Ahmedabad Jn~ADI~Mumbai Central~MMCT~Ahmedabad Jn~ADI~06.20~12.40~06.20~1111110~~~~~~~~~~000100000111000~0~0~1~1~06.20~12.40~9~1111110~First~Last~SHATABDI~1450~1~0~DATASOURCE_IR~2026-11-14~2031-11-14~491~78~SHATABDI:491:,,,,,:,,,,,:,,,,,:1115,1115,0,0,0,1470:,,,,,:,,,,,:,,,,,:,,,,,:2405,0,0,525,0,3330:2105,2105,0,460,0,2565:0,0,0,0,0,0:,,,,,:,,,,,:,,,,,:,,,,,~0~0~~~60~1~~~~Shatabdi~~~1~WR~~~~BG~12009,12010~~~011000000100~,,En:EV,EV2,EV:LPR,LPR,LPR:C,C1,CC:C,C2,CC:C,C3,CC:C,C4,CC:C,C5,CC:C,C6,CC:C,C7,CC:C,C8,CC:C,C9,CC:C,C10,CC:C,C11,CC:C,C12,CC:C,C13,CC:C,C14,CC:K,K1,EA:E,E1,EC:E,E2,EC:E,E3,EC:LPR,LPR,LPR:EV,EV1,EV:\\~0~1~~Mumbai Central Ahmedabad Jn SHATABDI EXPRESS~~~~~1~""".trimMargin()))

        // Enqueue TRAINROUTE response (9 stops, captured live 2026-11-14)
        server.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""MMCT-VAPI-CC|301||336:EA|28:EC|50||51:EV|42#MMCT-ST-CC|261||336:EA|26:EC|46||51:EV|40#MMCT-BH-CC|111||336:EA|16:EC|28||51:EV|36#MMCT-BRC-CC|105||336:EA|16:EC|28||51:EV|36#MMCT-ND-CC|99||336:EA|16:EC|28||51:EV|36#MMCT-ADI-CC|432||336:EA|34:EC|79||51:EV|72#VAPI-ST-CC|135||336:EA|18:EC|32||51:EV|38#VAPI-BH-CC|135||336:EA|18:EC|32||51:EV|38#VAPI-BRC-CC|135||336:EA|18:EC|32||51:EV|38#VAPI-ND-CC|135||336:EA|18:EC|32||51:EV|38#VAPI-ADI-CC|135||336:EA|18:EC|32||51:EV|38#ST-BH-CC|249||336:EA|24:EC|44||51:EV|36#ST-BRC-CC|249||336:EA|24:EC|44||51:EV|36#ST-ND-CC|249||336:EA|24:EC|44||51:EV|36#ST-ADI-CC|249||336:EA|24:EC|44||51:EV|36#BH-BRC-CC|105||336:EA|16:EC|28||51:EV|36#BH-ND-CC|105||336:EA|16:EC|28||51:EV|36#BH-ADI-CC|105||336:EA|16:EC|28||51:EV|36#BRC-ND-CC|105||336:EA|16:EC|28||51:EV|36#BRC-ADI-CC|105||336:EA|16:EC|28||51:EV|36#ND-ADI-CC|105||336:EA|16:EC|28||51:EV|36#^1~MMCT~Mumbai Central~First~06.20~0~0~1~1~~WR~BCT~मुंबई सेंट्रल ~PQ~18.9707165064074~72.8192871809006~0~0~^2~BVI~Borivali~06.43~06.45~2~30~1~6~~WR~BCT~बोरिवली~~19.2293923720121~72.8569051623344~23~25~^3~VAPI~Vapi~08.05~08.07~2~170~1~1~~WR~BCT~वापी~RL~20.3737088921281~72.9086664319038~105~107~^4~ST~Surat~09.21~09.24~3~263~1~1~~WR~BCT~सूरत~RL~21.2048831301752~72.8409326076508~181~184~^5~BH~Bharuch Jn~10.02~10.04~2~322~1~3~~WR~BRC~भरूच जंक्शन~RL~21.704286424155~72.9993546009064~222~224~^6~BRC~Vadodara Jn~10.54~10.59~5~392~1~2~~WR~BRC~वडोदरा जंक्शन~RL~22.3106665548763~73.1803286075592~274~279~^7~ANND~Anand Jn~11.30~11.32~2~427~1~3~~WR~BRC~आनंद जंक्शन~~22.5616708639484~72.966325879097~310~312~^8~ND~Nadiad Jn~11.46~11.48~2~446~1~2~~WR~BRC~नदियाद जंक्शन~RL~22.6948628337987~72.8561729192734~326~328~^9~ADI~Ahmedabad Jn~12.40~Last~0~491~1~1~~WR~ADI~अहमदाबाद जंक्शन~~23.0267435568972~72.601258456707~380~380~""".trimMargin()))

        val result = source.getSchedule("12009")

        assertTrue("Expected success, got ${result.exceptionOrNull()?.message}", result.isSuccess)
        server.takeRequest()
        assertEquals("1450", server.takeRequest().requestUrl?.queryParameter("Data1"))
        val schedule = result.getOrThrow()
        assertEquals("12009", schedule.trainNumber)
        assertTrue("Expected ≥1 stop, got ${schedule.stops.size}", schedule.stops.size >= 1)

        // Verify first stop (origin): arr=null, dep=06:20, dayOffset=0, haltMin=0, distanceKm=0
        val first = schedule.stops[0]
        assertEquals("MMCT", first.code)
        assertEquals("Mumbai Central", first.name)
        assertEquals(0, first.dayOffset)
        assertEquals(0, first.haltMin)
        // arrMin=0, depMin=0 for origin → arr=null, dep=06:20 (from field 3)
        assertEquals(java.time.LocalTime.of(6, 20), first.dep)
        assertTrue(first.arr == null || first.arr == java.time.LocalTime.of(6, 20))

        // Verify intermediate stop (Borivali): arrMin=23, depMin=25 → arr=06:43, dep=06:45, dayOffset=0, haltMin=2
        val borivali = schedule.stops.find { it.code == "BVI" } ?: error("BVI not found")
        assertEquals(java.time.LocalTime.of(6, 43), borivali.arr)
        assertEquals(java.time.LocalTime.of(6, 45), borivali.dep)
        assertEquals(0, borivali.dayOffset)
        assertEquals(2, borivali.haltMin)

        // Verify destination stop (ADI): arrMin=380, depMin=380 → arr=12:40, dep=null, dayOffset=0
        val last = schedule.stops.last()
        assertEquals("ADI", last.code)
        assertEquals("Ahmedabad Jn", last.name)
        assertEquals(java.time.LocalTime.of(12, 40), last.arr)
        assertTrue(last.dep == null || last.dep == java.time.LocalTime.of(12, 40))
        assertEquals(0, last.dayOffset)
    }

    // --- Fixture B: malformed/empty TRAINROUTE body ---
    @Test
    fun getSchedule_malformedResponse_returnsFailure() = runBlocking {
        server.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""~~~~~~2026-11-14-19-33-47~~~^12009~TEST TRAIN~A~AA~B~BB~A~AA~B~BB~06.00~12.00~06.00~1111111~~~~~~~~~~000000000000000~0~0~1~1~06.00~12.00~9~1111111~First~Last~EXP~999~1~0~DATASOURCE_IR~2026-11-14~2031-11-14~100~10~TEST:100:~~~0~0~~~60~1~~~~Test~~~1~WR~~~~BG~12009,12010~~~011000000100~,,En:EV:EV2,EV:LPR:LPR:C,C1,CC~~~0~1~~Test Train~~~~~1~""".trimMargin()))
        server.enqueue(MockResponse().setResponseCode(200).setBody("")) // empty TRAINROUTE

        val result = source.getSchedule("12009")
        assertTrue("Expected failure for empty body", result.isFailure)
    }

    // --- Fixture C: HTTP 500 on TRAINROUTE ---
    @Test
    fun getSchedule_http500_returnsFailure() = runBlocking {
        server.enqueue(MockResponse()
            .setResponseCode(200)
            .setBody("""~~~~~~2026-11-14-19-33-47~~~^12009~TEST TRAIN~A~AA~B~BB~A~AA~B~BB~06.00~12.00~06.00~1111111~~~~~~~~~~000000000000000~0~0~1~1~06.00~12.00~9~1111111~First~Last~EXP~999~1~0~DATASOURCE_IR~2026-11-14~2031-11-14~100~10~TEST:100:~~~0~0~~~60~1~~~~Test~~~1~WR~~~~BG~12009,12010~~~011000000100~,,En:EV:EV2,EV:LPR:LPR:C,C1,CC~~~0~1~~Test Train~~~~~1~""".trimMargin()))
        server.enqueue(MockResponse().setResponseCode(500))

        val result = source.getSchedule("12009")
        assertTrue("Expected failure for HTTP 500", result.isFailure)
    }
}
