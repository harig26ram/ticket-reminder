package com.ticketreminder.ui.reminders

import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.core.IST
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderAgendaTest {
    private val route = Route(
        id = 4, name = "Test Express", trainNumber = "20602",
        fromStationCode = "BDNK", toStationCode = "MAS",
        departureTime = LocalTime.of(7, 30), arrivalTime = LocalTime.of(16, 0),
        travelClass = TravelClass.SLEEPER, createdAt = Instant.EPOCH,
    )
    private val trip = Trip(
        id = 8, routeId = route.id, journeyDate = LocalDate.of(2027, 3, 2), createdAt = Instant.EPOCH,
        arpState = AlertState.SCHEDULED, bookingState = AlertState.SCHEDULED,
        tatkalState = AlertState.SCHEDULED, chartState = AlertState.SCHEDULED,
    )
    private val now = ZonedDateTime.parse("2026-12-31T03:30:00Z")

    @Test fun calendarUsesAlarmDatesInIndiaAcrossYearBoundary() {
        val entries = reminderAgenda(listOf(route), listOf(trip), now)
        assertEquals(
            listOf(
                ReminderType.ARP to "2026-12-31T09:00",
                ReminderType.BOOKING to "2027-01-01T07:55",
                ReminderType.TATKAL to "2027-03-01T10:00",
                ReminderType.CHART to "2027-03-01T20:00",
            ),
            entries.map { it.type to it.at.toLocalDateTime().toString() },
        )
        assertTrue(entries.all { it.at.zone == IST && it.trip == trip && it.route == route })
    }

    @Test fun pastFiredAndSkippedAlertsDisappearWhilePendingAlertsKeepTheirState() {
        val mixed = trip.copy(
            bookingState = AlertState.FIRED, tatkalState = AlertState.SKIPPED,
            chartState = AlertState.PENDING, bookingStatus = BookingStatus.CONFIRMED,
        )
        val entry = reminderAgenda(listOf(route), listOf(mixed), now.plusSeconds(1)).single()
        assertEquals(ReminderType.CHART, entry.type)
        assertEquals(AlertState.PENDING, entry.state)
    }

    @Test fun manualBookingsOrMissingRoutesDoNotCreateGhostAlarms() {
        val manual = trip.copy(
            arpState = AlertState.SKIPPED, bookingState = AlertState.SKIPPED,
            tatkalState = AlertState.SKIPPED, chartState = AlertState.SKIPPED,
        )
        assertTrue(reminderAgenda(listOf(route), listOf(manual, trip.copy(routeId = 99)), now).isEmpty())
        assertTrue(reminderAgenda(listOf(route), listOf(trip), now.plusYears(1)).isEmpty())
    }

    @Test fun sameDayAlertsAreInterleavedByTimeAcrossTrainsAndKeepBothCharts() {
        val ac = route.copy(id = 3, travelClass = TravelClass.TWO_TIER)
        val other = trip.copy(id = 9, routeId = ac.id)
        val entries = reminderAgenda(listOf(route, ac), listOf(trip, other), now.plusMonths(1))
        assertEquals(listOf(9, 10, 20, 20), entries.map { it.at.hour })
        assertEquals(listOf(other.id, trip.id), entries.take(2).map { it.trip.id })
        assertEquals(setOf(other.id, trip.id), entries.takeLast(2).map { it.trip.id }.toSet())
        assertTrue(entries.all { it.state == AlertState.SCHEDULED })
    }

    @Test fun disablingTatkalOmitsTheAlertEvenWhenTheTripHasAnOldState() {
        val entries = reminderAgenda(listOf(route.copy(tatkalEnabled = false)), listOf(trip), now.plusMonths(1))
        assertEquals(ReminderType.CHART, entries.single().type)
    }
}
