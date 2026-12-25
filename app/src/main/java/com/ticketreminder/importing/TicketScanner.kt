package com.ticketreminder.importing

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingConfirmationParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit

private const val MAX_BYTES = 16 * 1024 * 1024

/** User-granted file access only. No persistable permissions or saved ticket copies. */
internal class TicketScanner(context: Context) {
    private val app = context.applicationContext
    private val lock = Mutex()

    suspend fun read(uri: Uri): BookingConfirmation? = withContext(Dispatchers.IO) {
        if (uri.scheme != "content" || uri.authority.isNullOrBlank() ||
            uri.authority?.substringAfterLast('@') == "${app.packageName}.fileprovider"
        ) return@withContext null
        app.contentResolver.openInputStream(uri)?.use { scan(it) }
    }

    suspend fun scan(input: InputStream): BookingConfirmation? = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val document = File.createTempFile("scan-", ".tmp", app.cacheDir)
                try {
                    document.outputStream().use { output ->
                        ParcelFileDescriptor.open(document, ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
                            // A pipe from a document provider isn't seekable. Unlink our private file
                            // before writing the first byte, so process death leaves no readable copy.
                            check(document.delete())
                            val buffer = ByteArray(32 * 1024)
                            var total = 0
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > MAX_BYTES || count == 0) return@withLock null
                                output.write(buffer, 0, count)
                            }
                            if (total < 5) return@withLock null
                            recognize(file)
                        }
                    }
                } finally {
                    if (document.exists()) document.delete()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Corrupt, password-protected or inaccessible files never include diagnostics in UI.
                null
            }
        }
    }

    private suspend fun recognize(file: ParcelFileDescriptor): BookingConfirmation? {
        val bound = CompletableDeferred<ITicketPages?>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                bound.complete(ITicketPages.Stub.asInterface(binder))
            }
            override fun onServiceDisconnected(name: ComponentName) { bound.complete(null) }
            override fun onBindingDied(name: ComponentName) { bound.complete(null) }
            override fun onNullBinding(name: ComponentName) { bound.complete(null) }
        }
        val intent = Intent(app, TicketPageService::class.java)
        if (!app.bindService(intent, connection, Context.BIND_AUTO_CREATE)) return null
        try {
            val renderer = withTimeoutOrNull(10_000) { bound.await() } ?: return null
            val text = StringBuilder()
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                for (page in 0 until MAX_PAGES) {
                    currentCoroutineContext().ensureActive()
                    val bitmap = renderer.render(file, page) ?: break
                    try {
                        val task = recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        val result = Tasks.await(task, 30, TimeUnit.SECONDS)
                        text.appendLine(result.inReadingOrder())
                        if (text.length > 16_384) return null
                    } finally {
                        bitmap.recycle()
                    }
                }
            } finally {
                recognizer.close()
            }
            return BookingConfirmationParser.parse(text.toString())
        } finally {
            app.unbindService(connection)
        }
    }
}

/** OCR often puts each column in a separate block. Read across each visual row. */
private fun Text.inReadingOrder(): String {
    val lines = textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        .sortedBy { it.boundingBox!!.centerY() }
    if (lines.isEmpty()) return text
    val rows = mutableListOf<MutableList<Text.Line>>()
    for (line in lines) {
        val box = line.boundingBox!!
        val previous = rows.lastOrNull()?.first()?.boundingBox
        if (previous == null || box.centerY() - previous.centerY() > minOf(box.height(), previous.height()) / 2) {
            rows.add(mutableListOf(line))
        } else {
            rows.last().add(line)
        }
    }
    return rows.joinToString("\n") { row ->
        row.sortedBy { it.boundingBox!!.left }.joinToString(" ") { it.text }
    }
}
