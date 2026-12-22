package id.mamin.markas.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.IntOffset
import androidx.compose.animation.core.IntSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared motion tokens: one physics language for the whole app.
 * Springs for anything touched or resized, short fades for content swaps.
 * Only transform/alpha and genuine size morphs are animated, so a low-end
 * 32-bit phone stays at 60 Hz.
 */
object MarkasMotion {
    /** Tabs, chips, toggles: quick with a gentle settle. */
    val snappy: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val snappyInt: FiniteAnimationSpec<Int> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val snappyOffset: FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val snappyDp: FiniteAnimationSpec<Dp> =
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)

    /** Container morphs: card to editor, queue growth. No overshoot on big surfaces. */
    val morph: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.75f, stiffness = 300f)
    val morphSize: FiniteAnimationSpec<IntSize> =
        spring(dampingRatio = 0.75f, stiffness = 300f)

    /** Playful pop for avatar, badge, FAB. Used sparingly. */
    val pop: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)

    /** Dialogs and sheets: near critically damped, no wobble after arrival. */
    val settle: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)

    val fade: FiniteAnimationSpec<Float> = tween(durationMillis = 220)
    val fadeFast: FiniteAnimationSpec<Float> = tween(durationMillis = 140)
    val themeFade: FiniteAnimationSpec<Color> = tween(durationMillis = 350)
}

// Markas identity: deep emerald fortress + gold windows, matching the logo.
private val Emerald = Color(0xFF0B6B4F)
private val EmeraldBright = Color(0xFF2FBF8F)
private val Gold = Color(0xFFE3B341)
private val GoldDeep = Color(0xFF9A7414)

private val DarkColors = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = Color(0xFF04241A),
    primaryContainer = Color(0xFF0E4A37),
    onPrimaryContainer = Color(0xFFB9F0DA),
    secondary = Gold,
    onSecondary = Color(0xFF33260A),
    secondaryContainer = Color(0xFF4A3A12),
    onSecondaryContainer = Color(0xFFF6DFAC),
    background = Color(0xFF071410),
    onBackground = Color(0xFFE8F2EC),
    surface = Color(0xFF0E211B),
    onSurface = Color(0xFFE8F2EC),
    surfaceVariant = Color(0xFF16302A),
    onSurfaceVariant = Color(0xFFB7CCC2),
    outline = Color(0xFF2C4A40),
    outlineVariant = Color(0xFF1E382F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410)
)

private val LightColors = lightColorScheme(
    primary = Emerald,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB9F0DA),
    onPrimaryContainer = Color(0xFF04241A),
    secondary = GoldDeep,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6DFAC),
    onSecondaryContainer = Color(0xFF33260A),
    background = Color(0xFFF2F6F1),
    onBackground = Color(0xFF122019),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF122019),
    surfaceVariant = Color(0xFFDDEAE2),
    onSurfaceVariant = Color(0xFF3E554B),
    outline = Color(0xFF7E978B),
    outlineVariant = Color(0xFFC2D4CA),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

private val MarkasShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun MarkasTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val target = if (darkTheme) DarkColors else LightColors
    // Crossfade the palette on theme switch instead of snapping.
    val animated = animatedColorScheme(target)
    MaterialTheme(
        colorScheme = animated,
        typography = Typography(),
        shapes = MarkasShapes,
        content = content
    )
}

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    val primary by animateColorAsState(target.primary, MarkasMotion.themeFade, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, MarkasMotion.themeFade, label = "onPrimary")
    val primaryContainer by animateColorAsState(
        target.primaryContainer, MarkasMotion.themeFade, label = "primaryContainer"
    )
    val onPrimaryContainer by animateColorAsState(
        target.onPrimaryContainer, MarkasMotion.themeFade, label = "onPrimaryContainer"
    )
    val secondary by animateColorAsState(target.secondary, MarkasMotion.themeFade, label = "secondary")
    val onSecondary by animateColorAsState(
        target.onSecondary, MarkasMotion.themeFade, label = "onSecondary"
    )
    val secondaryContainer by animateColorAsState(
        target.secondaryContainer, MarkasMotion.themeFade, label = "secondaryContainer"
    )
    val onSecondaryContainer by animateColorAsState(
        target.onSecondaryContainer, MarkasMotion.themeFade, label = "onSecondaryContainer"
    )
    val background by animateColorAsState(
        target.background, MarkasMotion.themeFade, label = "background"
    )
    val onBackground by animateColorAsState(
        target.onBackground, MarkasMotion.themeFade, label = "onBackground"
    )
    val surface by animateColorAsState(target.surface, MarkasMotion.themeFade, label = "surface")
    val onSurface by animateColorAsState(target.onSurface, MarkasMotion.themeFade, label = "onSurface")
    val surfaceVariant by animateColorAsState(
        target.surfaceVariant, MarkasMotion.themeFade, label = "surfaceVariant"
    )
    val onSurfaceVariant by animateColorAsState(
        target.onSurfaceVariant, MarkasMotion.themeFade, label = "onSurfaceVariant"
    )
    val outline by animateColorAsState(target.outline, MarkasMotion.themeFade, label = "outline")
    val outlineVariant by animateColorAsState(
        target.outlineVariant, MarkasMotion.themeFade, label = "outlineVariant"
    )
    val error by animateColorAsState(target.error, MarkasMotion.themeFade, label = "error")
    val onError by animateColorAsState(target.onError, MarkasMotion.themeFade, label = "onError")
    val errorContainer by animateColorAsState(
        target.errorContainer, MarkasMotion.themeFade, label = "errorContainer"
    )
    val onErrorContainer by animateColorAsState(
        target.onErrorContainer, MarkasMotion.themeFade, label = "onErrorContainer"
    )
    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        outlineVariant = outlineVariant,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer
    )
}
