package com.ticketreminder.update

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UpdateCoordinatorTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("test_updates", Context.MODE_PRIVATE)
    private val release = """[{"tag_name":"test-9.9.9","prerelease":true,
        "assets":[{"name":"test.apk","browser_download_url":"https://github.com/example/app/releases/download/test-9.9.9/test.apk"}]}]"""

    @Before fun reset() { prefs.edit().clear().apply() }

    private fun CoroutineScope.coordinator(code: Int = 200): UpdateCoordinator {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("").body(release.toResponseBody()).build()
        }.build()
        return UpdateCoordinator(context, UpdateChecker(client, Json, "example/app"), prefs, this)
    }

    @Test fun launchHonorsLaterButManualChecksStillOfferTheDownload() = runBlocking {
        val first = coordinator()
        first.setIncludeTests(true)
        first.checkOnLaunch()
        assertTrue(first.state.first { !it.isChecking }.showDialog)
        first.dismissForVersion()
        val next = coordinator()
        assertTrue(next.state.value.includeTests)
        next.checkOnLaunch()
        assertFalse(next.state.first { !it.isChecking }.showDialog)
        next.checkManual()
        val result = next.state.first { !it.isChecking }
        assertTrue(result.showDialog)
        assertEquals("9.9.9", result.updateInfo?.version)
    }

    @Test fun stableOnlyPreferenceSurvivesRelaunch() = runBlocking {
        coordinator().setIncludeTests(false)
        val stable = coordinator()
        stable.checkManual()
        val result = stable.state.first { !it.isChecking }
        assertFalse(result.showDialog)
        assertTrue(result.checkMessage.orEmpty().contains("No stable releases"))
    }

    @Test fun githubErrorNeverClaimsUserIsUpToDate() = runBlocking {
        val check = coordinator(429)
        check.checkManual()
        val result = check.state.first { !it.isChecking }
        assertFalse(result.showDialog)
        assertTrue(result.checkMessage.orEmpty().contains("limited"))
    }
}
