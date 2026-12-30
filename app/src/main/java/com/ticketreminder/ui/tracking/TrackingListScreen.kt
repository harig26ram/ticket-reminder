package com.ticketreminder.ui.tracking

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.data.AppDao
import com.ticketreminder.ui.booking.BookingStatusField
import com.ticketreminder.ui.booking.openPnrEnquiry
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.surfacePanel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

internal fun Clock.trackingDay(): LocalDate = now.withZoneSameInstant(IST).toLocalDate()

private val dayFirstTrackingDate = DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

internal fun parseTrainStartDate(value: String): LocalDate? {
    val text = value.trim()
    val format = if ('/' in text) dayFirstTrackingDate else DateTimeFormatter.ISO_LOCAL_DATE
    return runCatching { LocalDate.parse(text, format) }.getOrNull()
}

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
    appDao: AppDao,
    onAddBooking: () -> Unit,
    onImportBooking: () -> Unit,
    recentTrains: List<String> = emptyList(),
    onOpenRadar: () -> Unit,
    onViewTrip: (Long) -> Unit,
    onTrackTrip: (Long) -> Unit,
    onTrackTrain: (trainNumber: String, journeyDate: String) -> Unit,
    onAddTrip: () -> Unit,
    modifier: Modifier = Modifier,
    onCheckPnr: (() -> Unit)? = null,
    loadRunDays: suspend (String) -> Set<DayOfWeek>? = { null },
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var trainNumber by rememberSaveable { mutableStateOf("") }
    var startDateText by rememberSaveable(trainNumber) { mutableStateOf<String?>(null) }
    var showDatePicker by remember(trainNumber) { mutableStateOf(false) }
    var runDays by remember(trainNumber) { mutableStateOf<Set<DayOfWeek>?>(null) }
    var lookupComplete by remember(trainNumber) { mutableStateOf(false) }
    var retry by remember(trainNumber) { mutableIntStateOf(0) }
    val validNumber = trainNumber.length in 4..6 && trainNumber.all { it in '0'..'9' }
    val startDate = startDateText?.let(::parseTrainStartDate)?.takeIf { date ->
        date <= today && runDays?.contains(date.dayOfWeek) != false
    }

    fun openDatePicker() {
        if (!validNumber) return
        focus.clearFocus()
        lookupComplete = runDays != null
        showDatePicker = true
    }

    if (showDatePicker) {
        if (runDays == null) {
            LaunchedEffect(trainNumber, retry) {
                runDays = loadRunDays(trainNumber)?.takeIf { it.isNotEmpty() }
                lookupComplete = true
            }
        }
        TrainStartDatePicker(
            today = today,
            selected = startDate,
            weekdays = runDays,
            loading = !lookupComplete,
            onRetry = {
                lookupComplete = false
                retry++
            },
            onSelect = { date ->
                startDateText = date.toString()
                showDatePicker = false
            },
            onClose = { showDatePicker = false },
        )
    }

    val routeById = remember(routes) { routes.associateBy { it.id } }
    var history by rememberSaveable { mutableStateOf(false) }
    val activeTrips = remember(trips, today, history) {
        val cutoff = today.minusDays(1)
        if (history) trips.filter { it.journeyDate < cutoff }.sortedByDescending { it.journeyDate }
        else trips.filter { it.journeyDate >= cutoff }.sortedBy { it.journeyDate }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding(),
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
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.animateContentSize(tween(MotionMedium, easing = MotionEasing)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Quick track", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                    OutlinedTextField(
                        value = trainNumber,
                        onValueChange = { trainNumber = it.filter { c -> c in '0'..'9' }.take(6) },
                        label = { Text("Train number") },
                        placeholder = { Text("e.g. 12951") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { openDatePicker() }),
                    )

                    OutlinedButton(
                        onClick = ::openDatePicker,
                        enabled = validNumber,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.CalendarMonth, null)
                        Spacer(Modifier.width(8.dp))
                        Text(startDate?.format(trackingDateLabel) ?: "Choose train start date")
                    }
                    if (startDate != null && runDays != null) LokoAttribution()

                    Button(
                        onClick = { startDate?.let { onTrackTrain(trainNumber, it.toString()) } },
                        enabled = validNumber && startDate != null,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Place, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Track live")
                    }

                    if (recentTrains.isNotEmpty()) {
                        Text("Recent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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

        item {
            Column(
                modifier = Modifier.fillMaxWidth().surfacePanel(20.dp).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onAddBooking, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.ConfirmationNumber, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add booking")
                }
                FilledTonalButton(onClick = onImportBooking, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import PDF or screenshot")
                }
                OutlinedButton(onClick = { onCheckPnr?.invoke() ?: openPnrEnquiry(context) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Check PNR")
                }
                Text("You can also share a ticket or PNR status screenshot to Ticket Reminder. Review the details before saving.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !history, onClick = { history = false }, label = { Text("Current") })
                    FilterChip(selected = history, onClick = { history = true }, label = { Text("Past trips") })
                }
            }
        }
        if (activeTrips.isEmpty()) {
            item(key = "empty-$history") {
                Card(
                    modifier = Modifier.animateItem(),
                    shape = RoundedCornerShape(20.dp),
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
                        Text(if (history) "No past trips" else "No active trips", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            if (history) "Earlier journeys will appear here." else "Add a booking or set reminders for a future journey.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(activeTrips, key = { it.id }) { trip ->
                val route = routeById[trip.routeId]
                if (route != null) {
                    TripTrackingCard(
                        trip = trip,
                        appDao = appDao,
                        route = route,
                        modifier = Modifier.animateItem(),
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
    appDao: AppDao,
    route: Route,
    onView: () -> Unit,
    onTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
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
                        text = "${route.trainNumber} • ${route.fromStationCode} → ${route.toStationCode} · ${route.travelClass.code}",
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

            BookingStatusField(trip, appDao)
            Spacer(Modifier.height(8.dp))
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


