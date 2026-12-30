package com.ticketreminder.ui.nav

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.School
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.ui.reminders.ReminderCalendarScreen
import com.ticketreminder.ui.reminders.reminderAgenda
import com.ticketreminder.BookingShare
import com.ticketreminder.BookingShareModel
import com.ticketreminder.importing.TicketScanner
import com.ticketreminder.ticketFileTypes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.ui.booking.BookingImportHost
import com.ticketreminder.ui.booking.PnrLookupDialog
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.Route
import com.ticketreminder.datasource.LokoRunDaysSource
import com.ticketreminder.datasource.TrainDataSource
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.detail.TripDetailScreen
import com.ticketreminder.ui.editor.RouteEditorScreen
import com.ticketreminder.ui.newtrip.NewTripScreen
import com.ticketreminder.ui.onboarding.OnboardingScreen
import com.ticketreminder.tracking.CompositeTrackingSource
import com.ticketreminder.tracking.LiveTrackingSource
import com.ticketreminder.tracking.NtesTrackingSource
import com.ticketreminder.tracking.RailRadarTrackingSource
import com.ticketreminder.ui.routes.RoutesScreen
import com.ticketreminder.ui.routes.HomeMapScreen
import com.ticketreminder.ui.stations.StationExplorerScreen
import com.ticketreminder.ui.stations.StationDetailScreen
import com.ticketreminder.ui.settings.SettingsScreen
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.MotionShort
import com.ticketreminder.update.UpdateDialog
import com.ticketreminder.ui.tracking.EnhancedLiveTrackingScreen
import com.ticketreminder.ui.tracking.LiveTrackingScreen
import com.ticketreminder.ui.tracking.TrackingListScreen
import com.ticketreminder.ui.tracking.trackingDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val LIVE_TRACKING_TRAIN_ROUTE =
    "liveTrackingTrain?trainNumber={trainNumber}&journeyDate={journeyDate}&trainName={trainName}"

internal fun liveTrackingTrainRoute(
    trainNumber: String,
    journeyDate: String,
    trainName: String = "Train $trainNumber",
): String = Uri.Builder()
    .path("liveTrackingTrain")
    .appendQueryParameter("trainNumber", trainNumber)
    .appendQueryParameter("journeyDate", journeyDate)
    .appendQueryParameter("trainName", trainName)
    .build()
    .toString()

/**
 * Screen transitions — defined once, driven by the Motion.kt tokens.
 *
 * Push: the incoming screen slides in ⅛-width from the right while both screens
 * crossfade; pop mirrors it. Bottom tabs override these with a plain crossfade
 * so the NavigationBar indicator morph is the only motion (Material 3 guidance).
 * NavHost applies these to predictive back automatically (navigation-compose 2.9).
 */
private val pushEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    fadeIn(tween(MotionMedium, easing = MotionEasing)) +
        slideInHorizontally(tween(MotionMedium, easing = MotionEasing)) { it / 8 }
}
private val pushExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    fadeOut(tween(MotionShort, easing = MotionEasing)) +
        slideOutHorizontally(tween(MotionMedium, easing = MotionEasing)) { -it / 8 }
}
private val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    fadeIn(tween(MotionMedium, easing = MotionEasing)) +
        slideInHorizontally(tween(MotionMedium, easing = MotionEasing)) { -it / 8 }
}
private val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    fadeOut(tween(MotionShort, easing = MotionEasing)) +
        slideOutHorizontally(tween(MotionMedium, easing = MotionEasing)) { it / 8 }
}
private val tabEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    fadeIn(tween(MotionMedium, easing = MotionEasing))
}
private val tabExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    fadeOut(tween(MotionShort, easing = MotionEasing))
}

/**
 * AppNavHost — Navigation host with all routes registered:
 *
 * Bottom nav tabs:
 * - home_map (start destination after onboarding)
 * - home_list
 * - reminders
 * - stations
 * - tracking
 *
 * Other routes:
 * - routeEditor?routeId={id}
 * - newTrip?routeId={id}
 * - tripDetail/{id}
 * - settings
 * - onboarding
 *
 * Predictive back: handled by NavHost (transitions above are predictive-back aware).
 * First launch → onboarding (via prefs "onboarding_done" flag); after done → home_map.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppNavHost(
    container: AppContainer,
    shares: BookingShareModel,
    scanner: TicketScanner,
) {
    val navController = rememberNavController()
    var showPnrLookup by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) shares.open(BookingShare(null, uri), scanner::read)
    }
    val scope = rememberCoroutineScope()

    // Access required dependencies from container
    val catalogSource: TrainDataSource = container.catalogSource
    val scheduler: ExactAlarmScheduler = container.exactAlarmScheduler
    val clock: Clock = container.clock
    val appDao = container.database.appDao()
    val catalogDao = container.database.catalogDao()
    val prefs = container.prefs
    val context = androidx.compose.ui.platform.LocalContext.current
    val permissionGate: PermissionGate = container.permissionGate

    // Observe routes from DAO
    val routes by remember(appDao) { appDao.observeRoutes() }.collectAsStateWithLifecycle(initialValue = emptyList())

    // Onboarding done flag
    val onboardingDone by remember {
        mutableStateOf(prefs.getBoolean("onboarding_done", false))
    }

    // Determine start destination based on onboarding state
    val startDestination = if (onboardingDone) "home_map" else "onboarding"

    // Get current route for bottom nav highlighting
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Routes that should show bottom nav
    val bottomNavRoutes = remember { bottomNavItems.map { it.route }.toSet() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            if (currentRoute in bottomNavRoutes) {
                BottomNavBar(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        if (route != currentRoute) navController.navigate(route) {
                            popUpTo("home_map") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
            enterTransition = pushEnter,
            exitTransition = pushExit,
            popEnterTransition = popEnter,
            popExitTransition = popExit,
        ) {
            // ============================================
            // Bottom Nav Tabs
            // ============================================

            // home_map - map-centric home screen (start destination)
            composable(
                route = "home_map",
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                val trips by remember(appDao) { appDao.observeTrips() }.collectAsStateWithLifecycle(initialValue = emptyList())
                HomeMapScreen(
                    routes = routes,
                    trips = trips,
                    today = clock.trackingDay(),
                    onViewTrip = { navController.navigate("tripDetail/$it") },
                    catalogDao = catalogDao,
                    onAddRoute = { navController.navigate("routeEditor?routeId=0") },
                    onEditRoute = { routeId -> navController.navigate("routeEditor?routeId=$routeId") },
                    onNewTrip = { routeId -> navController.navigate("newTrip?routeId=$routeId") },
                    onTrackRoute = { route ->
                        navController.navigate(liveTrackingTrainRoute(route.trainNumber, clock.trackingDay().toString(), route.name))
                    },
                    onDeleteRoute = { routeId ->
                        scope.launch(Dispatchers.IO) {
                            appDao.deleteRoute(routeId)
                        }
                    },
                    onOpenSettings = { navController.navigate("settings") },
                    permissionGate = permissionGate,
                )
            }

            // home_list — route list home screen
            composable(
                route = "home_list",
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                val trips by remember(appDao) { appDao.observeTrips() }.collectAsStateWithLifecycle(initialValue = emptyList())
                RoutesScreen(
                    routes = routes,
                    trips = trips,
                    today = clock.trackingDay(),
                    onViewTrip = { navController.navigate("tripDetail/$it") },
                    onAddRoute = { navController.navigate("routeEditor?routeId=0") },
                    onEditRoute = { routeId -> navController.navigate("routeEditor?routeId=$routeId") },
                    onNewTrip = { routeId -> navController.navigate("newTrip?routeId=$routeId") },
                    onTrackRoute = { route ->
                        navController.navigate(liveTrackingTrainRoute(route.trainNumber, clock.trackingDay().toString(), route.name))
                    },
                    onDeleteRoute = { routeId ->
                        scope.launch(Dispatchers.IO) {
                            appDao.deleteRoute(routeId)
                        }
                    },
                    permissionGate = permissionGate,
                )
            }

            composable(
                route = "reminders",
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                val trips by remember(appDao) { appDao.observeTrips() }.collectAsStateWithLifecycle(initialValue = emptyList())
                val now by remember(clock) {
                    kotlinx.coroutines.flow.flow {
                        while (true) {
                            val time = clock.now.withZoneSameInstant(IST)
                            emit(time)
                            kotlinx.coroutines.delay(60_000L - time.toInstant().toEpochMilli() % 60_000L)
                        }
                    }
                }.collectAsStateWithLifecycle(initialValue = clock.now.withZoneSameInstant(IST))
                val entries = remember(routes, trips, now) { reminderAgenda(routes, trips, now) }
                ReminderCalendarScreen(
                    entries, now.toLocalDate(),
                    onOpenTrip = { navController.navigate("tripDetail/$it") },
                    onAdd = {
                        navController.navigate(if (routes.isEmpty()) "routeEditor?routeId=0" else "newTrip?routeId=0")
                    },
                )
            }

            // stations - station explorer screen
            composable(
                route = "stations",
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                StationExplorerScreen(
                    catalogDao = catalogDao,
                    onStationClick = { station ->
                        navController.navigate("station3d/${station.code}")
                    },
                    onBack = { navController.popBackStack() },
                    onRefreshCatalog = { container.ensureCatalogPopulated(context) },
                )
            }

            // Station details. Retain the route for restored navigation state.
            composable("station3d/{code}") { backStackEntry ->
                val code = backStackEntry.arguments?.getString("code").orEmpty()
                var station by remember { mutableStateOf<com.ticketreminder.data.StationSummary?>(null) }
                LaunchedEffect(code) {
                    station = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        container.database.catalogDao().stationByCode(code)
                    } ?: com.ticketreminder.data.StationSummary(code = code, name = code, zone = "")
                }
                val s = station
                if (s == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                } else {
                    StationDetailScreen(
                        station = s,
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            // tracking - enhanced live tracking screen
            composable(
                route = "tracking",
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                // Observe trips
                val trips by remember(appDao) { appDao.observeTrips() }.collectAsStateWithLifecycle(initialValue = emptyList())
                val recentTrains = remember {
                    prefs.getString("recent_tracked_trains", "")?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                }
                val runDaysSource = remember(container.httpClient) { LokoRunDaysSource(container.httpClient) }

                TrackingListScreen(
                    today = clock.trackingDay(),
                    routes = routes,
                    trips = trips,
                    appDao = appDao,
                    onAddBooking = { shares.open(BookingShare(BookingConfirmation(null, null, null)), scanner::read) },
                    onCheckPnr = { showPnrLookup = true },
                    loadRunDays = runDaysSource::weekdays,
                    onImportBooking = { filePicker.launch(ticketFileTypes) },
                    recentTrains = recentTrains,
                    onOpenRadar = { navController.navigate("trainRadar") },
                    onViewTrip = { tripId -> navController.navigate("tripDetail/$tripId") },
                    onTrackTrip = { tripId ->
                        navController.navigate("liveTracking/$tripId")
                    },
                    onTrackTrain = { trainNumber, journeyDate ->
                        val updated = (listOf(trainNumber) + recentTrains.filterNot { it == trainNumber }).take(6)
                        prefs.edit().putString("recent_tracked_trains", updated.joinToString(",")).apply()
                        navController.navigate(liveTrackingTrainRoute(trainNumber, journeyDate))
                    },
                    onAddTrip = {
                        navController.navigate(if (routes.isEmpty()) "routeEditor?routeId=0" else "newTrip?routeId=0")
                    },
                )
            }

            // ============================================
            // Other Routes (no bottom nav)
            // ============================================

            composable("trainRadar") {
                com.ticketreminder.ui.tracking.TrainRadarScreen(
                    client = container.httpClient,
                    catalog = catalogDao,
                    onBack = { navController.popBackStack() },
                    onTrack = { number, date ->
                        navController.navigate(liveTrackingTrainRoute(number, date.toString()))
                    },
                )
            }

            // routeEditor?routeId={id} — create or edit a route
            composable(
                route = "routeEditor?routeId={routeId}",
                arguments = listOf(androidx.navigation.navArgument("routeId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val routeId = backStackEntry.arguments?.getLong("routeId") ?: 0L
                val editingRouteId = if (routeId > 0) routeId else null

                RouteEditorScreen(
                    routeId = editingRouteId,
                    clock = clock,
                    scheduler = scheduler,
                    onSaved = { tripId ->
                        if (tripId == null) navController.popBackStack()
                        else navController.navigate("tripDetail/$tripId") {
                            popUpTo(backStackEntry.destination.id) { inclusive = true }
                        }
                    },
                    onBack = {
                        navController.popBackStack()
                    },
                    catalogSource = catalogSource,
                    appDao = appDao,
                    scheduleSource = container.scheduleSource,
                )
            }

            // newTrip?routeId={id} — create a new trip for a route
            composable(
                route = "newTrip?routeId={routeId}",
                arguments = listOf(androidx.navigation.navArgument("routeId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val routeId = backStackEntry.arguments?.getLong("routeId") ?: 0L

                NewTripScreen(
                    routeId = routeId,
                    onBack = { navController.popBackStack() },
                    onSaved = { tripId ->
                        navController.navigate("tripDetail/$tripId") {
                            popUpTo(backStackEntry.destination.id) { inclusive = true }
                        }
                    },
                    routes = routes,
                    scheduler = scheduler,
                    clock = clock,
                )
            }

            // tripDetail/{id} — trip detail screen
            composable(
                route = "tripDetail/{tripId}",
                arguments = listOf(androidx.navigation.navArgument("tripId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getLong("tripId") ?: 0L
                TripDetailScreen(
                    tripId = tripId,
                    onBack = { navController.popBackStack() },
                    onTrack = { navController.navigate("liveTracking/$tripId") },
                    onCheckPnr = { showPnrLookup = true },
                    bookingPrefs = prefs,
                    appDao = appDao,
                    clock = clock,
                )
            }

            // liveTracking/{tripId} — live train tracking screen (from trip detail)
            composable(
                route = "liveTracking/{tripId}",
                arguments = listOf(androidx.navigation.navArgument("tripId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val tripId = backStackEntry.arguments?.getLong("tripId") ?: 0L
                var trip by remember { mutableStateOf<com.ticketreminder.data.Trip?>(null) }
                var route by remember { mutableStateOf<com.ticketreminder.data.Route?>(null) }
                LaunchedEffect(tripId) {
                    scope.launch(Dispatchers.IO) {
                        trip = appDao.observeTrip(tripId).first()
                        trip?.let { t ->
                            route = appDao.routeById(t.routeId)
                        }
                    }
                }
                val t = trip
                val r = route
                if (t != null && r != null) {
                    EnhancedLiveTrackingScreen(
                        trainNumber = r.trainNumber,
                        trainName = r.name,
                        journeyDate = t.journeyDate.toString(),
                        onBack = { navController.popBackStack() },
                        trackingSource = container.trackingSource,
                        catalog = catalogDao,
                    )
                } else {
                    // Loading
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
            }

            // liveTrackingTrain — direct tracking by train number/date (no trip required)
            composable(
                route = LIVE_TRACKING_TRAIN_ROUTE,
                arguments = listOf(
                    androidx.navigation.navArgument("trainNumber") { type = NavType.StringType; defaultValue = "" },
                    androidx.navigation.navArgument("journeyDate") { type = NavType.StringType; defaultValue = "" },
                    androidx.navigation.navArgument("trainName") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { backStackEntry ->
                val trainNumber = backStackEntry.arguments?.getString("trainNumber").orEmpty()
                val journeyDate = backStackEntry.arguments?.getString("journeyDate").orEmpty()
                val trainName = backStackEntry.arguments?.getString("trainName").orEmpty().ifBlank { "Train $trainNumber" }

                if (trainNumber.isBlank() || journeyDate.isBlank()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Missing train number or date")
                    }
                } else {
                    EnhancedLiveTrackingScreen(
                        trainNumber = trainNumber,
                        trainName = trainName,
                        journeyDate = journeyDate,
                        onBack = { navController.popBackStack() },
                        trackingSource = container.trackingSource,
                        catalog = catalogDao,
                    )
                }
            }

            // settings
            composable("settings") {
                val themeMode by container.themeMode.collectAsStateWithLifecycle()
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    permissionGate = permissionGate,
                    prefs = prefs,
                    updateCoordinator = container.updateCoordinator,
                    themeMode = themeMode,
                    onThemeModeChange = { container.setThemeMode(it) },
                )
            }

            // onboarding
            composable("onboarding") {
                OnboardingScreen(onDone = {
                    prefs.edit().putBoolean("onboarding_done", true).apply()
                    navController.navigate("home_map") {
                        popUpTo("onboarding") { inclusive = true }
                        launchSingleTop = true
                    }
                })
            }
        }
    }

    // Update dialog overlay — observes coordinator state
    val updateState by container.updateCoordinator.state.collectAsStateWithLifecycle()
    val incoming = shares.pending
    if (incoming != null && currentRoute != null && currentRoute != "onboarding") {
        androidx.compose.runtime.key(incoming) {
            BookingImportHost(
                container, incoming.details, scanning = incoming.scanning,
                onClose = shares::clear,
                onPickAgain = { shares.clear(); filePicker.launch(ticketFileTypes) },
                onSaved = { tripId ->
                    shares.clear()
                    navController.navigate("tripDetail/$tripId") { launchSingleTop = true }
                },
            )
        }
    } else if (showPnrLookup) {
        PnrLookupDialog(
            onDismiss = { showPnrLookup = false },
            onAddToTrack = { details ->
                showPnrLookup = false
                shares.open(BookingShare(details), scanner::read)
            },
        )
    } else if (updateState.showDialog && incoming == null) {
        UpdateDialog(
            state = updateState,
            onUpdate = { container.updateCoordinator.startDownload() },
            onDismiss = { container.updateCoordinator.dismissDialog() },
            onLater = { container.updateCoordinator.dismissForVersion() },
        )
    }
}

/**
 * Placeholder screen for routes not yet implemented.
 */
@Composable
private fun PlaceholderScreen(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Not implemented in Task 6",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
    }
}


