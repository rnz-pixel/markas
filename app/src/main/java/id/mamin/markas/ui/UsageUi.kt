package com.markas.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markas.app.data.Slot
import com.markas.app.data.Usage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A nearly empty quota reads as a warning in every color theme. */
private val UsageWarning = listOf(Color(0xFFF97316), Color(0xFFEF4444))
private const val WARNING_PERCENT = 90

/** Weekly quota bar: theme accent, red when nearly used up, grey when old. */
@Composable
fun UsageBar(percent: Int, stale: Boolean, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(
        targetValue = percent.coerceIn(0, 100) / 100f,
        animationSpec = MarkasMotion.morph,
        label = "usageBar"
    )
    val fill: Brush = when {
        stale -> SolidColor(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
        percent >= WARNING_PERCENT -> Brush.horizontalGradient(UsageWarning)
        else -> LocalMarkasAccent.current.gradient
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(shown.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(fill, CircleShape)
        )
    }
}

/** Compact quota block under an account card. */
@Composable
fun SlotUsage(slot: Slot, strings: Strings, language: String, modifier: Modifier = Modifier) {
    val stale = !Usage.isFresh(slot, System.currentTimeMillis())
    Column(modifier = modifier) {
        UsageBar(percent = slot.usagePercent, stale = stale)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = String.format(strings.token.used, slot.usagePercent),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (stale) MaterialTheme.colorScheme.onSurfaceVariant
                else LocalMarkasAccent.current.heading
            )
            Text(
                text = if (stale) strings.token.stale else listOfNotNull(
                    slot.usageReset.takeIf { it.isNotBlank() }
                        ?.let { String.format(strings.token.reset, it) },
                    String.format(
                        strings.token.checked,
                        shortDate(slot.usageCheckedAt, language)
                    )
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            )
        }
    }
}

/** Clock time for today, day and month for anything older. */
internal fun shortDate(epochMs: Long, language: String): String {
    val locale = if (language == "en") Locale.ENGLISH else Locale("id", "ID")
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    val pattern = if (day.format(Date(epochMs)) == day.format(Date())) "HH:mm" else "d MMM"
    return SimpleDateFormat(pattern, locale).format(Date(epochMs))
}
