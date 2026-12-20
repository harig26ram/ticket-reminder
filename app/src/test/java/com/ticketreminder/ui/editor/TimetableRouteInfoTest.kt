package com.ticketreminder.ui.editor

import com.ticketreminder.data.Stop
import com.ticketreminder.data.TrainSchedule
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TimetableRouteInfoTest {

    private fun stop(
        code: String,
        name: String = code,
        arr: LocalTime? = null,
        dep: LocalTime? = null,
        dayOffset: Int = 0,
        platform: String? = null,
    ) = Stop(code, name, arr, dep, dayOffset, 0, platform)

    @Test
    fun derivesOriginAndDestinationWithSameDayArrival() {
        val info = TrainSchedule(
            trainNumber = "12009",
            stops = listOf(
                stop("CBE", "Coimbatore", dep = LocalTime.of(6, 15), platform = "1"),
                stop("MAS", "MGR Chennai Central", arr = LocalTime.of(13, 45), platform = "3"),
            ),
        ).toTimetableRouteInfo()

        assertNotNull(info)
        assertEquals("CBE", info!!.fromCode)
        assertEquals("MAS", info.toCode)
        assertEquals(LocalTime.of(6, 15), info.departureTime)
        assertEquals(LocalTime.of(13, 45), info.arrivalTime)
        assertEquals(0, info.arrivalDayOffset)
        assertEquals("1", info.departurePlatform)
        assertEquals("3", info.arrivalPlatform)
        assertEquals(450, info.durationMinutes)
    }

    @Test
    fun keepsOvernightArrivalFromFeedDayOffset() {
        val info = TrainSchedule(
            trainNumber = "12951",
            stops = listOf(
                stop("MMCT", "Mumbai Central", dep = LocalTime.of(17, 0)),
                stop("NDLS", "New Delhi", arr = LocalTime.of(8, 30), dayOffset = 1),
            ),
        ).toTimetableRouteInfo()

        assertNotNull(info)
        assertEquals(LocalTime.of(17, 0), info!!.departureTime)
        assertEquals(LocalTime.of(8, 30), info.arrivalTime)
        assertEquals(1, info.arrivalDayOffset)
        assertEquals(930, info.durationMinutes)
    }

    @Test
    fun infersOvernightWhenFeedDayOffsetIsZero() {
        val info = TrainSchedule(
            trainNumber = "12345",
            stops = listOf(
                stop("A", dep = LocalTime.of(23, 50)),
                stop("B", arr = LocalTime.of(0, 20), dayOffset = 0),
            ),
        ).toTimetableRouteInfo()

        assertNotNull(info)
        assertEquals(1, info!!.arrivalDayOffset)
        assertEquals(30, info.durationMinutes)
    }

    @Test
    fun fallsBackToArrivalAndDepartureAtEnds() {
        val info = TrainSchedule(
            trainNumber = "10001",
            stops = listOf(
                stop("A", arr = LocalTime.of(5, 0)),
                stop("B", dep = LocalTime.of(9, 30)),
            ),
        ).toTimetableRouteInfo()

        assertNotNull(info)
        assertEquals(LocalTime.of(5, 0), info!!.departureTime)
        assertEquals(LocalTime.of(9, 30), info.arrivalTime)
        assertEquals(0, info.arrivalDayOffset)
    }

    @Test
    fun rejectsSchedulesWithoutUsableStops() {
        assertNull(TrainSchedule("1", emptyList()).toTimetableRouteInfo())
        assertNull(
            TrainSchedule(
                "1",
                listOf(stop("A", dep = LocalTime.of(5, 0))),
            ).toTimetableRouteInfo(),
        )
        assertNull(
            TrainSchedule(
                "1",
                listOf(stop("A"), stop("B")),
            ).toTimetableRouteInfo(),
        )
        assertNull(
            TrainSchedule(
                "1",
                listOf(
                    stop("", dep = LocalTime.of(5, 0)),
                    stop("B", arr = LocalTime.of(7, 0)),
                ),
            ).toTimetableRouteInfo(),
        )
    }

    @Test
    fun formatsDurations() {
        assertEquals("0m", formatTimetableDuration(0))
        assertEquals("45m", formatTimetableDuration(45))
        assertEquals("2h", formatTimetableDuration(120))
        assertEquals("15h 30m", formatTimetableDuration(930))
        assertEquals("1d 02h", formatTimetableDuration(1560))
    }
}
