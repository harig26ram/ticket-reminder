package com.ticketreminder.ui.editor

import com.ticketreminder.data.TrainSchedule
import java.time.LocalTime

/**
 * Journey details derived from a train's full timetable.
 *
 * [arrivalDayOffset] is relative to the departure day (0 = same day, 1 = next
 * day, ...). Indian Railways timetables routinely arrive after midnight, so
 * the editor treats the timetable as authoritative instead of rejecting
 * arrivals earlier than departures.
 */
data class TimetableRouteInfo(
    val fromCode: String,
    val fromName: String,
    val toCode: String,
    val toName: String,
    val departureTime: LocalTime,
    val arrivalTime: LocalTime,
    val arrivalDayOffset: Int,
    val departurePlatform: String? = null,
    val arrivalPlatform: String? = null,
) {
    val durationMinutes: Int
        get() = (arrivalDayOffset * 1440 +
            arrivalTime.toSecondOfDay() / 60 -
            departureTime.toSecondOfDay() / 60).coerceAtLeast(0)
}

/**
 * Converts a fetched [TrainSchedule] into the read-only values shown by the
 * route editor. Uses the first stop's departure and last stop's arrival,
 * falling back to arrival/departure respectively when a feed omits one end.
 * Returns null for schedules with fewer than two stops or no usable times.
 */
fun TrainSchedule.toTimetableRouteInfo(): TimetableRouteInfo? {
    if (stops.size < 2) return null
    val origin = stops.first()
    val destination = stops.last()

    val departure = origin.dep ?: origin.arr ?: return null
    val arrival = destination.arr ?: destination.dep ?: return null
    if (origin.code.isBlank() || destination.code.isBlank()) return null

    val feedDayDelta = (destination.dayOffset - origin.dayOffset).coerceAtLeast(0)
    // Some feeds omit a day increment on overnight arrivals; infer +1 day when
    // the arrival clock time is not after the departure clock time.
    val arrivalDayOffset = if (feedDayDelta == 0 && arrival <= departure) 1 else feedDayDelta

    return TimetableRouteInfo(
        fromCode = origin.code.trim(),
        fromName = origin.name.trim().ifBlank { origin.code.trim() },
        toCode = destination.code.trim(),
        toName = destination.name.trim().ifBlank { destination.code.trim() },
        departureTime = departure,
        arrivalTime = arrival,
        arrivalDayOffset = arrivalDayOffset,
        departurePlatform = origin.platform?.trim()?.takeIf { it.isNotBlank() },
        arrivalPlatform = destination.platform?.trim()?.takeIf { it.isNotBlank() },
    )
}

/** Short human duration for the timetable footer, e.g. "15h 30m" or "1d 04h". */
fun formatTimetableDuration(totalMinutes: Int): String {
    val minutes = totalMinutes.coerceAtLeast(0)
    val days = minutes / 1440
    val hours = (minutes % 1440) / 60
    val mins = minutes % 60
    return when {
        days > 0 -> "${days}d %02dh".format(hours)
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}
