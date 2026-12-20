package com.ticketreminder.ui.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Free vector style hosted by OpenFreeMap (no API key). */
const val MAP_STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

/** True when lat/lng is a usable map coordinate (0,0 and garbage are rejected). */
fun hasMapCoordinate(lat: Double, lng: Double): Boolean =
    lat.isFinite() && lng.isFinite() &&
        (kotlin.math.abs(lat) > 0.0001 || kotlin.math.abs(lng) > 0.0001) &&
        lat in -90.0..90.0 && lng in -180.0..180.0

/**
 * Hosts a MapLibre [MapView] inside Compose and forwards Android lifecycle
 * events (required by MapLibre or the map renders blank). Also notifies
 * [onMapReady] with the MapView so callers can fetch the map instance.
 */
@Composable
fun MapLibreMapView(
    modifier: Modifier = Modifier,
    styleUri: String = MAP_STYLE_DARK,
    onMapReady: (MapView) -> Unit = {},
) {
    val context = LocalContext.current
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context)
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        when {
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> {
                mapView.onStart()
                mapView.onResume()
            }
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> {
                mapView.onStart()
            }
        }
        onMapReady(mapView)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.onPause() }
            runCatching { mapView.onStop() }
            runCatching { mapView.onDestroy() }
        }
    }
}

/** Creates/replaces a GeoJSON source from a list of features (safe to call repeatedly). */
fun Style.upsertGeoJson(sourceId: String, features: List<Feature>) {
    val collection = FeatureCollection.fromFeatures(features)
    val existing = getSourceAs<GeoJsonSource>(sourceId)
    if (existing != null) {
        existing.setGeoJson(collection)
    } else {
        addSource(GeoJsonSource(sourceId, collection))
    }
}

/** Builds a point feature with the given string/number properties. */
fun pointFeature(
    lat: Double,
    lng: Double,
    properties: Map<String, Any> = emptyMap(),
): Feature {
    val feature = Feature.fromGeometry(Point.fromLngLat(lng, lat))
    properties.forEach { (key, value) ->
        when (value) {
            is Number -> feature.addNumberProperty(key, value)
            is Boolean -> feature.addBooleanProperty(key, value)
            else -> feature.addStringProperty(key, value.toString())
        }
    }
    return feature
}
