package com.ticketreminder.ui.editor

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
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
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.width
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

/**
 * RouteEditorScreen — create or edit a route with catalog autocomplete.
 *
 * Fields:
 * - Train search (debounced 300ms → BundledCatalogSource.searchTrains, top-8 dropdown)
 * - Name (auto-suggested "{fromCode}-{toCode} {name}" if untouched)
 * - Departure/arrival time pickers (platform TimePickerDialog with M3 styling)
 * - Class chips (TravelClass, single-select)
 * - Tatkal toggle
 * - Save validates: trainNumber non-empty, dep < arr (overnight not supported), at least one class
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RouteEditorScreen(
    routeId: Long?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    catalogSource: TrainDataSource,
    appDao: AppDao,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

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

    // Debounced search using LaunchedEffect with key cancellation
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            searchResults = emptyList()
            isSearching = false
            showDropdown = false
            return@LaunchedEffect
        }
        isSearching = true
        showDropdown = true
        try {
            delay(300) // debounce - LaunchedEffect key change cancels previous
            val result = catalogSource.searchTrains(searchQuery)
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

    // Focus requesters for accessibility and UX
    val trainSearchFocusRequester = remember { FocusRequester() }
    val routeNameFocusRequester = remember { FocusRequester() }

    // Auto-select an exactly-typed train number so Save works without an extra
    // tap on the list. Re-runs when the query or the results change: an exact
    // match selects it; a query that no longer shows the selected train (user
    // kept typing) drops the selection instead of saving a stale train.
    // A tap-selection sets searchQuery to "num name", which never equals a bare
    // num and still starts with "num ", so it is never clobbered or cleared.
    LaunchedEffect(searchResults, searchQuery) {
        val typed = searchQuery.trim()
        val exact = searchResults.firstOrNull { it.num.equals(typed, ignoreCase = true) }
        when {
            exact != null -> {
                trainNumber = exact.num
                trainName = exact.name
                fromCode = exact.fromCode
                toCode = exact.toCode
                if (!nameTouched) {
                    name = suggestedName
                }
                // Move focus to route name field after auto-select
                routeNameFocusRequester.requestFocus()
            }
            typed != trainNumber && !typed.startsWith("$trainNumber ") -> {
                trainNumber = ""
                trainName = ""
                fromCode = ""
                toCode = ""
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

    // --- Time pickers (Compose Dialog with TimePicker) ---
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    var timePickerOpen by remember { mutableStateOf(false) }
    var timePickerTarget by remember { mutableStateOf<((LocalTime) -> Unit)?>(null) }
    var timePickerInitial by remember { mutableStateOf<LocalTime?>(null) }

    fun showTimePicker(onSet: (LocalTime) -> Unit, initial: LocalTime? = null) {
        // Hide keyboard before showing time picker to avoid overlap
        keyboardController?.hide()
        timePickerTarget = onSet
        timePickerInitial = initial
        timePickerOpen = true
    }

    // Time picker dialog (custom overlay with dropdown pickers)
    if (timePickerOpen) {
        val initialTime = timePickerInitial ?: LocalTime.now()
        var selectedHour by remember { mutableStateOf(initialTime.hour) }
        var selectedMinute by remember { mutableStateOf(initialTime.minute) }
        val is24Hour = false
        var hourExpanded by remember { mutableStateOf(false) }
        var minuteExpanded by remember { mutableStateOf(false) }
        var amPmExpanded by remember { mutableStateOf(false) }

        // Full-screen overlay with centered card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable { timePickerOpen = false }, // Dismiss on background click
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Select time", style = MaterialTheme.typography.headlineSmall)
                        
                        // Hour picker
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text("Hour", style = MaterialTheme.typography.titleMedium, modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(top = 16.dp))
                            ExposedDropdownMenuBox(
                                expanded = hourExpanded,
                                onExpandedChange = { hourExpanded = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .height(48.dp)
                                    .padding(top = 16.dp),
                            ) {
                                DropdownMenu(
                                    expanded = hourExpanded,
                                    onDismissRequest = { hourExpanded = false },
                                ) {
                                    val hourRange = if (is24Hour) 0..23 else 1..12
                                    hourRange.forEach { h ->
                                        DropdownMenuItem(
                                            onClick = {
                                                selectedHour = if (is24Hour) h else (h % 12)
                                                hourExpanded = false
                                            },
                                            text = { 
                                                Text(
                                                    text = if (is24Hour) h.toString().padStart(2, '0') else h.toString(),
                                                    style = MaterialTheme.typography.bodyLarge
                                                )
                                            },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp),
                                        )
                                    }
                                }
                                TextField(
                                    value = if (is24Hour) selectedHour.toString().padStart(2, '0')
                                           else {
                                               val h = selectedHour % 12
                                               if (h == 0) "12" else h.toString().padStart(2, '0')
                                           },
                                    onValueChange = {},
                                    label = { Text("Hour") },
                                    readOnly = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = { Icon(Icons.Filled.ExpandMore, contentDescription = "") },
                                    
                                )
                            }
                            // AM/PM selector for 12-hour format
                            if (!is24Hour) {
                                ExposedDropdownMenuBox(
                                    expanded = amPmExpanded,
                                    onExpandedChange = { amPmExpanded = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.5f)
                                        .height(48.dp)
                                        .padding(top = 16.dp),
                                ) {
                                    DropdownMenu(
                                        expanded = amPmExpanded,
                                        onDismissRequest = { amPmExpanded = false },
                                    ) {
                                        listOf("AM", "PM").forEach { ap ->
                                            DropdownMenuItem(
                                                onClick = {
                                                    selectedHour = if (ap == "AM") selectedHour % 12 else (selectedHour % 12) + 12
                                                    amPmExpanded = false
                                                },
                                                text = { 
                                                    Text(
                                                        text = ap,
                                                        style = MaterialTheme.typography.bodyLarge
                                                    )
                                                },
                                                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp),
                                            )
                                        }
                                    }
                                    TextField(
                                        value = if (selectedHour < 12) "AM" else "PM",
                                        onValueChange = {},
                                        label = { Text("") },
                                        readOnly = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        trailingIcon = { Icon(Icons.Filled.ExpandMore, contentDescription = "") },
                                        
                                    )
                                }
                            }
                        }
                        
                        // Minute picker
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text("Minute", style = MaterialTheme.typography.titleMedium, modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(top = 8.dp))
                            ExposedDropdownMenuBox(
                                expanded = minuteExpanded,
                                onExpandedChange = { minuteExpanded = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .height(48.dp)
                                    .padding(top = 8.dp),
                            ) {
                                DropdownMenu(
                                    expanded = minuteExpanded,
                                    onDismissRequest = { minuteExpanded = false },
                                ) {
                                    (0..59 step 5).forEach { m ->
                                        DropdownMenuItem(
                                            onClick = {
                                                selectedMinute = m
                                                minuteExpanded = false
                                            },
                                            text = { 
                                                Text(
                                                    text = m.toString().padStart(2, '0'),
                                                    style = MaterialTheme.typography.bodyLarge
                                                )
                                            },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp),
                                        )
                                    }
                                }
                                TextField(
                                    value = selectedMinute.toString().padStart(2, '0'),
                                    onValueChange = {},
                                    label = { Text("Minute") },
                                    readOnly = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = { Icon(Icons.Filled.ExpandMore, contentDescription = "") },
                                    
                                )
                            }
                        }
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { timePickerOpen = false }) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    timePickerTarget?.invoke(LocalTime.of(selectedHour, selectedMinute))
                                    timePickerOpen = false
                                    timePickerTarget = null
                                },
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                Text("OK")
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Save action ---
    var showErrors by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun onSaveClick() {
        if (!isValid) {
            showErrors = true
            return
        }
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
            // onSaved() navigates (popBackStack); navigation must run on the main thread.
            withContext(Dispatchers.Main) {
                // Show success snackbar before navigating
                snackbarHostState.showSnackbar("Route saved")
                onSaved()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {

    TopAppBar(
        title = { Text(if (routeId != null) "Edit Route" else "New Route") },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.Close, contentDescription = "Back")
            }
        },
        actions = {
            TextButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onSaveClick()
                },
                modifier = Modifier
                    .padding(end = 16.dp)
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Save, contentDescription = "")
                    Text("Save")
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
    )

    SnackbarHost(hostState = snackbarHostState)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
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
                        onValueChange = { newText: String -> searchQuery = newText; showDropdown = newText.isNotBlank() },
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
                                IconButton(onClick = { searchQuery = ""; searchResults = emptyList(); showDropdown = false }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(trainSearchFocusRequester),
                        singleLine = true,
                    )
                }
            }

            // Dropdown results - AnimatedContent crossfade with skeleton shimmer while searching
            // Request focus on first render for accessibility
            LaunchedEffect(Unit) {
                trainSearchFocusRequester.requestFocus()
            }
            AnimatedContent(
                targetState = if (showDropdown && searchResults.isNotEmpty()) searchResults else emptyList<TrainSummary>(),
                transitionSpec = {
                    val isEnter = (targetState as List<*>).isNotEmpty()
                    val enter: EnterTransition = if (isEnter) {
                        fadeIn(animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing)) +
                            slideInVertically(
                                initialOffsetY = { -it }, animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing)
                            )
                    } else {
                        fadeIn(animationSpec = tween(durationMillis = 0)) // No enter animation when exiting
                    }
                    val exit: ExitTransition = if (isEnter) {
                        fadeOut(animationSpec = tween(durationMillis = 0)) // No exit animation when entering
                    } else {
                        fadeOut(animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing)) +
                            slideOutVertically(
                                targetOffsetY = { -it }, animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing)
                            )
                    }
                    ContentTransform(enter, exit)
                },
            ) { results ->
                if (results.isNotEmpty()) {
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
                            items(results) { train ->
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
                                            // Move focus to route name field for better UX
                                            routeNameFocusRequester.requestFocus()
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
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${train.fromCode} \u2192 ${train.toCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (train.num == trainNumber) {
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
                } else if (isSearching) {
                    // Skeleton shimmer while searching
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .padding(vertical = 8.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            shape = RoundedCornerShape(8.dp),
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Validation error: no train selected (Save tapped while incomplete)
        if (showErrors && trainNumber.isBlank()) {
            Text(
                text = "Choose a train from the list to continue",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Visible,
            )
        }

        // --- Route Name ---
        OutlinedTextField(
            value = name,
            onValueChange = { newName: String ->
                name = newName
                nameTouched = true
            },
            label = { Text("Route name") },
            placeholder = { Text(suggestedName) },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(routeNameFocusRequester),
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
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { showTimePicker({ departureTime = it }) }
                        )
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
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { showTimePicker({ arrivalTime = it }) }
                        )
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
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Visible,
            )
        }

        // Validation error: times not set (Save tapped while incomplete)
        if (showErrors && !overnightError && (departureTime == null || arrivalTime == null)) {
            Text(
                text = "Set both departure and arrival times to continue",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Visible,
            )
        }

        // --- Class Chips ---
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Travel class", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TravelClass.values().forEach { cls ->
                    val isSelected = selectedClass == cls
                    val badgeColor = travelClassBadgeColor(cls)
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable { selectedClass = cls }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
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
            // Plain-language legend so the codes are not jargon (issue #4)
            Text(
                text = "AC: 1A first class, 2A second class, 3A third class, EC executive. " +
                    "Non-AC: SL sleeper, 2S second sitting, CC chair car.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Visible,
            )
        }

        // Validation error: no travel class selected (Save tapped while incomplete)
        if (showErrors && selectedClass == null) {
            Text(
                text = "Choose a travel class to continue",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Visible,
            )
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
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Visible,
                )
            }
            Checkbox(
                checked = tatkalEnabled,
                onCheckedChange = { tatkalEnabled = it },
                modifier = Modifier
                    .padding(16.dp)
                    .semantics { contentDescription = "Tatkal booking" },
            )
        }

        // Bottom spacer for navigation bar (prevents content cutoff)
        androidx.compose.foundation.layout.Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(16.dp)
        )
    }

    } // wrapper Column: TopAppBar + form share one column so the bar never overlaps the form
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