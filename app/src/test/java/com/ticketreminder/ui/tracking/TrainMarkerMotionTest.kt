package com.ticketreminder.ui.tracking

import com.ticketreminder.tracking.RadarTrain
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.geojson.Point

class TrainMarkerMotionTest {
    private val observed = Instant.parse("2026-12-29T12:00:00Z")
    private val first = RadarTrain(
        "12841", LocalDate.parse("2026-12-29"), 22.0, 88.0, 90.0,
        null, true, null, null, null, observed,
    )

    @Test
    fun `animate only consecutive fresh reports for the same running train`() {
        val next = first.copy(latitude = 22.1, observed = observed.plusSeconds(300))
        assertTrue(first.canAnimateTo(next))
        assertFalse(next.canAnimateTo(first))
        assertFalse(first.canAnimateTo(next.copy(observed = null)))
        assertFalse(first.canAnimateTo(next.copy(observed = observed.plusSeconds(1_000))))
        assertFalse(first.canAnimateTo(next.copy(live = false)))
        assertFalse(first.canAnimateTo(next.copy(originDate = first.originDate.plusDays(1))))
        assertFalse(first.canAnimateTo(next.copy(latitude = first.latitude)))
    }

    @Test
    fun `marker transition interpolates both coordinates and stops on the new report`() {
        val start = Point.fromLngLat(88.0, 22.0)
        val end = Point.fromLngLat(89.0, 23.0)

        assertEquals(start, interpolateTrainPoint(start, end, 0f))
        assertEquals(Point.fromLngLat(88.5, 22.5), interpolateTrainPoint(start, end, .5f))
        assertEquals(end, interpolateTrainPoint(start, end, 1f))
    }
}
