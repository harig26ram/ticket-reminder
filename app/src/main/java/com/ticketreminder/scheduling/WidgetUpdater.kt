package com.ticketreminder.scheduling

import android.content.Context
import com.ticketreminder.widget.BookingWidgetReceiver

/** Request a refresh. Glance reads the journeys once when rendering the widget. */
object WidgetUpdater {
    fun update(context: Context) = BookingWidgetReceiver.update(context)
}
