package com.ticketreminder.ui.stations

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ticketreminder.data.StationSummary
import com.ticketreminder.ui.maps.MAP_STYLE_DARK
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
 * Station3DView — tilted 3D map preview centered on the station's real
 * coordinates. Stations without coordinates get a clear, friendly fallback
 * instead of a generic India-centered map.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Station3DView(
    station: StationSummary,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        if (station.hasCoordinates) {
            StationTiltedMap(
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

            StationInfoSheet(station = station)
        }
    }
}

@Composable
private fun StationTiltedMap(
    station: StationSummary,
    modifier: Modifier = Modifier,
) {
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    MapLibreMapView(
        modifier = modifier,
        onMapReady = { mapView ->
            mapView.getMapAsync { mapInstance ->
                mapInstance.uiSettings.isCompassEnabled = true
                mapInstance.uiSettings.isScrollGesturesEnabled = true
                mapInstance.uiSettings.isZoomGesturesEnabled = true
                mapInstance.uiSettings.isRotateGesturesEnabled = true
                mapInstance.uiSettings.isTiltGesturesEnabled = true
                map = mapInstance
                mapInstance.setStyle(Style.Builder().fromUri(MAP_STYLE_DARK)) { loaded ->
                    style = loaded
                }
            }
        },
    )

    val activeMap = map
    val activeStyle = style
    LaunchedEffect(activeMap, activeStyle, station.code) {
        if (activeMap == null || activeStyle == null) return@LaunchedEffect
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
        ensurePreviewLayers(activeStyle)
        activeMap.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(station.lat, station.lng))
                    .zoom(14.5)
                    .tilt(55.0)
                    .bearing(-20.0)
                    .build(),
            ),
            900,
        )
    }
}

private fun ensurePreviewLayers(style: Style) {
    if (style.getLayer("station-preview-halo") == null) {
        style.addLayer(
            CircleLayer("station-preview-halo", SRC_STATION_PREVIEW).withProperties(
                PropertyFactory.circleRadius(26f),
                PropertyFactory.circleColor("#38BDF8"),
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
                PropertyFactory.circleStrokeColor("#38BDF8"),
            ),
        )
    }
    if (style.getLayer("station-preview-label") == null) {
        style.addLayer(
            SymbolLayer("station-preview-label", SRC_STATION_PREVIEW).withProperties(
                PropertyFactory.textField(Expression.get("label")),
                PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                PropertyFactory.textSize(12f),
                PropertyFactory.textColor("#F8FAFC"),
                PropertyFactory.textHaloColor("#0F172A"),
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
            text = "3D preview unavailable",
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
                        text = "%.4f° N, %.4f° E • drag to orbit, pinch to zoom"
                            .format(station.lat, station.lng),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
