package com.ticketreminder.ui.newtrip

import android.app.DatePickerDialog
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ticketreminder.core.*
import com.ticketreminder.scheduling.Notifications
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.theme.GlassCard
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val journeyFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private val alertFormat = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale.ENGLISH)

@Composable
internal fun JourneyDateCard(
    date: LocalDate?,
    today: LocalDate,
    origin: String,
    onDate: (LocalDate) -> Unit,
    enabled: Boolean = true,
    allowPast: Boolean = false,
) {
    val context = LocalContext.current
    val initial = if (allowPast) date ?: today else date?.coerceAtLeast(today) ?: today
    GlassCard(
        onClick = {
            DatePickerDialog(
                context,
                { _, year, month, day -> onDate(LocalDate.of(year, month + 1, day)) },
                initial.year, initial.monthValue - 1, initial.dayOfMonth,
            ).apply {
                // DatePicker reads milliseconds in the device zone. Preserve the IST calendar date.
                if (!allowPast) datePicker.minDate = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.show()
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.CalendarMonth, null)
            Column(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = date,
                    transitionSpec = {
                        fadeIn(tween(MotionMedium, easing = MotionEasing)) +
                            slideInVertically(tween(MotionMedium, easing = MotionEasing)) { it / 3 } togetherWith
                            fadeOut(tween(MotionMedium, easing = MotionEasing))
                    },
                    label = "Journey date",
                ) { selected ->
                    Text(selected?.format(journeyFormat) ?: "Choose journey date",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(if (origin.isBlank()) "Use the date the train leaves its first station."
                    else "Departure from $origin · India time",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (date != null) Icon(Icons.Default.Edit, "Change journey date", Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun ReminderPreview(reminders: List<Reminder>, clock: Clock) {
    AnimatedContent(
        targetState = reminders,
        // Edits to the route name should not replay the preview animation.
        contentKey = { it.firstOrNull()?.journeyDate },
        transitionSpec = {
            (fadeIn(tween(MotionMedium, easing = MotionEasing)) togetherWith
                fadeOut(tween(MotionMedium, easing = MotionEasing)))
                .using(SizeTransform { _, _ -> tween(MotionMedium, easing = MotionEasing) })
        },
        label = "Reminder preview",
    ) { alerts ->
        val booking = alerts.find { it.type == ReminderType.BOOKING } ?: return@AnimatedContent
        val opening = booking.fireAt.plusMinutes(5)
        val opened = !clock.now.isBefore(opening)
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(
                Modifier.animateContentSize(tween(MotionMedium, easing = MotionEasing)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(if (opened) "General booking has opened" else "General booking opens",
                    style = MaterialTheme.typography.labelLarge)
                Text(opening.format(alertFormat) + " IST", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("Standard 60-day window. Some trains open later.",
                    style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                for (reminder in alerts) {
                    val label = when (reminder.type) {
                        ReminderType.ARP -> "Day before booking"
                        ReminderType.BOOKING -> "Opening day · 5 min before"
                        ReminderType.TATKAL -> "Tatkal · 1 hour before"
                        ReminderType.CHART -> "Chart preparation"
                    }
                    val skipped = reminder.state == AlertState.SKIPPED
                    val tint = if (skipped) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (skipped) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                            contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
                        Column {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                            Text(if (skipped) "Time passed · no alert" else reminder.fireAt.format(alertFormat) + " IST",
                                color = tint, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (alerts.all { it.state == AlertState.SKIPPED }) {
                    Text("All alert times have passed. Choose a later date.", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
internal fun ReminderPermissions(reminders: List<Reminder>) {
    val context = LocalContext.current
    var notificationsOff by remember { mutableStateOf(false) }
    var exactOff by remember { mutableStateOf(false) }
    LifecycleResumeEffect(reminders) {
        val manager = context.getSystemService(NotificationManager::class.java)
        notificationsOff = manager?.areNotificationsEnabled() == false || reminders.any {
            it.state in listOf(AlertState.PENDING, AlertState.SCHEDULED) &&
                manager?.getNotificationChannel(Notifications.channelFor(it.type))?.importance == NotificationManager.IMPORTANCE_NONE
        }
        exactOff = !PermissionGate.DEFAULT.canScheduleExact(context)
        onPauseOrDispose {}
    }
    if (notificationsOff || exactOff) {
        GlassSurface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer, strong = true) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                if (notificationsOff) {
                    Text("Notifications are off. Enable them to receive booking alerts.")
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }) { Text("Notification settings") }
                }
                if (exactOff && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Text("Allow alarms and reminders for on-time alerts. Otherwise Android may delay them.")
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}")))
                    }) { Text("Allow exact alarms") }
                }
            }
        }
    }
}
