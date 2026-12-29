package com.ticketreminder.ui.reminders

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.ReminderType
import com.ticketreminder.ui.settings.ReminderToneOptions
import com.ticketreminder.ui.theme.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthTitle = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH)
private val spokenDate = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH)
private val dayTitle = DateTimeFormatter.ofPattern("EEE, d MMM uuuu", Locale.ENGLISH)
private val timeLabel = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

@Composable
internal fun ReminderCalendarScreen(
    entries: List<AgendaEntry>,
    today: LocalDate,
    onOpenTrip: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var selection by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var expandedDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var showTones by rememberSaveable { mutableStateOf(false) }
    val journeys = remember(entries) { entries.groupBy { it.trip.journeyDate }.toSortedMap() }
    val alertsByDate = remember(entries) { entries.groupBy { it.at.toLocalDate() } }
    val visibleDates = selection?.let { date ->
        val alertJourneys = alertsByDate[date].orEmpty().map { it.trip.journeyDate }.distinct().sorted()
        if (date in journeys) listOf(date) + (alertJourneys - date) else alertJourneys
    } ?: journeys.keys.toList()
    val colors = MaterialTheme.colorScheme
    if (showTones) {
        AlertDialog(
            onDismissRequest = { showTones = false },
            title = { Text("Alarm tones") },
            text = { ReminderToneOptions() },
            confirmButton = { TextButton(onClick = { showTones = false }) { Text("Done") } },
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reminders", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Alert times in IST", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { showTones = true }) {
                    Icon(Icons.Default.Notifications, "Alarm tones")
                }
                FilledIconButton(onClick = onAdd) { Icon(Icons.Default.Add, "Add reminder") }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().surfacePanel().padding(horizontal = 8.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(month.format(monthTitle), modifier = Modifier.weight(1f).padding(start = 10.dp),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { month = YearMonth.from(today); selection = today }) { Text("Today") }
                    IconButton(onClick = { month = month.minusMonths(1); selection = null }) {
                        Icon(Icons.Default.ChevronLeft, "Previous month")
                    }
                    IconButton(onClick = { month = month.plusMonths(1); selection = null }) {
                        Icon(Icons.Default.ChevronRight, "Next month")
                    }
                }
                Row(Modifier.padding(bottom = 4.dp)) {
                    for (day in listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")) {
                        Text(day, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center, color = colors.onSurfaceVariant)
                    }
                }
                Crossfade(month, animationSpec = tween(MotionMedium, easing = MotionEasing), label = "Month") { page ->
                    MonthDays(page, today, selection, journeys.keys, alertsByDate) { date ->
                        selection = if (selection == date) null else date
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(selection?.let { it.format(dayTitle) } ?: "All upcoming · ${entries.size}",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (selection != null) TextButton(onClick = { selection = null }) { Text("Show all") }
            }
        }
        if (visibleDates.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().surfacePanel().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.NotificationsNone, null, tint = colors.primary)
                    Text(if (selection == null) "No upcoming reminders" else "No alerts for this day",
                        style = MaterialTheme.typography.titleMedium)
                    if (entries.isEmpty()) {
                        Text("Choose a train and journey date to set your first alert.", textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = onAdd) { Text("Set a reminder") }
                    }
                }
            }
        }
        items(visibleDates, key = { it.toString() }) { date ->
            val expanded = expandedDate == date
            JourneyGroup(date, journeys.getValue(date), expanded,
                onToggle = { expandedDate = if (expanded) null else date },
                onOpenTrip = onOpenTrip,
            )
        }
    }
}

@Composable
private fun MonthDays(
    month: YearMonth,
    today: LocalDate,
    selection: LocalDate?,
    journeyDates: Set<LocalDate>,
    alertsByDate: Map<LocalDate, List<AgendaEntry>>,
    onDay: (LocalDate) -> Unit,
) {
    val offset = month.atDay(1).dayOfWeek.value - 1
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val journeyGreen = if (dark) Color(0xFF8BDE9E) else Color(0xFF22733C)
    val onJourneyGreen = if (dark) Color(0xFF082711) else Color.White
    Column {
        repeat((offset + month.lengthOfMonth() + 6) / 7) { week ->
            Row {
                repeat(7) { weekday ->
                    val number = week * 7 + weekday - offset + 1
                    if (number !in 1..month.lengthOfMonth()) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val day = month.atDay(number)
                        val count = alertsByDate[day]?.size ?: 0
                        val isJourney = day in journeyDates
                        val active = day == selection
                        val highlight = if (isJourney) journeyGreen else colors.primary
                        val selectionColor by animateColorAsState(
                            if (active) highlight else highlight.copy(alpha = 0f),
                            tween(MotionShort, easing = MotionEasing), label = "Selected day",
                        )
                        val activeContent = if (isJourney) onJourneyGreen else colors.onPrimary
                        val label = buildString {
                            append(day.format(spokenDate))
                            if (isJourney) append(", journey date")
                            append(if (count == 1) ", 1 reminder" else ", $count reminders")
                        }
                        Box(
                            Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape)
                                .clickable(role = Role.Button) { onDay(day) }
                                .semantics { contentDescription = label; selected = active },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp)
                                    .then(
                                        when {
                                            isJourney -> Modifier.border(2.dp, journeyGreen, CircleShape)
                                            day == today && !active -> Modifier.border(1.dp, colors.primary, CircleShape)
                                            else -> Modifier
                                        }
                                    )
                                    .background(selectionColor, CircleShape)
                                    .padding(3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(number.toString(), color = if (active) activeContent else colors.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active || isJourney || day == today || count > 0) FontWeight.Bold else FontWeight.Normal)
                                Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    repeat(minOf(count, 3)) {
                                        Spacer(Modifier.size(4.dp).background(if (active) activeContent else colors.primary, CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JourneyGroup(
    date: LocalDate,
    alerts: List<AgendaEntry>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenTrip: (Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().surfacePanel(20.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Journey ${date.format(dayTitle)}", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Text(if (alerts.size == 1) "1 reminder" else "${alerts.size} reminders",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null,
                tint = colors.onSurfaceVariant)
        }
        if (expanded) {
            for (alert in alerts) {
                HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                AgendaRow(alert) { onOpenTrip(alert.trip.id) }
            }
        }
    }
}

@Composable
private fun AgendaRow(alert: AgendaEntry, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val route = alert.route
    val title = when (alert.type) {
        ReminderType.ARP -> "Day before booking"
        ReminderType.BOOKING -> "Opening day alert"
        ReminderType.TATKAL -> "Tatkal alert"
        ReminderType.CHART -> "Chart preparation"
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${alert.at.format(dayTitle)} · ${alert.at.format(timeLabel)}",
                style = MaterialTheme.typography.bodyMedium)
            Text("${route.trainNumber} · ${route.fromStationCode} → ${route.toStationCode} · ${route.travelClass.code}",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(if (alert.state == AlertState.PENDING) "Pending" else "Scheduled",
                style = MaterialTheme.typography.labelSmall, color = colors.primary)
        }
        Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
}
