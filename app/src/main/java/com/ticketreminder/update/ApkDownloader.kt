package com.ticketreminder.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Downloads an APK to `cacheDir/updates/` with a separate path for each release asset.
 * Publishes the APK only after the download completes and any provided digest matches.
 */
class ApkDownloader(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
) {

    suspend fun download(url: String, digest: String?, onProgress: (Float) -> Unit): File? =
        withContext(Dispatchers.IO) {
            val apkUrl = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return@withContext null
            val file = destinationFor(apkUrl, digest)
            var partial: File? = null
            try {
                val request = Request.Builder().url(apkUrl).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body ?: return@withContext null
                    val totalBytes = body.contentLength()
                    val hash = digest?.let { MessageDigest.getInstance("SHA-256") }
                    val stagingFile = File.createTempFile("app-update-", ".part", context.cacheDir)
                    partial = stagingFile
                    var bytesRead = 0L
                    var lastPercent = 0

                    body.byteStream().use { input ->
                        stagingFile.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                hash?.update(buffer, 0, read)
                                bytesRead += read
                                if (totalBytes > 0) {
                                    val percent = (100 * bytesRead.toDouble() / totalBytes).toInt().coerceAtMost(99)
                                    if (percent > lastPercent) {
                                        lastPercent = percent
                                        onProgress(percent / 100f)
                                    }
                                }
                            }
                        }
                    }

                    ensureActive()
                    if (bytesRead == 0L || (totalBytes >= 0 && bytesRead != totalBytes)) return@withContext null
                    val actual = hash?.let { "sha256:" + it.digest().toByteString().hex() }
                    if (!actual.equals(digest, ignoreCase = true)) return@withContext null

                    file.parentFile?.mkdirs()
                    Files.move(stagingFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                    pruneStaleApks(file)
                    onProgress(1f)
                    file
                }
            } catch (_: IOException) {
                null
            } finally {
                partial?.delete()
            }
        }

    internal fun destinationFor(url: HttpUrl, digest: String?): File {
        val asset = "$url\n${digest.orEmpty()}".encodeUtf8().sha256().hex()
        return File(context.cacheDir, "updates/app-update-$asset.apk")
    }

    private fun pruneStaleApks(current: File) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        current.parentFile?.listFiles { file ->
            file != current && file.name.startsWith("app-update") && file.extension == "apk" &&
                file.lastModified() < cutoff
        }?.forEach { it.delete() }
    }
}
