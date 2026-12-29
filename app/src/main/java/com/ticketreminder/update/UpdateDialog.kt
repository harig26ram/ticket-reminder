package com.ticketreminder.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ticketreminder.ui.theme.GlassAlertDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionShort
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Update dialog showing version, release notes, and download progress.
 *
 * Buttons: Update (primary, triggers download), Later (dismiss + remember),
 * Dismiss (close only). During download, buttons are disabled and a
 * progress bar is shown.
 */
@Composable
fun UpdateDialog(
    state: UpdateState,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
    onLater: () -> Unit,
) {
    val info = state.updateInfo ?: return

    val percent = ((state.downloadProgress ?: 0f).coerceIn(0f, 1f) * 100).roundToInt()
    val progress by animateFloatAsState(percent / 100f, tween(MotionShort, easing = MotionEasing),
        label = "Download progress")
    GlassAlertDialog(
        onDismissRequest = { if (!state.isDownloading) onDismiss() },
        title = {
            Text(
                text = "Update Available",
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = if (info.tag.startsWith("test-")) "Test release · ${info.version}" else "Version ${info.version}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (!state.isDownloading) {
                    Text(
                        text = info.releaseNotes.ifBlank { "Bug fixes and improvements." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(visible = state.isDownloading) {
                    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                        if (percent == 0) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = when (percent) {
                                0 -> "Downloading from GitHub…"
                                100 -> "Verifying update…"
                                else -> "Downloading · $percent%"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (state.error != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = state.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdate,
                enabled = !state.isDownloading,
            ) {
                Text(if (state.isDownloading) "Downloading..." else "Update")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onLater,
                    enabled = !state.isDownloading,
                ) {
                    Text("Later")
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !state.isDownloading,
                ) {
                    Text("Dismiss")
                }
            }
        },
    )
}
