package com.ticketreminder.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.net.Uri
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ticketreminder.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UpdateCoordinatorTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("test_updates", Context.MODE_PRIVATE)
    private val apkUrl = "https://github.com/example/app/releases/download/test-9.9.9/test.apk"
    private val release = """[{"tag_name":"test-9.9.9","prerelease":true,
        "assets":[{"name":"test.apk","browser_download_url":"$apkUrl"}]}]"""

    @Before fun reset() { prefs.edit().clear().apply() }

    private fun CoroutineScope.coordinator(
        code: Int = 200,
        downloader: ApkDownloader = ApkDownloader(context),
        installerUri: (File) -> Uri = { throw AssertionError("Installer should not open") },
    ): UpdateCoordinator {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("").body(release.toResponseBody()).build()
        }.build()
        return UpdateCoordinator(context, UpdateChecker(client, Json, "example/app"), prefs, this, downloader, installerUri)
    }

    private fun testDownloader(onDownload: () -> Unit): ApkDownloader {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            onDownload()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("").body("APK test bytes".toResponseBody()).build()
        }.build()
        return ApkDownloader(context, client)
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

    @Test fun promptsForInstallPermissionBeforeDownloading() = runBlocking {
        shadowOf(context.packageManager).setCanRequestPackageInstalls(false)
        val coordinator = coordinator(downloader = testDownloader { fail("Download should not start") })
        coordinator.setIncludeTests(true)
        coordinator.checkManual()
        assertTrue(coordinator.state.first { !it.isChecking }.showDialog)

        coordinator.startDownload()

        val intent = shadowOf(context).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
        assertTrue(coordinator.state.value.showDialog)
        assertFalse(coordinator.state.value.isDownloading)
        assertTrue(coordinator.state.value.error.orEmpty().contains("Allow installs"))
    }

    @Test fun appContainersShareOneUpdaterAcrossActivityRecreation() {
        val first = AppContainer(context)
        val recreated = AppContainer(context)
        assertSame(first.updateCoordinator, recreated.updateCoordinator)
    }

    @Suppress("DEPRECATION")
    @Test fun reopeningInstallerReusesTheVerifiedApkAndRedownloadsOnlyAfterEviction() = runBlocking {
        val manager = context.packageManager
        val packages = shadowOf(manager)
        packages.setCanRequestPackageInstalls(true)
        val signature = Signature(byteArrayOf(1, 2, 3))
        val installed = packages.getInternalMutablePackageInfo(context.packageName).apply {
            signatures = arrayOf(signature)
        }
        var downloads = 0
        val downloader = testDownloader { downloads++ }
        val cachedApk = downloader.destinationFor(apkUrl.toHttpUrl(), null)
        val authority = "${context.packageName}.fileprovider"
        val installerUri = Uri.parse("content://$authority/updates/${cachedApk.name}")
        packages.setPackageArchiveInfo(cachedApk.path, PackageInfo().apply {
            packageName = installed.packageName
            setLongVersionCode(installed.longVersionCode + 1)
            signatures = arrayOf(signature)
        })
        // Android's FileProvider expects slash-separated paths even on a Windows test host.
        val coordinator = coordinator(downloader = downloader, installerUri = { file ->
            assertEquals(cachedApk, file)
            assertTrue(file.isFile)
            installerUri
        })
        coordinator.setIncludeTests(true)
        repeat(3) { attempt ->
            if (attempt == 2) assertTrue(cachedApk.delete())
            coordinator.checkManual()
            assertTrue(coordinator.state.first { !it.isChecking }.showDialog)
            coordinator.startDownload()
            val result = coordinator.state.first { !it.isDownloading }
            assertNull(result.error)
            assertFalse(result.showDialog)
            val intent = shadowOf(context).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals(installerUri, intent.data)
            assertEquals(if (attempt == 2) 2 else 1, downloads)
        }
    }
}
