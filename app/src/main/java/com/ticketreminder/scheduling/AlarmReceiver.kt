package com.ticketreminder.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver that fires when an exact alarm triggers.
 *
 * Parses the requestCode to extract tripId and reminderType, fetches the
 * reminder details from the database, and dispatches the notification via
 * NotificationDispatcher. Handles "Snooze 5 min" and "Dismiss" actions.
 *
 * Intent extras (set by ExactAlarmScheduler):
 * - EXTRA_TRIP_ID: Long
 * - EXTRA_REMINDER_TYPE: Int (ordinal)
 * - EXTRA_FIRE_AT_MILLIS: Long (epoch millis of the original fire time)
 * - EXTRA_TITLE: String (notification title)
 * - EXTRA_BODY: String (notification body)
 * - EXTRA_DEEP_LINK: String (deep link URL)
 * - EXTRA_ROUTE_ID: Long
 * - EXTRA_JOURNEY_DATE: String (ISO-8601)
 *
 * Actions:
 * - Default (null): fire the reminder
 * - ACTION_SNOOZE: re-schedule for +5 minutes
 * - ACTION_DISMISS: mark FIRED, cancel any snooze alarm
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val tripId = intent.getLongExtra(Notifications.EXTRA_TRIP_ID, -1L)
        val reminderTypeOrdinal = intent.getIntExtra(Notifications.EXTRA_REMINDER_TYPE, -1)
        val fireAtMillis = intent.getLongExtra(EXTRA_FIRE_AT_MILLIS, -1L)
        val originalRequestCode = intent.getIntExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, -1)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""
        val deepLink = intent.getStringExtra(EXTRA_DEEP_LINK) ?: ""
        val routeId = intent.getLongExtra(EXTRA_ROUTE_ID, 0L)
        val journeyDateStr = intent.getStringExtra(EXTRA_JOURNEY_DATE) ?: ""

        if (tripId == -1L || reminderTypeOrdinal == -1 || fireAtMillis == -1L || originalRequestCode == -1) {
            return
        }

        val reminderType = ReminderType.values()[reminderTypeOrdinal]
        val fireAt = java.time.Instant.ofEpochMilli(fireAtMillis).atZone(com.ticketreminder.core.IST)
        val journeyDate = if (journeyDateStr.isNotEmpty()) {
            java.time.LocalDate.parse(journeyDateStr)
        } else {
            fireAt.toLocalDate()
        }

        val reminder = Reminder(
            type = reminderType,
            fireAt = fireAt,
            title = title,
            body = body,
            deepLink = deepLink,
            routeId = routeId,
            journeyDate = journeyDate,
            state = com.ticketreminder.core.AlertState.PENDING,
        )

        val container = AppContainer(context.applicationContext)

        when (action) {
            null -> {
                // Normal fire: dispatch notification and mark FIRED
                CoroutineScope(Dispatchers.IO).launch {
                    NotificationDispatcher.dispatch(
                        context = context,
                        container = container,
                        reminder = reminder,
                        tripId = tripId,
                        requestCode = originalRequestCode,
                    )
                    // Update widget after state change
                    WidgetUpdater.update(context)
                }
            }
            Notifications.ACTION_SNOOZE -> {
                // Snooze: dispatch notification first, then re-schedule for +5 min
                CoroutineScope(Dispatchers.IO).launch {
                    NotificationDispatcher.dispatch(
                        context = context,
                        container = container,
                        reminder = reminder,
                        tripId = tripId,
                        requestCode = originalRequestCode,
                    )
                    NotificationDispatcher.handleSnooze(
                        context = context,
                        container = container,
                        tripId = tripId,
                        reminderType = reminderType,
                        originalRequestCode = originalRequestCode,
                        originalFireAt = fireAt,
                    )
                    // Update widget after state change
                    WidgetUpdater.update(context)
                }
            }
            Notifications.ACTION_DISMISS -> {
                // Dismiss: mark FIRED, cancel any snooze alarm
                CoroutineScope(Dispatchers.IO).launch {
                    NotificationDispatcher.handleDismiss(
                        context = context,
                        container = container,
                        tripId = tripId,
                        reminderType = reminderType,
                        originalRequestCode = originalRequestCode,
                    )
                    // Update widget after state change
                    WidgetUpdater.update(context)
                }
            }
        }
    }

    companion object {
        // Input data keys (shared with ReminderWorker)
        const val EXTRA_FIRE_AT_MILLIS = "fire_at_millis"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_DEEP_LINK = "deep_link"
        const val EXTRA_ROUTE_ID = "route_id"
        const val EXTRA_JOURNEY_DATE = "journey_date"
    }
}