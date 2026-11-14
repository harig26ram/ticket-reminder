package com.ticketreminder.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Chart preparation times per the Dec-2025 Railway Board rule:
 *  - departures at/after 14:00 or before 05:00 → chart prepares 10 h before departure;
 *  - departures in [05:00, 14:00) → chart prepares the previous night at 20:00.
 */
fun chartTime(journeyDate: LocalDate, depTime: LocalTime): ZonedDateTime {
    val dep = journeyDate.atTime(depTime).atZone(IST)
    return if (depTime >= LocalTime.of(14, 0) || depTime < LocalTime.of(5, 0)) dep.minusHours(10)
    else journeyDate.minusDays(1).atTime(20, 0).atZone(IST)
}
