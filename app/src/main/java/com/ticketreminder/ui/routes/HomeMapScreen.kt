package com.ticketreminder.ui.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ticketreminder.data.Route
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.Source
import com.google.gson.JsonObject
import com.google.gson.JsonArray

/**
 * HomeMapScreen — Map-centric home screen (FlightRadar24-style).
 *
 * Shows a full-screen map with:
 * - User's active routes as colored lines
 * - Train position markers with status labels
 * - Station dots along routes
 * - Bottom sheet with route cards
 * - Search bar overlay
 * - FAB for adding new routes
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMapScreen(
    routes: List<Route>,
    onAddRoute: () -> Unit,
    onEditRoute: (Long) -> Unit,
    onNewTrip: (Long) -> Unit,
    onDeleteRoute: (Long) -> Unit,
    permissionGate: com.ticketreminder.scheduling.PermissionGate,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var showBottomSheet by remember { mutableStateOf(true) }

    Box(modifier = modifier.fillMaxSize()) {
        // Map background
        HomeMap(
            routes = routes,
            modifier = Modifier.fillMaxSize(),
        )

        // Search bar overlay
        SearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 56.dp),
        )

        // Map controls (right side)
        MapControls(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
        )

        // FAB
        FloatingActionButton(
            onClick = onAddRoute,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = if (showBottomSheet) 340.dp else 96.dp),
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add Route")
        }

        // Bottom sheet with routes
        if (showBottomSheet) {
            BottomSheet(
                routes = routes,
                onEditRoute = onEditRoute,
                onNewTrip = onNewTrip,
                onDeleteRoute = onDeleteRoute,
                permissionGate = permissionGate,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * MapLibre map view showing routes and train positions.
 */
@Composable
private fun HomeMap(
    routes: List<Route>,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx ->
            MapLibre.getInstance(ctx)
            MapView(ctx).apply {
                getMapAsync { map ->
                    map.setStyle(Style.Builder().fromUri("https://tiles.openfreemap.org/styles/dark")) { style ->
                        // Add route lines
                        addRouteLines(map, style, routes)

                        // Add station markers
                        addStationMarkers(map, style, routes)

                        // Fit camera to show all routes
                        fitToRoutes(map, routes)
                    }

                    // Enable gestures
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
 * Add route lines to the map.
 */
private fun addRouteLines(map: MapLibreMap, style: Style, routes: List<Route>) {
    // For each route, create a LineString source and layer
    // This is a simplified version — in production, we'd use actual station coordinates
    routes.forEachIndexed { index, route ->
        val sourceId = "route-$index"

        // Create a simple line from origin to destination
        // In production, this would use actual station coordinates
        val lineJson = JsonObject().apply {
            addProperty("type", "Feature")
            add("properties", JsonObject().apply {
                addProperty("id", route.id)
                addProperty("name", route.name)
                addProperty("color", if (index % 2 == 0) "#6366F1" else "#22C55E")
            })
            add("geometry", JsonObject().apply {
                addProperty("type", "LineString")
                add("coordinates", JsonArray().apply {
                    // Placeholder coordinates — replace with actual station coords
                    add(JsonArray().apply { add(77.2090); add(28.6139) })
                    add(JsonArray().apply { add(72.8333); add(18.9667) })
                })
            })
        }

        style.addSource(GeoJsonSource(sourceId, lineJson.toString()))

        style.addLayer(
            org.maplibre.android.style.layers.LineLayer("line-$index", sourceId).withProperties(
                PropertyFactory.lineColor(
                    if (index % 2 == 0) "#6366F1" else "#22C55E"
                ),
                PropertyFactory.lineWidth(3f),
                PropertyFactory.lineCap(org.maplibre.android.style.layers.Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(org.maplibre.android.style.layers.Property.LINE_JOIN_ROUND),
            )
        )
    }
}

/**
 * Add station markers to the map.
 */
private fun addStationMarkers(map: MapLibreMap, style: Style, routes: List<Route>) {
    // Placeholder — in production, add station markers using SymbolLayer
    // with actual station coordinates from the route data
}

/**
 * Fit camera to show all routes.
 */
private fun fitToRoutes(map: MapLibreMap, routes: List<Route>) {
    if (routes.isEmpty()) {
        // Default to India center
        map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(28.6139, 77.2090))
                    .zoom(5.0)
                    .build()
            )
        )
        return
    }

    // Fit to India bounds (placeholder — use actual route bounds)
    val bounds = LatLngBounds.Builder()
        .include(LatLng(8.0, 68.0))   // South-West India
        .include(LatLng(37.0, 97.0))  // North-East India
        .build()

    map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 60))
}

/**
 * Search bar overlay.
 */
@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                "Search train, station, or route...",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingIcon = {
            Icon(
                Icons.Filled.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        singleLine = true,
    )
}

/**
 * Map controls (zoom, 3D toggle, etc.).
 */
@Composable
private fun MapControls(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Zoom in
        MapControlButton(
            onClick = { /* TODO: zoom in */ },
            content = { Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        )

        // Zoom out
        MapControlButton(
            onClick = { /* TODO: zoom out */ },
            content = { Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        )

        // 3D toggle
        MapControlButton(
            onClick = { /* TODO: toggle 3D */ },
            content = { Text("3D", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
        )
    }
}

/**
 * Individual map control button.
 */
@Composable
private fun MapControlButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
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
            content()
        }
    }
}

/**
 * Bottom sheet showing route cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottomSheet(
    routes: List<Route>,
    onEditRoute: (Long) -> Unit,
    onNewTrip: (Long) -> Unit,
    onDeleteRoute: (Long) -> Unit,
    permissionGate: com.ticketreminder.scheduling.PermissionGate,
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

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Your Routes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${routes.size} active",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Route cards
            if (routes.isEmpty()) {
                EmptyRoutesState(onAddRoute = { onEditRoute(0) })
            } else {
                routes.forEach { route ->
                    RouteCard(
                        route = route,
                        onEdit = { onEditRoute(route.id) },
                        onNewTrip = { onNewTrip(route.id) },
                        onDelete = { onDeleteRoute(route.id) },
                        permissionGate = permissionGate,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

/**
 * Route card in the bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteCard(
    route: Route,
    onEdit: () -> Unit,
    onNewTrip: () -> Unit,
    onDelete: () -> Unit,
    permissionGate: com.ticketreminder.scheduling.PermissionGate,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant,
        ),
        onClick = onEdit,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Train icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "🚂",
                    fontSize = 20.sp,
                )
            }

            // Route info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = route.trainNumber,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${route.fromStationCode} → ${route.toStationCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Status badge (placeholder — use actual trip status)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Text(
                    text = "Active",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Empty state when no routes exist.
 */
@Composable
private fun EmptyRoutesState(
    onAddRoute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "🚂",
            fontSize = 48.sp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No routes yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Add your first train route to get started",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        FilledTonalButton(onClick = onAddRoute) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add Route")
        }
    }
}
