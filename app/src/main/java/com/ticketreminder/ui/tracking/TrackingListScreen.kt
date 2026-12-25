package com.ticketreminder.ui.tracking

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import java.time.LocalDate

internal fun Clock.trackingDay(): LocalDate = now.withZoneSameInstant(IST).toLocalDate()

/**
 * TrackingListScreen — Shows quick track input + active trips.
 *
 * Bottom nav "Track" tab:
 * - Quick track by train number + date (no trip required)
 * - List of upcoming/active trips
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackingListScreen(
    today: LocalDate,
    routes: List<Route>,
    trips: List<Trip>,
    recentTrains: List<String> = emptyList(),
    onOpenRadar: () -> Unit,
    onViewTrip: (Long) -> Unit,
    onTrackTrip: (Long) -> Unit,
    onTrackTrain: (trainNumber: String, journeyDate: String) -> Unit,
    onAddTrip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var trainNumber by remember { mutableStateOf("") }
    var editedDate by remember { mutableStateOf<String?>(null) }
    val journeyDate = editedDate ?: today.toString()
    var trainError by remember { mutableStateOf<String?>(null) }

    val activeTrips = trips.filter { trip ->
        trip.journeyDate >= today.minusDays(1)
    }.sortedBy { it.journeyDate }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Track Trains",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Card(
                onClick = onOpenRadar, modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(Icons.Filled.Radar, null, Modifier.size(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Train radar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Explore trains across India", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Filled.ChevronRight, null)
                }
            }
        }

        // Quick track card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Quick track", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                    OutlinedTextField(
                        value = trainNumber,
                        onValueChange = {
                            trainNumber = it.filter { c -> c.isDigit() }.take(6)
                            trainError = null
                        },
                        label = { Text("Train number") },
                        placeholder = { Text("e.g. 12951") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = trainError != null,
                        supportingText = {
                            if (trainError != null) Text(trainError!!) else Text("5-digit train number")
                        }
                    )

                    OutlinedTextField(
                        value = journeyDate,
                        onValueChange = { editedDate = it.trim() },
                        label = { Text("Journey date (YYYY-MM-DD)") },
                        placeholder = { Text(today.toString()) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            val tn = trainNumber.trim()
                            val jd = journeyDate.trim()
                            when {
                                tn.length < 4 -> trainError = "Enter a valid train number"
                                runCatching { LocalDate.parse(jd) }.isFailure -> trainError = "Use date format YYYY-MM-DD"
                                else -> onTrackTrain(tn, jd)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Place, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Track live")
                    }

                    if (recentTrains.isNotEmpty()) {
                        Text("Recent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            recentTrains.take(4).forEach { t ->
                                AssistChip(
                                    onClick = { trainNumber = t },
                                    label = { Text(t) },
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Your trips",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onAddTrip) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Set reminders")
                }
            }
        }

        if (activeTrips.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Filled.Train,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No active trips", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Use quick track above, or create a trip for reminders + tracking.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(activeTrips, key = { it.id }) { trip ->
                val route = routes.find { it.id == trip.routeId }
                if (route != null) {
                    TripTrackingCard(
                        trip = trip,
                        route = route,
                        onView = { onViewTrip(trip.id) },
                        onTrack = { onTrackTrip(trip.id) },
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripTrackingCard(
    trip: Trip,
    route: Route,
    onView: () -> Unit,
    onTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Train,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${route.trainNumber} • ${route.fromStationCode} → ${route.toStationCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = trip.journeyDate.toString(),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = onView,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("View reminders")
            }

            FilledTonalButton(
                onClick = onTrack,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Track Live")
            }
        }
    }
}


