package com.ticketreminder.ui.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ticketreminder.core.ReminderType
import com.ticketreminder.scheduling.Notifications

@Composable
internal fun ReminderToneOptions() {
    val context = LocalContext.current
    Column {
        TextButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { openReminderToneSettings(context, ReminderType.BOOKING) },
        ) {
            Text("Booking alert tone")
        }
        TextButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { openReminderToneSettings(context, ReminderType.TATKAL) },
        ) {
            Text("Tatkal alert tone")
        }
    }
}

private fun openReminderToneSettings(context: Context, type: ReminderType) {
    Notifications.createChannels(context)
    val manager = context.getSystemService(NotificationManager::class.java)
    val channelId = Notifications.channelFor(type)
    val importance = manager.getNotificationChannel(channelId)?.importance ?: NotificationManager.IMPORTANCE_NONE
    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        // Keep the full settings available when alerts need to be enabled first.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            manager.areNotificationsEnabled() &&
            importance >= NotificationManager.IMPORTANCE_DEFAULT
        ) {
            putStringArrayListExtra(Settings.EXTRA_CHANNEL_FILTER_LIST, arrayListOf(NotificationChannel.EDIT_SOUND))
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            })
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Notification settings are unavailable.", Toast.LENGTH_SHORT).show()
        }
    }
}
