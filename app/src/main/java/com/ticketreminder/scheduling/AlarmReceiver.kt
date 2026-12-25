package com.ticketreminder.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver that fires when an exact alarm triggers.
 *
 * Dispatches the reminder carried by the alarm and handles notification actions.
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
 * - ACTION_DISMISS: clear the visible notification
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val tripId = intent.getLongExtra(Notifications.EXTRA_TRIP_ID, -1L)
        val reminderTypeOrdinal = intent.getIntExtra(Notifications.EXTRA_REMINDER_TYPE, -1)
        val fireAtMillis = intent.getLongExtra(EXTRA_FIRE_AT_MILLIS, -1L)
        val originalRequestCode = intent.getIntExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, -1)
        if (originalRequestCode == -1) return
        if (action == Notifications.ACTION_DISMISS) {
            NotificationManagerCompat.from(context).cancel(originalRequestCode)
            return
        }
        if (action != null && action != Notifications.ACTION_SNOOZE) return
        val title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""
        val deepLink = intent.getStringExtra(EXTRA_DEEP_LINK) ?: ""
        val routeId = intent.getLongExtra(EXTRA_ROUTE_ID, 0L)
        val journeyDateStr = intent.getStringExtra(EXTRA_JOURNEY_DATE) ?: ""

        if (tripId == -1L || fireAtMillis == -1L) return
        val reminderType = ReminderType.entries.getOrNull(reminderTypeOrdinal) ?: return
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

        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = AppContainer(app)
                if (action == Notifications.ACTION_SNOOZE) {
                    NotificationDispatcher.handleSnooze(app, container, reminder, tripId, originalRequestCode)
                } else {
                    NotificationDispatcher.dispatch(app, container, reminder, tripId, originalRequestCode)
                }
            } finally {
                pending.finish()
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
