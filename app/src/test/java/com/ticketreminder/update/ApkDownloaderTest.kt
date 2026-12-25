package com.ticketreminder.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ApkDownloaderTest {
    @Test fun requiresMatchingGitHubDigestBeforePassingFileToInstaller() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val url = "https://github.com/example/app/releases/download/test-1.2.8/test.apk"
        val digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        var content = "abc"
        val mock = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("").body(content.toResponseBody()).build()
        }.build()
        val downloader = ApkDownloader(context, mock)
        assertEquals("abc", downloader.download(url, digest) {}?.readText())
        content = "damaged"
        assertNull(downloader.download(url, digest) {})
        assertFalse(File(context.cacheDir, "updates/app-update.apk").exists())
    }
}
