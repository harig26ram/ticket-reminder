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
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ticketreminder.data.Route
import com.ticketreminder.ui.routes.RoutesScreen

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
 * Placeholder screens (Text) for routes not built in this task.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(
    onAddRoute: () -> Unit,
    onEditRoute: (Long) -> Unit,
    onNewTrip: (Long) -> Unit,
    onDeleteRoute: (Long) -> Unit,
    routesList: List<Route>,
) {
    val navController = rememberNavController()
    val startDestination = "routes"

    NavHost(navController, startDestination) {
        // routes — main screen (start destination)
        composable("routes") {
            RoutesScreen(
                routes = routesList,
                onAddRoute = onAddRoute,
                onEditRoute = onEditRoute,
                onNewTrip = onNewTrip,
                onDeleteRoute = onDeleteRoute,
            )
        }

        // routeEditor?routeId={id} — create or edit a route
        composable(
            route = "routeEditor?routeId={routeId}",
            arguments = listOf(androidx.navigation.navArgument("routeId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val routeId = backStackEntry.arguments?.getLong("routeId") ?: 0L
            PlaceholderScreen(
                title = if (routeId > 0) "Edit Route ($routeId)" else "New Route",
                icon = Icons.Default.Edit,
            )
        }

        // newTrip?routeId={id} — create a new trip for a route
        composable(
            route = "newTrip?routeId={routeId}",
            arguments = listOf(androidx.navigation.navArgument("routeId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val routeId = backStackEntry.arguments?.getLong("routeId") ?: 0L
            PlaceholderScreen(
                title = "New Trip for Route $routeId",
                icon = Icons.Default.NoteAdd,
            )
        }

        // tripDetail/{id} — trip detail screen
        composable(
            route = "tripDetail/{tripId}",
            arguments = listOf(androidx.navigation.navArgument("tripId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val tripId = backStackEntry.arguments?.getLong("tripId") ?: 0L
            PlaceholderScreen(
                title = "Trip Detail ($tripId)",
                icon = Icons.Default.Info,
            )
        }

        // settings
        composable("settings") {
            PlaceholderScreen(
                title = "Settings",
                icon = Icons.Default.Settings,
            )
        }

        // onboarding
        composable("onboarding") {
            PlaceholderScreen(
                title = "Onboarding",
                icon = Icons.Default.School,
            )
        }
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