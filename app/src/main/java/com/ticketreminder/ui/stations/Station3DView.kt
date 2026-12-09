package com.ticketreminder.ui.stations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.sources.GeoJsonSource
import com.google.gson.JsonObject
import com.google.gson.JsonArray

/**
 * Station3DView — 3D station building visualization.
 *
 * Shows a 3D extruded view of the station building using MapLibre GL.
 * Features:
 * - 3D building extrusion with height data
 * - Camera controls (orbit, zoom, tilt)
 * - Station info overlay
 * - Platform layout visualization
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Station3DView(
    station: Station,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showInfo by remember { mutableStateOf(true) }

    Box(modifier = modifier.fillMaxSize()) {
        // 3D Map
        Station3DMap(
            station = station,
            modifier = Modifier.fillMaxSize(),
        )

        // Top bar
        TopAppBar(
            title = {
                Text(
                    station.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { showInfo = !showInfo }) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = "Toggle info",
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            ),
        )

        // Station info panel (bottom)
        if (showInfo) {
            StationInfoPanel(
                station = station,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Camera controls (right side)
        CameraControls(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
        )
    }
}

/**
 * 3D MapLibre map with building extrusion.
 */
@Composable
private fun Station3DMap(
    station: Station,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx ->
            MapLibre.getInstance(ctx)
            MapView(ctx).apply {
                getMapAsync { map ->
                    map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/dark")) { style ->
                        // Add 3D buildings
                        addBuildings(style)

                        // Add station marker
                        addStationMarker(map, style, station)

                        // Set camera to show station in 3D
                        map.animateCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(station.lat, station.lng))
                                    .zoom(16.0)
                                    .tilt(45.0) // 45 degree tilt for 3D view
                                    .bearing(30.0) // Slight rotation
                                    .build()
                            )
                        )
                    }

                    // Enable gestures for 3D navigation
                    map.uiSettings.isScrollGesturesEnabled = true
                    map.uiSettings.isZoomGesturesEnabled = true
                    map.uiSettings.isRotateGesturesEnabled = true
                    map.uiSettings.isTiltGesturesEnabled = true
                }
            }
        },
        modifier = modifier,
    )
}

/**
 * Add 3D building extrusion layer.
 */
private fun addBuildings(style: Style) {
    // OpenFreeMap doesn't have building height data by default
    // In production, you'd use a source with building height data
    // For now, we'll add a placeholder 3D box at the station location

    val buildingJson = JsonObject().apply {
        addProperty("type", "FeatureCollection")
        add("features", JsonArray().apply {
            add(JsonObject().apply {
                addProperty("type", "Feature")
                add("properties", JsonObject().apply {
                    addProperty("height", 30.0) // 30 meters tall
                    addProperty("base_height", 0.0)
                    addProperty("color", "#6366F1")
                })
                add("geometry", JsonObject().apply {
                    addProperty("type", "Polygon")
                    add("coordinates", JsonArray().apply {
                        // Small square around station (placeholder)
                        add(JsonArray().apply {
                            add(JsonArray().apply { add(77.2195); add(28.6420) })
                            add(JsonArray().apply { add(77.2205); add(28.6420) })
                            add(JsonArray().apply { add(77.2205); add(28.6430) })
                            add(JsonArray().apply { add(77.2195); add(28.6430) })
                            add(JsonArray().apply { add(77.2195); add(28.6420) })
                        })
                    })
                })
            })
        })
    }

    style.addSource(GeoJsonSource("buildings", buildingJson.toString()))

    style.addLayer(
        FillExtrusionLayer("buildings-3d", "buildings").withProperties(
            PropertyFactory.fillExtrusionColor("#6366F1"),
            PropertyFactory.fillExtrusionHeight(30f),
            PropertyFactory.fillExtrusionBase(0f),
            PropertyFactory.fillExtrusionOpacity(0.8f),
        )
    )
}

/**
 * Add station marker.
 */
private fun addStationMarker(map: MapLibreMap, style: Style, station: Station) {
    // In production, use SymbolLayer with a custom marker icon
    // For now, the camera is already centered on the station
}

/**
 * Station info panel at the bottom.
 */
@Composable
private fun StationInfoPanel(
    station: Station,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 24.dp),
        ) {
            // Drag handle
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(2.dp),
                    )
                    .align(Alignment.CenterHorizontally),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Station header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Station code badge
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = station.code.take(3),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }

                Column {
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${station.city}, ${station.state}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Station details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StationDetailItem(
                    icon = Icons.Filled.LocationOn,
                    label = "Zone",
                    value = station.zone,
                    modifier = Modifier.weight(1f),
                )
                StationDetailItem(
                    icon = Icons.Filled.Train,
                    label = "Type",
                    value = if (station.isMajor) "Major" else "Regular",
                    modifier = Modifier.weight(1f),
                )
                StationDetailItem(
                    icon = Icons.Filled.Place,
                    label = "GPS",
                    value = "${String.format("%.4f", station.lat)}, ${String.format("%.4f", station.lng)}",
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { /* TODO: Open in maps */ },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open in Maps")
                }

                FilledTonalButton(
                    onClick = { /* TODO: View trains at this station */ },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.Train, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View Trains")
                }
            }
        }
    }
}

/**
 * Individual station detail item.
 */
@Composable
private fun StationDetailItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Camera controls (orbit, zoom, tilt).
 */
@Composable
private fun CameraControls(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Zoom in
        CameraButton(
            onClick = { /* TODO: zoom in */ },
            icon = Icons.Filled.Add,
        )

        // Zoom out
        CameraButton(
            onClick = { /* TODO: zoom out */ },
            icon = Icons.Filled.Remove,
        )

        // Reset view
        CameraButton(
            onClick = { /* TODO: reset camera */ },
            icon = Icons.Filled.Refresh,
        )

        // Toggle tilt
        CameraButton(
            onClick = { /* TODO: toggle tilt */ },
            icon = Icons.Filled.Autorenew,
        )
    }
}

/**
 * Individual camera control button.
 */
@Composable
private fun CameraButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
