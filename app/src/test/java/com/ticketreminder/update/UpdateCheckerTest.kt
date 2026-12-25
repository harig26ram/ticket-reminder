package com.ticketreminder.update

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {
    private val download = "https://github.com/example/reminder/releases/download/v1.10.0"
    private val apk = """{"name":"app-release.apk","browser_download_url":"$download/app-release.apk"}"""
    private val debug = """{"name":"app-debug.apk","browser_download_url":"$download/app-debug.apk"}"""
    private val notes = """{"name":"changes.txt","browser_download_url":"$download/changes.txt"}"""

    private fun release(tag: String = "v1.10.0", assets: String = apk) = """
        {"tag_name":"$tag","body":"Updated timetables","published_at":"2026-12-25T00:00:00Z",
         "assets":[$assets],"id":123}
    """

    private suspend fun check(body: String, status: Int = 200): UpdateInfo? {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://api.github.com/repos/example/reminder/releases/latest", request.url.toString())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("").body(body.toResponseBody()).build()
        }.build()
        return UpdateChecker(client, Json { ignoreUnknownKeys = true }, "example/reminder")
            .checkForUpdate("1.2.2")
    }

    @Test
    fun comparesNumericComponentsAndKeepsReleaseDetails() = runBlocking {
        assertEquals(
            UpdateInfo(
                version = "1.10.0",
                tag = "v1.10.0",
                releaseNotes = "Updated timetables",
                apkUrl = "$download/app-release.apk",
                publishedAt = "2026-12-25T00:00:00Z",
            ),
            check(release(assets = "$notes,$apk")),
        )
    }

    @Test
    fun skipsOlderAndEquivalentVersionsWithOrWithoutTagPrefix() = runBlocking {
        for (tag in listOf("v1.2.1", "1.2", "1.2.2", "v1.2.2.0")) {
            assertNull(tag, check(release(tag)))
        }
    }

    @Test
    fun rejectsMalformedVersionComponentsEvenWhenMajorIsHigher() = runBlocking {
        for (tag in listOf("v2..0", "v2.1-beta", "v2.-1.0", "2.+1.0")) {
            assertNull(tag, check(release(tag)))
        }
    }

    @Test
    fun selectsReleaseApkWhenDebugBuildComesFirst() = runBlocking {
        assertEquals("$download/app-release.apk", check(release(assets = "$debug,$apk"))?.apkUrl)
    }

    @Test
    fun skipsReleasesWithoutADownloadableReleaseApk() = runBlocking {
        val blankUrl = """{"name":"app-release.apk","browser_download_url":""}"""
        for (assets in listOf("", notes, debug, blankUrl)) {
            assertNull(assets, check(release(assets = assets)))
        }
    }

    @Test
    fun unavailableOrMalformedReleaseDoesNotOfferInstallation() = runBlocking {
        for (status in listOf(403, 404, 500)) {
            assertNull(check(release(), status))
        }
        assertNull(check("{"))
    }
}
