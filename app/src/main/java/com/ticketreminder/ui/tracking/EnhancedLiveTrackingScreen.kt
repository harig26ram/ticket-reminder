package com.ticketreminder.ui.tracking

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.tracking.LiveTrainPosition
import com.ticketreminder.tracking.StationStatus
import com.ticketreminder.tracking.TrackingResult
import com.ticketreminder.tracking.TrackingStation
import kotlinx.coroutines.delay

/**
 * Enhanced LiveTrackingScreen â€” Material Design 3 redesign.
 *
 * Features:
 * - MapLibre map with train position and station markers
 * - Live status card with delay/speed/ETA
 * - Journey progress bar
 * - Station timeline with status indicators
 * - Auto-refresh every 60 seconds
 * - Pull-to-refresh
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedLiveTrackingScreen(
    trainNumber: String,
    trainName: String,
    journeyDate: String,
    onBack: () -> Unit,
    trackingSource: com.ticketreminder.tracking.LiveTrackingSource,
    modifier: Modifier = Modifier,
) {
    var trackingResult by remember { mutableStateOf<TrackingResult>(TrackingResult.Loading) }
    var isLoading by remember { mutableStateOf(true) }
    var lastRefresh by remember { mutableStateOf(0L) }
    var autoRefresh by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableStateOf(0) }

    // Auto-refresh every 60 seconds + manual refresh
    LaunchedEffect(trainNumber, journeyDate, autoRefresh, refreshTick) {
        isLoading = true
        trackingResult = trackingSource.track(trainNumber, journeyDate)
        isLoading = false
        lastRefresh = System.currentTimeMillis()
        if (autoRefresh) {
            while (true) {
                delay(60_000)
                trackingResult = trackingSource.track(trainNumber, journeyDate)
                lastRefresh = System.currentTimeMillis()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = trainName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "$trainNumber â€¢ $journeyDate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Auto-refresh toggle
                    IconButton(onClick = { autoRefresh = !autoRefresh }) {
                        Icon(
                            if (autoRefresh) Icons.Filled.Sync else Icons.Filled.SyncDisabled,
                            contentDescription = if (autoRefresh) "Auto-refresh on" else "Auto-refresh off",
                            tint = if (autoRefresh) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Manual refresh
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        when (trackingResult) {
            is TrackingResult.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Fetching live data...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            is TrackingResult.NoData -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        title = "No Live Data",
                        message = "Couldn't fetch live position. Check your internet connection.",
                        onRetry = { /* trigger refresh */ },
                    )
                }
            }

            is TrackingResult.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(
                        title = "Tracking Error",
                        message = (trackingResult as TrackingResult.Error).message,
                        onRetry = { /* trigger refresh */ },
                    )
                }
            }

            is TrackingResult.Success -> {
                val success = trackingResult as TrackingResult.Success
                val position = success.position

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Live status card
                    item {
                        LiveStatusCard(position = position)
                    }

                    // Map view
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            LiveTrackingMap(
                                stations = success.stations,
                                currentPosition = position,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Journey progress
                    item {
                        JourneyProgressCard(position = position)
                    }

                    // Station timeline header
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Station Timeline",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    text = "${success.stations.size} stations",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Station timeline
                    items(success.stations) { station ->
                        StationTimelineRow(station = station)
                    }

                    // Last updated
                    item {
                        val updatedText = if (position.lastUpdated.epochSecond > 0) {
                            val t = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
                                .withZone(java.time.ZoneId.of("Asia/Kolkata"))
                                .format(position.lastUpdated)
                            "Last updated: $t IST • Source: ${success.sourceName}"
                        } else {
                            "Last updated: ${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(lastRefresh))} • Source: ${success.sourceName}"
                        }
                        Text(
                            text = updatedText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Live status card with delay, speed, and current/next station.
 */
@Composable
private fun LiveStatusCard(position: LiveTrainPosition) {
    val isOnTime = position.delayMinutes <= 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Status header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Pulsing indicator
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            color = if (isOnTime) Color(0xFF22C55E) else Color(0xFFF59E0B)
                        ),
                )

                Text(
                    text = if (isOnTime) "â— Live â€” On Time" else "â— Live â€” ${position.delayMinutes} min late",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isOnTime) Color(0xFF22C55E) else Color(0xFFF59E0B),
                )

                Spacer(modifier = Modifier.weight(1f))

                // Speed badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${position.speedKmh} km/h",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Current and next station
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.Place,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Current",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = position.currentStationName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Arrow
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.Flag,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = "Next",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = position.nextStationName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Journey progress card with percentage and ETA.
 */
@Composable
private fun JourneyProgressCard(position: LiveTrainPosition) {
    val progress = position.progressPercent.coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Progress header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Journey Progress",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Progress labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = position.currentStationName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = position.nextStationName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Station timeline row with status indicator.
 */
@Composable
private fun StationTimelineRow(station: TrackingStation) {
    val statusColor = when (station.status) {
        StationStatus.PASSED -> Color(0xFF22C55E)
        StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
        StationStatus.UPCOMING -> if (station.delayMinutes > 0) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline
        StationStatus.SKIPPED -> MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Timeline column
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(24.dp),
        ) {
            // Dot
            Box(
                modifier = Modifier
                    .size(if (station.status == StationStatus.CURRENT) 14.dp else 10.dp)
                    .clip(CircleShape)
                    .background(statusColor),
            )

            // Line
            if (station.status != StationStatus.UPCOMING) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(40.dp)
                        .background(statusColor.copy(alpha = 0.3f)),
                )
            }
        }

        // Station info
        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (station.status == StationStatus.CURRENT)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (station.status == StationStatus.CURRENT)
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Station info
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${station.name} (${station.code})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (station.status == StationStatus.CURRENT) FontWeight.Bold else FontWeight.Normal,
                    )

                    Text(
                        text = buildString {
                            station.scheduledArrival?.let {
                                append("Arr ${it.hour}:${it.minute.toString().padStart(2, '0')}")
                            }
                            station.scheduledDeparture?.let {
                                if (station.scheduledArrival != null) append(" â€¢ ")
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (station.status) {
                        StationStatus.PASSED -> Color(0xFF22C55E).copy(alpha = 0.15f)
                        StationStatus.CURRENT -> MaterialTheme.colorScheme.primaryContainer
                        StationStatus.UPCOMING -> if (station.delayMinutes > 0)
                            Color(0xFFF59E0B).copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                        StationStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = when (station.status) {
                            StationStatus.PASSED -> "Passed"
                            StationStatus.CURRENT -> "Current"
                            StationStatus.UPCOMING -> if (station.delayMinutes > 0) "+${station.delayMinutes}" else "On time"
                            StationStatus.SKIPPED -> "Skipped"
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (station.status) {
                            StationStatus.PASSED -> Color(0xFF22C55E)
                            StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
                            StationStatus.UPCOMING -> if (station.delayMinutes > 0) Color(0xFFF59E0B) else Color(0xFF22C55E)
                            StationStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/**
 * Error state with retry button.
 */
@Composable
private fun ErrorState(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        FilledTonalButton(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Retry")
        }
    }
}


