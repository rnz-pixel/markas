package id.mamin.markas.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import id.mamin.markas.data.Slot
import id.mamin.markas.data.SlotStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Avatar palette: background to foreground pairs, emerald/gold family first. */
private val AvatarPalette = listOf(
    Color(0xFF4A1030) to Color(0xFFFBCFE8),
    Color(0xFF2E1065) to Color(0xFFDDD6FE),
    Color(0xFF123B4F) to Color(0xFFBFE3F2),
    Color(0xFF3D1E4F) to Color(0xFFE3CFF5),
    Color(0xFF4F1E2A) to Color(0xFFF5CFD8),
    Color(0xFF500F38) to Color(0xFFF9A8D4),
    Color(0xFF3B0764) to Color(0xFFC4B5FD),
    Color(0xFF1E2A4F) to Color(0xFFC8D4F5)
)

fun avatarColors(colorIndex: Int): Pair<Color, Color> =
    AvatarPalette[((colorIndex % AvatarPalette.size) + AvatarPalette.size) % AvatarPalette.size]

@Composable
fun SlotAvatar(slot: Slot, size: Dp = 52.dp) {
    val (bg, fg) = avatarColors(slot.colorIndex)
    val initials = slot.name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(1.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = fg,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun StatusChip(status: SlotStatus, strings: Strings) {
    val (label, dotColor) = when (status) {
        SlotStatus.WORKING -> strings.statusWorking to MaterialTheme.colorScheme.secondary
        SlotStatus.ACTIVE -> strings.statusActive to MaterialTheme.colorScheme.primary
        SlotStatus.NOT_LOGGED_IN -> strings.statusNotLoggedIn to MaterialTheme.colorScheme.outline
    }
    // Gentle pulse only while the slot is genuinely working.
    val dotAlpha = if (status == SlotStatus.WORKING) {
        val transition = rememberInfiniteTransition(label = "workingPulse")
        val alpha by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650),
                repeatMode = RepeatMode.Reverse
            ),
            label = "workingDotAlpha"
        )
        alpha
    } else {
        1f
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = MarkasMotion.themeFade,
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = MarkasMotion.themeFade,
        label = "chipFg"
    )
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text = label, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground
    )
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
    )
}

fun formatDateTime(epochMs: Long, language: String): String {
    val locale = if (language == "en") Locale.ENGLISH else Locale("id", "ID")
    return SimpleDateFormat("d MMM yyyy, HH:mm", locale).format(Date(epochMs))
}

fun formatDuration(totalMs: Long, strings: Strings): String {
    val totalMinutes = totalMs / 60000L
    if (totalMinutes < 60L) return "$totalMinutes ${strings.minutesShort}"
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return "$hours ${strings.hoursShort} $minutes ${strings.minutesShort}"
}

/** Tactile press feedback: scale down slightly while pressed, spring back. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = MarkasMotion.snappy,
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Dialog that arrives with a scale + fade settle instead of popping. */
@Composable
fun AnimatedDialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.92f,
        animationSpec = MarkasMotion.settle,
        label = "dialogScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = MarkasMotion.fade,
        label = "dialogAlpha"
    )
    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
        ) {
            Column(Modifier.padding(22.dp)) {
                content()
            }
        }
    }
}
