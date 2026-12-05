package com.ticketreminder.ui.newtrip

import android.app.DatePickerDialog
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.HourglassFull
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.IST
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.ui.toDraft
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.StaggerDelay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.PaddingValues

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTripScreen(
    routeId: Long,
    onSaved: (Long) -> Unit,
    routes: List<Route>,
    appDao: com.ticketreminder.data.AppDao,
    scheduler: ExactAlarmScheduler,
    clock: Clock,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // Convert routes to drafts for the carousel
    val routeDrafts = remember { routes.map { it.toDraft() } }
    var selectedIndex by remember { mutableStateOf(routes.indexOfFirst { it.id == routeId }.takeIf { it >= 0 } ?: 0) }
    val selectedRoute: RouteDraft = routeDrafts[selectedIndex]

    // Journey date state
    var journeyDate by remember { mutableStateOf(LocalDate.now(clock.now.zone)) }

    // Computed reminders
    val reminders: List<Reminder> = ReminderEngine.compute(
        route = selectedRoute,
        journeyDate = journeyDate,
        clock = clock,
    )

    // Check if all reminders are SKIPPED (date in past relative to earliest reminder)
    val allSkipped: Boolean = reminders.all { it.state == AlertState.SKIPPED }
    val dateInPastHelper: Boolean = allSkipped && journeyDate <= clock.now.toLocalDate()

    // Date formatter for display (dd MMM, h:mm a)
    val displayFormatter = DateTimeFormatter.ofPattern("dd MMM, h:mm a", Locale.US)
    val dateFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.US)

    // Icons for reminder types
    val reminderIcons = mapOf(
        ReminderType.ARP to Icons.Default.Schedule,
        ReminderType.BOOKING to Icons.Default.HourglassFull,
        ReminderType.TATKAL to Icons.Default.HourglassEmpty,
        ReminderType.CHART to Icons.Default.Edit,
    )

    // Date picker dialog with minDate = today (IST) to prevent past date selection
    fun showDatePicker() {
        val picker = DatePickerDialog(
            context,
            { _, year, month, day ->
                journeyDate = LocalDate.of(year, month + 1, day)
            },
            journeyDate.year,
            journeyDate.monthValue - 1,
            journeyDate.dayOfMonth
        )
        // Set minDate to today (IST) to prevent past date selection
        val todayMillis = LocalDate.now(IST).atStartOfDay(IST).toInstant().toEpochMilli()
        picker.datePicker.minDate = todayMillis
        picker.show()
    }

    // Save action
    fun onSaveClick() {
        if (allSkipped) return
        scope.launch(Dispatchers.IO) {
            // Create the trip
            val trip = Trip(
                routeId = selectedRoute.routeId,
                journeyDate = journeyDate,
                createdAt = clock.now.toInstant(),
            )
            val tripId = appDao.insertTrip(trip)

            // Schedule reminders
            val remindersToSchedule = ReminderEngine.compute(
                route = selectedRoute,
                journeyDate = journeyDate,
                clock = clock,
            )
            scheduler.schedule(tripId, remindersToSchedule)

            // onSaved() navigates; navigation must run on the main thread.
            withContext(Dispatchers.Main) {
                onSaved(tripId)
            }
        }
    }

    TopAppBar(
        title = { Text("New Trip") },
        navigationIcon = {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back", modifier = Modifier
                    .fillMaxSize()
                    .clickable { /* navigate back */ }
                    .padding(16.dp)
            )
        },
        actions = {
            TextButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onSaveClick()
                },
                enabled = !allSkipped,
                modifier = Modifier.padding(end = 16.dp),
            ) {
                Icon(Icons.Default.Save, contentDescription = "Save")
                Text("Save")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // --- Route Carousel ---
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Select route", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(routeDrafts) { route ->
                    val index = routeDrafts.indexOf(route)
                    val isSelected = index == selectedIndex
                    RouteCarouselItem(
                        route = route,
                        isSelected = isSelected,
                        onClick = { selectedIndex = index },
                    )
                }
            }
        }

        // --- Date Picker ---
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Journey date", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clickable { showDatePicker() }
                    .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = journeyDate.format(dateFormatter),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        Icons.Default.CalendarMonth,
                        contentDescription = "Open date picker",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Date in past helper (lowercase)
        if (dateInPastHelper) {
            Text(
                text = "this date is in the past",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        // --- Reminder Timeline Preview ---
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Reminders preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(reminders) { reminder ->
                    val idx = reminders.indexOf(reminder)
                    AnimatedVisibility(
                        visible = true,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = tween(
                                durationMillis = MotionMedium,
                                delayMillis = idx * StaggerDelay,
                                easing = MotionEasing,
                            ),
                        ) + fadeIn(
                            animationSpec = tween(
                                durationMillis = MotionMedium,
                                delayMillis = idx * StaggerDelay,
                                easing = MotionEasing,
                            ),
                        ),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(
                                durationMillis = MotionMedium,
                                easing = MotionEasing,
                            ),
                        ) + fadeOut(
                            animationSpec = tween(
                                durationMillis = MotionMedium,
                                easing = MotionEasing,
                            ),
                        ),
                    ) {
                        ReminderTimelineCard(
                            reminder = reminder,
                            displayFormatter = displayFormatter,
                            reminderIcons = reminderIcons,
                        )
                    }
                }
            }
        }

        // Save button at bottom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            horizontalArrangement = Arrangement.End,
        ) {
            FloatingActionButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onSaveClick()
                },
                containerColor = if (!allSkipped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                contentColor = if (!allSkipped) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            ) {
                Icon(Icons.Default.Save, contentDescription = "Save")
            }
        }
    }
}

@Composable
fun RouteCarouselItem(
    route: RouteDraft,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val badgeColor = travelClassBadgeColor(route.travelClass)

    Card(
        modifier = Modifier
            .width(280.dp)
            .height(160.dp)
            .clickable { onClick() }
            .border(
                width = if (isSelected) 2.dp else 0.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(16.dp),
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Train number + name
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(16.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = route.trainNumber,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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

            // FROM → TO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = route.fromStationCode,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    contentDescription = "to",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = route.toStationCode,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Badges row: travel class + tatkal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Travel class badge
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .background(
                            color = badgeColor,
                            shape = RoundedCornerShape(8.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = route.travelClass.code,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }

                if (route.tatkalEnabled) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            ),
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

@Composable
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

@Composable
fun ReminderTimelineCard(
    reminder: Reminder,
    displayFormatter: DateTimeFormatter,
    reminderIcons: Map<ReminderType, ImageVector>,
) {
    val isSkipped = reminder.state == AlertState.SKIPPED
    val icon = reminderIcons[reminder.type] ?: Icons.Default.Schedule

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isSkipped) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.5f),
                contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Icon
            Icon(
                imageVector = icon,
                contentDescription = reminder.type.name,
                modifier = Modifier.size(32.dp),
                tint = if (isSkipped) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f) else MaterialTheme.colorScheme.primary,
            )

            // Type and time
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = reminder.type.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (isSkipped) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f) else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = reminder.fireAt.format(displayFormatter),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSkipped) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isSkipped) {
                    Text(
                        text = "will not fire (time passed)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    )
                }
            }

            // State badge
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .background(
                        color = if (isSkipped) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = reminder.state.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = if (isSkipped) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}