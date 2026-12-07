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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusState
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown

/**
 * Mode for the custom time picker dialog.
 */
enum class TimePickerMode { DEPARTURE, ARRIVAL }

/**
 * RouteEditorScreen — create or edit a route with catalog autocomplete.
 *
 * Fields:
 * - Train search (debounced 300ms → BundledCatalogSource.searchTrains, top-8 dropdown)
 * - Name (auto-suggested "{fromCode}-{toCode} {name}" if untouched)
 * - Departure/arrival time pickers (custom Compose picker with 48dp touch targets)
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

    // --- Help dialog state ---
    var showClassHelp by remember { mutableStateOf(false) }
    var showTatkalHelp by remember { mutableStateOf(false) }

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
            fromCode = route.fromStationCode
            toCode = route.toStationCode
            name = route.name
            departureTime = route.departureTime
            arrivalTime = route.arrivalTime
            selectedClass = route.travelClass
            tatkalEnabled = route.tatkalEnabled
            nameTouched = true
            
            // Fetch train name from catalog using train number
            if (route.trainNumber.isNotBlank()) {
                scope.launch(Dispatchers.IO) {
                    val result = catalogSource.searchTrains(route.trainNumber)
                    result.getOrElse { emptyList() }.firstOrNull()?.let { train ->
                        trainName = train.name
                        // If name wasn't customized, update it with suggested format
                        if (name == route.trainNumber || name == route.name) {
                            name = "${train.fromCode}-${train.toCode} ${train.name}"
                        }
                    }
                }
            }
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

    // --- Time pickers (Custom Compose Time Picker with 48dp touch targets) ---
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    var showTimePickerDialog by remember { mutableStateOf(false) }
    var timePickerMode by remember { mutableStateOf<TimePickerMode?>(null) }
    var timePickerHour by remember { mutableStateOf(12) }
    var timePickerMinute by remember { mutableStateOf(0) }
    var timePickerIsAm by remember { mutableStateOf(true) }

    fun showTimePicker(initial: LocalTime? = null, mode: TimePickerMode) {
        // Hide keyboard before showing time picker to avoid overlap
        keyboardController?.hide()
        
        // Default to 8:00 AM if no initial time provided (morning departure is typical)
        val initialTime = initial ?: LocalTime.of(8, 0)
        timePickerHour = when {
            initialTime.hour == 0 -> 12
            initialTime.hour > 12 -> initialTime.hour - 12
            else -> initialTime.hour
        }
        timePickerMinute = initialTime.minute
        timePickerIsAm = initialTime.hour < 12
        timePickerMode = mode
        showTimePickerDialog = true
    }

    fun confirmTimePicker() {
        timePickerMode?.let { mode ->
            val hour24 = when {
                timePickerHour == 12 && timePickerIsAm -> 0      // 12 AM = 0
                timePickerHour == 12 && !timePickerIsAm -> 12    // 12 PM = 12
                timePickerIsAm -> timePickerHour                  // 1-11 AM
                else -> timePickerHour + 12                       // 1-11 PM
            }
            val selectedTime = LocalTime.of(hour24, timePickerMinute)
            when (mode) {
                TimePickerMode.DEPARTURE -> departureTime = selectedTime
                TimePickerMode.ARRIVAL -> arrivalTime = selectedTime
            }
        }
        timePickerMode = null
        showTimePickerDialog = false
    }

    fun cancelTimePicker() {
        timePickerMode = null
        showTimePickerDialog = false
    }

    // --- Save action ---
    var showErrors by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun onSaveClick() {
        // Accept manually typed train number if user hasn't left the field yet
        if (trainNumber.isBlank() && searchQuery.isNotBlank()) {
            trainNumber = searchQuery.trim()
            val match = searchResults.firstOrNull { it.num.equals(trainNumber, ignoreCase = true) }
            if (match != null) {
                trainName = match.name
                fromCode = match.fromCode
                toCode = match.toCode
            }
        }
        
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
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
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
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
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
                        onValueChange = { newText: String -> 
                            searchQuery = newText
                            showDropdown = newText.isNotBlank()
                        },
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
                                IconButton(onClick = { 
                                    searchQuery = ""
                                    searchResults = emptyList()
                                    showDropdown = false
                                    trainNumber = ""
                                    trainName = ""
                                    fromCode = ""
                                    toCode = ""
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(trainSearchFocusRequester)
                            .onFocusChanged { focusState: FocusState ->
                                if (!focusState.isFocused && searchQuery.isNotBlank() && trainNumber.isBlank()) {
                                    // Accept manually typed train number when field loses focus
                                    trainNumber = searchQuery.trim()
                                    // Try to find matching train for name/fromCode/toCode
                                    val match = searchResults.firstOrNull { it.num.equals(trainNumber, ignoreCase = true) }
                                    if (match != null) {
                                        trainName = match.name
                                        fromCode = match.fromCode
                                        toCode = match.toCode
                                    }
                                    showDropdown = false
                                }
                            },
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
                            onClick = { showTimePicker(departureTime, TimePickerMode.DEPARTURE) }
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
                            onClick = { showTimePicker(arrivalTime, TimePickerMode.ARRIVAL) }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Travel class", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(
                    onClick = { showClassHelp = true },
                    modifier = Modifier.padding(8.dp).defaultMinSize(48.dp, 48.dp),
                ) {
                    Icon(Icons.Default.Info, contentDescription = "Travel class help")
                }
            }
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
                            text = cls.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) badgeColor else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Tatkal booking", style = MaterialTheme.typography.bodyMedium)
                    IconButton(
                        onClick = { showTatkalHelp = true },
                        modifier = Modifier.padding(8.dp).defaultMinSize(48.dp, 48.dp),
                    ) {
                        Icon(Icons.Default.Info, contentDescription = "Tatkal help")
                    }
                }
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

    // Custom Time Picker Dialog with 48dp touch targets for accessibility
    if (showTimePickerDialog) {
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            title = { Text("Select time") },
            text = {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Hour picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Hour", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.weight(1f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { 
                                    timePickerHour = if (timePickerHour < 12) timePickerHour + 1 else 1 
                                },
                                modifier = Modifier.defaultMinSize(48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Increase hour")
                            }
                            Text(
                                text = "%02d".format(timePickerHour),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = { 
                                    timePickerHour = if (timePickerHour > 1) timePickerHour - 1 else 12 
                                },
                                modifier = Modifier.defaultMinSize(48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Decrease hour")
                            }
                        }
                    }
                    
                    // Minute picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Minute", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.weight(1f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { 
                                    timePickerMinute = (timePickerMinute + 1) % 60 
                                },
                                modifier = Modifier.defaultMinSize(48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Increase minute")
                            }
                            Text(
                                text = "%02d".format(timePickerMinute),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = { 
                                    timePickerMinute = (timePickerMinute + 59) % 60 
                                },
                                modifier = Modifier.defaultMinSize(48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Decrease minute")
                            }
                        }
                    }
                    
                    // AM/PM picker with 48dp touch targets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Period", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.weight(1f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { timePickerIsAm = true },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                                    .border(
                                        width = if (timePickerIsAm) 2.dp else 1.dp,
                                        color = if (timePickerIsAm) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (timePickerIsAm) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = if (timePickerIsAm) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("AM", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    if (timePickerIsAm) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(Icons.Default.Check, contentDescription = "", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Button(
                                onClick = { timePickerIsAm = false },
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                                    .border(
                                        width = if (!timePickerIsAm) 2.dp else 1.dp,
                                        color = if (!timePickerIsAm) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (!timePickerIsAm) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = if (!timePickerIsAm) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("PM", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    if (!timePickerIsAm) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(Icons.Default.Check, contentDescription = "", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { cancelTimePicker() },
                    modifier = Modifier.padding(end = 8.dp).defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) { Text("Cancel") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmTimePicker() },
                    modifier = Modifier.padding(start = 8.dp).defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) { Text("OK") }
            },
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