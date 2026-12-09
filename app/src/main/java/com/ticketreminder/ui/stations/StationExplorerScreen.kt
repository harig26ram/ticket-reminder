package com.ticketreminder.ui.stations

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Station data model for the explorer.
 */
data class Station(
    val code: String,
    val name: String,
    val city: String,
    val state: String,
    val zone: String,
    val isMajor: Boolean = false,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
)

/**
 * Sample station data — in production, this comes from the catalog API.
 */
val sampleStations = listOf(
    Station("NDLS", "New Delhi", "New Delhi", "Delhi", "NR", isMajor = true, lat = 28.6420, lng = 77.2195),
    Station("BCT", "Mumbai Central", "Mumbai", "Maharashtra", "WR", isMajor = true, lat = 18.9667, lng = 72.8333),
    Station("HWH", "Howrah Jn", "Kolkata", "West Bengal", "ER", isMajor = true, lat = 22.5854, lng = 88.3419),
    Station("MAS", "Chennai Central", "Chennai", "Tamil Nadu", "SR", isMajor = true, lat = 13.0827, lng = 80.2707),
    Station("SBC", "KSR Bengaluru", "Bengaluru", "Karnataka", "SWR", isMajor = true, lat = 12.9766, lng = 77.5713),
    Station("JP", "Jaipur Jn", "Jaipur", "Rajasthan", "NWR", lat = 26.9167, lng = 75.7833),
    Station("ADI", "Ahmedabad Jn", "Ahmedabad", "Gujarat", "WR", lat = 23.0333, lng = 72.5833),
    Station("BPL", "Bhopal Jn", "Bhopal", "Madhya Pradesh", "WCR", lat = 23.2667, lng = 77.4000),
    Station("LKO", "Lucknow Charbagh", "Lucknow", "Uttar Pradesh", "NER", lat = 26.8500, lng = 80.9167),
    Station("PUNE", "Pune Jn", "Pune", "Maharashtra", "CR", lat = 18.5289, lng = 73.8744),
    Station("HYB", "Hyderabad Decan", "Hyderabad", "Telangana", "SCR", lat = 17.3833, lng = 78.4667),
    Station("KOAA", "Kolkata", "Kolkata", "West Bengal", "ER", lat = 22.5697, lng = 88.3697),
    Station("TVC", "Thiruvananthapuram", "Thiruvananthapuram", "Kerala", "SR", lat = 8.4855, lng = 76.9492),
    Station("CSMT", "Chhatrapati Shivaji", "Mumbai", "Maharashtra", "CR", lat = 18.9398, lng = 72.8355),
    Station("BBS", "Bhubaneswar", "Bhubaneswar", "Odisha", "ECOR", lat = 20.2444, lng = 85.8178),
)

/**
 * StationExplorerScreen — Browse and search railway stations.
 *
 * Features:
 * - Search bar with real-time filtering
 * - Zone filter chips
 * - Station cards with code, name, city, zone
 * - Major station highlighting
 * - Tap to view station details / 3D view
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationExplorerScreen(
    onStationClick: (Station) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedZone by remember { mutableStateOf<String?>(null) }

    // Filter stations
    val filteredStations = sampleStations.filter { station ->
        val matchesSearch = searchQuery.isEmpty() ||
                station.name.contains(searchQuery, ignoreCase = true) ||
                station.code.contains(searchQuery, ignoreCase = true) ||
                station.city.contains(searchQuery, ignoreCase = true)

        val matchesZone = selectedZone == null || station.zone == selectedZone

        matchesSearch && matchesZone
    }

    // Get unique zones
    val zones = sampleStations.map { it.zone }.distinct().sorted()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Top bar
        TopAppBar(
            title = {
                Text(
                    "Stations",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = {
                Text(
                    "Search by name, code, or city...",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear")
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Zone filter chips
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // "All" chip
                    FilterChip(
                        selected = selectedZone == null,
                        onClick = { selectedZone = null },
                        label = { Text("All") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )

                    // Zone chips
                    zones.forEach { zone ->
                        FilterChip(
                            selected = selectedZone == zone,
                            onClick = { selectedZone = zone },
                            label = { Text(zone) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            // Results count
            item {
                Text(
                    text = "${filteredStations.size} stations found",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Station list
            items(filteredStations) { station ->
                StationCard(
                    station = station,
                    onClick = { onStationClick(station) },
                )
            }

            // Bottom padding
            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
}

/**
 * Individual station card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationCard(
    station: Station,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (station.isMajor) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Station code badge
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (station.isMajor) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = station.code.take(3),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (station.isMajor) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Station info
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (station.isMajor) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Major station",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = station.city,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = station.state,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Zone badge
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = station.zone,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
