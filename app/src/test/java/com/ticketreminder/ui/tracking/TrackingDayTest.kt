package com.ticketreminder.ui.tracking

import com.ticketreminder.core.fixedClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackingDayTest {
    @Test fun trackingDayChangesAtIndianMidnight() {
        val before = fixedClock("2026-12-23", "18:29", ZoneOffset.UTC)
        val after = fixedClock("2026-12-23", "18:30", ZoneOffset.UTC)
        assertEquals(LocalDate.of(2026, 12, 23), before.trackingDay())
        assertEquals(LocalDate.of(2026, 12, 24), after.trackingDay())
    }

    @Test fun parsesBothStartDateFormatsWithoutChangingAnOvernightRunDate() {
        val departure = LocalDate.of(2026, 12, 29)
        assertEquals(departure, parseTrainStartDate("29/12/2026"))
        assertEquals(departure, parseTrainStartDate("2026-12-29"))
        assertNull(parseTrainStartDate("31/02/2026"))
    }

    @Test fun weeklyDepartureDatesSkipOtherWeekdaysAndFutureDepartures() {
        val today = LocalDate.of(2026, 12, 23)
        val tuesdays = setOf(DayOfWeek.TUESDAY)
        val month = YearMonth.from(today)
        assertEquals(
            listOf(22, 15, 8, 1).map(month::atDay),
            scheduledStartDates(month, today, tuesdays),
        )
        assertEquals(emptyList<LocalDate>(), scheduledStartDates(month.plusMonths(1), today, tuesdays))
    }
}
