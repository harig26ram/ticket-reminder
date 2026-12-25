package com.ticketreminder.scheduling

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ticketreminder.data.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restore pending alarms after reboot or after the user allows exact alarms.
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
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            return
        }

        // goAsync() gives us ~10 seconds to complete the work
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = AppContainer(context.applicationContext)
                container.exactAlarmScheduler.rescheduleAllPending()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
