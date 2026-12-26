package com.ticketreminder.ui.routes

import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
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
import com.ticketreminder.ui.theme.GlassCard
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.glassFieldColors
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

    // Keep each result paired with its line color on the unfiltered map.
    val filteredRoutes = remember(routes, searchQuery) {
        val q = searchQuery.trim()
        routes.withIndex().filter { (_, route) ->
            q.isBlank() || route.name.contains(q, ignoreCase = true) ||
                route.trainNumber.contains(q, ignoreCase = true) ||
                route.fromStationCode.contains(q, ignoreCase = true) ||
                route.toStationCode.contains(q, ignoreCase = true)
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

        // Keep the toolbar directly above the sheet throughout its expansion.
        Column(Modifier.fillMaxSize()) {
            GlassSurface(
                strong = true,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (routes.isEmpty()) {
                        Box(
                            modifier = Modifier.size(40.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Train, null, tint = MaterialTheme.colorScheme.onPrimary)
                        }
                        Text(
                            "Journey map", Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        )
                    } else {
                        val plotted = routes.count { route ->
                            route.fromStationCode.uppercase() in routeCoords &&
                                route.toStationCode.uppercase() in routeCoords
                        }
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it; sheetExpanded = true },
                            modifier = Modifier.weight(1f),
                            label = { Text("Search routes") },
                            colors = glassFieldColors(),
                            leadingIcon = { Icon(Icons.Filled.Search, null) },
                            trailingIcon = if (searchQuery.isEmpty()) null else ({
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, "Clear search")
                                }
                            }),
                            supportingText = { Text("$plotted of ${routes.size} routes on map") },
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, "Settings")
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(24.dp),
                    strong = true,
                    shadowElevation = 2.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { map?.animateCamera(CameraUpdateFactory.zoomIn(), 250) }) {
                            Icon(Icons.Filled.Add, "Zoom in")
                        }
                        IconButton(onClick = { map?.animateCamera(CameraUpdateFactory.zoomOut(), 250) }) {
                            Icon(Icons.Filled.Remove, "Zoom out")
                        }
                        val tiltTint by animateColorAsState(
                            if (is3D) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            tween(MotionMedium, easing = MotionEasing),
                            label = "3D selection",
                        )
                        IconToggleButton(
                            checked = is3D,
                            onCheckedChange = { checked ->
                                is3D = checked
                                map?.animateCamera(CameraUpdateFactory.tiltTo(if (checked) 55.0 else 0.0), 400)
                            },
                        ) {
                            Text(
                                "3D", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(tiltTint, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                color = if (is3D) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = { fitTick++ }) {
                            Icon(Icons.Filled.Refresh, "Recenter on routes", Modifier.size(20.dp))
                        }
                    }
                }
                if (routes.isNotEmpty() || !sheetExpanded) {
                    Spacer(Modifier.weight(1f))
                    FloatingActionButton(
                        onClick = onAddRoute,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(Icons.Filled.Add, "Add Route")
                    }
                }
            }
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
            )
        }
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


/**
 * Collapsible bottom sheet showing saved routes (scrollable list, filtered by search).
 */
@Composable
private fun RoutesBottomSheet(
    routes: List<IndexedValue<Route>>,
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
    GlassSurface(
        strong = true,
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
            // A single target for the handle, title and disclosure arrow.
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button, onClick = onToggleExpanded)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (totalRoutes == 0) "No routes yet" else "Your Routes",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (totalRoutes > 0) Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = if (routes.size == totalRoutes) "$totalRoutes active"
                            else "${routes.size} of $totalRoutes",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse routes" else "Expand routes",
                        modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(MotionMedium, easing = MotionEasing)) + fadeIn(tween(MotionMedium)),
                exit = shrinkVertically(tween(MotionMedium, easing = MotionEasing)) + fadeOut(tween(MotionMedium / 2)),
            ) {
                when {
                    totalRoutes == 0 -> Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Add a route to see it on the map.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = onAddRoute, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Route")
                        }
                    }
                    showNoMatch -> Text(
                        "No matching routes. Clear the search to see all routes.",
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 4.dp),
                    ) {
                        items(routes, key = { it.value.id }) { (index, route) ->
                            HomeRouteCard(
                                route = route,
                                index = index,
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
 * Compact route card in the bottom sheet: edit on tap, set reminders, track live.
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

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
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
                    .background(lineColor, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Train,
                    contentDescription = null,
                    tint = Color(0xFF111B2B),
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

            FilledTonalIconButton(onClick = onTrack) {
                Icon(Icons.Filled.Place, contentDescription = "Track live")
            }
        }
        SetRemindersButton(
            onClick = onNewTrip,
            modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
        )
    }
}
