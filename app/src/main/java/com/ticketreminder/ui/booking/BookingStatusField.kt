package com.ticketreminder.ui.booking

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.theme.GlassAlertDialog
import com.ticketreminder.ui.theme.GlassSurface
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BookingStatusField(trip: Trip, dao: AppDao) {
    var editing by rememberSaveable(trip.id) { mutableStateOf(false) }
    val current = trip.bookingStatus
    GlassSurface(
        onClick = { editing = true },
        shape = MaterialTheme.shapes.medium,
        color = when (current) {
            BookingStatus.CONFIRMED, BookingStatus.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
            BookingStatus.RAC, BookingStatus.WAITLISTED -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Default.ConfirmationNumber, null, Modifier.size(20.dp))
            Text("Booking status", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    fadeIn(tween(MotionMedium, easing = MotionEasing)) togetherWith
                        fadeOut(tween(MotionMedium, easing = MotionEasing))
                },
                label = "Booking status",
            ) {
                Text(it.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.Default.Edit, "Edit booking status", Modifier.size(16.dp))
        }
    }
    if (!editing) return
    var draft by rememberSaveable(trip.id) { mutableStateOf(current) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    GlassAlertDialog(
        onDismissRequest = { if (!saving) editing = false },
        title = { Text("Booking status") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Text("This updates your record only. Your ticket and reminders stay unchanged.",
                    style = MaterialTheme.typography.bodySmall)
                if (failed) Text("Couldn’t update this trip. Reopen it and try again.", color = MaterialTheme.colorScheme.error)
                BookingStatus.entries.forEach { status ->
                    val selected = draft == status
                    val highlight by animateColorAsState(
                        targetValue = MaterialTheme.colorScheme.primary.copy(alpha = if (selected) .12f else 0f),
                        animationSpec = tween(MotionMedium, easing = MotionEasing),
                        label = "Selected booking status",
                    )
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(highlight)
                            .selectable(
                                selected = selected, enabled = !saving, role = Role.RadioButton,
                                onClick = { draft = status },
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = selected, enabled = !saving, onClick = null)
                        Text(status.label)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = !saving && draft != current, onClick = {
                saving = true
                scope.launch {
                    try {
                        if (dao.updateBookingStatus(trip.id, draft) == 1) editing = false else failed = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        saving = false
                    }
                }
            }) { Text("Save status") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = { editing = false }) { Text("Cancel") } },
    )
}

@Composable
internal fun BookingChoice(selected: BookingStatus?, enabled: Boolean, onChange: (BookingStatus) -> Unit) {
    Text("Booking status", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BookingStatus.entries.forEach { status ->
            FilterChip(selected = selected == status, onClick = { onChange(status) },
                enabled = enabled, label = { Text(status.label) })
        }
    }
}
