package com.ticketreminder.ui.routes

import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.data.CatalogDao
import com.ticketreminder.data.Route
import com.ticketreminder.ui.maps.MAP_STYLE_DARK
import com.ticketreminder.ui.maps.MapLibreMapView
import com.ticketreminder.ui.maps.hasMapCoordinate
import com.ticketreminder.ui.maps.pointFeature
import com.ticketreminder.ui.maps.upsertGeoJson
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SRC_ROUTE_LINES = "home-route-lines"
private const val SRC_ROUTE_ENDS = "home-route-ends"
private const val LAYER_ORIGIN_HALO = "home-route-origin-halo"

/** Distinct, readable line colors for saved routes (indexed by route order). */
private val RoutePalette = listOf("#818CF8", "#34D399", "#FBBF24", "#F472B6", "#22D3EE", "#C084FC")

/**
 * HomeMapScreen — map-centric home screen.
 *
 * - Plots each saved route as a colored line between its two station
 *   coordinates (resolved from the bundled station catalog).
 * - Labels endpoints, marks origins with a pulsing halo, and fits the camera
 *   to the saved routes (falling back to the India overview when none exist).
 * - Functional zoom / 3D-tilt / recenter map controls.
 * - Search filters the collapsible route sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMapScreen(
    routes: List<Route>,
    catalogDao: CatalogDao?,
    onAddRoute: () -> Unit,
    onEditRoute: (Long) -> Unit,
    onNewTrip: (Long) -> Unit,
    onTrackRoute: (Route) -> Unit = {},
    onDeleteRoute: (Long) -> Unit,
    onOpenSettings: () -> Unit = {},
    permissionGate: com.ticketreminder.scheduling.PermissionGate,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var sheetExpanded by remember { mutableStateOf(true) }
    var is3D by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var routeCoords by remember { mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap()) }
    var fitTick by remember { mutableStateOf(0) }
    var fittedKey by remember { mutableStateOf<String?>(null) }
    var haloAnimator by remember { mutableStateOf<ValueAnimator?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            haloAnimator?.cancel()
            haloAnimator = null
        }
    }

    // Resolve route endpoint coordinates from the station catalog.
    val stationCodes = remember(routes) {
        routes.flatMap { listOf(it.fromStationCode, it.toStationCode) }
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    LaunchedEffect(stationCodes, catalogDao) {
        routeCoords = withContext(Dispatchers.IO) {
            val dao = catalogDao
            if (dao == null) {
                emptyMap()
            } else {
                stationCodes.mapNotNull { code ->
                    dao.stationByCode(code)
                        ?.takeIf { hasMapCoordinate(it.lat, it.lng) }
                        ?.let { code to (it.lat to it.lng) }
                }.toMap()
            }
        }
    }

    val filteredRoutes = remember(routes, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) {
            routes
        } else {
            routes.filter { route ->
                route.name.contains(q, ignoreCase = true) ||
                    route.trainNumber.contains(q, ignoreCase = true) ||
                    route.fromStationCode.contains(q, ignoreCase = true) ||
                    route.toStationCode.contains(q, ignoreCase = true)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // --- Real MapLibre map ---
        MapLibreMapView(
            modifier = Modifier.fillMaxSize(),
            styleUri = MAP_STYLE_DARK,
            onMapReady = { mapView ->
                mapView.getMapAsync { mapInstance ->
                    mapInstance.uiSettings.isScrollGesturesEnabled = true
                    mapInstance.uiSettings.isZoomGesturesEnabled = true
                    mapInstance.uiSettings.isRotateGesturesEnabled = true
                    mapInstance.uiSettings.isTiltGesturesEnabled = true
                    mapInstance.uiSettings.isCompassEnabled = true
                    map = mapInstance
                    mapInstance.setStyle(Style.Builder().fromUri(MAP_STYLE_DARK)) { loaded ->
                        style = loaded
                    }
                }
            },
        )

        val activeStyle = style
        val activeMap = map

        // Draw / update route lines, endpoints, labels whenever data changes.
        LaunchedEffect(activeStyle, routes, routeCoords) {
            if (activeStyle == null) return@LaunchedEffect
            drawHomeRoutes(activeStyle, routes, routeCoords)
        }

        // Animate the origin halo while at least one route is plotted.
        LaunchedEffect(activeStyle, routes, routeCoords) {
            val hasOrigin = routes.any { route ->
                routeCoords[route.fromStationCode.uppercase()] != null
            }
            if (activeStyle != null && hasOrigin) {
                if (haloAnimator == null) {
                    haloAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 1600L
                        repeatCount = ValueAnimator.INFINITE
                        repeatMode = ValueAnimator.REVERSE
                        interpolator = AccelerateDecelerateInterpolator()
                        addUpdateListener { anim ->
                            val t = anim.animatedValue as Float
                            (activeStyle.getLayer(LAYER_ORIGIN_HALO) as? CircleLayer)?.setProperties(
                                PropertyFactory.circleRadius(7f + 11f * t),
                                PropertyFactory.circleOpacity(0.35f - 0.25f * t),
                            )
                        }
                        start()
                    }
                }
            } else {
                haloAnimator?.cancel()
                haloAnimator = null
            }
        }

        // Fit camera to the plotted routes when routes / coordinates / recenter change.
        LaunchedEffect(activeMap, routes, routeCoords, fitTick) {
            if (activeMap == null) return@LaunchedEffect
            val key = routes.joinToString("|") { route ->
                val from = routeCoords[route.fromStationCode.uppercase()]
                val to = routeCoords[route.toStationCode.uppercase()]
                "${route.id}:$from>$to"
            } + "#$fitTick"
            if (fittedKey != key) {
                fittedKey = key
                fitCameraToHomeRoutes(activeMap, routes, routeCoords)
            }
        }

        // Railway header and search controls over the map.
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .background(Brush.horizontalGradient(listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surface,
                    )))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier.size(40.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Train, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Journey map",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Your railway routes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            "Search routes or stations",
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
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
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
        }

        // Plotted-routes status pill under the search bar.
        if (routes.isNotEmpty()) {
            val plotted = routes.count { route ->
                routeCoords[route.fromStationCode.uppercase()] != null &&
                    routeCoords[route.toStationCode.uppercase()] != null
            }
            MapStatusPill(
                text = if (plotted == routes.size) {
                    "All ${routes.size} routes on map"
                } else {
                    "$plotted of ${routes.size} routes on map"
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 160.dp),
            )
        }

        // --- Map controls (right) ---
        val controlsBottom by animateDpAsState(
            targetValue = if (sheetExpanded) 430.dp else 188.dp,
            label = "controls-bottom",
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = controlsBottom),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MapControlButton(
                onClick = { map?.animateCamera(CameraUpdateFactory.zoomIn(), 250) },
                content = { Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold) },
            )
            MapControlButton(
                onClick = { map?.animateCamera(CameraUpdateFactory.zoomOut(), 250) },
                content = { Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold) },
            )
            MapControlButton(
                onClick = {
                    is3D = !is3D
                    map?.animateCamera(
                        CameraUpdateFactory.tiltTo(if (is3D) 55.0 else 0.0),
                        400,
                    )
                },
                content = {
                    Text(
                        "3D",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (is3D) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                },
            )
            MapControlButton(
                onClick = { fitTick++ },
                content = {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "Recenter on routes",
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }

        // --- Add route FAB ---
        val fabBottom by animateDpAsState(
            targetValue = if (sheetExpanded) 356.dp else 112.dp,
            label = "fab-bottom",
        )
        FloatingActionButton(
            onClick = onAddRoute,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = fabBottom),
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add Route")
        }

        // --- Collapsible bottom sheet with route cards ---
        RoutesBottomSheet(
            routes = filteredRoutes,
            totalRoutes = routes.size,
            expanded = sheetExpanded,
            showNoMatch = routes.isNotEmpty() && filteredRoutes.isEmpty(),
            onToggleExpanded = { sheetExpanded = !sheetExpanded },
            onEditRoute = onEditRoute,
            onAddRoute = onAddRoute,
            onNewTrip = onNewTrip,
            onTrackRoute = onTrackRoute,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Draws route lines, endpoints, labels and origin halos into the active style. */
private fun drawHomeRoutes(
    style: Style,
    routes: List<Route>,
    coords: Map<String, Pair<Double, Double>>,
) {
    val lineFeatures = mutableListOf<Feature>()
    val endFeatures = mutableListOf<Feature>()
    val originFeatures = mutableListOf<Feature>()

    routes.forEachIndexed { index, route ->
        val color = RoutePalette[index % RoutePalette.size]
        val from = coords[route.fromStationCode.uppercase()]
        val to = coords[route.toStationCode.uppercase()]

        if (from != null && to != null) {
            val line = LineString.fromLngLats(
                listOf(
                    Point.fromLngLat(from.second, from.first),
                    Point.fromLngLat(to.second, to.first),
                ),
            )
            val feature = Feature.fromGeometry(line)
            feature.addStringProperty("color", color)
            lineFeatures += feature
        }

        from?.let { (lat, lng) ->
            endFeatures += pointFeature(
                lat = lat,
                lng = lng,
                properties = mapOf(
                    "label" to route.fromStationCode.uppercase(),
                    "color" to color,
                    "role" to "from",
                ),
            )
            originFeatures += pointFeature(
                lat = lat,
                lng = lng,
                properties = mapOf("color" to "#F97316"),
            )
        }
        to?.let { (lat, lng) ->
            endFeatures += pointFeature(
                lat = lat,
                lng = lng,
                properties = mapOf(
                    "label" to route.toStationCode.uppercase(),
                    "color" to color,
                    "role" to "to",
                ),
            )
        }
    }

    // Create sources before adding layers that reference them.
    style.upsertGeoJson(SRC_ROUTE_LINES, lineFeatures)
    style.upsertGeoJson(SRC_ROUTE_ENDS, endFeatures)
    style.upsertGeoJson("home-route-origins", originFeatures)
    ensureHomeLayers(style)
}

private fun ensureHomeLayers(style: Style) {
    if (style.getLayer("home-route-glow") == null) {
        style.addLayer(
            LineLayer("home-route-glow", SRC_ROUTE_LINES).withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.lineWidth(11f),
                PropertyFactory.lineOpacity(0.20f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("home-route-line") == null) {
        style.addLayer(
            LineLayer("home-route-line", SRC_ROUTE_LINES).withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.lineWidth(3.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer(LAYER_ORIGIN_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_ORIGIN_HALO, "home-route-origins").withProperties(
                PropertyFactory.circleRadius(10f),
                PropertyFactory.circleColor("#F97316"),
                PropertyFactory.circleOpacity(0.28f),
            ),
        )
    }
    if (style.getLayer("home-route-end-dots") == null) {
        style.addLayer(
            CircleLayer("home-route-end-dots", SRC_ROUTE_ENDS).withProperties(
                PropertyFactory.circleRadius(
                    Expression.switchCase(
                        Expression.eq(Expression.get("role"), "from"),
                        Expression.literal(6.5f),
                        Expression.literal(5f),
                    ),
                ),
                PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.circleStrokeColor("#0F172A"),
                PropertyFactory.circleStrokeWidth(2f),
            ),
        )
    }
    if (style.getLayer("home-route-end-labels") == null) {
        style.addLayer(
            SymbolLayer("home-route-end-labels", SRC_ROUTE_ENDS).withProperties(
                PropertyFactory.textField(Expression.get("label")),
                PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                PropertyFactory.textSize(10.5f),
                PropertyFactory.textColor("#F8FAFC"),
                PropertyFactory.textHaloColor("#0F172A"),
                PropertyFactory.textHaloWidth(1.6f),
                PropertyFactory.textOffset(arrayOf(0f, 1.25f)),
                PropertyFactory.textAllowOverlap(true),
            ),
        )
    }
}

private fun fitCameraToHomeRoutes(
    map: MapLibreMap,
    routes: List<Route>,
    coords: Map<String, Pair<Double, Double>>,
) {
    val points = routes.flatMap { route ->
        listOfNotNull(
            coords[route.fromStationCode.uppercase()],
            coords[route.toStationCode.uppercase()],
        )
    }.distinct().map { (lat, lng) -> LatLng(lat, lng) }

    when {
        points.isEmpty() -> {
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(22.0, 79.0))
                        .zoom(4.5)
                        .tilt(0.0)
                        .build(),
                ),
                600,
            )
        }
        points.size == 1 -> {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 9.0), 700)
        }
        else -> {
            val bounds = LatLngBounds.Builder().apply {
                points.forEach { include(it) }
            }.build()
            val started = runCatching {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 140), 800)
            }.isSuccess
            if (!started) {
                map.animateCamera(
                    CameraUpdateFactory.newLatLngZoom(bounds.center, 6.0),
                    700,
                )
            }
        }
    }
}

@Composable
private fun MapStatusPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(Color(0xFF818CF8), CircleShape),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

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
 * Collapsible bottom sheet showing saved routes (scrollable list, filtered by search).
 */
@Composable
private fun RoutesBottomSheet(
    routes: List<Route>,
    totalRoutes: Int,
    expanded: Boolean,
    showNoMatch: Boolean,
    onToggleExpanded: () -> Unit,
    onEditRoute: (Long) -> Unit,
    onAddRoute: () -> Unit,
    onNewTrip: (Long) -> Unit,
    onTrackRoute: (Route) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 0f else 180f,
        animationSpec = tween(MotionMedium, easing = MotionEasing),
        label = "routes-chevron",
    )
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
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            // Drag handle (tap to expand/collapse)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .background(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(2.dp),
                        ),
                )
            }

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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = if (routes.size == totalRoutes) "${totalRoutes} active"
                            else "${routes.size} of $totalRoutes",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onToggleExpanded) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = if (expanded) "Collapse routes" else "Expand routes",
                            modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(MotionMedium, easing = MotionEasing)) + fadeIn(tween(MotionMedium)),
                exit = shrinkVertically(tween(MotionMedium, easing = MotionEasing)) + fadeOut(tween(MotionMedium / 2)),
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                when {
                    totalRoutes == 0 -> EmptyRoutesState(onAddRoute = onAddRoute)
                    showNoMatch -> EmptyRoutesState(
                        title = "No matching routes",
                        message = "No saved route matches your search. Clear it to see all routes.",
                        onAddRoute = onAddRoute,
                        showButton = false,
                    )
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 4.dp),
                    ) {
                        items(routes, key = { it.id }) { route ->
                            HomeRouteCard(
                                route = route,
                                index = routes.indexOf(route),
                                onClick = { onEditRoute(route.id) },
                                onNewTrip = { onNewTrip(route.id) },
                                onTrack = { onTrackRoute(route) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact route card in the bottom sheet: edit on tap, add trip, track live.
 */
@Composable
private fun HomeRouteCard(
    route: Route,
    index: Int,
    onClick: () -> Unit,
    onNewTrip: () -> Unit,
    onTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.US) }
    val lineColor = Color(android.graphics.Color.parseColor(RoutePalette[index % RoutePalette.size]))

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(lineColor.copy(alpha = 0.20f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Train,
                    contentDescription = null,
                    tint = lineColor,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${route.trainNumber} · ${route.fromStationCode} → ${route.toStationCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${route.departureTime.format(timeFormatter)} → ${route.arrivalTime.format(timeFormatter)} · ${route.travelClass.code}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledTonalIconButton(onClick = onNewTrip) {
                Icon(Icons.Filled.Add, contentDescription = "New trip")
            }
            FilledTonalIconButton(onClick = onTrack) {
                Icon(Icons.Filled.Place, contentDescription = "Track live")
            }
        }
    }
}

/**
 * Empty state when no routes exist (or none match the search).
 */
@Composable
private fun EmptyRoutesState(
    onAddRoute: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "No routes yet",
    message: String = "Add your first train route to see it on the map.",
    showButton: Boolean = true,
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val iconScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.85f,
        animationSpec = tween(MotionMedium, easing = MotionEasing),
        label = "empty-route-icon",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Train,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showButton) {
            Spacer(modifier = Modifier.height(14.dp))
            FilledTonalButton(onClick = onAddRoute) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Route")
            }
        }
    }
}
