package com.ticketreminder.data

import androidx.room.withTransaction
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingStatus
import java.time.Instant
import java.time.LocalDate

/** Only user-reviewed fields reach Room. Existing alarms belong to the reminder flow. */
suspend fun AppDatabase.recordBooking(
    route: Route, date: LocalDate, status: BookingStatus, createdAt: Instant,
): Long = withTransaction {
    val dao = appDao()
    val routeId = if (route.id == 0L) {
        dao.upsertRoute(route)
    } else {
        check(dao.routeById(route.id) == route) { "Route changed during review" }
        route.id
    }
    val existing = dao.tripForRoute(routeId, date)
    if (existing != null) {
        check(dao.updateBookingStatus(existing.id, status) == 1)
        existing.id
    } else {
        dao.insertTrip(Trip(
            routeId = routeId, journeyDate = date, createdAt = createdAt, bookingStatus = status,
            arpState = AlertState.SKIPPED, bookingState = AlertState.SKIPPED,
            tatkalState = AlertState.SKIPPED, chartState = AlertState.SKIPPED,
        ))
    }
}
