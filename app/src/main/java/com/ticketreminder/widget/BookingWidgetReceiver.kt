package com.ticketreminder.widget

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * GlanceAppWidgetReceiver for the BookingWidget.
 */
class BookingWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget = BookingWidget()

    companion object {
        /**
         * Updates all instances of the widget.
         * Called from AlarmReceiver, ReminderWorker, and WidgetUpdater.
         * Sends a broadcast to trigger the standard AppWidget update flow.
         */
        fun update(context: Context) {
            val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
            val componentName = android.content.ComponentName(context, BookingWidgetReceiver::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            if (appWidgetIds.isNotEmpty()) {
                val intent = Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                intent.component = componentName
                intent.putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds)
                context.sendBroadcast(intent)
            }
        }
    }
}
