package com.ticketreminder.ui.stations

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ticketreminder.data.CatalogDao
import com.ticketreminder.data.StationSummary
import com.ticketreminder.ui.theme.GlassCard
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.glassFieldColors
import com.ticketreminder.ui.theme.glassTopBarColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * StationExplorerScreen — browse/search railway stations from the bundled catalog.
 *
 * - Stations with coordinates are listed first under "Available stations".
 * - Stations lacking coordinates stay accessible in a separate section.
 * - The Map tab plots every station that has coordinates; tapping a dot opens its preview.
 * - Refresh re-reads the bundled catalog (used after catalog data updates).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationExplorerScreen(
    catalogDao: CatalogDao,
    onStationClick: (StationSummary) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Optional catalog refresh (since last app version); safe to skip in previews/tests. */
    onRefreshCatalog: (suspend () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var stations by remember { mutableStateOf<List<StationSummary>>(emptyList()) }
    var mapStations by remember { mutableStateOf<List<StationSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isMapLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }
    var showMap by rememberSaveable { mutableStateOf(false) }
    var selectedZone by rememberSaveable { mutableStateOf<String?>(null) }

    // Upgraded installs may still hold station rows without coordinates:
    // repopulate once from the enriched asset before the first query.
    LaunchedEffect(Unit) {
        val needsRefresh = withContext(Dispatchers.IO) {
            catalogDao.countStationsWithCoordinates() == 0
        }
        if (needsRefresh && onRefreshCatalog != null) {
            isRefreshing = true
            runCatching { onRefreshCatalog.invoke() }
            isRefreshing = false
            refreshTick++
        }
    }

    // List data (all catalog rows when idle, or matches for a query).
    LaunchedEffect(searchQuery, refreshTick) {
        isLoading = true
        stations = withContext(Dispatchers.IO) {
            val q = searchQuery.trim()
            if (q.isBlank()) {
                catalogDao.allStationsWithCoordinates() +
                    catalogDao.allStationsWithoutCoordinates()
            } else {
                catalogDao.searchStations(q, limit = 500)
            }
        }
        isLoading = false
    }

    // Full map dataset: every station that has coordinates (independent of filters).
    LaunchedEffect(refreshTick) {
        mapStations = withContext(Dispatchers.IO) {
            catalogDao.allStationsWithCoordinates()
        }
        isMapLoading = false
    }

    val zones = remember(stations) {
        stations.map { it.zone }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(stations, selectedZone) {
        val zone = selectedZone
        if (zone != null) stations.filter { it.zone == zone } else stations
    }
    val available = remember(filtered) { filtered.filter { it.hasCoordinates } }
    val withoutCoords = remember(filtered) { filtered.filter { !it.hasCoordinates } }

    val loading = if (showMap) isMapLoading else isLoading
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            colors = glassTopBarColors(),
            title = { Text("Stations", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (isRefreshing) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else {
                    IconButton(
                        onClick = {
                            if (onRefreshCatalog != null) {
                                scope.launch {
                                    isRefreshing = true
                                    runCatching { onRefreshCatalog.invoke() }
                                    isRefreshing = false
                                    refreshTick++
                                }
                            } else {
                                refreshTick++
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh stations")
                    }
                }
            },
        )

        GlassSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                // List / Map toggle + result count
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !showMap,
                        onClick = { showMap = false },
                        label = { Text("List") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                    )
                    FilterChip(
                        selected = showMap,
                        onClick = {
                            focus.clearFocus()
                            showMap = true
                        },
                        label = { Text("Map") },
                        leadingIcon = {
                            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = when {
                            loading -> "Loading..."
                            showMap -> "${mapStations.size} on map"
                            else -> "${filtered.size} stations"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(
                    visible = !showMap,
                    enter = expandVertically(tween(MotionMedium, easing = MotionEasing), expandFrom = Alignment.Top) +
                        fadeIn(tween(MotionMedium, easing = MotionEasing)),
                    exit = shrinkVertically(tween(MotionMedium, easing = MotionEasing), shrinkTowards = Alignment.Top) +
                        fadeOut(tween(MotionMedium / 2)),
                ) {
                    Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Search by station name or code...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear")
                                    }
                                }
                            },
                            colors = glassFieldColors(),
                            shape = RoundedCornerShape(18.dp),
                            singleLine = true,
                        )
                        if (zones.isNotEmpty() || selectedZone != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item(key = "__all__") {
                                    FilterChip(
                                        selected = selectedZone == null,
                                        onClick = { selectedZone = null },
                                        label = { Text("All zones") },
                                    )
                                }
                                items(zones, key = { it }) { zone ->
                                    FilterChip(
                                        selected = selectedZone == zone,
                                        onClick = { selectedZone = if (selectedZone == zone) null else zone },
                                        label = { Text(zone) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        when {
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            showMap -> {
                if (mapStations.isEmpty()) {
                    EmptyStations(
                        title = "No map data yet",
                        message = "Station coordinates are not loaded. Tap refresh to reload the bundled catalog.",
                    )
                } else {
                    StationMap(
                        stations = mapStations,
                        onStationClick = onStationClick,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            }

            filtered.isEmpty() -> {
                EmptyStations(
                    title = "No stations found",
                    message = if (searchQuery.isNotBlank()) "Try a different station name or code." else "The bundled station catalog is empty.",
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (available.isNotEmpty()) {
                        item(key = "header-available") {
                            StationSectionHeader(
                                title = "Available stations",
                                count = available.size,
                                subtitle = "With map coordinates",
                            )
                        }
                        items(available, key = { "avail-${it.code}" }) { station ->
                            StationCard(
                                station = station,
                                onClick = { onStationClick(station) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }

                    if (withoutCoords.isNotEmpty()) {
                        item(key = "header-unavailable") {
                            StationSectionHeader(
                                title = "Without coordinates",
                                count = withoutCoords.size,
                                subtitle = "Still tracked; 3D preview unavailable",
                            )
                        }
                        items(withoutCoords, key = { "no-${it.code}" }) { station ->
                            StationCard(
                                station = station,
                                onClick = { onStationClick(station) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }

                    item(key = "bottom-spacer") { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun StationSectionHeader(
    title: String,
    count: Int,
    subtitle: String,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = count.toString(),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyStations(title: String, message: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationCard(
    station: StationSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasCoords = station.hasCoordinates
    val details = buildList {
        if (station.state.isNotBlank()) add(station.state)
        if (station.zone.isNotBlank()) add("Zone ${station.zone}")
    }.joinToString(" • ").ifBlank {
        if (hasCoords) "Coordinates available" else "No map data in catalog"
    }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (hasCoords) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = station.code,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (hasCoords) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (hasCoords) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "3D",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}
