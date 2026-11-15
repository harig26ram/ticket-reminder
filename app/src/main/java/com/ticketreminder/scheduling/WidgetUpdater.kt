package com.ticketreminder.scheduling

import android.content.Context
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.toDraft
import com.ticketreminder.widget.BookingWidget
import com.ticketreminder.widget.BookingWidgetReceiver
import com.ticketreminder.widget.WidgetState
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Updates the Glance app widget with the next upcoming reminder across all trips.
 *
 * Computes next reminder across all trips (states PENDING/SCHEDULED only, min fireAt,
 * via engine recompute + DB states), pushes BookingWidget with that state;
 * no trips → "No trips yet".
 */
object WidgetUpdater {

    /**
     * Updates the widget with the current next reminder state.
     * Called from AlarmReceiver, ReminderWorker, and on app startup.
     */
    fun update(context: Context) {
        val container = AppContainer(context)
        val dao = container.database.appDao()
        val clock = container.clock

        // Fetch all trips synchronously for the widget update
        // We use runBlocking since this is called from broadcast receivers/workers
        kotlinx.coroutines.runBlocking {
            val trips = dao.observeTrips().first()
            val widgetState = BookingWidget.computeWidgetState(trips, dao, clock)

            // Update all widget instances
            BookingWidgetReceiver.update(context)
        }
    }

    /**
     * @deprecated Use [BookingWidget.computeWidgetState] directly.
     * Pure function to compute the widget state from trips.
     * Extracted for testability.
     *
     * @param trips List of all trips
     * @param dao AppDao to fetch routes
     * @param clock Clock for current time
     * @return WidgetState representing what to show
     */
    @Deprecated("Use BookingWidget.computeWidgetState instead", ReplaceWith("BookingWidget.computeWidgetState(trips, dao, clock)"))
    fun computeWidgetState(
        trips: List<Trip>,
        dao: com.ticketreminder.data.AppDao,
        clock: Clock,
    ): WidgetState {
        return BookingWidget.computeWidgetState(trips, dao, clock)
    }

    private fun formatCountdown(fireAt: ZonedDateTime, now: ZonedDateTime): String {
        if (fireAt <= now) return "now"
        val diffMillis = fireAt.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
        val days = TimeUnit.MILLISECONDS.toDays(diffMillis)
        val hours = TimeUnit.MILLISECONDS.toHours(diffMillis) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMillis) % 60

        return buildString {
            if (days > 0) append("$days d ")
            if (hours > 0 || days > 0) append("${hours}h ")
            append("${minutes}m")
        }
    }
}