package com.ticketreminder.ui.tracking

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ticketreminder.core.IST
import com.ticketreminder.data.CatalogDao
import com.ticketreminder.tracking.*
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

private val radarTime = DateTimeFormatter.ofPattern("dd MMM · HH:mm 'IST'").withZone(IST)

@Composable
internal fun TrainRadarScreen(
    client: OkHttpClient,
    catalog: CatalogDao,
    onBack: () -> Unit,
    onTrack: (RadarTrain) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var snapshot by remember { mutableStateOf<RadarSnapshot?>(null) }
    var failed by remember { mutableStateOf(false) }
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
    LaunchedEffect(lifecycle, retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try {
                    snapshot = loadRadarSnapshot(client)
                    failed = false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                }
                delay(300_000L)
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
    val stale = failed || snapshot?.timestamp?.isBefore(Instant.now().minusSeconds(900)) == true
    Box(Modifier.fillMaxSize()) {
        RadarMap(trains, selected, trainLivery(name), reset, ::select, Modifier.fillMaxSize())
        Surface(
            Modifier.align(Alignment.TopCenter).padding(12.dp).fillMaxWidth(),
            shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp,
        ) {
            Column(Modifier.padding(8.dp)) {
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
                        modifier = Modifier.weight(1f), singleLine = true, label = { Text("Train number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = ""; selectedId = null }) {
                                Icon(Icons.Filled.Close, "Clear search")
                            }
                        },
                    )
                    FilterChip(
                        selected = liveOnly, onClick = { liveOnly = !liveOnly; selectedId = null },
                        label = { Text("Live only") },
                        leadingIcon = if (liveOnly) ({ Icon(Icons.Filled.Check, null) }) else null,
                    )
                }
                if (snapshot == null && !failed) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (stale) {
                    Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (snapshot == null) "Couldn’t load positions" else "Showing older positions",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = { retry++ }) { Text("Retry") }
                    }
                }
            }
        }
        Surface(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 26.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp,
        ) {
            AnimatedContent(targetState = selected, label = "radar-train") { train ->
                Column(
                    Modifier.heightIn(max = 206.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (train == null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${trains.size} trains", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Box(Modifier.size(9.dp).background(androidx.compose.ui.graphics.Color(0xFFFFBA66), CircleShape))
                            Text(if (stale) "Reported" else "Live", style = MaterialTheme.typography.labelMedium)
                            if (!liveOnly) {
                                Box(Modifier.size(9.dp).background(androidx.compose.ui.graphics.Color(0xFF91AECA), CircleShape))
                                Text("Estimated", style = MaterialTheme.typography.labelMedium)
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
                                    snapshot == null -> if (failed) "Check your connection and retry." else "Loading train positions…"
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
                                "   ·   " + radarTime.format(train.observed ?: snapshot?.timestamp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(onClick = { onTrack(train) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Track journey · ${train.originDate}")
                        }
                    }
                }
            }
        }
    }
}
