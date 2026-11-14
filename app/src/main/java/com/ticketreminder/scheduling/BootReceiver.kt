package com.ticketreminder.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.Trip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver that handles BOOT_COMPLETED and re-schedules all pending alarms.
 *
 * Uses goAsync() to get a longer window for the async work. Fetches all trips
 * with at least one non-SKIPPED alert via AppDao.pendingTrips(), recomputes
 * reminders via ReminderEngine with the current clock, and re-schedules any
 * PENDING reminders via ExactAlarmScheduler.
 *
 * SKIPPED reminders stay silent (never fired late).
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }

        // goAsync() gives us ~10 seconds to complete the work
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = AppContainer(context.applicationContext)
                val scheduler = ExactAlarmScheduler(
                    context = context.applicationContext,
                    appDao = container.database.appDao(),
                    appDatabase = container.database,
                    permissionGate = PermissionGate.DEFAULT,
                    clock = container.clock,
                )

                // rescheduleAllPending does the heavy lifting:
                // - fetches pending trips
                // - recomputes reminders via ReminderEngine
                // - schedules non-SKIPPED ones
                scheduler.rescheduleAllPending()
            } finally {
                pendingResult.finish()
            }
        }
    }
}