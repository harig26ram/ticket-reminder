package com.ticketreminder.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Downloads an APK to `cacheDir/updates/app-update.apk` with progress callback.
 * Cleans up partial files on failure. Returns the File on success, null on failure.
 */
class ApkDownloader(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun download(url: String, onProgress: (Float) -> Unit): File? =
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "updates/app-update.apk")
            try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body ?: return@withContext null
                    val totalBytes = body.contentLength()

                    file.parentFile?.mkdirs()
                    if (file.exists()) file.delete()

                    body.byteStream().use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Long = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesRead += read
                                if (totalBytes > 0) {
                                    onProgress(bytesRead.toFloat() / totalBytes)
                                }
                            }
                        }
                    }

                    if (file.length() > 0) file else {
                        file.delete()
                        null
                    }
                }
            } catch (_: Exception) {
                file.delete()
                null
            }
        }
}
