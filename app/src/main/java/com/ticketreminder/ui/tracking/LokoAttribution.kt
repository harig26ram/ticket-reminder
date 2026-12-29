package com.ticketreminder.ui.tracking

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.ticketreminder.core.IST
import java.time.Instant
import java.time.format.DateTimeFormatter

private val trackingTime = DateTimeFormatter.ofPattern("d MMM, HH:mm:ss 'IST'").withZone(IST)

internal fun formatTrackingTime(instant: Instant): String = trackingTime.format(instant)

@Composable
internal fun LokoAttribution(modifier: Modifier = Modifier) {
    val linkStyle = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    Text(
        text = buildAnnotatedString {
            withLink(LinkAnnotation.Url("https://loko.devh.in", TextLinkStyles(style = linkStyle))) {
                append("Train data by Loko")
            }
        },
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
    )
}
