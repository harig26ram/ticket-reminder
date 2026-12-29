package com.ticketreminder.update

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateCheckerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val download = "https://github.com/example/reminder/releases/download/v1.10.0"
    private val apk = """{"name":"app-release.apk","browser_download_url":"$download/app-release.apk"}"""
    private val debug = """{"name":"app-debug.apk","browser_download_url":"$download/app-debug.apk"}"""
    private val notes = """{"name":"changes.txt","browser_download_url":"$download/changes.txt"}"""

    private fun release(tag: String = "v1.10.0", assets: String = apk) = """
        {"tag_name":"$tag","body":"Updated timetables","published_at":"2026-12-25T00:00:00Z",
         "assets":[$assets],"id":123}
    """

    private fun testRelease(version: String = "1.2.7", draft: Boolean = false): String {
        val name = "ticket-reminder-v$version-test.apk"
        val url = "https://github.com/example/reminder/releases/download/test-$version/$name"
        return """{"tag_name":"test-$version","prerelease":true,"draft":$draft,"body":null,
            "assets":[{"name":"$name","state":"uploaded","browser_download_url":"$url"}]}"""
    }

    private suspend fun check(body: String, status: Int = 200) = result(body, status).update

    private suspend fun result(
        body: String,
        status: Int = 200,
        includeTests: Boolean = true,
        current: String = "1.2.2",
    ): UpdateCheckResult {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://api.github.com/repos/example/reminder/releases", request.url.toString())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("").body("[$body]".toResponseBody()).build()
        }.build()
        return UpdateChecker(client, Json { ignoreUnknownKeys = true }, "example/reminder")
            .checkForUpdate(current, includeTests)
    }

    @Test
    fun reusesFreshReleaseMetadataAcrossChecksAndRevalidatesOnDemand() = runBlocking {
        MockWebServer().use { server ->
            val etag = "\"release-list-1\""
            server.enqueue(
                MockResponse()
                    .setHeader("Cache-Control", "public, max-age=300")
                    .setHeader("ETag", etag)
                    .setBody("[${release()}]"),
            )
            server.enqueue(MockResponse().setResponseCode(304))
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val localUrl = server.url(request.url.encodedPath)
                chain.proceed(request.newBuilder().url(localUrl).build())
            }.build()
            val json = Json { ignoreUnknownKeys = true }
            val directory = tempFolder.newFolder("release-metadata")
            Cache(directory, 1024 * 1024L).use { cache ->
                val checker = UpdateChecker(client, json, "example/reminder", cache)
                assertEquals("v1.10.0", checker.checkForUpdate("1.2.2", false).update?.tag)
            }
            Cache(directory, 1024 * 1024L).use { cache ->
                val checker = UpdateChecker(client, json, "example/reminder", cache)
                assertEquals("v1.10.0", checker.checkForUpdate("1.2.2", false).update?.tag)
                assertEquals(1, server.requestCount)

                assertEquals("v1.10.0", checker.checkForUpdate("1.2.2", false, refresh = true).update?.tag)
                assertEquals(2, server.requestCount)
                server.takeRequest()
                val refresh = server.takeRequest()
                assertEquals("max-age=0", refresh.getHeader("Cache-Control"))
                assertEquals(etag, refresh.getHeader("If-None-Match"))
            }
        }
    }

    @Test
    fun selectsNewestTestApkByNumberFromThePublishedList() = runBlocking {
        val feed = listOf(testRelease("2.0.0", draft = true), testRelease("1.2.7"),
            testRelease("1.2.10"), testRelease("1.2.9")).joinToString()
        assertEquals("test-1.2.10", check(feed)?.tag)
    }

    @Test
    fun ignoresAssetsOutsideThisRepositoryOrAttachedToTheWrongTag() = runBlocking {
        assertNull(check(release(assets = apk.replace("example/reminder", "example/other"))))
        assertNull(check(release(assets = apk.replace("v1.10.0", "v1.0.1"))))
    }

    @Test
    fun stableChannelExcludesTestsAndTestChannelCanMoveToANewerStableRelease() = runBlocking {
        val feed = testRelease("1.11.0") + "," + release()
        assertEquals("v1.10.0", result(feed, includeTests = false).update?.tag)
        assertEquals("test-1.11.0", result(feed).update?.tag)
        assertEquals("v1.10.0", result(testRelease() + "," + release()).update?.tag)
        assertNull(result(testRelease(), includeTests = false).update)
    }

    @Test
    fun installedTestIsCurrentAndNewerBuildIsDiscoverable() = runBlocking {
        val same = result(testRelease(), current = "1.2.7")
        assertNull(same.error)
        assertNull(same.update)
        assertEquals("test-1.2.8", result(testRelease("1.2.8"), current = "1.2.7").update?.tag)
        assertEquals("test-1.2.9", result(testRelease("1.2.9"), current = "1.2.8").update?.tag)
    }

    @Test
    fun failuresAndMissingApksAreDistinctFromCurrentVersion() = runBlocking {
        for (status in listOf(403, 404, 429, 500)) {
            org.junit.Assert.assertNotNull(result(release(), status).error)
        }
        org.junit.Assert.assertNotNull(result("{").error)
        org.junit.Assert.assertNotNull(result(release(assets = notes)).error)
        org.junit.Assert.assertNotNull(result(testRelease().replace("uploaded", "starter")).error)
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
