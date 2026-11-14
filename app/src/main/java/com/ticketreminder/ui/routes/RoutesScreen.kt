package com.ticketreminder.ui.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.data.Route

/**
 * RoutesScreen — main screen showing all saved routes.
 *
 * Parameters are hoisted (no ViewModel in this task):
 * - [routes]: List of Route from DAO flow via collectAsStateWithLifecycle()
 * - [onAddRoute]: FAB click → navigate to route editor (new)
 * - [onEditRoute]: Route card click → navigate to route editor (edit)
 * - [onNewTrip]: "New trip" action on a route
 * - [onDeleteRoute]: Swipe-to-delete callback
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(
    routes: List<Route>,
    onAddRoute: () -> Unit,
    onEditRoute: (Long) -> Unit,
    onNewTrip: (Long) -> Unit,
    onDeleteRoute: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (routes.isEmpty()) {
            // Empty state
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
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add route",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(64.dp),
                    )
                    Text(
                        text = "No routes yet — add one",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            // Routes list with staggered entrance
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 100.dp), // Space for FAB
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            ) {
                itemsIndexed(routes) { index, route ->
                    RouteCard(
                        route = route,
                        index = index,
                        onClick = { onEditRoute(route.id) },
                        onEdit = { onEditRoute(route.id) },
                        onNewTrip = { onNewTrip(route.id) },
                        onDelete = { onDeleteRoute(route.id) },
                    )
                }
            }
        }

        // FAB - Add new route
        FloatingActionButton(
            onClick = onAddRoute,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add route",
                modifier = Modifier.size(24.dp),
            )
        }
    }
}