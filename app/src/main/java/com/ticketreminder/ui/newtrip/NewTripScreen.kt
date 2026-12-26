package com.ticketreminder.ui.newtrip

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.data.Route
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.ui.theme.GlassCard
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.glassTopBarColors
import com.ticketreminder.ui.toDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTripScreen(
    routeId: Long,
    onSaved: (Long) -> Unit,
    routes: List<Route>,
    scheduler: ExactAlarmScheduler,
    clock: Clock,
    onBack: () -> Unit,
) {
    var selectedId by rememberSaveable(routeId) { mutableLongStateOf(routeId) }
    val route = if (selectedId == 0L) routes.firstOrNull() else routes.find { it.id == selectedId }
    LaunchedEffect(route?.id) { if (selectedId == 0L && route != null) selectedId = route.id }
    var date by rememberSaveable(route?.id) { mutableStateOf<LocalDate?>(null) }
    val today = clock.now.withZoneSameInstant(IST).toLocalDate()
    val reminders = date?.let { day -> route?.let { ReminderEngine.compute(it.toDraft(), day, clock) } }.orEmpty()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = saving) {}

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Booking reminders", style = MaterialTheme.typography.titleLarge) },
            colors = glassTopBarColors(),
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                }
            },
        )
        if (route == null) {
            Text("Add a route first to set booking reminders.", Modifier.padding(20.dp))
            return@Column
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            var choosing by remember { mutableStateOf(false) }
            Box {
                GlassCard(
                    onClick = if (routes.size > 1) { { choosing = true } } else null,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder(),
                    colors = CardDefaults.outlinedCardColors(disabledContentColor = MaterialTheme.colorScheme.onSurface),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${route.fromStationCode} → ${route.toStationCode}  ·  ${route.travelClass.code}",
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${route.trainNumber} · ${route.name}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (routes.size > 1) {
                            val angle by animateFloatAsState(
                                targetValue = if (choosing) 180f else 0f,
                                animationSpec = tween(MotionMedium, easing = MotionEasing),
                                label = "Route menu",
                            )
                            Icon(Icons.Default.ArrowDropDown, "Change route", Modifier.graphicsLayer { rotationZ = angle })
                        }
                    }
                }
                DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                    routes.forEach { item ->
                        DropdownMenuItem(
                            text = { Text("${item.trainNumber} · ${item.name} · ${item.travelClass.code}") },
                            trailingIcon = if (item.id == route.id) {
                                { Icon(Icons.Default.Check, "Selected", tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = { selectedId = item.id; choosing = false; error = null },
                        )
                    }
                }
            }
            JourneyDateCard(date, today, route.fromStationCode, { date = it; error = null }, !saving)
            if (date == null) {
                Text("Choose the date your train leaves ${route.fromStationCode} to see when booking opens and which alerts you’ll get.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            ReminderPreview(reminders, clock)
            ReminderPermissions(reminders)
        }
        GlassSurface(
            tonalElevation = 3.dp,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            strong = true,
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = !saving && reminders.any { it.state == AlertState.PENDING },
                    onClick = {
                        val day = date ?: return@Button
                        if (saving) return@Button
                        saving = true
                        scope.launch {
                            try {
                                onSaved(scheduler.saveJourney(route, day))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                error = "Couldn’t set reminders. Check the date and try again."
                            } finally {
                                saving = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    if (saving) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Notifications, null)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (saving) "Setting reminders…" else "Set reminders")
                }
            }
        }
    }
}
