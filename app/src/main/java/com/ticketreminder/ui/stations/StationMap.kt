package com.ticketreminder.ui.stations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ticketreminder.data.StationSummary
import com.ticketreminder.ui.maps.MapLibreMapView
import com.ticketreminder.ui.maps.mapUsesDarkStyle
import com.ticketreminder.ui.maps.pointFeature
import com.ticketreminder.ui.maps.rememberMapStyle
import com.ticketreminder.ui.maps.upsertGeoJson
import androidx.compose.material3.Surface
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer

private const val SRC_STATION_DOTS = "catalog-stations"
private const val LAYER_STATION_DOTS = "catalog-station-dots"
private const val LAYER_STATION_LABELS = "catalog-station-labels"

/** Max distance (km) for a map tap to count as hitting a station. */
private const val TAP_RADIUS_KM = 60.0

/**
 * Map of every station in the catalog that has coordinates.
 * Tapping near a dot opens that station's preview via [onStationClick].
 */
@Composable
fun StationMap(
    stations: List<StationSummary>,
    selectedCode: String? = null,
    onStationClick: (StationSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var savedCamera by rememberSaveable { mutableStateOf<CameraPosition?>(null) }
    val dark = mapUsesDarkStyle()
    val style = rememberMapStyle(map, dark)
    val withCoords = remember(stations) { stations.filter { it.hasCoordinates } }

    val activeMap = map
    val activeStyle = style

    LaunchedEffect(activeMap, activeStyle, withCoords, selectedCode) {
        if (activeMap == null || activeStyle == null) return@LaunchedEffect
        val features = withCoords.map { station ->
            pointFeature(
                lat = station.lat,
                lng = station.lng,
                properties = mapOf(
                    "code" to station.code,
                    "name" to station.name,
                    "selected" to (station.code == selectedCode),
                ),
            )
        }
        // Create the GeoJSON source before adding layers that reference it.
        activeStyle.upsertGeoJson(SRC_STATION_DOTS, features)
        ensureStationLayers(activeStyle, dark)
    }

    // A new basemap style does not reset the user's camera.
    LaunchedEffect(activeMap) {
        if (activeMap != null) {
            val camera = savedCamera
            if (camera == null) fitIndia(activeMap)
            else activeMap.moveCamera(CameraUpdateFactory.newCameraPosition(camera))
        }
    }

    // Tap → nearest plotted station within the hit radius.
    val tapListener = remember(withCoords, onStationClick) {
        MapLibreMap.OnMapClickListener { latLng ->
            val tap = LatLng(latLng.latitude, latLng.longitude)
            val nearest = withCoords
                .map { it to tap.distanceTo(LatLng(it.lat, it.lng)) }
                .minByOrNull { it.second }
            if (nearest != null && nearest.second <= TAP_RADIUS_KM) {
                onStationClick(nearest.first)
                true
            } else {
                false
            }
        }
    }

    androidx.compose.runtime.DisposableEffect(activeMap, tapListener) {
        activeMap?.addOnMapClickListener(tapListener)
        onDispose { activeMap?.removeOnMapClickListener(tapListener) }
    }

    androidx.compose.runtime.DisposableEffect(activeMap) {
        val listener = MapLibreMap.OnCameraIdleListener {
            if (activeMap != null) savedCamera = activeMap.cameraPosition
        }
        activeMap?.addOnCameraIdleListener(listener)
        onDispose { activeMap?.removeOnCameraIdleListener(listener) }
    }

    Box(modifier = modifier) {
        MapLibreMapView(
            modifier = Modifier.fillMaxSize(),
            onMapReady = { mapView ->
                mapView.getMapAsync { mapInstance ->
                    mapInstance.uiSettings.isCompassEnabled = true
                    mapInstance.uiSettings.isRotateGesturesEnabled = true
                    mapInstance.uiSettings.isTiltGesturesEnabled = false
                    mapInstance.uiSettings.isZoomGesturesEnabled = true
                    map = mapInstance
                }
            },
        )

        // Legend pill over the map.
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(Color(0xFF38BDF8), CircleShape),
                )
                Text(
                    text = "${withCoords.size} stations on map • tap a dot",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private fun ensureStationLayers(style: Style, dark: Boolean) {
    if (style.getLayer(LAYER_STATION_DOTS) == null) {
        style.addLayer(
            CircleLayer(LAYER_STATION_DOTS, SRC_STATION_DOTS).withProperties(
                PropertyFactory.circleRadius(
                    Expression.interpolate(
                        Expression.linear(),
                        Expression.zoom(),
                        Expression.stop(3, 1.4f),
                        Expression.stop(6, 2.8f),
                        Expression.stop(10, 5f),
                        Expression.stop(14, 8f),
                    ),
                ),
                PropertyFactory.circleColor(
                    Expression.switchCase(
                        Expression.eq(Expression.get("selected"), true),
                        Expression.color(0xFFF97316.toInt()),
                        Expression.color(0xFF38BDF8.toInt()),
                    ),
                ),
                PropertyFactory.circleStrokeColor("#0F172A"),
                PropertyFactory.circleStrokeWidth(0.6f),
                PropertyFactory.circleOpacity(0.92f),
            ),
        )
    }
    if (style.getLayer(LAYER_STATION_LABELS) == null) {
        style.addLayer(
            SymbolLayer(LAYER_STATION_LABELS, SRC_STATION_DOTS).apply {
                setMinZoom(7f)
                setProperties(
                    PropertyFactory.textField(Expression.get("code")),
                    PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                    PropertyFactory.textSize(10f),
                    PropertyFactory.textColor(if (dark) "#E2E8F0" else "#152339"),
                    PropertyFactory.textHaloColor(if (dark) "#0F172A" else "#FFFFFF"),
                    PropertyFactory.textHaloWidth(1.4f),
                    PropertyFactory.textOffset(arrayOf(0f, 1.2f)),
                    PropertyFactory.textAllowOverlap(true),
                )
            },
        )
    }
}

/** Fits the camera to the subcontinent so all catalog stations are in view. */
internal fun fitIndia(map: MapLibreMap) {
    map.animateCamera(
        CameraUpdateFactory.newLatLngZoom(LatLng(22.0, 79.0), 4.1),
        600,
    )
}
