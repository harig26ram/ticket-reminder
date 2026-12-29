package com.ticketreminder.ui.tracking

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ticketreminder.tracking.LiveTrainPosition
import com.ticketreminder.tracking.PositionInterpolator
import com.ticketreminder.tracking.StationStatus
import com.ticketreminder.tracking.TrackingResult
import com.ticketreminder.tracking.TrackingStation
import androidx.compose.material3.Card
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.surfacePanel
import kotlinx.coroutines.delay

/**
 * Live Tracking Screen — shows real-time train position on a map
 * with station-by-station timeline, delay status, and ETA.
 *
 * Data sources: NTES (official) + RailRadar (third-party) via CompositeTrackingSource.
 * Position is interpolated between stations using PositionInterpolator for smooth updates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTrackingScreen(
    trainNumber: String,
    trainName: String,
    journeyDate: String,
    onBack: () -> Unit,
    trackingSource: com.ticketreminder.tracking.LiveTrackingSource,
    modifier: Modifier = Modifier,
) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(trainNumber, journeyDate) { mutableStateOf(false) }
    var trackingResult by remember { mutableStateOf<TrackingResult>(TrackingResult.Loading) }
    var refreshTick by remember { mutableStateOf(0) }

    // Auto-refresh every 60 seconds
    LaunchedEffect(trackingSource, trainNumber, journeyDate, refreshTick) {
        trackingResult = TrackingResult.Loading
        while (true) {
            trackingResult = trackingSource.track(trainNumber, journeyDate)
            delay(60_000) // Refresh every 60 seconds
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top bar
        TopAppBar(
            title = { Text("Live Tracking") },
            navigationIcon = {
                TextButton(onClick = onBack) { Text("←") }
            },
            actions = {
                TextButton(onClick = { refreshTick++ }) { Text("🔄") }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Train header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().surfacePanel(20.dp).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = trainNumber,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(
                            text = trainName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = journeyDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Live status or loading/error
            when (trackingResult) {
                is TrackingResult.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is TrackingResult.NoData -> {
                    item {
                        ErrorCard(
                            message = "No data found",
                            onRetry = { refreshTick++ },
                        )
                    }
                }
                is TrackingResult.Error -> {
                    item {
                        ErrorCard(
                            message = (trackingResult as TrackingResult.Error).message,
                            onRetry = { refreshTick++ },
                        )
                    }
                }
                is TrackingResult.Success -> {
                    val success = trackingResult as TrackingResult.Success
                    val position = success.stopSummary(expanded)
                    val isLoko = success.sourceName == "Loko"

                    // Live status card
                    item {
                        LiveStatusCard(position = position, isLoko = isLoko)
                    }
                    if (isLoko) {
                        item(key = "loko-attribution") {
                            Column {
                                LokoAttribution()
                                if (position.lastUpdated.epochSecond > 0) {
                                    Text(
                                        text = "Position time: ${formatTrackingTime(position.lastUpdated)}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }

                    // Map view
                    item {
                        LiveTrackingMap(
                            positionSource = success.sourceName,
                            stations = success.stations,
                            currentPosition = position,
                            trainName = trainName,
                            showAllStations = expanded,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .surfacePanel(20.dp),
                        )
                    }

                    // Progress bar
                    item {
                        JourneyProgressBar(progress = position.progressPercent)
                    }

                    item {
                        StationStopsHeader(success.stations, expanded) { expanded = !expanded }
                    }
                    items(success.stations.visibleStations(expanded), key = { "station-${it.index}" }) { (_, station) ->
                        TrackingStationRow(station = station, modifier = Modifier.animateItem())
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatusCard(position: LiveTrainPosition, isLoko: Boolean) {
    val statusLabel = if (isLoko) "Reported" else "Live"
    val statusColor = if (position.delayMinutes <= 0) MaterialTheme.colorScheme.trackingOnTime
        else MaterialTheme.colorScheme.trackingLate
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = statusColor,
                            shape = RoundedCornerShape(4.dp),
                        ),
                )
                Text(
                    text = if (position.delayMinutes <= 0) "$statusLabel — On time" else "$statusLabel — ${position.delayMinutes} min late",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Current Station",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = position.currentStationName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Next Station",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = position.nextStationName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Speed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (isLoko) "Unavailable" else "${position.speedKmh} km/h",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Delay",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (position.delayMinutes <= 0) "On time" else "+${position.delayMinutes} min",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun JourneyProgressBar(progress: Float) {
    val target = progress.coerceIn(0f, 1f)
    val displayed by animateFloatAsState(target, tween(MotionMedium, easing = MotionEasing), label = "journey-progress")
    Column(Modifier.fillMaxWidth().surfacePanel(16.dp).padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Journey Progress",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${(displayed * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .progressSemantics(target)
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(3.dp),
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(displayed)
                    .height(6.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(3.dp),
                    ),
            )
        }
    }
}

@Composable
private fun TrackingStationRow(station: TrackingStation, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().surfacePanel(16.dp).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Timeline dot
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(12.dp)
                .background(
                    color = when (station.status) {
                        StationStatus.PASSED -> MaterialTheme.colorScheme.trackingOnTime
                        StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
                        StationStatus.UPCOMING -> MaterialTheme.colorScheme.outline
                        StationStatus.SKIPPED -> MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = RoundedCornerShape(6.dp),
                ),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${station.name} (${station.code})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (station.status == StationStatus.CURRENT) FontWeight.Bold else FontWeight.Normal,
                color = when (station.status) {
                    StationStatus.PASSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = buildString {
                    station.scheduledArrival?.let { append("Arr ${it.hour}:${it.minute.toString().padStart(2, '0')}") }
                    station.scheduledDeparture?.let {
                        if (station.scheduledArrival != null) append(" • ")
                        append("Dep ${it.hour}:${it.minute.toString().padStart(2, '0')}")
                    }
                    if (station.delayMinutes > 0) {
                        append(" (+${station.delayMinutes} min)")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Status badge
        Text(
            text = when (station.status) {
                StationStatus.PASSED -> "Passed"
                StationStatus.CURRENT -> "Current"
                StationStatus.UPCOMING -> if (station.delayMinutes > 0) "+${station.delayMinutes}" else "On time"
                StationStatus.SKIPPED -> "Skipped"
            },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = when (station.status) {
                StationStatus.PASSED -> MaterialTheme.colorScheme.trackingOnTime
                StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
                StationStatus.UPCOMING -> if (station.delayMinutes > 0) MaterialTheme.colorScheme.trackingLate
                    else MaterialTheme.colorScheme.trackingOnTime
                StationStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}
