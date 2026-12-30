package com.ticketreminder.ui.tracking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthLabel = DateTimeFormatter.ofPattern("MMMM yyyy")
internal val trackingDateLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

internal fun scheduledStartDates(month: YearMonth, today: LocalDate, weekdays: Set<DayOfWeek>): List<LocalDate> =
    (month.lengthOfMonth() downTo 1).map(month::atDay).filter { it <= today && it.dayOfWeek in weekdays }

@Composable
internal fun TrainStartDatePicker(
    today: LocalDate,
    selected: LocalDate?,
    weekdays: Set<DayOfWeek>?,
    loading: Boolean,
    onRetry: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    onClose: () -> Unit,
) {
    var manual by remember { mutableStateOf(false) }
    var typedDate by remember { mutableStateOf(selected?.toString().orEmpty()) }
    val manualDate = parseTrainStartDate(typedDate)?.takeIf { it <= today }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Train start date") },
        text = {
            when {
                weekdays != null -> ScheduledDateList(today, selected, weekdays, onSelect)
                loading -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                    Text("Loading scheduled running days…")
                }
                manual -> OutlinedTextField(
                    value = typedDate, onValueChange = { typedDate = it },
                    label = { Text("Date at the first station") },
                    supportingText = { Text("Use DD/MM/YYYY or YYYY-MM-DD, up to today (IST).") },
                    singleLine = true,
                    isError = typedDate.isNotBlank() && manualDate == null,
                )
                else -> Text("Scheduled running days are unavailable. Retry or enter a known departure date.")
            }
        },
        confirmButton = {
            when {
                weekdays != null || loading -> Unit
                manual -> TextButton(enabled = manualDate != null, onClick = { manualDate?.let(onSelect) }) {
                    Text("Use date")
                }
                else -> TextButton(onClick = onRetry) { Text("Retry") }
            }
        },
        dismissButton = {
            if (weekdays == null && !loading && !manual) {
                TextButton(onClick = { manual = true }) { Text("Enter date manually") }
            }
            TextButton(onClick = onClose) { Text("Close") }
        },
    )
}

@Composable
private fun ScheduledDateList(today: LocalDate, selected: LocalDate?, weekdays: Set<DayOfWeek>, onSelect: (LocalDate) -> Unit) {
    val latestMonth = YearMonth.from(today)
    val latestDate = (0L..6L).asSequence().map(today::minusDays).first { it.dayOfWeek in weekdays }
    var month by remember(today, selected, weekdays) {
        mutableStateOf(YearMonth.from(selected?.takeIf { it <= today && it.dayOfWeek in weekdays } ?: latestDate))
    }
    val dates = remember(month, today, weekdays) { scheduledStartDates(month, today, weekdays) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Scheduled departures from the first station (IST).")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Previous month")
            }
            Text(month.format(monthLabel), style = MaterialTheme.typography.titleSmall)
            IconButton(enabled = month < latestMonth, onClick = { month = month.plusMonths(1) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Next month")
            }
        }
        if (dates.isEmpty()) {
            Text("No scheduled departures in this month through today.")
        }
        key(month) {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                items(dates, key = { it.toEpochDay() }) { date ->
                    TextButton(onClick = { onSelect(date) }, modifier = Modifier.fillMaxWidth()) {
                        Text(date.format(trackingDateLabel), Modifier.weight(1f))
                        if (date == selected) Icon(Icons.Filled.Check, "Selected")
                    }
                }
            }
        }
        LokoAttribution()
    }
}
