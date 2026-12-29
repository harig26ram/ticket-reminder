package com.ticketreminder.ui.maps

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer

private const val MAP_STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"

@Composable
internal fun mapUsesDarkStyle(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Updates the basemap on the existing map, preserving its camera and gestures. */
@Composable
internal fun rememberMapStyle(map: MapLibreMap?, dark: Boolean = mapUsesDarkStyle()): Style? {
    var style by remember(map, dark) { mutableStateOf<Style?>(null) }
    DisposableEffect(map, dark) {
        var active = true
        val uri = if (dark) MAP_STYLE_DARK else MAP_STYLE_LIGHT
        map?.setStyle(Style.Builder().fromUri(uri)) { loaded ->
            if (active) {
                applyBasemapContrast(loaded, dark)
                style = loaded
            }
        }
        onDispose { active = false }
    }
    return style
}

private fun applyBasemapContrast(style: Style, dark: Boolean) {
    // Recolor the provider's existing features. Keep its geometry, filters and zoom rules.
    if (dark) {
        style.getLayerAs<FillLayer>("water")
            ?.setProperties(PropertyFactory.fillColor("#18354D"))
        style.layers.filterIsInstance<LineLayer>().filter { it.id.startsWith("railway") }.forEach { layer ->
            val color = if (layer.id.endsWith("_dashline")) "#302645" else "#B4A7D4"
            layer.setProperties(PropertyFactory.lineColor(color))
        }
        style.layers.filterIsInstance<SymbolLayer>().filter {
            it.id.startsWith("place_") || it.id.startsWith("highway_name_") || it.id == "water_name"
        }.forEach { layer ->
            layer.setProperties(PropertyFactory.textColor("#D5DFEA"))
        }
    } else {
        style.layers.filterIsInstance<LineLayer>().filter {
            it.id.contains("_major_rail") || it.id.contains("_transit_rail")
        }.forEach { layer ->
            layer.setProperties(PropertyFactory.lineColor("#69577F"))
        }
    }
}
