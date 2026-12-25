package com.ticketreminder.scheduling

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppContainer
import com.ticketreminder.widget.BookingWidgetReceiver
import kotlinx.coroutines.flow.first

/** Shared delivery path for exact alarms and the WorkManager fallback. */
object NotificationDispatcher {

    suspend fun dispatch(
        context: Context,
        container: AppContainer,
        reminder: Reminder,
        tripId: Long,
        requestCode: Int,
    ) {
        Notifications.createChannels(context)
        // Serialize the state check and delivery so a leftover fallback cannot post twice.
        val updated = container.database.withTransaction {
            val dao = container.database.appDao()
            val trip = dao.observeTrip(tripId).first() ?: return@withTransaction false
            when (trip.stateFor(reminder.type)) {
                AlertState.FIRED, AlertState.SKIPPED -> return@withTransaction false
                AlertState.PENDING, AlertState.SCHEDULED -> Unit
            }

            val state = if (post(context, reminder, tripId, requestCode)) {
                AlertState.FIRED
            } else {
                AlertState.SKIPPED
            }
            val updatedTrip = when (reminder.type) {
                ReminderType.ARP -> trip.copy(arpState = state)
                ReminderType.BOOKING -> trip.copy(bookingState = state)
                ReminderType.TATKAL -> trip.copy(tatkalState = state)
                ReminderType.CHART -> trip.copy(chartState = state)
            }
            dao.upsertTrip(updatedTrip)
            true
        }
        if (updated) BookingWidgetReceiver.update(context)
    }

    private fun post(context: Context, reminder: Reminder, tripId: Long, requestCode: Int): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false

        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(Notifications.channelFor(reminder.type)) ?: return false
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false

        return try {
            manager.notify(requestCode, Notifications.buildNotification(context, reminder, tripId, requestCode))
            true
        } catch (_: SecurityException) {
            // Permission can be revoked after the check above.
            false
        }
    }

    suspend fun handleSnooze(
        context: Context,
        container: AppContainer,
        reminder: Reminder,
        tripId: Long,
        requestCode: Int,
    ) {
        val trip = container.database.appDao().observeTrip(tripId).first()
        if (trip?.stateFor(reminder.type) == AlertState.FIRED) {
            val snoozed = reminder.copy(
                fireAt = container.clock.now.plusMinutes(5),
                title = "Snoozed: ${reminder.type.name}",
                state = AlertState.PENDING,
            )
            container.exactAlarmScheduler.schedule(tripId, listOf(snoozed))
            BookingWidgetReceiver.update(context)
        }
        NotificationManagerCompat.from(context).cancel(requestCode)
    }
}
