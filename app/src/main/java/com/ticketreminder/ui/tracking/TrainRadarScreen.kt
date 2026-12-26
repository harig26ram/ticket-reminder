package com.ticketreminder.ui.tracking

import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ticketreminder.core.IST
import com.ticketreminder.data.CatalogDao
import com.ticketreminder.tracking.*
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.glassFieldColors
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

private val radarTime = DateTimeFormatter.ofPattern("dd MMM · HH:mm 'IST'").withZone(IST)

@Composable
internal fun TrainRadarScreen(
    client: OkHttpClient,
    catalog: CatalogDao,
    onBack: () -> Unit,
    onTrack: (String, LocalDate) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    val cacheDir = context.cacheDir
    val feed = remember(client, cacheDir) { RadarFeed(client, cacheDir) }
    var snapshot by remember { mutableStateOf<RadarSnapshot?>(null) }
    var failure by remember { mutableStateOf<IOException?>(null) }
    var cached by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var reset by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var liveOnly by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun select(id: String?) {
        focus.clearFocus()
        selectedId = id
    }
    // A blocked Wi-Fi connection may be replaced by a working mobile connection.
    if (failure != null && (failure as? RadarException)?.reason != RadarException.Reason.RATE_LIMITED) {
        DisposableEffect(context) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
                ?: return@DisposableEffect onDispose {}
            var previous = manager.activeNetwork
            val listener = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (network != previous && !refreshing) retry++
                    previous = network
                }
                override fun onLost(network: Network) {
                    if (previous == network) previous = null
                }
            }
            manager.registerDefaultNetworkCallback(listener, Handler(Looper.getMainLooper()))
            onDispose { manager.unregisterNetworkCallback(listener) }
        }
    }
    LaunchedEffect(snapshot?.timestamp) {
        val report = snapshot ?: return@LaunchedEffect
        delay(Duration.between(Instant.now(), report.timestamp.plusSeconds(1800)).toMillis())
        snapshot = null
        if (failure == null) failure = RadarException(RadarException.Reason.OUTDATED)
    }
    LaunchedEffect(lifecycle, feed, retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (snapshot == null) {
                snapshot = feed.cached()
                cached = snapshot != null
            }
            var failures = 0
            while (true) {
                refreshing = true
                try {
                    snapshot = feed.refresh()
                    cached = false
                    failure = null
                    failures = 0
                } catch (error: IOException) {
                    failure = error
                    failures++
                } finally {
                    refreshing = false
                }
                delay(radarDelayMs(failure, failures))
            }
        }
    }
    val trains = remember(snapshot, query, liveOnly) {
        snapshot?.trains.orEmpty().filter { (!liveOnly || it.live) && it.number.contains(query) }
    }
    val selected = trains.firstOrNull { it.id == selectedId }
    val name by produceState("", selected?.number) {
        value = ""
        if (selected != null) value = catalog.searchTrains(selected.number).firstOrNull { it.num == selected.number }?.name.orEmpty()
    }
    val stale = cached || failure != null || snapshot?.timestamp?.isBefore(Instant.now().minusSeconds(900)) == true
    val problem = failure?.let {
        when ((it as? RadarException)?.reason) {
            RadarException.Reason.ACCESS_DENIED -> "Loko denied access. Try mobile data."
            RadarException.Reason.RATE_LIMITED -> "Loko is limiting requests. Try again later."
            RadarException.Reason.UNAVAILABLE -> "Loko is down. Retrying automatically."
            RadarException.Reason.INVALID_RESPONSE -> "Loko returned unreadable train data."
            RadarException.Reason.OUTDATED -> "No recent update from Loko."
            null -> "Can’t reach Loko. Retrying automatically."
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        RadarMap(trains, selected, trainLivery(name), reset, ::select, Modifier.fillMaxSize())
        // Keep both panels reachable and a strip of map interactive on short displays.
        GlassSurface(
            modifier = Modifier.align(Alignment.TopCenter)
                .heightIn(max = if (snapshot == null) maxHeight else maxHeight * .5f)
                .padding(12.dp).widthIn(max = 560.dp).fillMaxWidth(),
            strong = true, shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp,
        ) {
            Column(
                Modifier.animateContentSize(tween(MotionMedium, easing = MotionEasing))
                    .verticalScroll(rememberScrollState()).padding(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Column(Modifier.weight(1f)) {
                        Text("Train radar", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            snapshot?.let { "Loko · ${radarTime.format(it.timestamp)}" } ?: "Loko · Network map",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    IconButton(onClick = { select(null); query = ""; reset++ }) {
                        Icon(Icons.Filled.Public, "Show India")
                    }
                }
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.filter(Char::isDigit).take(6); selectedId = null },
                        modifier = Modifier.weight(1f), singleLine = true, label = { Text("Train no.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = glassFieldColors(),
                        trailingIcon = if (query.isEmpty()) null else ({
                            IconButton(onClick = { query = ""; selectedId = null }) {
                                Icon(Icons.Filled.Close, "Clear search")
                            }
                        }),
                    )
                    FilterChip(
                        selected = liveOnly, onClick = { liveOnly = !liveOnly; selectedId = null },
                        label = { Text(if (stale && snapshot != null) "Reported" else "Live only") },
                        enabled = snapshot != null,
                        leadingIcon = if (liveOnly) ({ Icon(Icons.Filled.Check, null) }) else null,
                    )
                }
                if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (stale) {
                    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            listOfNotNull(if (snapshot != null) "Last known positions." else null, problem).joinToString(" "),
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(enabled = !refreshing, onClick = { retry++ }) { Text("Retry") }
                    }
                    if (failure != null && query.length in 4..6) {
                        val today = LocalDate.now(IST)
                        FilledTonalButton(
                            onClick = { onTrack(query, today) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Track $query · $today") }
                    } else if (failure != null && snapshot == null) {
                        Text("Enter a train number to try individual tracking.", Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        val report = snapshot ?: return@BoxWithConstraints
        GlassSurface(
            modifier = Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight * .45f)
                .padding(start = 12.dp, end = 12.dp, bottom = 30.dp).widthIn(max = 560.dp).fillMaxWidth(),
            strong = true, shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp,
        ) {
            AnimatedContent(
                targetState = selected,
                contentKey = { it?.id },
                transitionSpec = {
                    (fadeIn(tween(MotionMedium, easing = MotionEasing)) +
                        slideInVertically(tween(MotionMedium, easing = MotionEasing)) { it / 8 } togetherWith
                        fadeOut(tween(MotionMedium / 2, easing = MotionEasing)))
                        .using(SizeTransform { _, _ -> tween(MotionMedium, easing = MotionEasing) })
                },
                label = "radar-train",
            ) { train ->
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (train == null) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            itemVerticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("${trains.size} trains", fontWeight = FontWeight.Bold)
                            RadarLegendItem(if (stale) "Reported" else "Live", Color(0xFFFFBA66))
                            if (!liveOnly) {
                                RadarLegendItem("Estimated", Color(0xFF91AECA))
                            }
                        }
                        if (query.isNotEmpty() && trains.size in 1..6) {
                            trains.forEach { match ->
                                TextButton(onClick = { select(match.id) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("${match.number}   ·   ${match.originDate}   ·   ${match.station.orEmpty()}  ›  ${match.next.orEmpty()}")
                                }
                            }
                        } else {
                            Text(
                                when {
                                    trains.isEmpty() -> "No matching trains in this update."
                                    else -> "Zoom in and tap a train. Updates about every 5 min."
                                },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${train.number}  $name", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            IconButton(onClick = { selectedId = null }) { Icon(Icons.Filled.Close, "Close train details") }
                        }
                        Text(listOfNotNull(
                            if (!train.live) "Estimated" else if (stale) "Reported" else "Live",
                            train.speed?.let { "${it.toInt()} km/h" },
                            train.delayMinutes?.let { when {
                                it > 0 -> "$it min late"
                                it < 0 -> "${-it} min early"
                                else -> "On time"
                            } },
                        ).joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            listOfNotNull(train.station, train.next).joinToString(" → ") +
                                "   ·   " + radarTime.format(train.observed ?: report.timestamp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(onClick = { onTrack(train.number, train.originDate) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Track journey · ${train.originDate}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(9.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
