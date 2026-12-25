package com.ticketreminder.ui.reminders

import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.scheduling.stateFor
import com.ticketreminder.ui.toDraft
import java.time.ZonedDateTime

internal data class AgendaEntry(
    val route: Route,
    val trip: Trip,
    val type: ReminderType,
    val at: ZonedDateTime,
    val state: AlertState,
)

/** Match the booking widget's upcoming alerts, retaining the stored alarm state. */
internal fun reminderAgenda(routes: List<Route>, trips: List<Trip>, now: ZonedDateTime): List<AgendaEntry> {
    val nowInIndia = now.withZoneSameInstant(IST)
    val clock = object : Clock { override val now = nowInIndia }
    val byId = routes.associateBy { it.id }
    return buildList {
        for (trip in trips) {
            if (trip.journeyDate.isBefore(nowInIndia.toLocalDate())) continue
            val route = byId[trip.routeId] ?: continue
            for (reminder in ReminderEngine.compute(route.toDraft(), trip.journeyDate, clock)) {
                if (reminder.state == AlertState.SKIPPED) continue
                val state = trip.stateFor(reminder.type)
                if (state != AlertState.PENDING && state != AlertState.SCHEDULED) continue
                add(AgendaEntry(route, trip, reminder.type, reminder.fireAt, state))
            }
        }
    }.sortedBy { it.at }
}
