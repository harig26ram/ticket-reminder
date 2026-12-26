package com.ticketreminder.ui.detail

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRailway
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.HourglassFull
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.toDraft
import com.ticketreminder.ui.newtrip.ReminderPermissions
import com.ticketreminder.ui.booking.BookingStatusField
import com.ticketreminder.ui.theme.GlassCard
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.glassTopBarColors
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * TripDetailScreen — vertical timeline of the 4 reminders for a trip.
 *
 * Shows: type icon, formatted fireAt (IST), live countdown ("Alert in 2h 14m"
 * ticked every second; past ones show "passed"), state badge from DB
 * (PENDING/SCHEDULED/FIRED/SKIPPED — FIRED dimmed + checkmark, SKIPPED dimmed
 * + explanation), primary button "Open IRCTC" (deep link from Reminder).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailScreen(
    tripId: Long,
    onBack: () -> Unit,
    onTrack: () -> Unit = {},
    appDao: AppDao,
    clock: Clock,
    initialTrip: Trip? = null,
    initialRoute: Route? = null,
) {
    val context = LocalContext.current

    val trip = remember(tripId) { mutableStateOf(initialTrip) }
    val route = remember(tripId) { mutableStateOf(initialRoute) }
    val loaded = remember(tripId) { mutableStateOf(initialTrip != null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(tripId, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            appDao.observeTrip(tripId).collect { current ->
                route.value = current?.let { appDao.routeById(it.routeId) }
                trip.value = current
                loaded.value = true
            }
        }
    }

    // Compute reminders via engine when we have trip and route
    val reminders = remember(trip.value, route.value, clock) {
        if (trip.value != null && route.value != null) {
            ReminderEngine.compute(
                route = route.value!!.toDraft(),
                journeyDate = trip.value!!.journeyDate,
                clock = clock,
            )
        } else {
            emptyList()
        }
    }

    // Merge engine reminders with DB states
    val mergedReminders = remember(reminders, trip.value) {
        trip.value?.let { t ->
            reminders.map { reminder ->
                val dbState = when (reminder.type) {
                    ReminderType.ARP -> t.arpState
                    ReminderType.BOOKING -> t.bookingState
                    ReminderType.TATKAL -> t.tatkalState
                    ReminderType.CHART -> t.chartState
                }
                reminder.copy(state = dbState)
            }
        } ?: emptyList()
    }

    // Countdown ticker — ticks every second via LaunchedEffect
    val tick = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                tick.value++
            }
        }
    }

    // Derived countdown strings that update every tick
    val countdownStrings = remember(mergedReminders, clock) { derivedStateOf {
        // Read tick.value to trigger recomputation every second
        tick.value
        mergedReminders.map { reminder ->
            formatCountdown(reminder.fireAt, clock.now)
        }
    } }

    // Formatters
    val dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm 'IST'", Locale.US)

    // Icons for reminder types
    val reminderIcons = mapOf(
        ReminderType.ARP to Icons.Default.Schedule,
        ReminderType.BOOKING to Icons.Default.HourglassFull,
        ReminderType.TATKAL to Icons.Default.HourglassEmpty,
        ReminderType.CHART to Icons.Default.DirectionsRailway,
    )

    val reminderLabels = mapOf(
        ReminderType.ARP to "Day before booking",
        ReminderType.BOOKING to "Opening day alert",
        ReminderType.TATKAL to "Tatkal alert",
        ReminderType.CHART to "Chart Preparation",
    )

    val reminderExplanations = mapOf(
        ReminderType.ARP to "Booking window opens 60 days before journey",
        ReminderType.BOOKING to "General booking opens at 08:00 IST, 5 minutes after this alert.",
        ReminderType.TATKAL to "Tatkal quota opens 1 day before journey",
        ReminderType.CHART to "Final chart preparation before departure",
    )

    // Early return if trip is null
    if (trip.value == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (!loaded.value) androidx.compose.material3.CircularProgressIndicator()
            else Text("Trip not found", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val currentTrip = trip.value!!
    val currentRoute = route.value

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // Top App Bar
        TopAppBar(
            title = {
                Text(
                    text = "${currentTrip.journeyDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US))}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
            },
            actions = {
                TextButton(onClick = {
                    openIrctc(context, "https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.jsp?locale=en")
                }) { Text("Check PNR") }
            },
            colors = glassTopBarColors(),
        )

        // Timeline
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { BookingStatusField(currentTrip, appDao) }
            if (mergedReminders.any { it.state == AlertState.SCHEDULED }) {
                item { ReminderPermissions(mergedReminders) }
            }
            val noAlerts = mergedReminders.all { it.state == AlertState.SKIPPED } &&
                mergedReminders.any { it.fireAt.isAfter(clock.now) }
            if (noAlerts) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth().animateItem()) {
                        Text("No alarms set. To add reminders, choose this route and date under Routes.",
                            modifier = Modifier.padding(16.dp))
                    }
                }
            }
            items(if (noAlerts) emptyList() else mergedReminders, key = { it.type }) { reminder ->
                val idx = mergedReminders.indexOf(reminder)
                val countdown = countdownStrings.value[idx]
                val icon = reminderIcons[reminder.type] ?: Icons.Default.Schedule
                val label = reminderLabels[reminder.type] ?: reminder.type.name
                val explanation = reminderExplanations[reminder.type] ?: ""

                TripDetailCard(
                    reminder = reminder,
                    countdown = countdown,
                    icon = icon,
                    label = label,
                    explanation = explanation,
                    dateTimeFormatter = dateTimeFormatter,
                    onOpenIrctc = { openIrctc(context, reminder.deepLink) },
                    clock = clock,
                    modifier = Modifier.animateItem(),
                )
            }

            // Journey summary card at the bottom
            item(key = "summary") {
                Box(modifier = Modifier.animateItem()) {
                    currentRoute?.let { r ->
                        JourneySummaryCard(route = r)
                    }
                }
            }

            // Live Track button
            item(key = "tracking") {
                androidx.compose.material3.OutlinedButton(
                    onClick = onTrack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .animateItem(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(8.dp))
                        Text("Live Track", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun TripDetailCard(
    reminder: Reminder,
    countdown: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    explanation: String,
    dateTimeFormatter: DateTimeFormatter,
    onOpenIrctc: () -> Unit,
    clock: Clock,
    modifier: Modifier = Modifier,
) {
    val isPast = reminder.fireAt < clock.now
    val isFired = reminder.state == AlertState.FIRED
    val isSkipped = reminder.state == AlertState.SKIPPED
    val isDimmed = isFired || isSkipped

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        colors = if (isDimmed) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            CardDefaults.cardColors()
        },
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header: icon + type label + state badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        modifier = Modifier.size(24.dp),
                        tint = if (isDimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (isDimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = reminder.fireAt.format(dateTimeFormatter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // State badge
                StateBadge(state = reminder.state, isSkipped = isSkipped)
            }

            // Countdown line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isPast) Icons.Default.Info else Icons.Default.Schedule,
                    contentDescription = if (isPast) "Passed" else "Countdown",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (isPast) "Alert time passed" else "Alert in $countdown",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (isPast || isDimmed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                )
            }

            if (reminder.type == ReminderType.BOOKING && !isSkipped) {
                Text(explanation, style = MaterialTheme.typography.bodySmall)
            }
            // Explanation for SKIPPED
            if (isSkipped) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Skipped info",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "Skipped · $explanation",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Open IRCTC button
            Button(
                onClick = onOpenIrctc,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = "Open", modifier = Modifier.size(18.dp))
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(8.dp))
                    Text("Open IRCTC", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun StateBadge(state: AlertState, isSkipped: Boolean) {
    val backgroundColor: Color
    val textColor: Color
    val text: String
    when (state) {
        AlertState.PENDING -> {
            backgroundColor = MaterialTheme.colorScheme.primaryContainer
            textColor = MaterialTheme.colorScheme.onPrimaryContainer
            text = "PENDING"
        }
        AlertState.SCHEDULED -> {
            backgroundColor = MaterialTheme.colorScheme.secondaryContainer
            textColor = MaterialTheme.colorScheme.onSecondaryContainer
            text = "SCHEDULED"
        }
        AlertState.FIRED -> {
            backgroundColor = MaterialTheme.colorScheme.tertiaryContainer
            textColor = MaterialTheme.colorScheme.onTertiaryContainer
            text = "FIRED"
        }
        AlertState.SKIPPED -> {
            backgroundColor = MaterialTheme.colorScheme.errorContainer
            textColor = MaterialTheme.colorScheme.onErrorContainer
            text = "SKIPPED"
        }
    }

    val fill by animateColorAsState(
        targetValue = backgroundColor,
        animationSpec = tween(MotionMedium, easing = MotionEasing),
        label = "Reminder status",
    )
    Box(
        modifier = Modifier
            .background(fill, RoundedCornerShape(8.dp))
            .animateContentSize(tween(MotionMedium, easing = MotionEasing))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state == AlertState.FIRED) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Fired", modifier = Modifier.size(12.dp), tint = textColor)
            } else if (isSkipped) {
                Icon(Icons.Default.Close, contentDescription = "Skipped", modifier = Modifier.size(12.dp), tint = textColor)
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = textColor,
            )
        }
    }
}

@Composable
fun JourneySummaryCard(route: Route) {
    val badgeColor = travelClassBadgeColor(route.travelClass)

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Train badge line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = route.trainNumber,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // Keep the endpoints together and allow the badges to wrap on narrow screens.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    val stationStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                    Text(route.fromStationCode, style = stationStyle)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "to",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(route.toStationCode, style = stationStyle)
                }
                // Travel class badge
                Box(
                    modifier = Modifier
                        .background(badgeColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = route.travelClass.code,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (badgeColor.luminance() > .18f) Color.Black else Color.White,
                    )
                }
                if (route.tatkalEnabled) {
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Tatkal",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

private fun travelClassBadgeColor(travelClass: com.ticketreminder.core.TravelClass): Color {
    return when (travelClass) {
        com.ticketreminder.core.TravelClass.ANUBHOG -> Color(0xFF6A1B9A)
        com.ticketreminder.core.TravelClass.FIRST -> Color(0xFF6A1B9A)
        com.ticketreminder.core.TravelClass.TWO_TIER -> Color(0xFF1565C0)
        com.ticketreminder.core.TravelClass.THREE_TIER -> Color(0xFF00695C)
        com.ticketreminder.core.TravelClass.SLEEPER -> Color(0xFF2E7D32)
        com.ticketreminder.core.TravelClass.SECOND_SITTING -> Color(0xFF424242)
        com.ticketreminder.core.TravelClass.CHAIR_CAR -> Color(0xFFF57F17)
        com.ticketreminder.core.TravelClass.EXEC_CHAIR -> Color(0xFF6A1B9A)
    }
}

private fun formatCountdown(fireAt: ZonedDateTime, now: ZonedDateTime): String {
    if (fireAt <= now) return "0s"
    val diffMillis = fireAt.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
    val days = TimeUnit.MILLISECONDS.toDays(diffMillis)
    val hours = TimeUnit.MILLISECONDS.toHours(diffMillis) % 24
    val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMillis) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(diffMillis) % 60

    return buildString {
        if (days > 0) append("$days d ")
        if (hours > 0 || days > 0) append("${hours}h ")
        append("${minutes}m ${seconds}s")
    }
}

private fun openIrctc(context: Context, deepLink: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "Install a browser to open this link.", android.widget.Toast.LENGTH_LONG).show()
    }
}
