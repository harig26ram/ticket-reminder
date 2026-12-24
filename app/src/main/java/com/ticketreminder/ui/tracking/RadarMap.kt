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
import kotlin.math.max

private const val TRAINS = "radar-trains"
private const val SELECTED = "radar-selection"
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
    var style by remember { mutableStateOf<Style?>(null) }
    val select by rememberUpdatedState(onSelect)
    val density = LocalDensity.current.density
    val hitRadius = 18f * density
    var mapHeight by remember { mutableIntStateOf(0) }
    MapLibreMapView(modifier.onSizeChanged { mapHeight = it.height }) { view ->
        view.getMapAsync { instance ->
            map = instance
            instance.setStyle(Style.Builder().fromUri(MAP_STYLE_DARK)) { loaded ->
                loaded.addImage("reported", headingIcon(true))
                loaded.addImage("estimate", headingIcon(false))
                loaded.upsertGeoJson(TRAINS, emptyList())
                loaded.upsertGeoJson(SELECTED, emptyList())
                loaded.addLayer(SymbolLayer(TRAINS, TRAINS).withProperties(
                    iconImage(get("icon")),
                    iconRotate(get("bearing")),
                    iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    iconSize(interpolate(linear(), zoom(), stop(3, .55f), stop(10, 1.3f))),
                    iconPadding(arrayOf(1f, 1f, 1f, 1f)),
                    symbolSortKey(get("priority")),
                ))
                val labels = SymbolLayer("radar-numbers", TRAINS).withProperties(
                    textField(get("number")), textSize(12f), textColor("#F8FAFC"),
                    textHaloColor("#101929"), textHaloWidth(1.5f), textOffset(arrayOf(0f, 1.9f)),
                )
                labels.minZoom = 8f
                loaded.addLayer(labels)
                loaded.addLayer(SymbolLayer(SELECTED, SELECTED).withProperties(
                    iconImage("selected-train"), iconAllowOverlap(true), iconIgnorePlacement(true),
                    iconOffset(arrayOf(0f, -12f)),
                ))
                style = loaded
            }
        }
    }
    val active = map
    val loaded = style
    DisposableEffect(active, loaded, hitRadius) {
        if (active == null || loaded == null) return@DisposableEffect onDispose {}
        val listener = MapLibreMap.OnMapClickListener { coordinates ->
            val p = active.projection.toScreenLocation(coordinates)
            val area = RectF(p.x-hitRadius, p.y-hitRadius, p.x+hitRadius, p.y+hitRadius)
            val hit = active.queryRenderedFeatures(area, TRAINS, "radar-numbers").minByOrNull {
                val point = it.geometry() as org.maplibre.geojson.Point
                val screen = active.projection.toScreenLocation(LatLng(point.latitude(), point.longitude()))
                kotlin.math.hypot(screen.x - p.x, screen.y - p.y)
            }
            select(hit?.getStringProperty("id"))
            true
        }
        active.addOnMapClickListener(listener)
        onDispose { active.removeOnMapClickListener(listener) }
    }
    LaunchedEffect(loaded, trains) {
        if (loaded == null) return@LaunchedEffect
        val features = withContext(Dispatchers.Default) {
            trains.map { train ->
                pointFeature(train.latitude, train.longitude, mapOf(
                    "id" to train.id, "number" to train.number, "bearing" to train.bearing,
                    "icon" to if (train.live) "reported" else "estimate",
                    "priority" to if (train.live) 0 else 1,
                ))
            }
        }
        loaded.upsertGeoJson(TRAINS, features)
    }
    if (selected != null) TrainModelImage(active, loaded, "selected-train", livery)
    LaunchedEffect(loaded, selected) {
        if (loaded == null) return@LaunchedEffect
        loaded.upsertGeoJson(SELECTED, listOfNotNull(selected?.let { pointFeature(it.latitude, it.longitude) }))
    }
    LaunchedEffect(active, loaded, selected?.id) {
        if (active == null || loaded == null) return@LaunchedEffect
        if (selected != null) {
            active.animateCamera(CameraUpdateFactory.newLatLngZoom(
                LatLng(selected.latitude, selected.longitude), max(8.5, active.cameraPosition.zoom),
            ))
            val marker = loaded.getLayer(SELECTED) as? SymbolLayer ?: return@LaunchedEffect
            animateTrainEntry { scale -> marker.setProperties(iconSize(scale)) }
        }
    }
    LaunchedEffect(active, loaded, reset, mapHeight > 0) {
        if (active != null && loaded != null && selected == null && mapHeight > 0) {
            val pad = (12 * density).toInt()
            val top = (150 * density).coerceAtMost(mapHeight * .30f).toInt()
            val bottom = (112 * density).coerceAtMost(mapHeight * .25f).toInt()
            active.moveCamera(CameraUpdateFactory.newLatLngBounds(india, pad, top, pad, bottom))
        }
    }
}
