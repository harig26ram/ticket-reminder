package com.ticketreminder.ui.booking

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.IST
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.recordBooking
import com.ticketreminder.ui.editor.RouteEditorScreen
import com.ticketreminder.ui.theme.GlassAlertDialog
import com.ticketreminder.ui.theme.glassBackdrop
import kotlinx.coroutines.flow.combine

@Composable
internal fun BookingImportHost(
    container: AppContainer,
    details: BookingConfirmation?,
    scanning: Boolean,
    onClose: () -> Unit,
    onPickAgain: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    if (scanning) {
        GlassAlertDialog(
            onDismissRequest = onClose,
            icon = { CircularProgressIndicator() },
            title = { Text("Reading ticket") },
            text = { Text("Looking for your train, date and status on this device. You’ll review them before saving.") },
            confirmButton = { TextButton(onClick = onClose) { Text("Cancel") } },
        )
        return
    }
    if (details == null) {
        GlassAlertDialog(
            onDismissRequest = onClose,
            title = { Text("Couldn’t read the booking") },
            text = { Text("Use one clear English ticket showing the train number and date. Choose a screenshot or an unlocked PDF up to 6 pages and 16 MB. You can also share plain text or add the booking manually.") },
            confirmButton = { TextButton(onClick = onPickAgain) { Text("Choose file") } },
            dismissButton = { TextButton(onClick = onClose) { Text("Close") } },
        )
        return
    }

    val database = container.database
    val dao = database.appDao()
    val clock = container.clock
    val data by remember(dao) {
        combine(dao.observeRoutes(), dao.observeTrips()) { routes, trips -> routes to trips }
    }.collectAsStateWithLifecycle(initialValue = null)
    val (routes, trips) = data ?: return
    var newRoute by remember { mutableStateOf<BookingConfirmation?>(null) }
    val draft = newRoute
    if (draft == null) {
        BookingReview(
            details, routes, trips, clock.now.withZoneSameInstant(IST).toLocalDate(),
            onSave = { route, date, status ->
                onSaved(database.recordBooking(route, date, status, clock.now.toInstant()))
            },
            onNewRoute = { newRoute = it },
            onDismiss = onClose,
        )
    } else {
        Dialog(
            onDismissRequest = { newRoute = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().glassBackdrop().systemBarsPadding(),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
            ) {
                RouteEditorScreen(
                    routeId = null, onSaved = { id -> id?.let(onSaved) },
                    onBack = { newRoute = null }, clock = clock, scheduler = container.exactAlarmScheduler,
                    appDao = dao, catalogSource = container.catalogSource, scheduleSource = container.scheduleSource,
                    booking = draft,
                    recordBooking = { route, date, status ->
                        database.recordBooking(route, date, status, clock.now.toInstant())
                    },
                )
            }
        }
    }
}
