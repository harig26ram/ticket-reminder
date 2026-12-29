package com.ticketreminder.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ApkDownloaderTest {
    @Test fun requiresMatchingGitHubDigestBeforePassingFileToInstaller() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val url = "https://github.com/example/app/releases/download/test-1.2.8/test.apk"
        val digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        var content = "damaged"
        val mock = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("").body(content.toResponseBody()).build()
        }.build()
        val downloader = ApkDownloader(context, mock)
        assertNull(downloader.download(url, digest) {})
        val cachedApk = downloader.destinationFor(url.toHttpUrl(), digest)
        assertFalse(cachedApk.exists())
        content = "abc"
        assertEquals("abc", downloader.download(url, digest) {}?.readText())
        content = "damaged"
        assertNull(downloader.download(url, digest) {})
        assertEquals("abc", cachedApk.readText())
        assertTrue(context.cacheDir.listFiles().orEmpty().none { it.extension == "part" })
        content = "next release"
        val nextApk = downloader.download(url.replace("test-1.2.8", "test-1.2.9"), null) {}
        assertEquals("next release", nextApk?.readText())
        assertEquals("abc", cachedApk.readText())
        assertNotEquals(cachedApk, nextApk)
    }

    @Test fun reportsOnlyWholePercentageProgressAndCompletesAfterPublishing() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val url = "https://github.com/example/app/releases/download/test-1.2.8/test.apk"
        val content = ByteArray(8 * 1024 * 1024)
        val mock = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("").body(content.toResponseBody()).build()
        }.build()
        val progress = mutableListOf<Float>()
        val downloader = ApkDownloader(context, mock)
        val destination = downloader.destinationFor(url.toHttpUrl(), null)
        val file = downloader.download(url, null) {
            progress += it
            assertEquals(it == 1f, destination.exists())
        }
        assertEquals(content.size.toLong(), file?.length())
        assertTrue(progress.size in 2..100)
        assertTrue(progress.zipWithNext().all { (previous, next) -> previous < next })
        assertEquals(1f, progress.last(), 0f)
    }
}
