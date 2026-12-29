package com.ticketreminder.ui.tracking

import android.Manifest
import android.content.pm.PackageManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncDisabled
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.ticketreminder.tracking.LiveTrainPosition
import com.ticketreminder.tracking.StationStatus
import com.ticketreminder.tracking.TrackingResult
import com.ticketreminder.tracking.TrackingStation
import androidx.compose.material3.Card
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.surfacePanel
import kotlinx.coroutines.delay

internal val ColorScheme.trackingOnTime: Color
    get() = if (surface.luminance() < .5f) Color(0xFF64E99D) else Color(0xFF116138)

internal val ColorScheme.trackingLate: Color
    get() = if (surface.luminance() < .5f) Color(0xFFFFBF66) else Color(0xFF804000)

/**
 * Enhanced LiveTrackingScreen — Material Design 3 live tracking.
 *
 * Features:
 * - Real MapLibre route line, station markers, pulsing train marker and camera fit
 * - Live status card with pulsing indicator, delay/speed
 * - Animated journey progress bar
 * - Station timeline with status indicators
 * - Auto-refresh every 60 seconds + working manual retry/refresh
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedLiveTrackingScreen(
    trainNumber: String,
    trainName: String,
    journeyDate: String,
    onBack: () -> Unit,
    trackingSource: com.ticketreminder.tracking.LiveTrackingSource,
    catalog: com.ticketreminder.data.CatalogDao,
    modifier: Modifier = Modifier,
) {
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(trainNumber, journeyDate) { mutableStateOf(false) }
    val canonicalName by androidx.compose.runtime.produceState("", trainNumber) {
        value = catalog.searchTrains(trainNumber).firstOrNull { it.num == trainNumber }?.name.orEmpty()
    }
    val context = LocalContext.current
    var trackingResult by remember(trackingSource, trainNumber, journeyDate) {
        mutableStateOf<TrackingResult>(TrackingResult.Loading)
    }
    var showingLastReport by remember(trackingSource, trainNumber, journeyDate) { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var lastRefresh by remember { mutableStateOf(0L) }
    var autoRefresh by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableStateOf(0) }
    var myLocationEnabled by remember { mutableStateOf(false) }
    var deviceLocation by remember { mutableStateOf<DeviceLocation?>(null) }
    var locationError by remember { mutableStateOf<String?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            myLocationEnabled = true
            locationError = null
        } else {
            myLocationEnabled = false
            locationError = "Location permission denied"
        }
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    LifecycleResumeEffect(myLocationEnabled) {
        if (!myLocationEnabled) {
            deviceLocation = null
            onPauseOrDispose { }
        } else if (!hasLocationPermission()) {
            myLocationEnabled = false
            deviceLocation = null
            onPauseOrDispose { }
        } else {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L)
                .setMinUpdateIntervalMillis(5_000L)
                .setMinUpdateDistanceMeters(10f)
                .build()
            var active = true
            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    if (!active) return
                    val loc = result.lastLocation ?: return
                    deviceLocation = DeviceLocation(
                        lat = loc.latitude,
                        lng = loc.longitude,
                        accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                    )
                    locationError = null
                }
            }
            try {
                client.lastLocation.addOnSuccessListener { loc ->
                    if (active && loc != null) {
                        deviceLocation = DeviceLocation(
                            lat = loc.latitude,
                            lng = loc.longitude,
                            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
                        )
                    }
                }
                client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            } catch (e: SecurityException) {
                locationError = "Location permission missing"
                myLocationEnabled = false
            } catch (e: Exception) {
                locationError = "Location unavailable"
                myLocationEnabled = false
            }
            onPauseOrDispose {
                active = false
                runCatching { client.removeLocationUpdates(callback) }
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, trackingSource, trainNumber, journeyDate, refreshTick) {
        // A manual request runs once even with polling off. Pausing cancels the timer.
        // Retain the map, camera and scroll position while refreshing a loaded journey.
        if (trackingResult !is TrackingResult.Success) trackingResult = TrackingResult.Loading
        var pending = true
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (pending || autoRefresh) {
                refreshing = true
                try {
                    val fetched = trackingSource.track(trainNumber, journeyDate)
                    showingLastReport = fetched !is TrackingResult.Success && trackingResult is TrackingResult.Success
                    if (!showingLastReport) trackingResult = fetched
                    lastRefresh = System.currentTimeMillis()
                } finally {
                    refreshing = false
                }
                pending = false
                if (!autoRefresh) break
                delay(60_000)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (trainName == "Train $trainNumber") canonicalName.ifBlank { trainName } else trainName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$trainNumber • $journeyDate",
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
                    // Device location (GPS/mobile network) toggle
                    IconButton(
                        onClick = {
                            if (myLocationEnabled) {
                                myLocationEnabled = false
                                deviceLocation = null
                                locationError = null
                            } else if (hasLocationPermission()) {
                                locationError = null
                                myLocationEnabled = true
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            }
                        },
                    ) {
                        Icon(
                            Icons.Filled.MyLocation,
                            contentDescription = if (myLocationEnabled) "Disable my location" else "Show my location",
                            tint = if (myLocationEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Auto-refresh toggle
                    IconButton(onClick = {
                        autoRefresh = !autoRefresh
                        if (autoRefresh) refreshTick++
                    }) {
                        Icon(
                            if (autoRefresh) Icons.Filled.Sync else Icons.Filled.SyncDisabled,
                            contentDescription = if (autoRefresh) "Auto-refresh on" else "Auto-refresh off",
                            tint = if (autoRefresh) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Manual refresh / retry
                    IconButton(onClick = { refreshTick++ }, enabled = !refreshing) {
                        if (refreshing && trackingResult is TrackingResult.Success) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                        }
                    }
                },
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        when (val result = trackingResult) {
            is TrackingResult.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).surfacePanel(20.dp).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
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
                        title = "No data found",
                        message = "Check the date the train left its first station. An overnight train may have started yesterday.",
                        onRetry = { refreshTick++ },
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
                        message = result.message,
                        onRetry = { refreshTick++ },
                    )
                }
            }

            is TrackingResult.Success -> {
                val position = result.stopSummary(expanded)
                val isLoko = result.sourceName == "Loko"
                val visibleStations = remember(result.stations, expanded) { result.stations.visibleStations(expanded) }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "status") {
                        LiveStatusCard(position = position, isLoko = isLoko)
                    }
                    if (showingLastReport) {
                        item(key = "last-report") {
                            Text(
                                "Showing the last report. The latest check returned no data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isLoko) {
                        item(key = "loko-attribution") { LokoAttribution() }
                    }

                    // Live map card
                    item(key = "map") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                LiveTrackingMap(
                                    stations = result.stations,
                                    currentPosition = position,
                                    trainName = canonicalName.ifBlank { trainName },
                                    positionSource = result.sourceName,
                                    showAllStations = expanded,
                                    deviceLocation = deviceLocation,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                MapBadge(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp),
                                )
                                MapLegend(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(start = 10.dp, end = 10.dp, bottom = 30.dp),
                                )
                            }
                        }
                    }

                    if (myLocationEnabled || locationError != null) {
                        item(key = "device-location") {
                            val text = when {
                                locationError != null -> locationError!!
                                deviceLocation != null -> {
                                    val acc = deviceLocation?.accuracyMeters?.toInt()?.let { " ±${it}m" } ?: ""
                                    "Your location: GPS/mobile network$acc"
                                }
                                else -> "Getting your location (GPS/mobile network)…"
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (locationError != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }

                    item(key = "progress") {
                        JourneyProgressCard(position = position)
                    }

                    item(key = "timeline-header") {
                        StationStopsHeader(result.stations, expanded) { expanded = !expanded }
                    }
                    items(visibleStations, key = { "station-${it.index}" }) { (_, station) ->
                        StationTimelineRow(
                            station = station,
                            nextStop = station.status == StationStatus.UPCOMING &&
                                station.code.isNotBlank() && station.code == position.nextStationCode,
                            modifier = Modifier.animateItem(),
                        )
                    }

                    // Last updated
                    item(key = "updated") {
                        val timeText = if (isLoko && position.lastUpdated.epochSecond > 0) {
                            "Position time: ${formatTrackingTime(position.lastUpdated)}"
                        } else {
                            "Checked at: ${formatTrackingTime(java.time.Instant.ofEpochMilli(lastRefresh))}"
                        }
                        Text(
                            text = "$timeText • Source: ${result.sourceName}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** Small "Live map" pill over the map card. */
@Composable
private fun MapBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                Icons.Filled.Place,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                "Live map",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Compact legend explaining station dot colors on the tracking map. */
@Composable
private fun MapLegend(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 3.dp,
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot("Passed", Color(0xFF22C55E))
            LegendDot("Current", Color(0xFF38BDF8))
            LegendDot("Upcoming", Color(0xFF94A3B8))
            LegendDot("Next stop", Color(0xFFFFBA66))
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Live status card with pulsing indicator, delay, speed, current/next station.
 */
@Composable
private fun LiveStatusCard(position: LiveTrainPosition, isLoko: Boolean) {
    val isOnTime = position.delayMinutes <= 0
    val statusLabel = if (isLoko) "Reported" else "Live"
    val statusColor by animateColorAsState(
        targetValue = if (isOnTime) MaterialTheme.colorScheme.trackingOnTime else MaterialTheme.colorScheme.trackingLate,
        animationSpec = tween(MotionMedium, easing = MotionEasing),
        label = "status-color",
    )

    // A single pulse marks a fresh position without animating an idle card.
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(position.lastUpdated) {
        pulse.snapTo(0f)
        pulse.animateTo(1f, tween(MotionMedium * 2, easing = MotionEasing))
    }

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
                Box(
                    modifier = Modifier.size(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                val scale = 0.7f + pulse.value * 0.9f
                                scaleX = scale
                                scaleY = scale
                                alpha = (1f - pulse.value) * 0.55f
                            }
                            .background(statusColor, CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(statusColor, CircleShape),
                    )
                }

                Text(
                    text = if (isOnTime) "$statusLabel — On Time" else "$statusLabel — ${position.delayMinutes} min late",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                )

                if (!isLoko) {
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
                        text = position.currentStationName.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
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
                            text = "Next stop",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = position.nextStationName.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Journey progress card with animated progress bar and ETA.
 */
@Composable
private fun JourneyProgressCard(position: LiveTrainPosition) {
    val progress = position.progressPercent.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(MotionMedium, easing = MotionEasing),
        label = "journey-progress",
    )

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
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )

                Text(
                    text = "${(animatedProgress * 100).toInt()}%",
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
                    .progressSemantics(progress)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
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
                    text = position.currentStationName.ifBlank { "Start" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = position.nextStationName.ifBlank { "Destination" },
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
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
private fun StationTimelineRow(
    station: TrackingStation,
    nextStop: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!station.isHalt) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(horizontal = 9.dp).size(6.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
            Text(
                "${station.name} (${station.code})  ·  Pass-through",
                Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val highlighted = station.status == StationStatus.CURRENT || nextStop
    val statusColor = when (station.status) {
        StationStatus.PASSED -> MaterialTheme.colorScheme.trackingOnTime
        StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
        StationStatus.UPCOMING -> if (nextStop) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
        StationStatus.SKIPPED -> MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = modifier.fillMaxWidth(),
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
                    .size(if (highlighted) 16.dp else 12.dp)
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
                containerColor = if (highlighted)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (highlighted) MaterialTheme.colorScheme.primary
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${station.name} (${station.code})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }

                    val arr = station.actualArrival ?: station.scheduledArrival
                    val dep = station.actualDeparture ?: station.scheduledDeparture
                    val hasActual = station.actualArrival != null || station.actualDeparture != null

                    Text(
                        text = buildString {
                            arr?.let { append("Arr ${"%02d:%02d".format(it.hour, it.minute)}") }
                            dep?.let {
                                if (arr != null) append("  •  ")
                                append("Dep ${"%02d:%02d".format(it.hour, it.minute)}")
                            }
                            if (arr == null && dep == null) append("Timing not available")
                            if (hasActual) append(" (actual)")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (station.delayMinutes > 0) {
                        Text(
                            text = "Delayed by ${station.delayMinutes} min",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.trackingLate,
                        )
                    }
                }

                // Status badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (station.status) {
                        StationStatus.PASSED -> MaterialTheme.colorScheme.trackingOnTime.copy(alpha = 0.15f)
                        StationStatus.CURRENT -> MaterialTheme.colorScheme.primaryContainer
                        StationStatus.UPCOMING -> if (station.delayMinutes > 0)
                            MaterialTheme.colorScheme.trackingLate.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                        StationStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = when (station.status) {
                            StationStatus.PASSED -> "Passed"
                            StationStatus.CURRENT -> "Current"
                            StationStatus.UPCOMING -> if (nextStop) "Next stop" else "Upcoming"
                            StationStatus.SKIPPED -> "Skipped"
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (station.status) {
                            StationStatus.PASSED -> MaterialTheme.colorScheme.trackingOnTime
                            StationStatus.CURRENT -> MaterialTheme.colorScheme.primary
                            StationStatus.UPCOMING -> MaterialTheme.colorScheme.onSurface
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
        modifier = modifier.padding(24.dp).surfacePanel(20.dp).verticalScroll(rememberScrollState()).padding(24.dp),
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
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        FilledTonalButton(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Retry")
        }
    }
}
