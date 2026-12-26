package com.ticketreminder.ui.stations

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.ticketreminder.data.StationSummary
import com.ticketreminder.ui.maps.pointFeature
import com.ticketreminder.ui.maps.upsertGeoJson
import com.ticketreminder.ui.theme.GlassSurface
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory

private const val USER_LOCATION = "station-user-location"

@Composable
internal fun StationMapControls(
    map: MapLibreMap?,
    style: Style?,
    station: StationSummary,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val permission = Manifest.permission.ACCESS_COARSE_LOCATION
    var request by remember { mutableStateOf<CancellationTokenSource?>(null) }
    var userLocation by remember { mutableStateOf<LatLng?>(null) }

    fun locate() {
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) return
        val token = CancellationTokenSource()
        request = token
        val options = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setDurationMillis(12_000L)
            .setMaxUpdateAgeMillis(30_000L)
            .build()
        try {
            LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(options, token.token)
                .addOnCompleteListener { task ->
                    if (request !== token) return@addOnCompleteListener
                    request = null
                    val location = if (task.isSuccessful) task.result else null
                    if (location == null) {
                        Toast.makeText(context, "Current location is unavailable.", Toast.LENGTH_SHORT).show()
                    } else {
                        val point = LatLng(location.latitude, location.longitude)
                        userLocation = point
                        map?.animateCamera(CameraUpdateFactory.newLatLng(point))
                    }
                }
        } catch (_: SecurityException) {
            request = null
            Toast.makeText(context, "Location permission changed.", Toast.LENGTH_SHORT).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate()
        else Toast.makeText(context, "You can still browse the map without location access.", Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(Unit) {
        onDispose {
            val active = request
            request = null
            active?.cancel()
        }
    }

    LaunchedEffect(style, userLocation) {
        val location = userLocation ?: return@LaunchedEffect
        if (style == null) return@LaunchedEffect
        style.upsertGeoJson(USER_LOCATION, listOf(pointFeature(location.latitude, location.longitude)))
        if (style.getLayer(USER_LOCATION) == null) {
            style.addLayer(CircleLayer(USER_LOCATION, USER_LOCATION).withProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleColor("#2563EB"),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
            ))
        }
    }

    GlassSurface(modifier = modifier, shape = RoundedCornerShape(20.dp), strong = true) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(enabled = map != null, onClick = {
                map?.animateCamera(CameraUpdateFactory.zoomBy(1.0))
            }) {
                Icon(Icons.Filled.Add, contentDescription = "Zoom in")
            }
            IconButton(enabled = map != null, onClick = {
                map?.animateCamera(CameraUpdateFactory.zoomBy(-1.0))
            }) {
                Icon(Icons.Filled.Remove, contentDescription = "Zoom out")
            }
            IconButton(enabled = map != null, onClick = {
                map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(station.lat, station.lng), 14.5))
            }) {
                Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Recenter on station")
            }
            IconButton(enabled = map != null && request == null, onClick = {
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) locate()
                else permissionLauncher.launch(permission)
            }) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Find approximate location")
            }
        }
    }
}
