package com.ticketreminder.ui.booking

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role

private const val RAIL_ONE_PACKAGE = "org.cris.aikyam"
private const val RAIL_ONE_STORE_URL =
    "https://play.google.com/store/apps/details?id=$RAIL_ONE_PACKAGE"
private const val BOOKING_DESTINATION_KEY = "booking_destination"

internal enum class BookingDestination(val label: String) {
    ASK("Ask each time"),
    RAIL_ONE("RailOne"),
    BROWSER("Browser"),
}

internal fun SharedPreferences.bookingDestination(): BookingDestination {
    val saved = getString(BOOKING_DESTINATION_KEY, null)
    return BookingDestination.entries.firstOrNull { it.name == saved } ?: BookingDestination.ASK
}

internal fun SharedPreferences.setBookingDestination(destination: BookingDestination) {
    edit().putString(BOOKING_DESTINATION_KEY, destination.name).apply()
}

private fun Context.canOpenRailOne(): Boolean =
    packageManager.getLaunchIntentForPackage(RAIL_ONE_PACKAGE) != null

private fun Context.openRailOne(): Boolean {
    val intent = packageManager.getLaunchIntentForPackage(RAIL_ONE_PACKAGE) ?: return false
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

@Composable
internal fun rememberOpenBooking(prefs: SharedPreferences?): (String) -> Unit {
    val context = LocalContext.current
    var bookingUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var railOneAvailable by rememberSaveable { mutableStateOf(false) }
    var rememberChoice by rememberSaveable { mutableStateOf(false) }

    bookingUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { bookingUrl = null },
            title = { Text("Choose where to book") },
            text = {
                Column {
                    if (!railOneAvailable) {
                        Text("RailOne is unavailable on this device. Get it from Google Play or use the IRCTC website.")
                    }
                    if (prefs != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().toggleable(
                                value = rememberChoice,
                                role = Role.Checkbox,
                                onValueChange = { rememberChoice = it },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = rememberChoice, onCheckedChange = null)
                            Text("Remember my choice")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (!railOneAvailable) {
                        bookingUrl = null
                        openBookingLink(context, RAIL_ONE_STORE_URL)
                    } else if (context.openRailOne()) {
                        if (rememberChoice) prefs?.setBookingDestination(BookingDestination.RAIL_ONE)
                        bookingUrl = null
                    } else {
                        railOneAvailable = false
                    }
                }) { Text(if (railOneAvailable) "RailOne" else "Get RailOne") }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (rememberChoice) prefs?.setBookingDestination(BookingDestination.BROWSER)
                    bookingUrl = null
                    openBookingLink(context, url)
                }) { Text("Open website") }
            },
        )
    }

    return { url ->
        when (prefs?.bookingDestination() ?: BookingDestination.ASK) {
            BookingDestination.ASK -> {
                rememberChoice = false
                railOneAvailable = context.canOpenRailOne()
                bookingUrl = url
            }
            BookingDestination.RAIL_ONE -> if (!context.openRailOne()) {
                rememberChoice = false
                railOneAvailable = false
                bookingUrl = url
            }
            BookingDestination.BROWSER -> openBookingLink(context, url)
        }
    }
}
