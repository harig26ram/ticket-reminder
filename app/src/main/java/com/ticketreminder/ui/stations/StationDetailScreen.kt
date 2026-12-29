package com.ticketreminder.ui.stations

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.ticketreminder.data.StationSummary
import com.ticketreminder.ui.maps.MapLibreMapView
import com.ticketreminder.ui.maps.pointFeature
import com.ticketreminder.ui.maps.upsertGeoJson
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.glassTopBarColors
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer

private const val SRC_STATION_PREVIEW = "station-preview"

/**
 * Station details with a map centered on the bundled station coordinates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationDetailScreen(
    station: StationSummary,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var fullscreen by rememberSaveable(station.code) { mutableStateOf(false) }
    BackHandler(fullscreen) { fullscreen = false }
    Box(modifier.fillMaxSize()) {
        if (station.hasCoordinates) {
            StationDetailMap(
                station = station,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(Modifier.fillMaxSize()) {
            GlassSurface(
                strong = true,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = station.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (station.hasCoordinates) {
                            IconButton(onClick = {
                                val destination = "${station.lat},${station.lng}"
                                val uri = "https://www.google.com/maps/dir/".toUri().buildUpon()
                                    .appendQueryParameter("api", "1")
                                    .appendQueryParameter("destination", destination)
                                    .build()
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No app can open directions.", Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Icon(Icons.Filled.Directions, contentDescription = "Directions to ${station.name}")
                            }
                            IconButton(onClick = { fullscreen = !fullscreen }) {
                                Icon(
                                    if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                    contentDescription = if (fullscreen) "Exit full-screen map" else "Full-screen map",
                                )
                            }
                        }
                    },
                    colors = glassTopBarColors(),
                )
            }

            if (station.hasCoordinates) {
                Spacer(Modifier.weight(1f))
            } else {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    MissingCoordinatesBackdrop(Modifier.padding(vertical = 16.dp))
                }
            }

            if (!fullscreen) StationInfoSheet(station = station)
        }
    }
}

@Composable
private fun StationDetailMap(
    station: StationSummary,
    modifier: Modifier = Modifier,
) {
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var savedCamera by rememberSaveable(station.code) { mutableStateOf<CameraPosition?>(null) }
    val dark = stationMapUsesDarkStyle()
    val style = rememberStationMapStyle(map, dark)

    Box(modifier) {
        MapLibreMapView(
            modifier = Modifier.fillMaxSize(),
            onMapReady = { mapView ->
                mapView.getMapAsync { mapInstance ->
                    mapInstance.uiSettings.isCompassEnabled = true
                    mapInstance.uiSettings.isScrollGesturesEnabled = true
                    mapInstance.uiSettings.isZoomGesturesEnabled = true
                    mapInstance.uiSettings.isRotateGesturesEnabled = true
                    mapInstance.uiSettings.isTiltGesturesEnabled = false
                    map = mapInstance
                }
            },
        )
        StationMapControls(
            map = map,
            style = style,
            station = station,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
        )
    }

    val activeMap = map
    val activeStyle = style
    LaunchedEffect(activeStyle, station) {
        if (activeStyle == null) return@LaunchedEffect
        // Create the GeoJSON source before adding layers that reference it.
        activeStyle.upsertGeoJson(
            SRC_STATION_PREVIEW,
            listOf(
                pointFeature(
                    lat = station.lat,
                    lng = station.lng,
                    properties = mapOf("label" to "${station.code} • ${station.name}"),
                ),
            ),
        )
        ensurePreviewLayers(activeStyle, dark)
    }
    LaunchedEffect(activeMap, station.code, station.lat, station.lng) {
        val camera = savedCamera ?: CameraPosition.Builder()
            .target(LatLng(station.lat, station.lng))
            .zoom(14.5)
            .tilt(0.0)
            .bearing(0.0)
            .build()
        activeMap?.moveCamera(CameraUpdateFactory.newCameraPosition(camera))
    }
    DisposableEffect(activeMap, station.code) {
        val listener = MapLibreMap.OnCameraIdleListener {
            if (activeMap != null) savedCamera = activeMap.cameraPosition
        }
        activeMap?.addOnCameraIdleListener(listener)
        onDispose { activeMap?.removeOnCameraIdleListener(listener) }
    }
}

private fun ensurePreviewLayers(style: Style, dark: Boolean) {
    if (style.getLayer("station-preview-halo") == null) {
        style.addLayer(
            CircleLayer("station-preview-halo", SRC_STATION_PREVIEW).withProperties(
                PropertyFactory.circleRadius(26f),
                PropertyFactory.circleColor("#F59E0B"),
                PropertyFactory.circleOpacity(0.22f),
            ),
        )
    }
    if (style.getLayer("station-preview-dot") == null) {
        style.addLayer(
            CircleLayer("station-preview-dot", SRC_STATION_PREVIEW).withProperties(
                PropertyFactory.circleRadius(8f),
                PropertyFactory.circleColor("#F8FAFC"),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor("#B65B12"),
            ),
        )
    }
    if (style.getLayer("station-preview-label") == null) {
        style.addLayer(
            SymbolLayer("station-preview-label", SRC_STATION_PREVIEW).withProperties(
                PropertyFactory.textField(Expression.get("label")),
                PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                PropertyFactory.textSize(12f),
                PropertyFactory.textColor(if (dark) "#F8FAFC" else "#152339"),
                PropertyFactory.textHaloColor(if (dark) "#0F172A" else "#FFFFFF"),
                PropertyFactory.textHaloWidth(1.8f),
                PropertyFactory.textOffset(arrayOf(0f, 1.9f)),
                PropertyFactory.textAllowOverlap(true),
            ),
        )
    }
}

@Composable
private fun MissingCoordinatesBackdrop(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(
                    brush = Brush.radialGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOff,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Station map unavailable",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "This station does not have map coordinates in the bundled catalog yet. Its code and name are still available for reminders and tracking.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 36.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationInfoSheet(
    station: StationSummary,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        strong = true,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = station.code,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val region = buildList {
                        if (station.state.isNotBlank()) add(station.state)
                        if (station.zone.isNotBlank()) add("Zone ${station.zone}")
                    }.joinToString(" • ")
                    Text(
                        text = region.ifBlank { "Indian Railways station" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (station.hasCoordinates) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Place,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                    text = "%.4f° N, %.4f° E"
                            .format(station.lat, station.lng),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
