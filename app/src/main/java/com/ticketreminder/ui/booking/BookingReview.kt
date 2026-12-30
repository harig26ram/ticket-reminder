package com.ticketreminder.ui.booking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ticketreminder.ui.newtrip.JourneyDateCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import java.time.LocalDate

@Composable
internal fun BookingReview(
    details: BookingConfirmation,
    routes: List<Route>,
    trips: List<Trip>,
    today: LocalDate,
    onSave: suspend (Route, LocalDate, BookingStatus) -> Unit,
    onNewRoute: (BookingConfirmation) -> Unit,
    onDismiss: () -> Unit,
) {
    val candidates = remember(routes, details) {
        routes.filter { details.trainNumber == null || it.trainNumber == details.trainNumber }
    }
    val suggested = remember(candidates, details, trips) {
        if (details.trainNumber == null) return@remember null
        val matchingRoutes = candidates.filter { details.classCode == null || details.classCode == it.travelClass.code }
        val matchingStations = matchingRoutes.filter { route ->
            (details.boardingStationCode == null || details.boardingStationCode == route.fromStationCode) &&
                (details.destinationStationCode == null || details.destinationStationCode == route.toStationCode)
        }
        val suggestions = matchingStations.ifEmpty { matchingRoutes }
        val onDate = trips.filter { it.journeyDate == details.journeyDate }.mapTo(mutableSetOf()) { it.routeId }
        suggestions.singleOrNull { it.id in onDate } ?: suggestions.singleOrNull()
    }
    var routeId by rememberSaveable { mutableStateOf(suggested?.id) }
    var date by rememberSaveable { mutableStateOf(details.journeyDate) }
    var status by rememberSaveable { mutableStateOf(details.status) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val selected = candidates.find { it.id == routeId }
    val existing = trips.find { it.routeId == routeId && it.journeyDate == date }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Review booking") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Verify the train’s departure date at its first station and the current status. Your PNR and original file or message won’t be saved.",
                    style = MaterialTheme.typography.bodySmall)
                details.trainNumber?.let {
                    Text("Train $it" + (details.classCode?.let { code -> " · $code" } ?: ""),
                        style = MaterialTheme.typography.titleMedium)
                }
                details.boardingDate?.let { boardingDate ->
                    val boardingStation = details.boardingStationCode?.let { " at $it" }.orEmpty()
                    val destination = details.destinationStationCode?.let { " → $it" }.orEmpty()
                    Text("Ticket boarding: $boardingDate$boardingStation$destination", style = MaterialTheme.typography.bodyMedium)
                }
                if (candidates.isNotEmpty()) {
                    Box {
                        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !saving, onClick = { choosing = true }) {
                            Text(selected?.summary() ?: "Choose saved route", Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            candidates.forEach { route ->
                                DropdownMenuItem(text = { Text(route.summary() + " · " + route.name) }, onClick = {
                                    routeId = route.id
                                    choosing = false
                                    error = false
                                })
                            }
                        }
                    }
                    if (selected != null && details.classCode != null && selected.travelClass.code != details.classCode) {
                        Text("This route has a different travel class.", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text("No matching saved route. Add the train on the next screen.",
                        style = MaterialTheme.typography.bodyMedium)
                }
                JourneyDateCard(date, today, selected?.fromStationCode.orEmpty(),
                    onDate = { date = it }, enabled = !saving, allowPast = true)
                if (selected != null) {
                    val nearby = trips.filter { it.routeId == selected.id && it.journeyDate != date }
                        .sortedBy { kotlin.math.abs(it.journeyDate.toEpochDay() - (date ?: today).toEpochDay()) }.take(3)
                    if (nearby.isNotEmpty()) {
                        Text("Other saved dates", style = MaterialTheme.typography.labelSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            nearby.forEach { trip ->
                                AssistChip(onClick = { date = trip.journeyDate }, enabled = !saving,
                                    label = { Text(trip.journeyDate.toString()) })
                            }
                        }
                    }
                }
                if (details.status == null) {
                    Text("Choose the status that applies to this journey.", style = MaterialTheme.typography.bodySmall)
                }
                BookingChoice(status, !saving) { status = it }
                Text(if (existing != null) "Current status · ${existing.bookingStatus.label}. Reminders will stay unchanged."
                    else "A new journey will be saved without alarms. You can add reminders later.",
                    style = MaterialTheme.typography.bodySmall)
                if (error) Text("Couldn’t save this booking. Check the route and retry.", color = MaterialTheme.colorScheme.error)
                if (candidates.isNotEmpty()) TextButton(enabled = !saving, onClick = {
                    onNewRoute(details.copy(journeyDate = date, status = status))
                }) { Text("Add a new route") }
            }
        },
        confirmButton = {
            if (candidates.isEmpty()) {
                Button(onClick = { onNewRoute(details.copy(journeyDate = date, status = status)) }) {
                    Text("Add a new route")
                }
            } else Button(
                enabled = !saving && selected != null && date != null && status != null,
                onClick = {
                    val day = date ?: return@Button
                    val state = status ?: return@Button
                    if (saving || selected == null) return@Button
                    saving = true
                    scope.launch {
                        try {
                            onSave(selected, day, state)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            error = true
                        } finally {
                            saving = false
                        }
                    }
                },
            ) { Text(if (saving) "Saving…" else "Save booking") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun Route.summary() = "$trainNumber · $fromStationCode → $toStationCode · ${travelClass.code}"
