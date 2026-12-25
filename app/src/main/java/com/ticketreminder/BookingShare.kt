package com.ticketreminder

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingConfirmationParser

internal class BookingShare(val details: BookingConfirmation?)

/** Retain only the review fields across rotation. Never persist the incoming message. */
internal class BookingShareModel : ViewModel() {
    var pending by mutableStateOf<BookingShare?>(null)
}

internal fun takeBookingShare(intent: Intent): BookingShare? {
    if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain") return null
    val history = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    val text = try {
        if (history) null else intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            ?.takeIf { it.length in 1..16_384 }?.toString()
    } catch (_: RuntimeException) {
        null // Untrusted extras from another app.
    } finally {
        intent.replaceExtras(null as Bundle?)
        intent.clipData = null
        intent.action = Intent.ACTION_MAIN
        intent.setDataAndType(null, null)
    }
    return if (history) null else BookingShare(text?.let(BookingConfirmationParser::parse))
}
