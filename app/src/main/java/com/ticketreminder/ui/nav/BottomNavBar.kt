package com.ticketreminder.ui.nav

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.ticketreminder.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bottom navigation bar for the app.
 * One item per top-level destination.
 */
sealed class BottomNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Map : BottomNavItem(
        route = "home_map",
        label = "Map",
        selectedIcon = Icons.Filled.Map,
        unselectedIcon = Icons.Outlined.Map
    )

    data object Routes : BottomNavItem(
        route = "home_list",
        label = "Routes",
        selectedIcon = Icons.Filled.List,
        unselectedIcon = Icons.Outlined.List
    )

    data object Reminders : BottomNavItem(
        route = "reminders",
        label = "Reminders",
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth
    )

    data object Stations : BottomNavItem(
        route = "stations",
        label = "Stations",
        selectedIcon = Icons.Filled.Train,
        unselectedIcon = Icons.Outlined.Train
    )

    data object Track : BottomNavItem(
        route = "tracking",
        label = "Track",
        selectedIcon = Icons.Filled.Place,
        unselectedIcon = Icons.Outlined.Place
    )
}

val bottomNavItems = listOf(
    BottomNavItem.Map,
    BottomNavItem.Routes,
    BottomNavItem.Reminders,
    BottomNavItem.Stations,
    BottomNavItem.Track
)

@Composable
fun BottomNavBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val glass = LocalGlassEnabled.current
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().glassPane(28.dp).padding(4.dp)) {
            val cell = maxWidth / bottomNavItems.size
            val index = bottomNavItems.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
            val left by animateDpAsState(cell * index, tween(MotionMedium, easing = MotionEasing), label = "Tab position")
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset { IntOffset(left.roundToPx(), 0) }.width(cell).fillMaxHeight().clip(shape)
                    .background(colors.primaryContainer.copy(alpha = if (glass) .88f else 1f)))
            }
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                bottomNavItems.forEach { item ->
                    val selected = item.route == currentRoute
                    val tint = if (selected) colors.onPrimaryContainer else colors.onSurface
                    val iconSize by animateFloatAsState(
                        if (selected) 1.09f else 1f, tween(MotionMedium, easing = MotionEasing), label = "Tab emphasis",
                    )
                    Column(
                        Modifier.weight(1f).clip(shape)
                            .selectable(selected, role = Role.Tab, onClick = { onNavigate(item.route) })
                            .heightIn(min = 56.dp).padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(if (selected) item.selectedIcon else item.unselectedIcon, null,
                            modifier = Modifier.size(22.dp).graphicsLayer {
                                scaleX = iconSize
                                scaleY = iconSize
                            }, tint = tint)
                        Text(
                            item.label, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = if (cell < 65.dp) 10.sp else 11.sp,
                            letterSpacing = 0.sp, textAlign = TextAlign.Center,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
