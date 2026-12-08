package com.ticketreminder.ui.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ticketreminder.core.Clock
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.Route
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
import com.ticketreminder.ui.settings.SettingsScreen
import com.ticketreminder.update.UpdateDialog
import com.ticketreminder.ui.tracking.LiveTrackingScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * AppNavHost — Navigation host with all six routes registered:
 * - routes (start destination)
 * - routeEditor?routeId={id}
 * - newTrip?routeId={id}
 * - tripDetail/{id}
 * - settings
 * - onboarding
 *
 * Predictive back: uses NavHost defaults (no opt-out).
 * First launch → onboarding (via prefs "onboarding_done" flag); after onDone → routes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(
    container: AppContainer,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    // Access required dependencies from container
    val catalogSource: TrainDataSource = container.catalogSource
    val scheduler: ExactAlarmScheduler = container.exactAlarmScheduler
    val clock: Clock = container.clock
    val appDao = container.database.appDao()
    val prefs = container.prefs
    val permissionGate: PermissionGate = container.permissionGate

    // Observe routes from DAO
    val routes by appDao.observeRoutes().collectAsStateWithLifecycle(initialValue = emptyList())

    // Onboarding done flag
    val onboardingDone by remember {
        mutableStateOf(prefs.getBoolean("onboarding_done", false))
    }

    // Determine start destination based on onboarding state
    val startDestination = if (onboardingDone) "routes" else "onboarding"

    NavHost(navController, startDestination) {
        // routes — main screen (start destination after onboarding)
        composable("routes") {
            RoutesScreen(
                routes = routes,
                onAddRoute = { navController.navigate("routeEditor?routeId=0") },
                onEditRoute = { routeId -> navController.navigate("routeEditor?routeId=$routeId") },
                onNewTrip = { routeId -> navController.navigate("newTrip?routeId=$routeId") },
                onDeleteRoute = { routeId ->
                    scope.launch(Dispatchers.IO) {
                        appDao.deleteRoute(routeId)
                    }
                },
                permissionGate = permissionGate,
            )
        }

        // routeEditor?routeId={id} — create or edit a route
        composable(
            route = "routeEditor?routeId={routeId}",
            arguments = listOf(androidx.navigation.navArgument("routeId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val routeId = backStackEntry.arguments?.getLong("routeId") ?: 0L
            val editingRouteId = if (routeId > 0) routeId else null

            // If editing, load the route
            var routeToEdit by remember { mutableStateOf<Route?>(null) }
            LaunchedEffect(routeId) {
                if (routeId > 0) {
                    scope.launch(Dispatchers.IO) {
                        val route = appDao.routeById(routeId)
                        routeToEdit = route
                    }
                }
            }

            RouteEditorScreen(
                routeId = editingRouteId,
                onSaved = {
                    // Navigate back after save
                    navController.popBackStack()
                },
                onBack = {
                    navController.popBackStack()
                },
                catalogSource = catalogSource,
                appDao = appDao,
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
                onSaved = { tripId ->
                    // Navigate to trip detail after save
                    navController.navigate("tripDetail/$tripId")
                },
                routes = routes,
                appDao = appDao,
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
                appDao = appDao,
                clock = clock,
            )
        }

        // liveTracking/{tripId} — live train tracking screen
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
                LiveTrackingScreen(
                    trainNumber = r.trainNumber,
                    trainName = r.name,
                    journeyDate = t.journeyDate.toString(),
                    onBack = { navController.popBackStack() },
                    trackingSource = container.trackingSource,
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

        // settings
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                permissionGate = permissionGate,
                prefs = prefs,
                updateCoordinator = container.updateCoordinator,
            )
        }

        // onboarding
        composable("onboarding") {
            OnboardingScreen(onDone = {
                prefs.edit().putBoolean("onboarding_done", true).apply()
                navController.navigate("routes") {
                    popUpTo("onboarding") { inclusive = true }
                    launchSingleTop = true
                }
            })
        }
    }

    // Update dialog overlay — observes coordinator state
    val updateState by container.updateCoordinator.state.collectAsStateWithLifecycle()
    if (updateState.showDialog) {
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