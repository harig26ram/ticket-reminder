package com.ticketreminder.ui.editor

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.core.TravelClass
import com.ticketreminder.datasource.TrainDataSource
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.Route
import com.ticketreminder.data.TrainSummary
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.StaggerDelay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * RouteEditorScreen — create or edit a route with catalog autocomplete.
 *
 * Fields:
 * - Train search (debounced 300ms → BundledCatalogSource.searchTrains, top-8 dropdown)
 * - Name (auto-suggested "{fromCode}-{toCode} {name}" if untouched)
 * - Departure/arrival time pickers (M3 TimePickerDialog)
 * - Class chips (TravelClass, single-select)
 * - Tatkal toggle
 * - Save validates: trainNumber non-empty, dep < arr (overnight not supported), at least one class
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteEditorScreen(
    routeId: Long?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    catalogSource: TrainDataSource,
    appDao: AppDao,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // --- Form state ---
    var trainNumber by remember { mutableStateOf("") }
    var trainName by remember { mutableStateOf("") }
    var fromCode by remember { mutableStateOf("") }
    var toCode by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var nameTouched by remember { mutableStateOf(false) }
    var departureTime by remember { mutableStateOf<LocalTime?>(null) }
    var arrivalTime by remember { mutableStateOf<LocalTime?>(null) }
    var selectedClass by remember { mutableStateOf<TravelClass?>(TravelClass.SLEEPER) }
    var tatkalEnabled by remember { mutableStateOf(true) }

    // --- Search state ---
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<TrainSummary>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var showDropdown by remember { mutableStateOf(false) }

    // Debounced search
    val debouncedQuery: String by remember {
        derivedStateOf { searchQuery }
    }

    // Trigger search with 300ms debounce
    LaunchedEffect(debouncedQuery) {
        if (debouncedQuery.isBlank()) {
            searchResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        try {
            delay(300) // debounce
            val result = catalogSource.searchTrains(debouncedQuery)
            searchResults = result.getOrElse { emptyList() }.take(8)
        } catch (e: Exception) {
            searchResults = emptyList()
        } finally {
            isSearching = false
        }
    }

    // Auto-suggest name when train selected and name not touched
    val suggestedName: String by remember {
        derivedStateOf {
            if (fromCode.isNotBlank() && toCode.isNotBlank() && trainName.isNotBlank()) {
                "${fromCode}-${toCode} $trainName"
            } else {
                ""
            }
        }
    }

    // Load existing route if editing
    var routeToEdit by remember { mutableStateOf<Route?>(null) }
    LaunchedEffect(routeId) {
        if (routeId != null && routeId > 0) {
            scope.launch(Dispatchers.IO) {
                val route = appDao.routeById(routeId)
                routeToEdit = route
            }
        }
    }

    // Initialize form from existing route
    LaunchedEffect(routeToEdit) {
        routeToEdit?.let { route ->
            trainNumber = route.trainNumber
            trainName = route.name
            fromCode = route.fromStationCode
            toCode = route.toStationCode
            name = route.name
            departureTime = route.departureTime
            arrivalTime = route.arrivalTime
            selectedClass = route.travelClass
            tatkalEnabled = route.tatkalEnabled
            nameTouched = true
        }
    }

    // --- Validation ---
    val isValid: Boolean by remember {
        derivedStateOf {
            trainNumber.isNotBlank() &&
            departureTime != null &&
            arrivalTime != null &&
            departureTime!! < arrivalTime!! &&
            selectedClass != null
        }
    }

    val overnightError: Boolean by remember {
        derivedStateOf {
            departureTime != null && arrivalTime != null && departureTime!! >= arrivalTime!!
        }
    }

    // --- Time pickers ---
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun showTimePicker(onSet: (LocalTime) -> Unit, initial: LocalTime? = null) {
        val initialTime = initial ?: LocalTime.now()
        TimePickerDialog(
            context,
            { _, hour, minute -> onSet(LocalTime.of(hour, minute)) },
            initialTime.hour,
            initialTime.minute,
            true, // 24-hour format
        ).show()
    }

    // --- Save action ---
    fun onSaveClick() {
        if (!isValid) return
        scope.launch(Dispatchers.IO) {
            val route = Route(
                id = routeId ?: 0L,
                name = if (name.isBlank()) suggestedName else name,
                trainNumber = trainNumber,
                fromStationCode = fromCode,
                toStationCode = toCode,
                departureTime = departureTime!!,
                arrivalTime = arrivalTime!!,
                travelClass = selectedClass!!,
                tatkalEnabled = tatkalEnabled,
                scheduleCached = false,
                createdAt = Instant.now(),
            )
            appDao.upsertRoute(route)
            onSaved()
        }
    }

    TopAppBar(
        title = { Text(if (routeId != null) "Edit Route" else "New Route") },
        navigationIcon = {
            Icon(Icons.Default.Close, contentDescription = "Back", modifier = Modifier
                .fillMaxSize()
                .clickable { onBack() }
                .padding(16.dp)
            )
        },
        actions = {
            TextButton(
                onClick = { onSaveClick() },
                enabled = isValid,
                modifier = Modifier.padding(end = 16.dp),
            ) {
                Icon(Icons.Default.Save, contentDescription = "Save")
                Text("Save")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // --- Train Search ---
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it; showDropdown = it.isNotBlank() },
                        label = { Text("Train number or name") },
                        leadingIcon = {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                )
                            } else {
                                Icon(Icons.Default.Search, contentDescription = "Search")
                            }
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { searchQuery = ""; searchResults = emptyList(); showDropdown = false }
                                    .padding(16.dp)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }

            // Dropdown results
            AnimatedVisibility(
                visible = showDropdown && searchResults.isNotEmpty(),
                enter = androidx.compose.animation.fadeIn(
                    animationSpec = tween(
                        durationMillis = MotionMedium,
                        easing = MotionEasing,
                    ),
                ) + androidx.compose.animation.slideInVertically(
                    initialOffsetY = { -it },
                    animationSpec = tween(
                        durationMillis = MotionMedium,
                        easing = MotionEasing,
                    ),
                ),
                exit = androidx.compose.animation.fadeOut(
                    animationSpec = tween(
                        durationMillis = MotionMedium,
                        easing = MotionEasing,
                    ),
                ) + androidx.compose.animation.slideOutVertically(
                    targetOffsetY = { -it },
                    animationSpec = tween(
                        durationMillis = MotionMedium,
                        easing = MotionEasing,
                    ),
                ),
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(searchResults) { train ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .clickable {
                                        trainNumber = train.num
                                        trainName = train.name
                                        fromCode = train.fromCode
                                        toCode = train.toCode
                                        searchQuery = "${train.num} ${train.name}"
                                        showDropdown = false
                                        // Auto-suggest name if not touched
                                        if (!nameTouched) {
                                            name = suggestedName
                                        }
                                    }
                                    .background(MaterialTheme.colorScheme.surface),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Train,
                                    contentDescription = "Train",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp).padding(end = 12.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "${train.num} \u2014 ${train.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${train.fromCode} \u2192 ${train.toCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- Route Name ---
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                nameTouched = true
            },
            label = { Text("Route name") },
            placeholder = { Text(suggestedName) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        // --- Time Pickers ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Departure time
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Departure", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimePicker({ departureTime = it }) }
                        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = departureTime?.format(timeFormatter) ?: "Select time",
                            style = MaterialTheme.typography.bodyLarge,
                            color = departureTime?.let { MaterialTheme.colorScheme.onSurface } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = "Open time picker",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Arrival time
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Arrival", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimePicker({ arrivalTime = it }) }
                        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = arrivalTime?.format(timeFormatter) ?: "Select time",
                            style = MaterialTheme.typography.bodyLarge,
                            color = arrivalTime?.let { MaterialTheme.colorScheme.onSurface } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = "Open time picker",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Overnight error
        if (overnightError) {
            Text(
                text = "Overnight trains not supported yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            )
        }

        // --- Class Chips ---
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Travel class", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TravelClass.values().forEach { cls ->
                    val isSelected = selectedClass == cls
                    val badgeColor = travelClassBadgeColor(cls)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clickable { selectedClass = cls }
                            .padding(vertical = 12.dp)
                            .background(
                                color = if (isSelected) badgeColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) badgeColor else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(12.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cls.code,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) badgeColor else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // --- Tatkal Toggle ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Tatkal booking", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Get reminder 1 hour before Tatkal opens",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Checkbox(
                checked = tatkalEnabled,
                onCheckedChange = { tatkalEnabled = it },
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

/**
 * Maps [TravelClass] to a distinct badge color (matches RouteCard).
 */
@Composable
private fun travelClassBadgeColor(travelClass: TravelClass): Color {
    return when (travelClass) {
        TravelClass.ANUBHOG -> Color(0xFF6A1B9A)
        TravelClass.FIRST -> Color(0xFF6A1B9A)
        TravelClass.TWO_TIER -> Color(0xFF1565C0)
        TravelClass.THREE_TIER -> Color(0xFF00695C)
        TravelClass.SLEEPER -> Color(0xFF2E7D32)
        TravelClass.SECOND_SITTING -> Color(0xFF424242)
        TravelClass.CHAIR_CAR -> Color(0xFFF57F17)
        TravelClass.EXEC_CHAIR -> Color(0xFF6A1B9A)
    }
}