package com.markas.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.window.Dialog
import com.markas.app.data.Slot
import com.markas.app.data.SlotStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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

val avatarPaletteSize: Int get() = AvatarPalette.size

/** Bright two-stop gradients for round avatars, matching the hues above. */
private val AvatarGradients = listOf(
    listOf(Color(0xFFDB2777), Color(0xFFF472B6)),
    listOf(Color(0xFF6D28D9), Color(0xFFA78BFA)),
    listOf(Color(0xFF0E7490), Color(0xFF22D3EE)),
    listOf(Color(0xFF9333EA), Color(0xFFE879F9)),
    listOf(Color(0xFFE11D48), Color(0xFFFB7185)),
    listOf(Color(0xFFBE185D), Color(0xFFF9A8D4)),
    listOf(Color(0xFF4C1D95), Color(0xFF8B5CF6)),
    listOf(Color(0xFF2563EB), Color(0xFF60A5FA))
)

fun avatarGradient(colorIndex: Int): List<Color> =
    AvatarGradients[((colorIndex % AvatarGradients.size) + AvatarGradients.size) % AvatarGradients.size]

fun avatarColors(colorIndex: Int): Pair<Color, Color> =
    AvatarPalette[((colorIndex % AvatarPalette.size) + AvatarPalette.size) % AvatarPalette.size]

fun slotInitials(name: String): String = name.trim()
    .split(Regex("\\s+"))
    .filter { it.isNotEmpty() }
    .take(2)
    .joinToString("") { it.first().uppercaseChar().toString() }
    .ifEmpty { "?" }

/** Optional avatar icons; a slot without one shows its initials. */
val AvatarIcons = listOf("🚀", "💼", "💰", "💻", "🎬", "🎨", "📈", "🤖", "🎮", "🛒", "📚", "⭐")

fun slotGlyph(slot: Slot): String = slot.icon.ifBlank { slotInitials(slot.name) }

@Composable
fun SlotAvatar(slot: Slot, size: Dp = 52.dp) {
    val shape = when (slot.avatarShape) {
        1 -> CircleShape
        2 -> CircleShape
        else -> RoundedCornerShape(percent = 35)
    }
    val gradient = avatarGradient(slot.colorIndex)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = gradient.first().copy(alpha = 0.65f),
                spotColor = gradient.last().copy(alpha = 0.65f)
            )
            .clip(shape)
            .background(Brush.linearGradient(gradient))
            .border(
                if (slot.avatarShape == 1) 2.5.dp else 1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.White.copy(alpha = 0.15f)
                    )
                ),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        // Glass highlight: soft white sheen across the top half.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.38f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent
                        )
                    )
                )
        )
        // Inner glow pooling at the bottom edge.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color.Transparent,
                            gradient.last().copy(alpha = 0.35f)
                        )
                    )
                )
        )
        AvatarGlyph(glyph = slotGlyph(slot), isIcon = slot.icon.isNotBlank(), size = size)
    }
}

/** Initials or icon, sized to the avatar rather than to the font setting. */
@Composable
fun AvatarGlyph(glyph: String, isIcon: Boolean, size: Dp) {
    if (isIcon) {
        val density = LocalDensity.current
        Text(
            text = glyph,
            fontSize = with(density) { (size * 0.46f).toSp() },
            lineHeight = with(density) { (size * 0.56f).toSp() }
        )
    } else {
        Text(
            text = glyph,
            color = Color.White,
            style = if (size < 40.dp) MaterialTheme.typography.labelMedium
            else MaterialTheme.typography.titleMedium,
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
    val dark = isDarkPalette()
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = MarkasMotion.themeFade,
        label = "chipFg"
    )
    val base = Modifier.clip(CircleShape)
    val filled = if (selected) {
        base.background(MarkasGradient)
    } else {
        base.background(
            if (dark) Color.White.copy(alpha = 0.06f)
            else MaterialTheme.colorScheme.surfaceVariant
        ).border(
            1.dp,
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            CircleShape
        )
    }
    Box(
        modifier = filled
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(text = label, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    brush = LocalMarkasAccent.current.titleBrush
                ),
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        trailing?.invoke()
    }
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
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                content()
            }
        }
    }
}

/** True when the active palette is the dark one, so glass/gradient adapt. */
@Composable
fun isDarkPalette(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Signature Markas backdrop: deep color base with one glow in the top left
 * corner and another near the bottom right. Static brushes only.
 */
@Composable
fun MarkasBackground(
    modifier: Modifier = Modifier,
    wallpaper: String = "aurora",
    content: @Composable () -> Unit
) {
    val dark = isDarkPalette()
    val spec = LocalThemeSpec.current
    val colors = wallpaperColors(wallpaper, dark).mapIndexed { index, color ->
        animateColorAsState(color, spec, label = "wallpaper$index").value
    }
    val base = Brush.verticalGradient(
        colorStops = arrayOf(0f to colors[0], 0.5f to colors[1], 1f to colors[2])
    )
    val glowTop = colors[3].copy(alpha = if (dark) 0.36f else 0.14f)
    val glowBottom = colors[4].copy(alpha = if (dark) 0.30f else 0.12f)
    Box(modifier = modifier.fillMaxSize().background(base)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowTop, Color.Transparent),
                            center = Offset(size.width * 0.05f, size.height * 0.04f),
                            radius = size.width * 0.95f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowBottom, Color.Transparent),
                            center = Offset(size.width * 1.02f, size.height * 0.88f),
                            radius = size.width * 1.05f
                        )
                    )
                }
        )
        content()
    }
}

/** Top, middle, bottom, upper glow and lower glow of one wallpaper. */
fun wallpaperColors(wallpaper: String, dark: Boolean): List<Color> = when (wallpaper) {
    "sunset" -> if (dark) {
        listOf(Color(0xFF2E0A24), Color(0xFF12060F), Color(0xFF22090A), Color(0xFFF43F5E), Color(0xFFF97316))
    } else {
        listOf(Color(0xFFFFE4E6), Color(0xFFFFF7ED), Color(0xFFFFEDD5), Color(0xFFFB7185), Color(0xFFFB923C))
    }
    "ocean" -> if (dark) {
        listOf(Color(0xFF05243A), Color(0xFF04101A), Color(0xFF07122A), Color(0xFF0EA5E9), Color(0xFF6366F1))
    } else {
        listOf(Color(0xFFE0F2FE), Color(0xFFF0FDFA), Color(0xFFCCFBF1), Color(0xFF38BDF8), Color(0xFF818CF8))
    }
    "emerald" -> if (dark) {
        listOf(Color(0xFF022C22), Color(0xFF03100C), Color(0xFF042F2E), Color(0xFF10B981), Color(0xFF14B8A6))
    } else {
        listOf(Color(0xFFD1FAE5), Color(0xFFF7FDFB), Color(0xFFCCFBF1), Color(0xFF34D399), Color(0xFF2DD4BF))
    }
    "rose" -> if (dark) {
        listOf(Color(0xFF2E0A1F), Color(0xFF12040C), Color(0xFF240620), Color(0xFFEC4899), Color(0xFFD946EF))
    } else {
        listOf(Color(0xFFFCE7F3), Color(0xFFFFF7FB), Color(0xFFFAE8FF), Color(0xFFF472B6), Color(0xFFE879F9))
    }
    "mono" -> if (dark) {
        listOf(Color(0xFF1B1B1F), Color(0xFF0A0A0C), Color(0xFF141416), Color(0xFFA1A1AA), Color(0xFF71717A))
    } else {
        listOf(Color(0xFFF4F4F5), Color(0xFFFAFAFA), Color(0xFFE4E4E7), Color(0xFFA1A1AA), Color(0xFF71717A))
    }
    else -> if (dark) {
        listOf(Color(0xFF180733), Color(0xFF0C0517), Color(0xFF17041F), Color(0xFF7C3AED), Color(0xFFDB2777))
    } else {
        listOf(Color(0xFFEDE9FE), Color(0xFFFBF5FA), Color(0xFFFCE7F3), Color(0xFF8B5CF6), Color(0xFFEC4899))
    }
}

/** Glass surface: translucent fill, light gradient edge, big radius. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlight: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = isDarkPalette()
    val accent = LocalMarkasAccent.current
    val shape = RoundedCornerShape(22.dp)
    val fill = if (dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (highlight) 0.11f else 0.075f),
                Color.White.copy(alpha = 0.03f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.86f), Color.White.copy(alpha = 0.7f))
        )
    }
    val edge: Brush = when {
        highlight -> Brush.linearGradient(
            listOf(accent.title[0], accent.end, accent.start)
        )
        dark -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.22f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.05f)
            )
        )
        else -> SolidColor(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    }
    var boxModifier = modifier
        .clip(shape)
        .background(fill)
        .border(if (highlight) 1.5.dp else 1.dp, edge, shape)
    if (onClick != null) {
        boxModifier = boxModifier.clickable { onClick() }
    }
    Box(modifier = boxModifier) {
        // Glass has no Material surface of its own, so declare the content
        // color explicitly: text inside a card follows onSurface in both
        // themes instead of defaulting to black on dark glass.
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onSurface
        ) {
            content()
        }
    }
}

/** Full-width primary action with the accent gradient. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: MarkasIconKind? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(interaction)
            .clip(RoundedCornerShape(18.dp))
            .background(MarkasGradient)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(horizontal = 20.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            MarkasIcon(kind = icon, tint = Color.White, size = 18.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Progress ring in the accent gradient with the percentage inside. */
@Composable
fun GradientRing(fraction: Float, size: Dp = 68.dp, caption: String? = null) {
    val shown by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = MarkasMotion.morph,
        label = "ring"
    )
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val accent = LocalMarkasAccent.current
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val width = 7.dp.toPx()
            val corner = Offset(width / 2, width / 2)
            val arcSize = Size(this.size.width - width, this.size.height - width)
            drawArc(track, 0f, 360f, false, corner, arcSize, style = Stroke(width))
            rotate(-90f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(accent.start, accent.end, accent.start)
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f * shown.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = corner,
                    size = arcSize,
                    style = Stroke(width, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${(shown.coerceIn(0f, 1f) * 100).roundToInt()}%",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold
            )
            if (caption != null) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/** Rounded square holding a line icon, used in cards and rows. */
@Composable
fun IconTile(kind: MarkasIconKind, size: Dp = 46.dp, gradient: Boolean = false) {
    val shape = RoundedCornerShape(size * 0.3f)
    val base = Modifier.size(size).clip(shape)
    val tile = if (gradient) {
        base.background(MarkasGradient)
    } else {
        base.background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f))
            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f), shape)
    }
    Box(modifier = tile, contentAlignment = Alignment.Center) {
        MarkasIcon(
            kind = kind,
            tint = if (gradient) Color.White else MaterialTheme.colorScheme.onSurface,
            size = size * 0.5f
        )
    }
}

/** Colored label next to an account: green active, pink loading, amber logged out. */
@Composable
fun StatusPill(status: SlotStatus, label: String) {
    val color = when (status) {
        SlotStatus.WORKING -> MaterialTheme.colorScheme.primary
        SlotStatus.ACTIVE -> Color(0xFF34D399)
        SlotStatus.NOT_LOGGED_IN -> Color(0xFFFBBF24)
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isDarkPalette()) color else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/** Dashed outline card for "add something" actions. */
@Composable
fun DashedCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .clip(RoundedCornerShape(22.dp))
            .drawBehind {
                val width = 1.5.dp.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                    style = Stroke(
                        width = width,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(7.dp.toPx(), 6.dp.toPx())
                        )
                    )
                )
            }
            .clickable(interactionSource = interaction, indication = null) { onClick() }
    ) { content() }
}

enum class MarkasIconKind {
    PERSON, PULSE, GRID, GEAR, PLAY, CHAT, PERSON_PLUS, HASH, SWAP, BOX, LIST, USERS, GLOBE, BACK,
    CHEVRON_UP, CHEVRON_DOWN, BELL, LAYERS, PLUS, CHEVRON_RIGHT, PENCIL, RESET, HANDLE
}

/**
 * Hand-drawn line icons (no material-icons dependency). One consistent
 * stroke weight and round caps across the whole set.
 */
@Composable
fun MarkasIcon(
    kind: MarkasIconKind,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(
            width = w * 0.085f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, Offset(x1 * w, y1 * h), Offset(x2 * w, y2 * h), stroke.width, StrokeCap.Round)
        }
        fun path(points: List<Pair<Float, Float>>, close: Boolean = false) {
            val p = Path()
            points.forEachIndexed { index, (x, y) ->
                if (index == 0) p.moveTo(x * w, y * h) else p.lineTo(x * w, y * h)
            }
            if (close) p.close()
            drawPath(p, tint, style = stroke)
        }
        when (kind) {
            MarkasIconKind.BELL -> {
                path(
                    listOf(
                        0.50f to 0.10f, 0.50f to 0.18f
                    )
                )
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(0.24f * w, 0.18f * h),
                    size = Size(0.52f * w, 0.52f * h),
                    style = stroke
                )
                line(0.24f, 0.44f, 0.24f, 0.72f)
                line(0.76f, 0.44f, 0.76f, 0.72f)
                line(0.16f, 0.72f, 0.84f, 0.72f)
                drawArc(
                    color = tint,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(0.40f * w, 0.72f * h),
                    size = Size(0.20f * w, 0.20f * h),
                    style = stroke
                )
            }
            MarkasIconKind.PERSON -> {
                drawCircle(tint, radius = w * 0.17f, center = Offset(0.5f * w, 0.34f * h), style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(0.18f * w, 0.52f * h),
                    size = Size(0.64f * w, 0.64f * h),
                    style = stroke
                )
            }
            MarkasIconKind.PERSON_PLUS -> {
                drawCircle(tint, radius = w * 0.15f, center = Offset(0.42f * w, 0.34f * h), style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(0.10f * w, 0.52f * h),
                    size = Size(0.64f * w, 0.64f * h),
                    style = stroke
                )
                line(0.80f, 0.62f, 0.80f, 0.92f)
                line(0.65f, 0.77f, 0.95f, 0.77f)
            }
            MarkasIconKind.PULSE -> {
                path(
                    listOf(
                        0.06f to 0.55f, 0.30f to 0.55f, 0.42f to 0.28f,
                        0.56f to 0.78f, 0.66f to 0.55f, 0.94f to 0.55f
                    )
                )
            }
            MarkasIconKind.GRID -> {
                for (row in 0..1) {
                    for (col in 0..1) {
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset((0.14f + col * 0.40f) * w, (0.14f + row * 0.40f) * h),
                            size = Size(0.32f * w, 0.32f * h),
                            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                            style = stroke
                        )
                    }
                }
            }
            MarkasIconKind.GEAR -> {
                drawCircle(tint, radius = w * 0.13f, center = Offset(0.5f * w, 0.5f * h), style = stroke)
                drawCircle(tint, radius = w * 0.30f, center = Offset(0.5f * w, 0.5f * h), style = stroke)
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val inner = 0.30f
                    val outer = 0.40f
                    line(
                        0.5f + inner * kotlin.math.cos(angle).toFloat(),
                        0.5f + inner * kotlin.math.sin(angle).toFloat(),
                        0.5f + outer * kotlin.math.cos(angle).toFloat(),
                        0.5f + outer * kotlin.math.sin(angle).toFloat()
                    )
                }
            }
            MarkasIconKind.PLAY -> {
                val p = Path()
                p.moveTo(0.34f * w, 0.22f * h)
                p.lineTo(0.80f * w, 0.5f * h)
                p.lineTo(0.34f * w, 0.78f * h)
                p.close()
                drawPath(p, tint)
            }
            MarkasIconKind.CHAT -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(0.12f * w, 0.16f * h),
                    size = Size(0.76f * w, 0.56f * h),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                    style = stroke
                )
                path(listOf(0.30f to 0.72f, 0.30f to 0.90f, 0.52f to 0.72f))
            }
            MarkasIconKind.HASH -> {
                line(0.38f, 0.14f, 0.30f, 0.86f)
                line(0.70f, 0.14f, 0.62f, 0.86f)
                line(0.16f, 0.38f, 0.86f, 0.38f)
                line(0.14f, 0.64f, 0.84f, 0.64f)
            }
            MarkasIconKind.SWAP -> {
                path(listOf(0.18f to 0.36f, 0.78f to 0.36f))
                path(listOf(0.62f to 0.20f, 0.80f to 0.36f, 0.62f to 0.52f))
                path(listOf(0.82f to 0.68f, 0.22f to 0.68f))
                path(listOf(0.38f to 0.52f, 0.20f to 0.68f, 0.38f to 0.84f))
            }
            MarkasIconKind.BOX -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(0.14f * w, 0.14f * h),
                    size = Size(0.72f * w, 0.72f * h),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    style = stroke
                )
                line(0.14f, 0.38f, 0.86f, 0.38f)
                line(0.38f, 0.58f, 0.62f, 0.58f)
            }
            MarkasIconKind.LIST -> {
                for (i in 0..2) {
                    val y = 0.26f + i * 0.24f
                    drawCircle(tint, radius = w * 0.045f, center = Offset(0.20f * w, y * h))
                    line(0.36f, y, 0.86f, y)
                }
            }
            MarkasIconKind.USERS -> {
                drawCircle(tint, radius = w * 0.14f, center = Offset(0.38f * w, 0.36f * h), style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(0.08f * w, 0.54f * h),
                    size = Size(0.60f * w, 0.60f * h),
                    style = stroke
                )
                drawArc(
                    color = tint,
                    startAngle = 250f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(0.52f * w, 0.20f * h),
                    size = Size(0.34f * w, 0.34f * h),
                    style = stroke
                )
                drawArc(
                    color = tint,
                    startAngle = 230f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(0.56f * w, 0.54f * h),
                    size = Size(0.52f * w, 0.52f * h),
                    style = stroke
                )
            }
            MarkasIconKind.GLOBE -> {
                drawCircle(tint, radius = w * 0.38f, center = Offset(0.5f * w, 0.5f * h), style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(0.32f * w, 0.12f * h),
                    size = Size(0.36f * w, 0.76f * h),
                    style = stroke
                )
                line(0.12f, 0.5f, 0.88f, 0.5f)
            }
            MarkasIconKind.BACK -> {
                path(listOf(0.62f to 0.18f, 0.34f to 0.5f, 0.62f to 0.82f))
            }
            MarkasIconKind.CHEVRON_UP -> {
                path(listOf(0.22f to 0.64f, 0.5f to 0.36f, 0.78f to 0.64f))
            }
            MarkasIconKind.CHEVRON_DOWN -> {
                path(listOf(0.22f to 0.36f, 0.5f to 0.64f, 0.78f to 0.36f))
            }
            MarkasIconKind.CHEVRON_RIGHT -> {
                path(listOf(0.38f to 0.22f, 0.64f to 0.5f, 0.38f to 0.78f))
            }
            MarkasIconKind.PENCIL -> {
                path(listOf(0.20f to 0.80f, 0.24f to 0.62f, 0.62f to 0.24f, 0.76f to 0.38f, 0.38f to 0.76f, 0.20f to 0.80f))
                line(0.56f, 0.30f, 0.70f, 0.44f)
            }
            MarkasIconKind.RESET -> {
                drawArc(tint, startAngle = -40f, sweepAngle = 290f, useCenter = false,
                    topLeft = Offset(0.22f * w, 0.22f * h),
                    size = androidx.compose.ui.geometry.Size(0.56f * w, 0.56f * h), style = stroke)
                path(listOf(0.78f to 0.14f, 0.80f to 0.34f, 0.60f to 0.30f))
            }
            MarkasIconKind.HANDLE -> {
                // Demo style: two short rounded bars, like a queue handle.
                line(0.28f, 0.40f, 0.72f, 0.40f)
                line(0.28f, 0.60f, 0.72f, 0.60f)
            }
            MarkasIconKind.PLUS -> {
                line(0.5f, 0.18f, 0.5f, 0.82f)
                line(0.18f, 0.5f, 0.82f, 0.5f)
            }
            MarkasIconKind.LAYERS -> {
                path(
                    listOf(0.50f to 0.12f, 0.90f to 0.32f, 0.50f to 0.52f, 0.10f to 0.32f),
                    close = true
                )
                path(listOf(0.10f to 0.50f, 0.50f to 0.70f, 0.90f to 0.50f))
                path(listOf(0.10f to 0.68f, 0.50f to 0.88f, 0.90f to 0.68f))
            }
        }
    }
}

/** Small status dot, pulsing only while the slot is genuinely working. */
@Composable
fun StatusDot(status: SlotStatus, size: Dp = 8.dp) {
    val dotColor = when (status) {
        SlotStatus.WORKING -> MaterialTheme.colorScheme.primary
        SlotStatus.ACTIVE -> Color(0xFF34D399)
        SlotStatus.NOT_LOGGED_IN -> MaterialTheme.colorScheme.outline
    }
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
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { alpha = dotAlpha }
            .clip(CircleShape)
            .background(dotColor)
    )
}

fun formatTime(epochMs: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(epochMs))
