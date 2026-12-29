package com.ticketreminder.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun Modifier.surfacePanel(radius: Dp = 24.dp): Modifier =
    clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.surfaceContainerLow)
