package com.ticketreminder.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.room.withTransaction
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.toDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

internal fun Trip.stateFor(type: ReminderType): AlertState = when (type) {
    ReminderType.ARP -> arpState
    ReminderType.BOOKING -> bookingState
    ReminderType.TATKAL -> tatkalState
    ReminderType.CHART -> chartState
}

/**
 * Exact alarm scheduler with WorkManager fallback.
 *
 * Responsibilities:
 * - Schedule exact alarms (setExactAndAllowWhileIdle) when permission allows
 * - Fall back to WorkManager when canScheduleExactAlarms() == false
 * - Track degraded mode (isDegraded) when WorkManager fallback is in use
 * - Update Trip alert states in DB: PENDING → SCHEDULED when alarmed
 * - Cancel all alarms for a trip
 * - Re-schedule all pending trips on boot (via BootReceiver)
 *
 * Request code scheme: tripId * 10 + type.ordinal
 * WorkManager unique work name: "trip{tripId}type{ordinal}"
 */
class ExactAlarmScheduler(
    private val context: Context,
    private val appDao: AppDao,
    private val appDatabase: AppDatabase,
    private val permissionGate: PermissionGate,
    private val clock: Clock,
) {

    /** True when WorkManager fallback is in use (permission denied). */
    var isDegraded: Boolean = false
        private set

    private val alarmManager by lazy {
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }

    /** Save a dated journey once, even if its reminder setup is repeated. */
    suspend fun saveJourney(route: Route, date: LocalDate): Long = withContext(Dispatchers.IO) {
        val (tripId, reminders) = appDatabase.withTransaction {
            val saved = if (route.id == 0L) {
                route.copy(id = appDao.upsertRoute(route))
            } else {
                requireNotNull(appDao.routeById(route.id))
            }
            val alerts = ReminderEngine.compute(saved.toDraft(), date, clock)
            require(alerts.any { it.state == AlertState.PENDING })
            val existing = appDao.observeTrips().first().find { it.routeId == saved.id && it.journeyDate == date }
            val id = existing?.id ?: appDao.insertTrip(
                Trip(
                    routeId = saved.id,
                    journeyDate = date,
                    createdAt = clock.now.toInstant(),
                    tatkalState = if (saved.tatkalEnabled) AlertState.PENDING else AlertState.SKIPPED,
                ),
            )
            id to alerts.filterNot { existing?.stateFor(it.type) == AlertState.FIRED }
        }
        schedule(tripId, reminders)
        tripId
    }

    /**
     * Schedules reminders for a trip.
     *
     * For each reminder with state != SKIPPED:
     * - If canScheduleExact: register exact alarm via AlarmManager
     * - Else: enqueue WorkManager OneTimeWorkRequest
     * - Update DAO state PENDING → SCHEDULED for scheduled reminders
     * For SKIPPED reminders: cancel any existing alarm and update DAO state to SKIPPED
     */
    suspend fun schedule(tripId: Long, reminders: List<Reminder>) {
        isDegraded = false
        val canScheduleExact = permissionGate.canScheduleExact(context)

        for (reminder in reminders) {
            val requestCode = computeRequestCode(tripId, reminder.type)

            if (reminder.state == AlertState.SKIPPED) {
                // Cancel any existing alarm for this SKIPPED reminder
                cancelAlarmForReminder(tripId, reminder.type)
                // Update DB state to SKIPPED
                updateTripState(tripId, reminder.type, AlertState.SKIPPED)
                continue
            }

            val fireAtMillis = reminder.fireAt.toInstant().toEpochMilli()

            if (canScheduleExact) {
                scheduleExactAlarm(tripId, reminder, requestCode, fireAtMillis)
            } else {
                isDegraded = true
                scheduleWorkManagerFallback(tripId, reminder, requestCode, fireAtMillis)
            }

            // Update DB state to SCHEDULED
            updateTripState(tripId, reminder.type, AlertState.SCHEDULED)
        }
    }

    /**
     * Cancels the exact alarm and WorkManager work for a specific reminder type of a trip.
     */
    private fun cancelAlarmForReminder(tripId: Long, type: ReminderType) {
        val requestCode = computeRequestCode(tripId, type)
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(Notifications.EXTRA_TRIP_ID, tripId)
            putExtra(Notifications.EXTRA_REMINDER_TYPE, type.ordinal)
            putExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()

        // Also cancel snooze alarm if exists
        val snoozeRequestCode = requestCode + Notifications.SNOOZE_REQUEST_CODE_OFFSET
        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = Notifications.ACTION_SNOOZE
            putExtra(Notifications.EXTRA_TRIP_ID, tripId)
            putExtra(Notifications.EXTRA_REMINDER_TYPE, type.ordinal)
            putExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, requestCode)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode,
            snoozeIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        alarmManager.cancel(snoozePendingIntent)
        snoozePendingIntent.cancel()

        // Cancel WorkManager work
        WorkManager.getInstance(context).cancelUniqueWork(ReminderWorker.uniqueWorkName(tripId, type))
    }

    /**
     * Cancels all alarms (exact + WorkManager) for a trip.
     */
    suspend fun cancel(tripId: Long) {
        // Cancel exact alarms for all 4 reminder types
        for (type in ReminderType.values()) {
            val requestCode = computeRequestCode(tripId, type)
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra(Notifications.EXTRA_TRIP_ID, tripId)
                putExtra(Notifications.EXTRA_REMINDER_TYPE, type.ordinal)
                putExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, requestCode)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()

            // Also cancel snooze alarm if exists
            val snoozeRequestCode = requestCode + Notifications.SNOOZE_REQUEST_CODE_OFFSET
            val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = Notifications.ACTION_SNOOZE
                putExtra(Notifications.EXTRA_TRIP_ID, tripId)
                putExtra(Notifications.EXTRA_REMINDER_TYPE, type.ordinal)
                putExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, requestCode)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                snoozeRequestCode,
                snoozeIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            alarmManager.cancel(snoozePendingIntent)
            snoozePendingIntent.cancel()

            // Cancel WorkManager work
            WorkManager.getInstance(context).cancelUniqueWork(ReminderWorker.uniqueWorkName(tripId, type))
        }
    }

    /**
     * Re-schedules all pending trips on boot.
     *
     * Fetches trips with at least one non-SKIPPED alert via AppDao.pendingTrips(),
     * recomputes reminders via ReminderEngine with current clock, and schedules
     * non-SKIPPED reminders. SKIPPED past reminders stay silent.
     */
    suspend fun rescheduleAllPending() {
        isDegraded = false
        val pendingTrips = appDao.pendingTrips()

        for (trip in pendingTrips) {
            // Recompute reminders using current clock
            val route = appDao.routeById(trip.routeId)?.toDraft() ?: continue
            val reminders = ReminderEngine.compute(
                route = route,
                journeyDate = trip.journeyDate,
                clock = clock,
            )

            schedule(trip.id, reminders.filterNot { trip.stateFor(it.type) == AlertState.FIRED })
        }
    }

    /**
     * Computes the request code for a trip + reminder type.
     * Scheme: tripId * 10 + type.ordinal
     */
    private fun computeRequestCode(tripId: Long, type: ReminderType): Int {
        return (tripId * 10 + type.ordinal).toInt()
    }

    /**
     * Schedules an exact alarm via AlarmManager.setExactAndAllowWhileIdle.
     */
    private fun scheduleExactAlarm(
        tripId: Long,
        reminder: Reminder,
        requestCode: Int,
        fireAtMillis: Long,
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(Notifications.EXTRA_TRIP_ID, tripId)
            putExtra(Notifications.EXTRA_REMINDER_TYPE, reminder.type.ordinal)
            putExtra(AlarmReceiver.EXTRA_FIRE_AT_MILLIS, fireAtMillis)
            putExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, requestCode)
            putExtra(AlarmReceiver.EXTRA_TITLE, reminder.title)
            putExtra(AlarmReceiver.EXTRA_BODY, reminder.body)
            putExtra(AlarmReceiver.EXTRA_DEEP_LINK, reminder.deepLink)
            putExtra(AlarmReceiver.EXTRA_ROUTE_ID, reminder.routeId)
            putExtra(AlarmReceiver.EXTRA_JOURNEY_DATE, reminder.journeyDate.toString())
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                fireAtMillis,
                pendingIntent
            )
        } else {
            // Pre-M fallback (should not happen with minSdk 26)
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, fireAtMillis, pendingIntent)
        }
    }

    /**
     * Schedules a WorkManager fallback when exact alarms are not available.
     */
    private fun scheduleWorkManagerFallback(
        tripId: Long,
        reminder: Reminder,
        requestCode: Int,
        fireAtMillis: Long,
    ) {
        val now = clock.now.toInstant().toEpochMilli()
        val initialDelayMillis = maxOf(0, fireAtMillis - now)

        val workRequest = OneTimeWorkRequest.Builder(ReminderWorker::class.java)
            .setInitialDelay(initialDelayMillis, java.util.concurrent.TimeUnit.MILLISECONDS)
            .setInputData(androidx.work.Data.Builder()
                .putLong(ReminderWorker.EXTRA_TRIP_ID, tripId)
                .putInt(ReminderWorker.EXTRA_REMINDER_TYPE, reminder.type.ordinal)
                .putLong(ReminderWorker.EXTRA_FIRE_AT_MILLIS, fireAtMillis)
                .putInt(ReminderWorker.EXTRA_REQUEST_CODE, requestCode)
                .putString(ReminderWorker.EXTRA_TITLE, reminder.title)
                .putString(ReminderWorker.EXTRA_BODY, reminder.body)
                .putString(ReminderWorker.EXTRA_DEEP_LINK, reminder.deepLink)
                .putLong(ReminderWorker.EXTRA_ROUTE_ID, reminder.routeId)
                .putString(ReminderWorker.EXTRA_JOURNEY_DATE, reminder.journeyDate.toString())
                .build())
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            ReminderWorker.uniqueWorkName(tripId, reminder.type),
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    /**
     * Updates the trip's alert state for a specific reminder type.
     */
    private suspend fun updateTripState(tripId: Long, type: ReminderType, state: AlertState) {
        appDatabase.withTransaction {
            val trip = appDao.observeTrip(tripId).first() ?: return@withTransaction
            val updatedTrip = when (type) {
                ReminderType.ARP -> trip.copy(arpState = state)
                ReminderType.BOOKING -> trip.copy(bookingState = state)
                ReminderType.TATKAL -> trip.copy(tatkalState = state)
                ReminderType.CHART -> trip.copy(chartState = state)
            }
            appDao.upsertTrip(updatedTrip)
        }
    }
}
