package com.ticketreminder.ui.routes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.StaggerDelay

/**
 * RouteCard — displays a single route with:
 * - Train number chip
 * - Route name
 * - FROM → TO station codes
 * - Travel class badge
 * - Tatkal badge (if enabled)
 * - Staggered entrance animation
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteCard(
    route: Route,
    index: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onNewTrip: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val travelClassColor = travelClassBadgeColor(route.travelClass)
    val travelClassLabel = route.travelClass.code

    // Staggered entrance animation
    AnimatedVisibility(
        visible = true,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(
                durationMillis = MotionMedium,
                delayMillis = index * StaggerDelay,
                easing = MotionEasing,
            ),
        ) + fadeIn(
            animationSpec = tween(
                durationMillis = MotionMedium,
                delayMillis = index * StaggerDelay,
                easing = MotionEasing,
            ),
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(
                durationMillis = MotionMedium,
                easing = MotionEasing,
            ),
        ) + fadeOut(
            animationSpec = tween(
                durationMillis = MotionMedium,
                easing = MotionEasing,
            ),
        ),
    ) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clickable { onClick() }
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Train number chip + name + delete button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Train number as a colored box with text
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(16.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = route.trainNumber,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }

                    Text(
                        text = route.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    // Delete button
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete route",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(24.dp)
                            .fillMaxWidth()
                            .clickable { onDelete() }
                            .padding(8.dp),
                    )
                }

                // FROM → TO
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = route.fromStationCode,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowForward,
                        contentDescription = "to",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = route.toStationCode,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                // Badges row: travel class + tatkal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Travel class badge
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .background(
                                color = travelClassColor,
                                shape = RoundedCornerShape(8.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = travelClassLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }

                    if (route.tatkalEnabled) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Tatkal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Maps [TravelClass] to a distinct badge color.
 */
@Composable
private fun travelClassBadgeColor(travelClass: TravelClass): Color {
    return when (travelClass) {
        TravelClass.ANUBHOG -> Color(0xFF6A1B9A) // Deep Purple
        TravelClass.FIRST -> Color(0xFF6A1B9A) // Deep Purple
        TravelClass.TWO_TIER -> Color(0xFF1565C0) // Blue
        TravelClass.THREE_TIER -> Color(0xFF00695C) // Teal
        TravelClass.SLEEPER -> Color(0xFF2E7D32) // Green
        TravelClass.SECOND_SITTING -> Color(0xFF424242) // Grey
        TravelClass.CHAIR_CAR -> Color(0xFFF57F17) // Amber
        TravelClass.EXEC_CHAIR -> Color(0xFF6A1B9A) // Deep Purple
    }
}