package com.ticketreminder.scheduling

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.Trip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/**
 * Shared notification dispatch logic used by both [AlarmReceiver] and [ReminderWorker].
 *
 * Centralizes:
 * - Notification building and posting
 * - POST_NOTIFICATIONS runtime permission check (API 33+)
 * - Database state transition to FIRED
 * - WidgetUpdater callback (placeholder for Task 8)
 */
object NotificationDispatcher {

    /**
     * Dispatches a notification for the given reminder and marks it FIRED in the database.
     *
     * @param context Application context.
     * @param container AppContainer providing DAO and database access.
     * @param reminder The reminder to notify for.
     * @param tripId The trip ID this reminder belongs to.
     * @param requestCode The original request code used for the alarm (needed for snooze/dismiss).
     */
    fun dispatch(
        context: Context,
        container: AppContainer,
        reminder: Reminder,
        tripId: Long,
        requestCode: Int,
    ) {
        // POST_NOTIFICATIONS runtime check for API 33+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val perm = ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
            if (perm != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                // Permission not granted; skip notification but still mark FIRED to avoid re-firing.
                markFired(container, tripId, reminder.type)
                WidgetUpdater.update(context)
                return
            }
        }

        // Build and show notification
        val notification = Notifications.buildNotification(context, reminder, tripId, requestCode)
        val manager = NotificationManagerCompat.from(context)
        manager.notify(requestCode, notification)

        // Update DB state to FIRED
        markFired(container, tripId, reminder.type)

        // Notify widget (placeholder for Task 8)
        WidgetUpdater.update(context)
    }

    /**
     * Handles the "Snooze 5 min" action: re-schedules the alarm for +5 minutes.
     */
    fun handleSnooze(
        context: Context,
        container: AppContainer,
        tripId: Long,
        reminderType: ReminderType,
        originalRequestCode: Int,
        originalFireAt: java.time.ZonedDateTime,
    ) {
        val newFireAt = originalFireAt.plusMinutes(5)
        val scheduler = ExactAlarmScheduler(
            context = context,
            appDao = container.database.appDao(),
            appDatabase = container.database,
            permissionGate = PermissionGate.DEFAULT,
            clock = container.clock,
        )
        // Create a synthetic reminder with the new fire time for scheduling
        val formatter = DateTimeFormatter.ofPattern("h:mm a")
        val snoozeReminder = Reminder(
            type = reminderType,
            fireAt = newFireAt,
            title = "Snoozed: ${reminderType.name}",
            body = "Rescheduled for ${newFireAt.format(formatter)}",
            deepLink = "",
            routeId = 0,
            journeyDate = newFireAt.toLocalDate(),
            state = com.ticketreminder.core.AlertState.PENDING,
        )
        CoroutineScope(Dispatchers.IO).launch {
            scheduler.schedule(tripId, listOf(snoozeReminder))
        }
    }

    /**
     * Handles the "Dismiss" action: marks reminder FIRED and cancels any snooze alarm.
     */
    fun handleDismiss(
        context: Context,
        container: AppContainer,
        tripId: Long,
        reminderType: ReminderType,
        originalRequestCode: Int,
    ) {
        markFired(container, tripId, reminderType)
        cancelSnoozeAlarm(context, originalRequestCode)
        WidgetUpdater.update(context)
    }

    internal fun markFired(container: AppContainer, tripId: Long, type: ReminderType) {
        CoroutineScope(Dispatchers.IO).launch {
            container.database.withTransaction {
                val dao = container.database.appDao()
                val trip = dao.observeTrip(tripId).first() ?: return@withTransaction
                val updatedTrip = when (type) {
                    ReminderType.ARP -> trip.copy(arpState = com.ticketreminder.core.AlertState.FIRED)
                    ReminderType.BOOKING -> trip.copy(bookingState = com.ticketreminder.core.AlertState.FIRED)
                    ReminderType.TATKAL -> trip.copy(tatkalState = com.ticketreminder.core.AlertState.FIRED)
                    ReminderType.CHART -> trip.copy(chartState = com.ticketreminder.core.AlertState.FIRED)
                }
                dao.upsertTrip(updatedTrip)
            }
        }
    }

    internal fun cancelSnoozeAlarm(context: Context, originalRequestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = Notifications.ACTION_SNOOZE
        }
        val snoozePendingIntent = android.app.PendingIntent.getBroadcast(
            context,
            originalRequestCode + Notifications.SNOOZE_REQUEST_CODE_OFFSET,
            snoozeIntent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )
        alarmManager.cancel(snoozePendingIntent)
        snoozePendingIntent.cancel()
    }
}