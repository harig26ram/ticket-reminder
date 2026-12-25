package com.ticketreminder

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingConfirmationParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val ticketFileTypes = arrayOf("application/pdf", "image/png", "image/jpeg", "image/webp")

internal class BookingShare(
    val details: BookingConfirmation?,
    val document: Uri? = null,
    val scanning: Boolean = false,
)

/** Retain reviewed fields across rotation. The file URI exists only for the running scan. */
internal class BookingShareModel : ViewModel() {
    var pending by mutableStateOf<BookingShare?>(null)
        private set
    private var scan: Job? = null

    fun open(input: BookingShare, read: suspend (Uri) -> BookingConfirmation?) {
        clear()
        val uri = input.document
        if (uri == null) {
            pending = input
            return
        }
        val loading = BookingShare(null, scanning = true)
        pending = loading
        scan = viewModelScope.launch {
            val result = try {
                read(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (pending === loading) pending = BookingShare(result)
        }
    }

    fun clear() {
        pending = null
        scan?.cancel()
        scan = null
    }
}

internal fun takeBookingShare(intent: Intent): BookingShare? {
    if (intent.action != Intent.ACTION_SEND) return null
    return try {
        val type = intent.type?.substringBefore(';')?.lowercase()
        when {
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
            type == "text/plain" -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.takeIf { it.length in 1..16_384 }
                BookingShare(text?.let { BookingConfirmationParser.parse(it.toString()) })
            }
            type in ticketFileTypes || type == "image/*" -> BookingShare(null, ticketUri(intent))
            else -> null
        }
    } catch (_: RuntimeException) {
        BookingShare(null)
    } finally {
        intent.replaceExtras(null as Bundle?)
        intent.clipData = null
        intent.action = Intent.ACTION_MAIN
        intent.setDataAndType(null, null)
    }
}

private fun ticketUri(intent: Intent): Uri? {
    val clip = intent.clipData
    if (clip != null && clip.itemCount != 1) return null
    val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
    if (intent.hasExtra(Intent.EXTRA_STREAM) && stream == null) return null
    // Some senders supply the same grant in both fields.
    val uri = listOfNotNull(stream, clip?.getItemAt(0)?.uri, intent.data).distinct().singleOrNull() ?: return null
    if (uri.scheme != "content" || uri.authority.isNullOrBlank() ||
        uri.authority?.substringAfterLast('@') == "${BuildConfig.APPLICATION_ID}.fileprovider"
    ) return null
    return uri
}
