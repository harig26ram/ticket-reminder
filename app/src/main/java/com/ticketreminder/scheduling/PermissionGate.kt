package com.ticketreminder.scheduling

import android.app.AlarmManager
import android.content.Context
import android.os.Build

/**
 * Gate for the SCHEDULE_EXACT_ALARM permission.
 *
 * On Android 12 (API 31) and above, exact alarms require the special
 * [SCHEDULE_EXACT_ALARM] permission which is granted by default for apps
 * targeting API 31+ but can be revoked by the user. On API 26-30, exact
 * alarms work without this permission check. This interface encapsulates the
 * version-guarded check so callers don't need to scatter `if (Build.VERSION.SDK_INT >= 31)`.
 */
interface PermissionGate {

    /**
     * Returns true if the app can schedule exact alarms at this moment.
     *
     * - API 26-30: always true (no special permission gate).
     * - API 31+: delegates to [AlarmManager.canScheduleExactAlarms()].
     */
    fun canScheduleExact(context: Context): Boolean

    companion object {
        /** Default implementation that checks the system permission. */
        val DEFAULT: PermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    return true
                }
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                return alarmManager.canScheduleExactAlarms()
            }
        }
    }
}