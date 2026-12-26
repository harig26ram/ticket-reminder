package com.ticketreminder.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import com.ticketreminder.ui.theme.GlassCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import com.ticketreminder.ui.tracking.TrainLivery
import com.ticketreminder.ui.tracking.trainModel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.CheckCircle
import com.ticketreminder.ui.theme.GlassAlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.theme.glassPane
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch

/**
 * OnboardingScreen — 3-page horizontal pager:
 * 1. Welcome — app name, one-line purpose, train icon
 * 2. Exact alarm permission — explanation + button to request SCHEDULE_EXACT_ALARM
 *    (and POST_NOTIFICATIONS runtime request); shows current permission state after return
 * 3. Widget setup hint — "Add the Booking Reminder widget from your home screen"
 *    + sample reminder + "Get started" → onDone (sets pref)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {}
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {}

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.padding(top = 12.dp, bottom = 6.dp).semantics {
                contentDescription = "Step ${pagerState.currentPage + 1} of 3"
            },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(3) { index ->
                val active = index == pagerState.currentPage
                val width by animateDpAsState(if (active) 28.dp else 8.dp,
                    tween(MotionMedium, easing = MotionEasing), label = "Setup step")
                val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(.45f)
                Spacer(Modifier.height(7.dp).width(width).background(color, CircleShape))
            }
        }
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> WelcomePage(onNext = { scope.launch { pagerState.animateScrollToPage(1) } })
                1 -> ExactAlarmPermissionPage(
                    context = context,
                    permissionGate = PermissionGate.DEFAULT,
                    exactAlarmLauncher = exactAlarmLauncher,
                    notificationPermissionLauncher = notificationPermissionLauncher,
                    onNext = { scope.launch { pagerState.animateScrollToPage(2) } },
                )
                2 -> WidgetSetupPage(onGetStarted = onDone)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WelcomePage(onNext: () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxWidth().glassPane(32.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            val train = remember { trainModel(TrainLivery.VANDE_BHARAT).asImageBitmap() }
            val arrival = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                arrival.animateTo(1f, tween(MotionMedium * 2, easing = MotionEasing))
            }
            Box(Modifier.fillMaxWidth().height(176.dp), contentAlignment = Alignment.Center) {
                val track = MaterialTheme.colorScheme.onSurfaceVariant
                val glow = MaterialTheme.colorScheme.primaryContainer
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(glow, size.height * .42f, center)
                    val tangent = Offset(1f, .7f)
                    val origin = center + Offset(0f, 30.dp.toPx())
                    for (i in -7..7) {
                        val tie = origin + tangent * (i * 13.dp.toPx())
                        val side = Offset(-1f, .7f) * 19.dp.toPx()
                        drawLine(track.copy(.22f), tie - side, tie + side, 3.dp.toPx())
                    }
                    for (side in listOf(-1f, 1f)) {
                        val rail = origin + Offset(-1f, .7f) * (side * 12.dp.toPx())
                        val span = tangent * 94.dp.toPx()
                        drawLine(track.copy(.42f), rail - span, rail + span, 2.dp.toPx())
                    }
                }
                Image(train, contentDescription = "Train icon", modifier = Modifier.size(168.dp).graphicsLayer {
                    translationX = (arrival.value - 1f) * size.width * .35f
                    translationY = translationX * .7f
                    alpha = arrival.value
                })
            }
            Text("Booking Reminder", style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Text("Choose a train and a journey date. Get an alert before general or Tatkal booking opens.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                Text("Set up reminders", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExactAlarmPermissionPage(
    context: Context,
    permissionGate: PermissionGate,
    exactAlarmLauncher: androidx.activity.result.ActivityResultLauncher<Intent>,
    notificationPermissionLauncher: androidx.activity.result.ActivityResultLauncher<String>,
    onNext: () -> Unit,
) {
    val exactAlarmGranted = remember { mutableStateOf(permissionGate.canScheduleExact(context)) }
    val notificationGranted = remember { mutableStateOf(checkNotificationPermission(context)) }
    var showTatkalHelp by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        exactAlarmGranted.value = permissionGate.canScheduleExact(context)
        notificationGranted.value = checkNotificationPermission(context)
        onPauseOrDispose { }
    }

    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Permission info",
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Exact Alarms Permission",
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    IconButton(
                        onClick = { showTatkalHelp = true },
                        modifier = Modifier.padding(start = 8.dp).size(48.dp),
                    ) {
                        Icon(Icons.Default.Info, contentDescription = "Tatkal help")
                    }
                }
                Text(
                    text = "To deliver reminders at the exact minute (e.g. Tatkal at 10:00 AM), the app needs the \"Alarms & reminders\" permission. Without it, reminders may be delayed by the system.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Visible,
                )
            }

            // Permission status card
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                colors = androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Alarms & reminders",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (exactAlarmGranted.value) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Granted",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Not granted",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    if (!exactAlarmGranted.value) {
                        Button(
                            onClick = {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                exactAlarmLauncher.launch(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open Settings to Grant", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Text(
                            text = "Granted — reminders will fire on time",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            maxLines = Int.MAX_VALUE,
                            overflow = TextOverflow.Visible,
                        )
                    }
                }
            }

            // POST_NOTIFICATIONS status (Android 13+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Notifications",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (notificationGranted.value) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Granted",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Not granted",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        if (!notificationGranted.value) {
                            Button(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Allow Notifications", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Text(
                                text = "Granted — you'll receive reminders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                maxLines = Int.MAX_VALUE,
                                overflow = TextOverflow.Visible,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text("Continue", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    // Tatkal help dialog
    if (showTatkalHelp) {
        GlassAlertDialog(
            onDismissRequest = { showTatkalHelp = false },
            title = { Text("Tatkal Booking") },
            text = {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Tatkal is Indian Railways' last-minute booking quota:\n\n• Opens 1 day before journey (D-1)\n• AC classes: 10:00 AM\n• Non-AC classes: 11:00 AM\n• Limited seats, high demand\n• Premium fare (+₹100-500)\n\nEnable this to get a reminder 1 hour before Tatkal opens, so you're ready to book the moment it opens.",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = Int.MAX_VALUE,
                        overflow = TextOverflow.Visible,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showTatkalHelp = false }) { Text("Got it") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetSetupPage(onGetStarted: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Widgets,
                contentDescription = "Widget icon",
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Add the Widget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Add the Booking Reminder widget to your home screen to see upcoming booking windows at a glance.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = Int.MAX_VALUE,
                    overflow = TextOverflow.Visible,
                )
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Widget preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("20602   BDNK → MAS", style = MaterialTheme.typography.titleMedium)
                    Text("Opening day alert in 30 min", style = MaterialTheme.typography.bodyMedium)
                    Text("Open IRCTC", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }

            Button(
                onClick = onGetStarted,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text("Get Started", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    return true // Pre-Android 13, no runtime permission needed
}
