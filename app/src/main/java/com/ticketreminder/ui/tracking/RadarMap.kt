package com.ticketreminder.ui.tracking

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.DisplayMetrics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.createBitmap
import com.ticketreminder.tracking.RadarTrain
import com.ticketreminder.ui.maps.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.*
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.geojson.Point
import kotlin.math.max

private const val TRAINS = "radar-trains"
private const val MOVING = "radar-moving"
private const val SELECTED = "radar-selection"
private const val DETAIL_ZOOM = 8.5
private const val MAX_ANIMATED_TRAINS = 24
private val india by lazy {
    LatLngBounds.Builder().include(LatLng(7.0, 68.0)).include(LatLng(36.0, 98.0)).build()
}

private fun headingIcon(live: Boolean): Bitmap {
    val image = createBitmap(64, 80)
    image.density = DisplayMetrics.DENSITY_XXXHIGH
    val canvas = Canvas(image)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0D1724.toInt()
        strokeWidth = 8f
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.FILL_AND_STROKE
    }
    val pointer = Path().apply {
        moveTo(32f, 5f)
        lineTo(58f, 74f)
        lineTo(32f, 60f)
        lineTo(6f, 74f)
        close()
    }
    canvas.drawPath(pointer, paint)
    paint.color = if (live) 0xFFFFBA66.toInt() else 0xFF91AECA.toInt()
    paint.style = Paint.Style.FILL
    canvas.drawPath(pointer, paint)
    return image
}

@Composable
internal fun RadarMap(
    trains: List<RadarTrain>,
    selected: RadarTrain?,
    livery: TrainLivery,
    reset: Int,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    val dark = mapUsesDarkStyle()
    val style = rememberMapStyle(map, dark)
    var previousTrains by remember(style) { mutableStateOf(emptyMap<String, RadarTrain>()) }
    val select by rememberUpdatedState(onSelect)
    val density = LocalDensity.current.density
    val hitRadius = 18f * density
    var mapHeight by remember { mutableIntStateOf(0) }
    MapLibreMapView(modifier.onSizeChanged { mapHeight = it.height }) { view ->
        view.getMapAsync { map = it }
    }
    val active = map
    val loaded = style
    DisposableEffect(active, loaded, hitRadius) {
        if (active == null || loaded == null) return@DisposableEffect onDispose {}
        val listener = MapLibreMap.OnMapClickListener { coordinates ->
            val p = active.projection.toScreenLocation(coordinates)
            val area = RectF(p.x-hitRadius, p.y-hitRadius, p.x+hitRadius, p.y+hitRadius)
            val hit = active.queryRenderedFeatures(area, TRAINS, "$TRAINS-numbers", MOVING, "$MOVING-numbers", SELECTED)
                .minByOrNull {
                    val point = it.geometry() as Point
                    val screen = active.projection.toScreenLocation(LatLng(point.latitude(), point.longitude()))
                    kotlin.math.hypot(screen.x - p.x, screen.y - p.y)
                }
            select(hit?.getStringProperty("id"))
            true
        }
        active.addOnMapClickListener(listener)
        onDispose { active.removeOnMapClickListener(listener) }
    }
    if (selected != null) TrainModelImage(active, loaded, "selected-train", livery)
    LaunchedEffect(active, loaded, trains, selected, dark) {
        if (active == null || loaded == null) return@LaunchedEffect
        if (loaded.getLayer(TRAINS) == null) loaded.addRadarLayers(dark)
        val previous = previousTrains
        previousTrains = trains.associateBy(RadarTrain::id)
        val nearby = if (active.cameraPosition.zoom >= DETAIL_ZOOM) active.projection.visibleRegion.latLngBounds else null
        val moving = if (nearby == null) emptyList() else trains.asSequence()
            .filter { it.id != selected?.id }
            .mapNotNull { train -> previous[train.id]?.takeIf { it.canAnimateTo(train) }?.let { it to train } }
            .filter { (start, end) -> nearby.contains(start.latLng()) || nearby.contains(end.latLng()) }
            .take(MAX_ANIMATED_TRAINS)
            .toList()
        val selectedStart = selected?.let { train -> previous[train.id]?.takeIf { it.canAnimateTo(train) } }
        val movingIds = moving.mapTo(hashSetOf()) { (_, train) -> train.id }
        val (stationaryFeatures, allFeatures) = withContext(Dispatchers.Default) {
            val all = trains.filter { it.id != selected?.id }.map { it.radarFeature() }
            all.filterNot { it.getStringProperty("id") in movingIds } to all
        }
        loaded.upsertGeoJson(TRAINS, stationaryFeatures)
        loaded.upsertGeoJson(MOVING, moving.map { (start, end) -> end.radarFeature(start.point()) })
        loaded.upsertGeoJson(SELECTED, listOfNotNull(selected?.let { it.radarFeature(selectedStart?.point() ?: it.point()) }))
        if (moving.isNotEmpty() || selectedStart != null) {
            animateTrainMovement { progress ->
                if (moving.isNotEmpty()) {
                    loaded.upsertGeoJson(MOVING, moving.map { (start, end) ->
                        end.radarFeature(interpolateTrainPoint(start.point(), end.point(), progress))
                    })
                }
                if (selected != null && selectedStart != null) {
                    loaded.upsertGeoJson(SELECTED, listOf(selected.radarFeature(
                        interpolateTrainPoint(selectedStart.point(), selected.point(), progress),
                    )))
                }
            }
        }
        if (moving.isNotEmpty()) {
            loaded.upsertGeoJson(TRAINS, allFeatures)
            loaded.upsertGeoJson(MOVING, emptyList())
        }
    }
    LaunchedEffect(active, selected?.id) {
        if (active != null && selected != null) {
            active.animateCamera(CameraUpdateFactory.newLatLngZoom(
                selected.latLng(), max(DETAIL_ZOOM, active.cameraPosition.zoom),
            ))
        }
    }
    LaunchedEffect(loaded, selected?.id) {
        if (selected == null) return@LaunchedEffect
        val marker = loaded?.getLayerAs<SymbolLayer>(SELECTED) ?: return@LaunchedEffect
        animateTrainEntry { scale -> marker.setProperties(iconSize(scale)) }
    }
    LaunchedEffect(active, reset, mapHeight > 0) {
        if (active != null && selected == null && mapHeight > 0) {
            val pad = (12 * density).toInt()
            val top = (150 * density).coerceAtMost(mapHeight * .30f).toInt()
            val bottom = (112 * density).coerceAtMost(mapHeight * .25f).toInt()
            active.moveCamera(CameraUpdateFactory.newLatLngBounds(india, pad, top, pad, bottom))
        }
    }
}

private fun Style.addRadarLayers(dark: Boolean) {
    addImage("reported", headingIcon(true))
    addImage("estimate", headingIcon(false))
    for (source in listOf(TRAINS, MOVING)) {
        upsertGeoJson(source, emptyList())
        addLayer(SymbolLayer(source, source).withProperties(
            iconImage(get("icon")),
            iconRotate(get("bearing")),
            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            iconSize(interpolate(linear(), zoom(), stop(3, .55f), stop(10, 1.3f), stop(15, 1.5f))),
            iconPadding(arrayOf(1f, 1f, 1f, 1f)),
            symbolSortKey(get("priority")),
        ))
        val labels = SymbolLayer("$source-numbers", source).withProperties(
            textField(get("number")), textSize(12f), textColor(if (dark) "#F8FAFC" else "#162437"),
            textHaloColor(if (dark) "#101929" else "#FFFFFF"), textHaloWidth(1.5f), textOffset(arrayOf(0f, 1.9f)),
        )
        labels.minZoom = 8f
        addLayer(labels)
    }
    upsertGeoJson(SELECTED, emptyList())
    addLayer(SymbolLayer(SELECTED, SELECTED).withProperties(
        iconImage("selected-train"), iconAllowOverlap(true), iconIgnorePlacement(true),
        iconOffset(arrayOf(0f, -12f)),
    ))
}

private fun RadarTrain.latLng() = LatLng(latitude, longitude)

private fun RadarTrain.point() = Point.fromLngLat(longitude, latitude)

private fun RadarTrain.radarFeature(point: Point = point()) = pointFeature(
    point.latitude(), point.longitude(), mapOf(
        "id" to id, "number" to number, "bearing" to bearing,
        "icon" to if (live) "reported" else "estimate",
        "priority" to if (live) 0 else 1,
    ),
)
