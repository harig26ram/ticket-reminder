package com.ticketreminder.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.datasource.LokoPnrSource
import com.ticketreminder.datasource.PnrDetails
import com.ticketreminder.datasource.PnrLookup
import com.ticketreminder.datasource.isPnrNumber
import com.ticketreminder.ui.tracking.LokoAttribution
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val travelDate = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH)

@Composable
internal fun PnrLookupDialog(
    onDismiss: () -> Unit,
    onAddToTrack: (BookingConfirmation) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pnr by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<PnrLookup?>(null) }
    var loading by remember { mutableStateOf(false) }
    val details = (result as? PnrLookup.Success)?.details
    val failure = result as? PnrLookup.Failure
    val booking = remember(details) { details?.toBookingConfirmation() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Check PNR")
                LokoAttribution()
            }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Only check a PNR you own or have the owner’s permission to check. A lookup sends the PNR to Loko and enrolls it in Loko’s background tracking.")
                OutlinedTextField(
                    value = pnr,
                    onValueChange = {
                        val digits = it.filter { char -> char in '0'..'9' }.take(10)
                        if (digits != pnr) {
                            pnr = digits
                            result = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("10-digit PNR") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !loading,
                )
                Button(
                    onClick = {
                        if (!loading) {
                            val number = pnr
                            loading = true
                            result = null
                            scope.launch {
                                try {
                                    result = LokoPnrSource.lookup(number)
                                } finally {
                                    loading = false
                                }
                            }
                        }
                    },
                    enabled = !loading && isPnrNumber(pnr),
                ) { Text(if (loading) "Checking…" else "Look up PNR with Loko") }
                TextButton(onClick = { openPnrEnquiry(context) }) { Text("Open Indian Railways in browser") }
                failure?.let {
                    Text(it.message(), color = MaterialTheme.colorScheme.error)
                }
                if (details != null) {
                    HorizontalDivider()
                    PnrResult(details)
                }
            }
        },
        confirmButton = {
            if (booking != null) Button(onClick = { onAddToTrack(booking) }) { Text("Add to Track") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun PnrResult(details: PnrDetails) {
    val title = listOfNotNull(details.trainNumber, details.trainName).joinToString(" · ")
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text("Boarding date · ${details.boardingDate.format(travelDate)}")
    details.classCode?.let { Text("Class · $it") }
    details.boardingStation?.let { Text("Boarding · ${it.label}") }
    details.destinationStation?.let { Text("Destination · ${it.label}") }
    Text(when (details.chartPrepared) {
        true -> "Chart prepared"
        false -> "Chart pending"
        null -> "Chart status unavailable"
    })

    if (details.passengers.isEmpty()) {
        Text("No passenger status was returned. Check Indian Railways for details.")
    }
    details.passengers.forEach { passenger ->
        HorizontalDivider()
        Text("Passenger ${passenger.number}", style = MaterialTheme.typography.titleSmall)
        Text("Booking status · ${passenger.bookingStatus ?: "Unavailable"}")
        Text("Current status · ${passenger.currentStatus ?: "Unavailable"}")
        val seat = listOfNotNull(
            passenger.coach?.let { "Coach $it" },
            passenger.berth?.let { "Berth $it" },
            passenger.berthType,
        ).joinToString(" · ")
        if (seat.isNotEmpty()) Text(seat)
    }
}

private fun PnrLookup.Failure.message() = when (this) {
    PnrLookup.Failure.INVALID_NUMBER -> "Enter a 10-digit PNR."
    PnrLookup.Failure.ACCESS_DENIED -> "Loko denied access to the lookup. Check Indian Railways in your browser."
    PnrLookup.Failure.NOT_FOUND -> "Loko found no booking for this PNR. Check the number or try Indian Railways."
    PnrLookup.Failure.RATE_LIMITED -> "Loko is receiving too many requests. Wait a moment or check Indian Railways."
    PnrLookup.Failure.UNAVAILABLE -> "Couldn’t reach Loko. Check your connection, retry, or open Indian Railways."
    PnrLookup.Failure.INCOMPLETE -> "Loko returned incomplete booking details. Check Indian Railways in your browser."
}
