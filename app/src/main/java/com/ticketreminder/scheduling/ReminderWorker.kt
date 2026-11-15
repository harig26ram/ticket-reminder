package com.ticketreminder.scheduling

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.ListenableWorker
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * WorkManager fallback worker for exact alarms when SCHEDULE_EXACT_ALARM permission is not available.
 *
 * Receives input data:
 * - tripId (Long)
 * - reminderType (Int, ordinal of ReminderType)
 * - fireAtMillis (Long, epoch millis of when the reminder should fire)
 * - requestCode (Int, the request code that would have been used for exact alarm)
 * - title (String)
 * - body (String)
 * - deepLink (String)
 * - routeId (Long)
 * - journeyDate (String, ISO-8601)
 *
 * Executes the same notification logic as AlarmReceiver via NotificationDispatcher.
 */
class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): ListenableWorker.Result {
        val input = inputData

        val tripId = input.getLong(EXTRA_TRIP_ID, -1L)
        val reminderTypeOrdinal = input.getInt(EXTRA_REMINDER_TYPE, -1)
        val fireAtMillis = input.getLong(EXTRA_FIRE_AT_MILLIS, -1L)
        val requestCode = input.getInt(EXTRA_REQUEST_CODE, -1)
        val title = input.getString(EXTRA_TITLE) ?: ""
        val body = input.getString(EXTRA_BODY) ?: ""
        val deepLink = input.getString(EXTRA_DEEP_LINK) ?: ""
        val routeId = input.getLong(EXTRA_ROUTE_ID, 0L)
        val journeyDateStr = input.getString(EXTRA_JOURNEY_DATE) ?: ""

        if (tripId == -1L || reminderTypeOrdinal == -1 || fireAtMillis == -1L || requestCode == -1) {
            return ListenableWorker.Result.failure()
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

        // We need an AppContainer to access the DAO. Since this is a Worker,
        // we create a minimal container with the application context.
        val container = AppContainer(applicationContext)

        NotificationDispatcher.dispatch(
            context = applicationContext,
            container = container,
            reminder = reminder,
            tripId = tripId,
            requestCode = requestCode,
        )

        // Update widget after state change
        WidgetUpdater.update(applicationContext)

        return ListenableWorker.Result.success()
    }

    companion object {
        // Input data keys
        const val EXTRA_TRIP_ID = "trip_id"
        const val EXTRA_REMINDER_TYPE = "reminder_type"
        const val EXTRA_FIRE_AT_MILLIS = "fire_at_millis"
        const val EXTRA_REQUEST_CODE = "request_code"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_DEEP_LINK = "deep_link"
        const val EXTRA_ROUTE_ID = "route_id"
        const val EXTRA_JOURNEY_DATE = "journey_date"

        /**
         * Builds the unique work name for a reminder.
         * Format: "trip{tripId}type{ordinal}"
         */
        fun uniqueWorkName(tripId: Long, type: ReminderType): String {
            return "trip${tripId}type${type.ordinal}"
        }
    }
}