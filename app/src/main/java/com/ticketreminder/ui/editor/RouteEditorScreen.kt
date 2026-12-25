package com.ticketreminder.ui.editor

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.TravelClass
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.ui.booking.BookingChoice
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.ui.newtrip.JourneyDateCard
import com.ticketreminder.ui.newtrip.ReminderPermissions
import com.ticketreminder.ui.newtrip.ReminderPreview
import com.ticketreminder.ui.toDraft
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.Route
import com.ticketreminder.data.TrainSummary
import com.ticketreminder.datasource.TrainDataSource
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ScheduleLoadState { IDLE, LOADING, LOADED, CACHED, ERROR }

/**
 * RouteEditorScreen — create or edit a route with catalog autocomplete.
 *
 * Journey stations and departure/arrival times are fetched read-only from the
 * selected train's timetable (via [scheduleSource]); there is no manual time
 * entry. Overnight arrivals (next-day, or even later) are accepted because the
 * timetable is authoritative.
 *
 * Fields: train search, timetable summary, route name, travel class selector,
 * Tatkal reminder toggle. Save validates the train + timetable + class.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteEditorScreen(
    routeId: Long?,
    onSaved: (Long?) -> Unit,
    clock: Clock,
    scheduler: ExactAlarmScheduler,
    onBack: () -> Unit,
    catalogSource: TrainDataSource,
    appDao: AppDao,
    scheduleSource: TrainDataSource,
    booking: BookingConfirmation? = null,
    recordBooking: (suspend (Route, LocalDate, BookingStatus) -> Long)? = null,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // --- Form state ---
    var trainNumber by remember { mutableStateOf("") }
    var trainName by remember { mutableStateOf("") }
    var fromCode by remember { mutableStateOf("") }
    var fromName by remember { mutableStateOf("") }
    var toCode by remember { mutableStateOf("") }
    var toName by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var nameTouched by remember { mutableStateOf(false) }
    var departureTime by remember { mutableStateOf<LocalTime?>(null) }
    var arrivalTime by remember { mutableStateOf<LocalTime?>(null) }
    var arrivalDayOffset by remember { mutableStateOf(0) }
    var departurePlatform by remember { mutableStateOf<String?>(null) }
    var arrivalPlatform by remember { mutableStateOf<String?>(null) }
    var selectedClass by rememberSaveable { mutableStateOf<TravelClass?>(
        if (booking == null) TravelClass.SLEEPER else TravelClass.entries.find { it.code == booking.classCode },
    ) }
    var tatkalEnabled by remember { mutableStateOf(booking == null) }
    var journeyDate by rememberSaveable(routeId) { mutableStateOf(booking?.journeyDate) }
    var bookingStatus by rememberSaveable { mutableStateOf(booking?.status) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = saving) {}

    // --- Timetable load state ---
    var scheduleState by remember { mutableStateOf(ScheduleLoadState.IDLE) }
    var scheduleError by remember { mutableStateOf<String?>(null) }
    var scheduleRetry by remember { mutableStateOf(0) }
    // Route whose saved times should stay visible while the first timetable
    // fetch for an edit is loading/fails (prevents wiping an existing route
    // while offline).
    var preservedRouteTimesFor by remember { mutableStateOf<String?>(null) }

    // --- Search state ---
    var searchQuery by remember { mutableStateOf(booking?.trainNumber.orEmpty()) }
    var searchResults by remember { mutableStateOf<List<TrainSummary>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var showDropdown by remember { mutableStateOf(false) }

    // Debounced search using LaunchedEffect with key cancellation.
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
            delay(300)
            val result = catalogSource.searchTrains(searchQuery)
            searchResults = result.getOrElse { emptyList() }.take(8)
        } catch (e: Exception) {
            searchResults = emptyList()
        } finally {
            isSearching = false
        }
    }

    // Auto-suggest name when train selected and name not touched.
    val suggestedName: String by remember {
        derivedStateOf {
            if (fromCode.isNotBlank() && toCode.isNotBlank() && trainName.isNotBlank()) {
                "$fromCode-$toCode $trainName"
            } else {
                ""
            }
        }
    }
    LaunchedEffect(suggestedName, nameTouched) {
        if (!nameTouched && suggestedName.isNotBlank()) {
            name = suggestedName
        }
    }

    val trainSearchFocusRequester = remember { FocusRequester() }

    // Auto-select an exactly-typed train number so the timetable loads without
    // an extra tap on the list. A tap-selection sets searchQuery to
    // "num name", so it is never clobbered or cleared here.
    LaunchedEffect(searchResults, searchQuery) {
        val typed = searchQuery.trim()
        val exact = searchResults.firstOrNull { it.num.equals(typed, ignoreCase = true) }
        when {
            exact != null -> {
                showDropdown = false
                trainNumber = exact.num
                trainName = exact.name
                fromCode = exact.fromCode
                fromName = exact.fromName
                toCode = exact.toCode
                toName = exact.toName
            }
            typed != trainNumber && !typed.startsWith("$trainNumber ") && trainNumber.isNotBlank() -> {
                trainNumber = ""
                trainName = ""
                fromCode = ""
                fromName = ""
                toCode = ""
                toName = ""
                preservedRouteTimesFor = null
            }
        }
    }

    // Load existing route if editing.
    var routeToEdit by remember { mutableStateOf<Route?>(null) }
    LaunchedEffect(routeId) {
        if (routeId != null && routeId > 0) {
            scope.launch(Dispatchers.IO) {
                val route = appDao.routeById(routeId)
                routeToEdit = route
            }
        }
    }

    // Initialize form from existing route.
    LaunchedEffect(routeToEdit) {
        routeToEdit?.let { route ->
            trainNumber = route.trainNumber
            searchQuery = route.trainNumber
            fromCode = route.fromStationCode
            fromName = route.fromStationCode
            toCode = route.toStationCode
            toName = route.toStationCode
            name = route.name
            departureTime = route.departureTime
            arrivalTime = route.arrivalTime
            arrivalDayOffset = if (route.arrivalTime <= route.departureTime) 1 else 0
            departurePlatform = null
            arrivalPlatform = null
            selectedClass = route.travelClass
            tatkalEnabled = route.tatkalEnabled
            nameTouched = true
            preservedRouteTimesFor = route.trainNumber

            if (route.trainNumber.isNotBlank()) {
                scope.launch(Dispatchers.IO) {
                    catalogSource.searchTrains(route.trainNumber).getOrNull()
                        ?.firstOrNull { it.num.equals(route.trainNumber, ignoreCase = true) }
                        ?.let { train -> trainName = train.name }
                }
            }
        }
    }

    // Fetch stations + times from the selected train's timetable.
    LaunchedEffect(trainNumber, scheduleRetry) {
        val number = trainNumber.trim()
        if (number.isBlank()) {
            scheduleState = ScheduleLoadState.IDLE
            scheduleError = null
            preservedRouteTimesFor = null
            fromCode = ""
            fromName = ""
            toCode = ""
            toName = ""
            departureTime = null
            arrivalTime = null
            arrivalDayOffset = 0
            departurePlatform = null
            arrivalPlatform = null
            return@LaunchedEffect
        }

        val keepExisting = preservedRouteTimesFor?.equals(number, ignoreCase = true) == true
        if (!keepExisting) {
            preservedRouteTimesFor = null
            fromCode = ""
            fromName = ""
            toCode = ""
            toName = ""
            departureTime = null
            arrivalTime = null
            arrivalDayOffset = 0
            departurePlatform = null
            arrivalPlatform = null
        }

        scheduleState = ScheduleLoadState.LOADING
        scheduleError = null

        val result = try {
            scheduleSource.getSchedule(number)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }

        result.fold(
            onSuccess = { schedule ->
                val info = schedule.toTimetableRouteInfo()
                if (info == null) {
                    scheduleState = ScheduleLoadState.ERROR
                    scheduleError = "The timetable for $number has no usable stops."
                } else {
                    fromCode = info.fromCode
                    fromName = info.fromName
                    toCode = info.toCode
                    toName = info.toName
                    departureTime = info.departureTime
                    arrivalTime = info.arrivalTime
                    arrivalDayOffset = info.arrivalDayOffset
                    departurePlatform = info.departurePlatform
                    arrivalPlatform = info.arrivalPlatform
                    preservedRouteTimesFor = null
                    scheduleState = if (schedule.fromCache) ScheduleLoadState.CACHED else ScheduleLoadState.LOADED
                }
            },
            onFailure = { error ->
                scheduleState = ScheduleLoadState.ERROR
                scheduleError = error.message?.takeIf { it.isNotBlank() }
                    ?: "Timetable service unavailable"
            },
        )
    }

    val hasTimes = departureTime != null && arrivalTime != null
    val isLoading = scheduleState == ScheduleLoadState.LOADING
    val isValid: Boolean by remember {
        derivedStateOf {
            trainNumber.isNotBlank() &&
                fromCode.isNotBlank() &&
                toCode.isNotBlank() &&
                departureTime != null &&
                arrivalTime != null &&
                selectedClass != null
        }
    }

    // --- Save action ---
    var showErrors by remember { mutableStateOf(false) }
    val draft = if (isValid) {
        Route(
            id = routeId ?: 0L,
            name = name.ifBlank { suggestedName },
            trainNumber = trainNumber.trim(),
            fromStationCode = fromCode,
            toStationCode = toCode,
            departureTime = requireNotNull(departureTime),
            arrivalTime = requireNotNull(arrivalTime),
            travelClass = selectedClass!!,
            tatkalEnabled = tatkalEnabled,
            scheduleCached = scheduleState == ScheduleLoadState.CACHED,
            createdAt = routeToEdit?.createdAt ?: clock.now.toInstant(),
        )
    } else null
    val reminders = journeyDate?.takeIf { booking == null }?.let { date ->
        draft?.let { ReminderEngine.compute(it.toDraft(), date, clock) }
    }.orEmpty()
    val canSave = !saving && if (booking != null) {
        isValid && bookingStatus != null && journeyDate != null
    } else journeyDate == null || reminders.any { it.state == AlertState.PENDING }

    fun onSaveClick() {
        if (draft == null) {
            showErrors = true
            return
        }
        if (!canSave) return
        val date = journeyDate
        saving = true
        scope.launch {
            try {
                val tripId = if (booking != null) {
                    requireNotNull(recordBooking)(draft, requireNotNull(date), requireNotNull(bookingStatus))
                } else if (date != null) {
                    scheduler.saveJourney(draft, date)
                } else {
                    appDao.upsertRoute(draft)
                    null
                }
                onSaved(tripId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                saveError = "Couldn’t save. Check the date and try again."
            } finally {
                saving = false
            }
        }
    }

    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.US) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(when {
                booking != null -> "Add booking"
                routeId != null -> "Edit Route"
                else -> "New Route"
            }) },
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.Default.Close, contentDescription = "Back")
                }
            },
            actions = {
                TextButton(
                    enabled = canSave,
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
                        Icon(Icons.Default.Save, contentDescription = null)
                        Text(if (routeId == null && journeyDate == null && booking == null) "Route only" else "Save")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        )

        saveError?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- Train Search ---
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { newText: String ->
                        searchQuery = newText
                        showDropdown = newText.isNotBlank()
                    },
                    label = { Text("Train number or name") },
                    leadingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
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
                                fromName = ""
                                toCode = ""
                                toName = ""
                                preservedRouteTimesFor = null
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(trainSearchFocusRequester)
                        .onFocusChanged { focusState ->
                            if (!focusState.isFocused && searchQuery.isNotBlank() && trainNumber.isBlank()) {
                                trainNumber = searchQuery.trim()
                                val match = searchResults.firstOrNull {
                                    it.num.equals(trainNumber, ignoreCase = true)
                                }
                                if (match != null) {
                                    trainName = match.name
                                    fromCode = match.fromCode
                                    fromName = match.fromName
                                    toCode = match.toCode
                                    toName = match.toName
                                }
                                showDropdown = false
                            }
                        },
                    singleLine = true,
                )

                if (routeId == null && booking?.trainNumber == null) {
                    LaunchedEffect(Unit) {
                        trainSearchFocusRequester.requestFocus()
                    }
                }

                // Dropdown results - AnimatedContent crossfade with loading skeleton.
                AnimatedContent(
                    targetState = if (showDropdown && searchResults.isNotEmpty()) searchResults else emptyList(),
                    transitionSpec = {
                        val isEnter = targetState.isNotEmpty()
                        val enter: EnterTransition = if (isEnter) {
                            fadeIn(animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing)) +
                                slideInVertically(
                                    initialOffsetY = { -it },
                                    animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing),
                                )
                        } else {
                            fadeIn(animationSpec = tween(durationMillis = 0))
                        }
                        val exit: ExitTransition = if (isEnter) {
                            fadeOut(animationSpec = tween(durationMillis = 0))
                        } else {
                            fadeOut(animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing)) +
                                slideOutVertically(
                                    targetOffsetY = { -it },
                                    animationSpec = tween(durationMillis = MotionMedium, easing = MotionEasing),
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
                            ) {
                                items(results, key = { it.num }) { train ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp)
                                            .clickable {
                                                trainNumber = train.num
                                                trainName = train.name
                                                fromCode = train.fromCode
                                                fromName = train.fromName
                                                toCode = train.toCode
                                                toName = train.toName
                                                searchQuery = "${train.num} ${train.name}"
                                                showDropdown = false
                                            }
                                            .background(MaterialTheme.colorScheme.surface),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Default.Train,
                                            contentDescription = "Train",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(end = 12.dp)
                                                .size(24.dp),
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = "${train.num} — ${train.name}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${train.fromCode} → ${train.toCode}",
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
                                            .height(40.dp)
                                            .padding(vertical = 6.dp)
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

            if (showErrors && trainNumber.isBlank()) {
                Text(
                    text = "Choose a train from the list to continue",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (routeId == null) {
                JourneyDateCard(
                    journeyDate, clock.now.withZoneSameInstant(IST).toLocalDate(), fromCode,
                    onDate = { journeyDate = it; saveError = null }, enabled = !saving,
                    allowPast = booking != null,
                )
                if (booking != null) {
                    BookingChoice(bookingStatus, !saving) { bookingStatus = it }
                    Text("This saves a route and booking without alarms.", style = MaterialTheme.typography.bodySmall)
                } else if (journeyDate == null) {
                    Text("Choose a date for booking alerts. Saving without a date saves only the route.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    TextButton(enabled = !saving, onClick = { journeyDate = null; saveError = null }) {
                        Text("Clear date")
                    }
                }
            }

            // --- Read-only timetable (stations + times depend on the train) ---
            TimetableCard(
                trainNumber = trainNumber,
                state = scheduleState,
                error = scheduleError,
                fromCode = fromCode,
                fromName = fromName,
                toCode = toCode,
                toName = toName,
                departureTime = departureTime,
                arrivalTime = arrivalTime,
                arrivalDayOffset = arrivalDayOffset,
                departurePlatform = departurePlatform,
                arrivalPlatform = arrivalPlatform,
                hasTimes = hasTimes,
                isEditingFallback = preservedRouteTimesFor?.equals(trainNumber, ignoreCase = true) == true,
                timeFormatter = timeFormatter,
                onRetry = {
                    scheduleRetry++
                    showErrors = false
                },
            )

            if (showErrors && trainNumber.isNotBlank() && !isValid) {
                val message = when {
                    isLoading -> "Timetable is still loading. Please wait a moment."
                    scheduleState == ScheduleLoadState.ERROR ->
                        "Timetable could not be loaded. Retry before saving."
                    else -> "Timetable times are unavailable for this train."
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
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
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            // --- Travel Class ---
            var classExpanded by remember { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Travel class",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                ExposedDropdownMenuBox(
                    expanded = classExpanded,
                    onExpandedChange = { classExpanded = !classExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedClass?.let { "${it.code} - ${it.displayName}" } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select class") },
                        placeholder = { Text("Choose travel class") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = classExpanded) },
                        isError = showErrors && selectedClass == null,
                        supportingText = {
                            Text(
                                selectedClass?.let {
                                    if (it.isAc) "AC class - Tatkal opens 10:00 AM" else "Non-AC class - Tatkal opens 11:00 AM"
                                } ?: "Required for Tatkal timing",
                            )
                        },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = classExpanded,
                        onDismissRequest = { classExpanded = false },
                    ) {
                        TravelClass.entries.forEach { cls ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${cls.code} - ${cls.displayName}")
                                        Text(
                                            if (cls.isAc) "AC" else "Non-AC",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    selectedClass = cls
                                    classExpanded = false
                                },
                                contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            )
                        }
                    }
                }
                if (showErrors && selectedClass == null) {
                    Text(
                        text = "Choose a class",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // --- Tatkal Toggle (full-width card, never clips off-screen) ---
            if (booking == null) {
                TatkalCard(enabled = tatkalEnabled, onToggle = { tatkalEnabled = !tatkalEnabled })
            }

            if (routeId == null) {
                ReminderPreview(reminders, clock)
                if (journeyDate != null && booking == null) ReminderPermissions(reminders)
                Button(
                    onClick = ::onSaveClick, enabled = canSave && isValid,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                ) {
                    Text(when {
                        booking != null -> "Save booking"
                        journeyDate != null -> "Save & set reminders"
                        else -> "Save route only"
                    })
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TimetableCard(
    trainNumber: String,
    state: ScheduleLoadState,
    error: String?,
    fromCode: String,
    fromName: String,
    toCode: String,
    toName: String,
    departureTime: LocalTime?,
    arrivalTime: LocalTime?,
    arrivalDayOffset: Int,
    departurePlatform: String?,
    arrivalPlatform: String?,
    hasTimes: Boolean,
    isEditingFallback: Boolean,
    timeFormatter: DateTimeFormatter,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isBlank = trainNumber.isBlank()
    val isLoading = state == ScheduleLoadState.LOADING

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (state == ScheduleLoadState.ERROR) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Train,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Journey timetable",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = when {
                            isBlank -> "Stations and times load from the train schedule"
                            isLoading -> "Fetching timetable for $trainNumber…"
                            state == ScheduleLoadState.CACHED -> "Saved timetable · Check for changes before travelling."
                            else -> "Read-only — fetched from the train timetable"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }

            when {
                isBlank -> {
                    Text(
                        text = "Select a train above to load its origin, destination, departure and arrival times.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                isLoading && !hasTimes -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(2) { index ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (index == 0) 54.dp else 38.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerHighest,
                                        RoundedCornerShape(12.dp),
                                    ),
                            )
                        }
                    }
                }

                state == ScheduleLoadState.ERROR && !hasTimes -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Could not load timetable for $trainNumber.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        if (!error.isNullOrBlank()) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(onClick = onRetry) {
                            Text("Retry timetable")
                        }
                    }
                }

                else -> {
                    departureTime?.let { dep ->
                        arrivalTime?.let { arr ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TimetableEndpoint(
                                    modifier = Modifier.weight(1f),
                                    label = "DEPARTS",
                                    time = dep.format(timeFormatter),
                                    dayOffset = 0,
                                    code = fromCode,
                                    stationName = fromName.ifBlank { fromCode },
                                    platform = departurePlatform,
                                    emphasizeTime = true,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = 22.dp)
                                        .size(20.dp),
                                )
                                TimetableEndpoint(
                                    modifier = Modifier.weight(1f),
                                    label = "ARRIVES",
                                    time = arr.format(timeFormatter),
                                    dayOffset = arrivalDayOffset,
                                    code = toCode,
                                    stationName = toName.ifBlank { toCode },
                                    platform = arrivalPlatform,
                                    emphasizeTime = true,
                                )
                            }

                            val duration = TimetableRouteInfo(
                                fromCode = fromCode,
                                fromName = fromName,
                                toCode = toCode,
                                toName = toName,
                                departureTime = dep,
                                arrivalTime = arr,
                                arrivalDayOffset = arrivalDayOffset,
                            ).durationMinutes

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (isEditingFallback) {
                                        "Showing saved times — tap retry to refresh"
                                    } else {
                                        "Duration ${formatTimetableDuration(duration)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (state == ScheduleLoadState.ERROR || state == ScheduleLoadState.CACHED) {
                                    TextButton(
                                        onClick = onRetry,
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                                    ) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading && hasTimes) {
                Text(
                    text = "Refreshing from timetable…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun TimetableEndpoint(
    label: String,
    time: String,
    dayOffset: Int,
    code: String,
    stationName: String,
    platform: String?,
    emphasizeTime: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = time,
                style = if (emphasizeTime) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (dayOffset > 0) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "+${dayOffset}d",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        Text(
            text = buildString {
                append(code)
                platform?.let { append(" · PF $it") }
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stationName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TatkalCard(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onToggle,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) accent.copy(alpha = 0.10f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) accent.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (enabled) accent.copy(alpha = 0.18f)
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Flag,
                    contentDescription = null,
                    tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tatkal booking",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Get reminder 1 hour before Tatkal opens",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Checkbox(
                checked = enabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = "Tatkal booking" },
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
