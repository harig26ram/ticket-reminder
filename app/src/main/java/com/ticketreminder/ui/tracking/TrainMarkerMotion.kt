package com.ticketreminder.ui.tracking

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import com.ticketreminder.tracking.RadarTrain
import java.time.Duration
import java.time.Instant
import org.maplibre.geojson.Point

private val maxReportGap = Duration.ofMinutes(15)

internal fun isNewNearbyReport(previous: Instant, next: Instant): Boolean =
    next > previous && Duration.between(previous, next) <= maxReportGap

internal fun RadarTrain.canAnimateTo(next: RadarTrain): Boolean {
    val previousTime = observed ?: return false
    val nextTime = next.observed ?: return false
    return id == next.id && live && next.live &&
        (latitude != next.latitude || longitude != next.longitude) &&
        isNewNearbyReport(previousTime, nextTime)
}

/** A short transition between known positions. The marker stops at the latest report. */
internal suspend fun animateTrainMovement(onFrame: (Float) -> Unit) {
    animate(0f, 1f, animationSpec = tween(1_250, easing = LinearEasing)) { progress, _ ->
        onFrame(progress)
    }
}

internal fun interpolateTrainPoint(start: Point, end: Point, progress: Float): Point =
    Point.fromLngLat(
        start.longitude() + (end.longitude() - start.longitude()) * progress,
        start.latitude() + (end.latitude() - start.latitude()) * progress,
    )
