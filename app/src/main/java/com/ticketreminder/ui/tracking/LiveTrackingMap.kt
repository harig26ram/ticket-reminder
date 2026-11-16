package com.ticketreminder.ui.tracking

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ticketreminder.tracking.LiveTrainPosition
import com.ticketreminder.tracking.TrackingStation
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * MapLibre GL map view for live train tracking.
 *
 * Uses OpenFreeMap tiles (free, no API key) with a dark style
 * that matches the app's theme.
 *
 * Station markers are placed along the route, with the current
 * position highlighted. Train position is interpolated between
 * stations based on schedule and current time.
 */
@Composable
fun LiveTrackingMap(
    stations: List<TrackingStation>,
    currentPosition: LiveTrainPosition?,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    // Initialize MapLibre (once per process)
    // MapLibre.getInstance(context)

    AndroidView(
        factory = { ctx ->
            MapLibre.getInstance(ctx)
            MapView(ctx).apply {
                getMapAsync { map ->
                    map.setStyle(
                        Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")
                    ) { style ->
                        // Add station markers
                        addStationMarkers(map, stations, currentPosition)
                        // Fit camera to route bounds
                        fitBounds(map, stations)
                    }
                }
            }
        },
        modifier = modifier,
    )
}

private fun addStationMarkers(
    map: MapLibreMap,
    stations: List<TrackingStation>,
    currentPosition: LiveTrainPosition?,
) {
    // In a real implementation, this would use SymbolLayer
    // with GeoJSON source for station markers and train position.
    // For now, this is a placeholder that will be enhanced with
    // proper MapLibre symbol layers.
    //
    // Station markers: small circles, color-coded by status
    // Train marker: larger icon with rotation based on bearing
    // Route line: LineLayer connecting all stations
}

private fun fitBounds(map: MapLibreMap, stations: List<TrackingStation>) {
    if (stations.isEmpty()) return
    val bounds = LatLngBounds.Builder()
    stations.forEach { station ->
        bounds.include(LatLng(station.lat, station.lng))
    }
    map.animateCamera(
        org.maplibre.android.camera.CameraUpdateFactory.newLatLngBounds(
            bounds.build(),
            60, // padding
        )
    )
}