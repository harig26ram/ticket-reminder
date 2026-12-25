package com.ticketreminder.scheduling

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.Reminder

/**
 * Notification channel IDs and builder utilities.
 *
 * Four channels per spec §7:
 * - booking_critical: HIGH priority, sound + vibrate
 * - tatkal_critical: HIGH priority, sound + vibrate
 * - chart_info: DEFAULT priority, silent
 * - arp_info: DEFAULT priority, silent
 */
object Notifications {

    // Channel IDs
    const val CHANNEL_BOOKING_CRITICAL = "booking_critical"
    const val CHANNEL_TATKAL_CRITICAL = "tatkal_critical"
    const val CHANNEL_CHART_INFO = "chart_info"
    const val CHANNEL_ARP_INFO = "arp_info"

    // Action IDs for notification buttons
    const val ACTION_SNOOZE = "snooze"
    const val ACTION_DISMISS = "dismiss"

    // Request code offset for snooze to avoid collision with original alarm
    const val SNOOZE_REQUEST_CODE_OFFSET = 100_000

    /**
     * Creates all notification channels. Safe to call multiple times.
     */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // booking_critical — HIGH, sound + vibrate
        if (manager.getNotificationChannel(CHANNEL_BOOKING_CRITICAL) == null) {
            val channel = NotificationChannel(
                CHANNEL_BOOKING_CRITICAL,
                "Booking Critical",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent booking window alerts (ARP, Booking opens)"
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }

        // tatkal_critical — HIGH, sound + vibrate
        if (manager.getNotificationChannel(CHANNEL_TATKAL_CRITICAL) == null) {
            val channel = NotificationChannel(
                CHANNEL_TATKAL_CRITICAL,
                "Tatkal Critical",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent Tatkal window alerts"
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }

        // chart_info — DEFAULT, silent
        if (manager.getNotificationChannel(CHANNEL_CHART_INFO) == null) {
            val channel = NotificationChannel(
                CHANNEL_CHART_INFO,
                "Chart Info",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Chart preparation reminders (silent)"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }

        // arp_info — DEFAULT, silent
        if (manager.getNotificationChannel(CHANNEL_ARP_INFO) == null) {
            val channel = NotificationChannel(
                CHANNEL_ARP_INFO,
                "ARP Info",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Advance Reservation Period reminders (silent)"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * Returns the channel ID for a given reminder type.
     */
    fun channelFor(type: ReminderType): String = when (type) {
        ReminderType.ARP -> CHANNEL_ARP_INFO
        ReminderType.BOOKING -> CHANNEL_BOOKING_CRITICAL
        ReminderType.TATKAL -> CHANNEL_TATKAL_CRITICAL
        ReminderType.CHART -> CHANNEL_CHART_INFO
    }

    /**
     * Builds a notification for the given reminder.
     *
     * Tap action: opens the deep-link URL in a browser (web fallback; app deep-link added later).
     * Snooze action: re-schedules the reminder for +5 minutes via AlarmReceiver.
     * Dismiss action: clears the delivered notification.
     */
    fun buildNotification(
        context: Context,
        reminder: Reminder,
        tripId: Long,
        originalRequestCode: Int,
    ): Notification {
        val channelId = channelFor(reminder.type)

        // Tap -> deep-link to IRCTC train search (web fallback)
        val tapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(reminder.deepLink)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            context,
            originalRequestCode,
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Snooze -> re-schedule +5 min via AlarmReceiver with offset request code
        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(EXTRA_TRIP_ID, tripId)
            putExtra(EXTRA_REMINDER_TYPE, reminder.type.ordinal)
            putExtra(EXTRA_ORIGINAL_REQUEST_CODE, originalRequestCode)
            putExtra(AlarmReceiver.EXTRA_FIRE_AT_MILLIS, reminder.fireAt.toInstant().toEpochMilli())
            putExtra(AlarmReceiver.EXTRA_TITLE, reminder.title)
            putExtra(AlarmReceiver.EXTRA_BODY, reminder.body)
            putExtra(AlarmReceiver.EXTRA_DEEP_LINK, reminder.deepLink)
            putExtra(AlarmReceiver.EXTRA_ROUTE_ID, reminder.routeId)
            putExtra(AlarmReceiver.EXTRA_JOURNEY_DATE, reminder.journeyDate.toString())
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            originalRequestCode + SNOOZE_REQUEST_CODE_OFFSET,
            snoozeIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Delivery has already recorded FIRED. Dismissing only clears the notification.
        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DISMISS
            putExtra(EXTRA_TRIP_ID, tripId)
            putExtra(EXTRA_REMINDER_TYPE, reminder.type.ordinal)
            putExtra(EXTRA_ORIGINAL_REQUEST_CODE, originalRequestCode)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            originalRequestCode + SNOOZE_REQUEST_CODE_OFFSET + 1,
            dismissIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info) // Placeholder; Task 8 provides real icon
            .setContentTitle(reminder.title)
            .setContentText(reminder.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.body))
            .setContentIntent(tapPendingIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_media_play, "Snooze 5 min", snoozePendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissPendingIntent)
            .setPriority(when (reminder.type) {
                ReminderType.BOOKING, ReminderType.TATKAL -> NotificationCompat.PRIORITY_HIGH
                else -> NotificationCompat.PRIORITY_DEFAULT
            })
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
    }

    // Extras for AlarmReceiver intent
    const val EXTRA_TRIP_ID = "trip_id"
    const val EXTRA_REMINDER_TYPE = "reminder_type"
    const val EXTRA_ORIGINAL_REQUEST_CODE = "original_request_code"
}
