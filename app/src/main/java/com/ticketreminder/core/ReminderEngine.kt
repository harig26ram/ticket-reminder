package com.ticketreminder.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Computes the four booking-window reminders for one journey, all in IST:
 *  - ARP:     D-61 @09:00 — "booking opens tomorrow" (booking opens D-60 @08:00,
 *             60 days before journey excluding the journey date)
 *  - BOOKING: D-60 @07:55 — five minutes before the ARP window opens
 *  - TATKAL:  D-1  @09:00 (AC) / @10:00 (non-AC) — one hour before Tatkal opens;
 *             only when [RouteDraft.tatkalEnabled]
 *  - CHART:   per [chartTime] (Dec-2025 Railway Board rule)
 *
 * Reminders whose [Reminder.fireAt] is already past the injected clock are
 * returned with [AlertState.SKIPPED] so callers never fire them late.
 */
object ReminderEngine {

    private val linkDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val timeLabelFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun compute(
        route: RouteDraft,
        journeyDate: LocalDate,
        clock: Clock,
        chartRule: ChartRuleVersion = ChartRuleVersion.DEC_2025,
    ): List<Reminder> {
        val now = clock.now
        val dateText = journeyDate.format(linkDateFormatter)
        val deepLink =
            "https://www.irctc.co.in/nget/train-search?trainNumber=${route.trainNumber}&journeyDate=$dateText"

        fun reminder(type: ReminderType, fireAt: ZonedDateTime, title: String, body: String) = Reminder(
            type = type,
            fireAt = fireAt,
            title = title,
            body = body,
            deepLink = deepLink,
            routeId = route.routeId,
            journeyDate = journeyDate,
            state = if (fireAt < now) AlertState.SKIPPED else AlertState.PENDING,
        )

        val train = "${route.name} (${route.trainNumber})"
        val chartAt = chartTime(journeyDate, route.departureTime)

        return buildList {
            add(
                reminder(
                    ReminderType.ARP,
                    ZonedDateTime.of(journeyDate.minusDays(61), LocalTime.of(9, 0), IST),
                    "Booking opens tomorrow",
                    "Tickets for $train on $dateText open at 8:00 AM",
                ),
            )
            add(
                reminder(
                    ReminderType.BOOKING,
                    ZonedDateTime.of(journeyDate.minusDays(60), LocalTime.of(7, 55), IST),
                    "Booking opens in 5 min",
                    "Booking for $train on $dateText opens at 8:00 AM IST. Tap to open IRCTC.",
                ),
            )
            if (route.tatkalEnabled) {
                val ac = route.travelClass.isAc
                add(
                    reminder(
                        ReminderType.TATKAL,
                        ZonedDateTime.of(
                            journeyDate.minusDays(1),
                            if (ac) LocalTime.of(9, 0) else LocalTime.of(10, 0),
                            IST,
                        ),
                        "Tatkal opens in 1 hour",
                        "Tatkal for $train ${route.travelClass.code} opens at ${if (ac) "10:00 AM" else "11:00 AM"}",
                    ),
                )
            }
            add(
                reminder(
                    ReminderType.CHART,
                    chartAt,
                    "Chart prepares soon",
                    "Final chart for $train at ${chartAt.format(timeLabelFormatter)} — last chance for WL",
                ),
            )
        }
    }
}
