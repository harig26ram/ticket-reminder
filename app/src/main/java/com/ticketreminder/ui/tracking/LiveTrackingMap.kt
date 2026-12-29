package com.ticketreminder.ui.tracking

import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ticketreminder.tracking.LiveTrainPosition
import com.ticketreminder.tracking.StationStatus
import com.ticketreminder.tracking.TrackingStation
import com.ticketreminder.ui.maps.MapLibreMapView
import com.ticketreminder.ui.maps.hasMapCoordinate
import com.ticketreminder.ui.maps.mapUsesDarkStyle
import com.ticketreminder.ui.maps.pointFeature
import com.ticketreminder.ui.maps.rememberMapStyle
import com.ticketreminder.ui.maps.upsertGeoJson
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
import kotlin.math.max

private const val SRC_ROUTE = "tracking-route"
private const val SRC_STATIONS = "tracking-stations"
private const val SRC_LABELS = "tracking-labels"
private const val SRC_TRAIN = "tracking-train"
private const val SRC_DEVICE = "tracking-device"
private const val LAYER_TRAIN_HALO = "tracking-train-halo"
private const val LAYER_TRAIN_MARKER = "tracking-train-marker"

private const val COLOR_PASSED = "#22C55E"
private const val COLOR_CURRENT_STATION = "#38BDF8"
private const val COLOR_UPCOMING = "#94A3B8"
private const val COLOR_SKIPPED = "#64748B"
private const val COLOR_TRAIN = "#F97316"
private const val COLOR_DEVICE = "#3B82F6"

data class DeviceLocation(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float? = null,
)

/**
 * MapLibre GL map view for live train tracking.
 *
 * Uses the app's resolved theme for the basemap and renders:
 * - the route line through every station that has coordinates,
 * - station dots colored by status (passed / current / upcoming / skipped),
 * - labels for the current and next station,
 * - a pulsing train position marker,
 * - optional device location (GPS/network) marker for "where I am now",
 * - camera auto-fit to the route (once per route/result load).
 *
 * Coordinates missing from the live feed are filled from the bundled catalog
 * by [com.ticketreminder.tracking.RailRadarTrackingSource]; stations without
 * any coordinates are simply skipped instead of being plotted at 0,0.
 */
@Composable
fun LiveTrackingMap(
    stations: List<TrackingStation>,
    currentPosition: LiveTrainPosition?,
    modifier: Modifier = Modifier,
    fitPadding: Int = 56,
    deviceLocation: DeviceLocation? = null,
    trainName: String = "",
    showAllStations: Boolean = false,
    positionSource: String = "",
) {
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val dark = mapUsesDarkStyle()
    val style = rememberMapStyle(map, dark)
    var fittedRoute by remember(map, currentPosition?.trainNumber) { mutableStateOf<Boolean?>(null) }
    var previousPosition by remember(style, positionSource) { mutableStateOf<LiveTrainPosition?>(null) }
    val trainPoint = remember(stations, currentPosition) { trainPoint(stations, currentPosition) }

    Box(modifier) {
        MapLibreMapView(Modifier.matchParentSize()) { mapView ->
            mapView.getMapAsync { mapInstance ->
                mapInstance.uiSettings.isCompassEnabled = true
                mapInstance.uiSettings.isRotateGesturesEnabled = true
                mapInstance.uiSettings.isTiltGesturesEnabled = true
                map = mapInstance
            }
        }
        val activeMap = map
        if (activeMap != null && trainPoint != null) {
            FilledTonalIconButton(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 54.dp, end = 8.dp),
                onClick = {
                    activeMap.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        LatLng(trainPoint.latitude(), trainPoint.longitude()), max(13.0, activeMap.cameraPosition.zoom),
                    ))
                },
            ) { Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Zoom to train") }
        }
    }

    val activeMap = map
    val activeStyle = style
    val livery = remember(trainName) { trainLivery(trainName) }
    TrainModelImage(activeMap, activeStyle, "train-model", livery)
    LaunchedEffect(activeStyle, stations, currentPosition, deviceLocation, showAllStations, dark) {
        if (activeStyle != null) applyTrackingStyle(activeStyle, stations, currentPosition, deviceLocation, showAllStations, dark)
    }

    val hasCoordinates = trainPoint != null || stations.any { hasMapCoordinate(it.lat, it.lng) }
    LaunchedEffect(activeMap, activeStyle, hasCoordinates) {
        if (activeMap != null && activeStyle != null && (fittedRoute == null || (fittedRoute == false && hasCoordinates))) {
            fittedRoute = hasCoordinates
            fitCameraToRoute(activeMap, stations, trainPoint, fitPadding)
        }
    }

    LaunchedEffect(activeStyle, trainPoint, currentPosition, positionSource) {
        if (activeStyle == null) return@LaunchedEffect
        val previous = previousPosition
        previousPosition = currentPosition
        val start = if (currentPosition != null && previous != null && previous.trainNumber == currentPosition.trainNumber &&
            isNewNearbyReport(previous.lastUpdated, currentPosition.lastUpdated) &&
            hasMapCoordinate(currentPosition.currentLat, currentPosition.currentLng) &&
            hasMapCoordinate(previous.currentLat, previous.currentLng)
        ) Point.fromLngLat(previous.currentLng, previous.currentLat) else null
        if (trainPoint != null && start != null && start != trainPoint) {
            animateTrainMovement { progress ->
                val point = interpolateTrainPoint(start, trainPoint, progress)
                activeStyle.upsertGeoJson(SRC_TRAIN, listOf(Feature.fromGeometry(point)))
            }
        }
        activeStyle.upsertGeoJson(SRC_TRAIN, listOfNotNull(trainPoint?.let { Feature.fromGeometry(it) }))
    }
    LaunchedEffect(activeStyle, currentPosition?.trainNumber, trainPoint != null) {
        if (trainPoint == null) return@LaunchedEffect
        val marker = activeStyle?.getLayerAs<SymbolLayer>(LAYER_TRAIN_MARKER) ?: return@LaunchedEffect
        animateTrainEntry { scale -> marker.setProperties(PropertyFactory.iconSize(trainIconSize(scale))) }
    }

    DisposableEffect(activeStyle, trainPoint != null) {
        if (activeStyle == null || trainPoint == null) return@DisposableEffect onDispose {}
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                (activeStyle.getLayer(LAYER_TRAIN_HALO) as? CircleLayer)?.setProperties(
                    PropertyFactory.circleRadius(15f + 9f * t),
                    PropertyFactory.circleOpacity(0.32f - 0.20f * t),
                )
            }
            start()
        }
        onDispose { animator.cancel() }
    }
}

private fun ensureTrackingLayers(style: Style, dark: Boolean) {
    if (style.getLayer("tracking-route-glow") == null) {
        style.addLayer(
            LineLayer("tracking-route-glow", SRC_ROUTE).withProperties(
                PropertyFactory.lineColor("#6366F1"),
                PropertyFactory.lineWidth(11f),
                PropertyFactory.lineOpacity(Expression.interpolate(
                    Expression.linear(), Expression.zoom(), Expression.stop(10, 0.22f), Expression.stop(12, 0f),
                )),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("tracking-route-line") == null) {
        style.addLayer(
            LineLayer("tracking-route-line", SRC_ROUTE).withProperties(
                PropertyFactory.lineColor(if (dark) "#A5B4FC" else "#4F46A0"),
                PropertyFactory.lineWidth(3.5f),
                // At high zoom the basemap's railway geometry gives a more useful view than straight station links.
                PropertyFactory.lineOpacity(Expression.interpolate(
                    Expression.linear(), Expression.zoom(), Expression.stop(10, 1f), Expression.stop(12, 0f),
                )),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("tracking-stations") == null) {
        style.addLayer(
            CircleLayer("tracking-stations", SRC_STATIONS).withProperties(
                PropertyFactory.circleRadius(Expression.get("radius")),
                PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.circleStrokeWidth(1.5f),
                PropertyFactory.circleStrokeColor(if (dark) "#0F172A" else "#FFFFFF"),
            ),
        )
    }
    if (style.getLayer("tracking-labels") == null) {
        style.addLayer(
            SymbolLayer("tracking-labels", SRC_LABELS).withProperties(
                PropertyFactory.textField(Expression.get("label")),
                PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                PropertyFactory.textSize(11f),
                PropertyFactory.textColor(if (dark) "#F8FAFC" else "#162437"),
                PropertyFactory.textHaloColor(if (dark) "#0F172A" else "#FFFFFF"),
                PropertyFactory.textHaloWidth(1.6f),
                PropertyFactory.textOffset(arrayOf(0f, 1.3f)),
                PropertyFactory.textAllowOverlap(true),
            ),
        )
    }
    if (style.getLayer(LAYER_TRAIN_HALO) == null) {
        style.addLayer(
            CircleLayer(LAYER_TRAIN_HALO, SRC_TRAIN).withProperties(
                PropertyFactory.circleRadius(16f),
                PropertyFactory.circleColor(COLOR_TRAIN),
                PropertyFactory.circleOpacity(0.25f),
            ),
        )
    }
    if (style.getLayer("tracking-device-halo") == null) {
        style.addLayer(
            CircleLayer("tracking-device-halo", SRC_DEVICE).withProperties(
                PropertyFactory.circleColor(COLOR_DEVICE),
                PropertyFactory.circleRadius(18f),
                PropertyFactory.circleOpacity(0.18f),
            ),
        )
    }
    if (style.getLayer("tracking-device-dot") == null) {
        style.addLayer(
            CircleLayer("tracking-device-dot", SRC_DEVICE).withProperties(
                PropertyFactory.circleColor(COLOR_DEVICE),
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(2.5f),
            ),
        )
    }
    if (style.getLayer(LAYER_TRAIN_MARKER) == null) {
        style.addLayer(
            SymbolLayer(LAYER_TRAIN_MARKER, SRC_TRAIN).withProperties(
                PropertyFactory.iconImage("train-model"),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconSize(trainIconSize(1f)),
                PropertyFactory.iconOffset(arrayOf(0f, -13f)),
            ),
        )
    }
}

private fun trainIconSize(scale: Float): Expression = Expression.interpolate(
    Expression.linear(), Expression.zoom(), Expression.stop(5, .8f * scale),
    Expression.stop(13, 1.15f * scale), Expression.stop(17, 1.35f * scale),
)

private fun applyTrackingStyle(
    style: Style,
    stations: List<TrackingStation>,
    position: LiveTrainPosition?,
    deviceLocation: DeviceLocation?,
    showAllStations: Boolean,
    dark: Boolean,
) {
    // Route line through stations with usable coordinates.
    val routeFeatures = mutableListOf<Feature>()
    val routePoints = stations.mapNotNull { station ->
        if (hasMapCoordinate(station.lat, station.lng)) {
            Point.fromLngLat(station.lng, station.lat)
        } else {
            null
        }
    }
    if (routePoints.size >= 2) {
        routeFeatures += Feature.fromGeometry(LineString.fromLngLats(routePoints))
    }

    // Station dots colored / sized by status.
    val stationFeatures = stations.mapNotNull { station ->
        if (!hasMapCoordinate(station.lat, station.lng)) return@mapNotNull null
        if (!station.isHalt && !showAllStations) return@mapNotNull null
        val (color, radius) = when {
            !station.isHalt -> COLOR_SKIPPED to 2.5f
            station.status == StationStatus.UPCOMING && station.code == position?.nextStationCode -> "#FFBA66" to 8f
            else -> when (station.status) {
                StationStatus.PASSED -> COLOR_PASSED to 5.5f
                StationStatus.CURRENT -> COLOR_CURRENT_STATION to 7f
                StationStatus.UPCOMING -> COLOR_UPCOMING to 5f
                StationStatus.SKIPPED -> COLOR_SKIPPED to 3.5f
            }
        }
        pointFeature(
            lat = station.lat,
            lng = station.lng,
            properties = mapOf(
                "color" to color,
                "radius" to radius,
                "status" to station.status.name.lowercase(),
            ),
        )
    }

    // Labels only for current and next station to keep the card readable.
    val labelFeatures = mutableListOf<Feature>()
    if (position != null) {
        val currentStation = stations.firstOrNull {
            it.code.equals(position.currentStationCode, ignoreCase = true)
        }
        val currentCoord = currentStation
            ?.takeIf { hasMapCoordinate(it.lat, it.lng) }
            ?.let { it.lat to it.lng }
            ?: (position.currentLat to position.currentLng)
                .takeIf { hasMapCoordinate(position.currentLat, position.currentLng) }
        val currentLabel = currentStation?.name ?: position.currentStationName
        if (currentCoord != null && currentLabel.isNotBlank() && (showAllStations || currentStation?.isHalt != false)) {
            labelFeatures += pointFeature(
                currentCoord.first,
                currentCoord.second,
                mapOf("label" to currentLabel),
            )
        }

        val nextStation = stations.firstOrNull {
            it.status == StationStatus.UPCOMING && it.code.equals(position.nextStationCode, ignoreCase = true)
        }
        val nextLabel = nextStation?.name ?: position.nextStationName
        if (nextStation != null && (showAllStations || nextStation.isHalt) && hasMapCoordinate(nextStation.lat, nextStation.lng) && nextLabel.isNotBlank()) {
            labelFeatures += pointFeature(
                nextStation.lat,
                nextStation.lng,
                mapOf("label" to nextLabel),
            )
        }
    }

    val deviceFeatures = if (deviceLocation != null && hasMapCoordinate(deviceLocation.lat, deviceLocation.lng)) {
        listOf(pointFeature(deviceLocation.lat, deviceLocation.lng))
    } else {
        emptyList()
    }

    // Create sources before adding layers that reference them.
    style.upsertGeoJson(SRC_ROUTE, routeFeatures)
    style.upsertGeoJson(SRC_STATIONS, stationFeatures)
    style.upsertGeoJson(SRC_LABELS, labelFeatures)
    if (style.getSource(SRC_TRAIN) == null) style.upsertGeoJson(SRC_TRAIN, emptyList())
    style.upsertGeoJson(SRC_DEVICE, deviceFeatures)
    ensureTrackingLayers(style, dark)
}

private fun trainPoint(stations: List<TrackingStation>, position: LiveTrainPosition?): Point? =
    position?.takeIf { hasMapCoordinate(it.currentLat, it.currentLng) }
        ?.let { Point.fromLngLat(it.currentLng, it.currentLat) }
        ?: stations.firstOrNull {
            it.code.equals(position?.currentStationCode, ignoreCase = true) && hasMapCoordinate(it.lat, it.lng)
        }?.let { Point.fromLngLat(it.lng, it.lat) }
        ?: stations.firstOrNull { it.status == StationStatus.CURRENT && hasMapCoordinate(it.lat, it.lng) }
            ?.let { Point.fromLngLat(it.lng, it.lat) }

private fun fitCameraToRoute(
    map: MapLibreMap,
    stations: List<TrackingStation>,
    position: Point?,
    padding: Int,
) {
    val points = buildList {
        stations.forEach { station ->
            if (hasMapCoordinate(station.lat, station.lng)) {
                add(LatLng(station.lat, station.lng))
            }
        }
        if (position != null) add(LatLng(position.latitude(), position.longitude()))
    }

    when {
        points.isEmpty() -> {
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(20.5937, 78.9629))
                        .zoom(4.3)
                        .build(),
                ),
            )
        }
        points.size == 1 || points.distinct().size == 1 -> {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 9.0), 800)
        }
        else -> {
            val bounds = LatLngBounds.Builder().apply {
                points.forEach { include(it) }
            }.build()
            val started = runCatching {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, padding), 900)
            }.isSuccess
            if (!started) {
                val center = bounds.center
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(center, 7.0), 800)
            }
        }
    }
}
