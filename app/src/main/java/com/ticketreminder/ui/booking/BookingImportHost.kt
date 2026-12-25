package com.ticketreminder.ui.booking

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ticketreminder.core.BookingConfirmation
import com.ticketreminder.core.IST
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.recordBooking
import com.ticketreminder.ui.editor.RouteEditorScreen
import kotlinx.coroutines.flow.combine

@Composable
internal fun BookingImportHost(
    container: AppContainer,
    details: BookingConfirmation?,
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    if (details == null) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Couldn’t read the booking") },
            text = { Text("Share one confirmation as plain text with its train number and journey date. You can also use Add booking in Track.") },
            confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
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
            Surface(Modifier.fillMaxSize().systemBarsPadding()) {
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
