package com.ticketreminder.ui.tracking

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ticketreminder.tracking.*
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.surfacePanel

// Keep original indices as keys even when a route visits the same station twice.
internal fun List<TrackingStation>.visibleStations(expanded: Boolean) =
    withIndex().filter { expanded || it.value.isHalt }

internal fun TrackingResult.Success.stopSummary(expanded: Boolean): LiveTrainPosition {
    val current = stations.firstOrNull { it.code == position.currentStationCode }
    val next = stations.firstOrNull { it.code == position.nextStationCode }
    val summary = if (!expanded && current?.isHalt == false) {
        position.copy(currentStationName = "Between stops")
    } else position
    if (next?.isHalt != false) return summary
    val halt = stations.drop(stations.indexOf(next) + 1).firstOrNull { it.isHalt && it.status == StationStatus.UPCOMING }
    return summary.copy(
        nextStationName = halt?.name.orEmpty(),
        nextStationCode = halt?.code.orEmpty(),
        estimatedArrivalNext = halt?.actualArrival ?: halt?.scheduledArrival,
    )
}

@Composable
internal fun StationStopsHeader(stations: List<TrackingStation>, expanded: Boolean, onToggle: () -> Unit) {
    val stops = stations.count { it.isHalt }
    val rotation by animateFloatAsState(
        if (expanded) 180f else 0f, tween(MotionMedium, easing = MotionEasing), label = "station-list",
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth().surfacePanel(20.dp)
            .animateContentSize(tween(MotionMedium, easing = MotionEasing)).padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text("Route stops", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                if (expanded) "$stops stops · ${stations.size - stops} pass-through"
                else "$stops scheduled stops",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (stations.size > stops) {
            FilledTonalButton(onClick = onToggle, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(if (expanded) "Stops only" else "All stations")
                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.graphicsLayer { rotationZ = rotation })
            }
        }
    }
}
