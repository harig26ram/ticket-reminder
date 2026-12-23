package com.ticketreminder.ui.tracking

import android.animation.ValueAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ticketreminder.tracking.LiveTrainPosition
import com.ticketreminder.tracking.StationStatus
import com.ticketreminder.tracking.TrackingStation
import com.ticketreminder.ui.maps.MAP_STYLE_DARK
import com.ticketreminder.ui.maps.MapLibreMapView
import com.ticketreminder.ui.maps.hasMapCoordinate
import com.ticketreminder.ui.maps.pointFeature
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

private const val SRC_ROUTE = "tracking-route"
private const val SRC_STATIONS = "tracking-stations"
private const val SRC_LABELS = "tracking-labels"
private const val SRC_TRAIN = "tracking-train"
private const val SRC_DEVICE = "tracking-device"
private const val LAYER_TRAIN_HALO = "tracking-train-halo"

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
 * Uses OpenFreeMap's free dark vector style (no API key) and renders:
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
) {
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var fittedKey by remember { mutableStateOf<String?>(null) }
    var haloAnimator by remember { mutableStateOf<ValueAnimator?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            haloAnimator?.cancel()
            haloAnimator = null
        }
    }

    MapLibreMapView(
        modifier = modifier,
        onMapReady = { mapView ->
            mapView.getMapAsync { mapInstance ->
                mapInstance.uiSettings.isCompassEnabled = true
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
    val livery = remember(trainName) { trainLivery(trainName) }
    DisposableEffect(activeMap, activeStyle, livery) {
        if (activeMap == null || activeStyle == null) return@DisposableEffect onDispose {}
        var previousTilt = -1
        fun renderModel() {
            val tilt = activeMap.cameraPosition.tilt.toInt()
            if (tilt == previousTilt || !activeStyle.isFullyLoaded) return
            previousTilt = tilt
            activeStyle.addImage("train-model", trainModel(livery, tilt.toDouble()))
        }
        renderModel()
        val listener = MapLibreMap.OnCameraIdleListener { renderModel() }
        activeMap.addOnCameraIdleListener(listener)
        onDispose { activeMap.removeOnCameraIdleListener(listener) }
    }
    LaunchedEffect(activeMap, activeStyle, stations, currentPosition, deviceLocation, showAllStations) {
        if (activeMap == null || activeStyle == null) return@LaunchedEffect

        applyTrackingStyle(activeStyle, stations, currentPosition, deviceLocation, showAllStations)

        val fitKey = buildString {
            append(currentPosition?.trainNumber.orEmpty())
            append('|')
            stations.forEach { append(it.code).append(it.lat).append(it.lng).append(',') }
        }
        if (fitKey != fittedKey) {
            fittedKey = fitKey
            fitCameraToRoute(activeMap, stations, currentPosition, fitPadding)
        }

        if (haloAnimator == null) {
            haloAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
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
        }
    }
}

private fun ensureTrackingLayers(style: Style) {
    if (style.getLayer("tracking-route-glow") == null) {
        style.addLayer(
            LineLayer("tracking-route-glow", SRC_ROUTE).withProperties(
                PropertyFactory.lineColor("#6366F1"),
                PropertyFactory.lineWidth(11f),
                PropertyFactory.lineOpacity(0.22f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("tracking-route-line") == null) {
        style.addLayer(
            LineLayer("tracking-route-line", SRC_ROUTE).withProperties(
                PropertyFactory.lineColor("#A5B4FC"),
                PropertyFactory.lineWidth(3.5f),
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
                PropertyFactory.circleStrokeColor("#0F172A"),
            ),
        )
    }
    if (style.getLayer("tracking-labels") == null) {
        style.addLayer(
            SymbolLayer("tracking-labels", SRC_LABELS).withProperties(
                PropertyFactory.textField(Expression.get("label")),
                PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                PropertyFactory.textSize(11f),
                PropertyFactory.textColor("#F8FAFC"),
                PropertyFactory.textHaloColor("#0F172A"),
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
    if (style.getLayer("tracking-train-marker") == null) {
        style.addLayer(
            SymbolLayer("tracking-train-marker", SRC_TRAIN).withProperties(
                PropertyFactory.iconImage("train-model"),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
                PropertyFactory.iconOffset(arrayOf(0f, -13f)),
            ),
        )
    }
}

private fun applyTrackingStyle(
    style: Style,
    stations: List<TrackingStation>,
    position: LiveTrainPosition?,
    deviceLocation: DeviceLocation?,
    showAllStations: Boolean,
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

    // Train marker: prefer live coordinates, fall back to current station.
    val trainCoord = position
        ?.takeIf { hasMapCoordinate(it.currentLat, it.currentLng) }
        ?.let { it.currentLat to it.currentLng }
        ?: stations.firstOrNull {
            it.code.equals(position?.currentStationCode, ignoreCase = true) &&
                hasMapCoordinate(it.lat, it.lng)
        }?.let { it.lat to it.lng }
        ?: stations.firstOrNull { it.status == StationStatus.CURRENT && hasMapCoordinate(it.lat, it.lng) }
            ?.let { it.lat to it.lng }
    val trainFeatures = if (trainCoord != null) {
        listOf(pointFeature(trainCoord.first, trainCoord.second))
    } else {
        emptyList()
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
    style.upsertGeoJson(SRC_TRAIN, trainFeatures)
    style.upsertGeoJson(SRC_DEVICE, deviceFeatures)
    ensureTrackingLayers(style)
}

private fun fitCameraToRoute(
    map: MapLibreMap,
    stations: List<TrackingStation>,
    position: LiveTrainPosition?,
    padding: Int,
) {
    val points = buildList {
        stations.forEach { station ->
            if (hasMapCoordinate(station.lat, station.lng)) {
                add(LatLng(station.lat, station.lng))
            }
        }
        if (position != null && hasMapCoordinate(position.currentLat, position.currentLng)) {
            add(LatLng(position.currentLat, position.currentLng))
        }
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
