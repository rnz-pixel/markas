package com.markas.app.ui

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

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

/**
 * What one color theme recolors beyond the Material scheme: the accent
 * gradient, gradient titles, section headings and the bottom bar.
 */
@Immutable
data class MarkasAccent(
    val start: Color,
    val end: Color,
    /** Stops for big gradient titles, tuned for the current mode. */
    val title: List<Color>,
    val heading: Color,
    val navBar: Color,
    val navEdge: Color,
    val navPill: Color,
    val navOnPill: Color
) {
    val gradient: Brush get() = Brush.horizontalGradient(listOf(start, end))
    val titleBrush: Brush get() = Brush.horizontalGradient(title)
}

/** Seed colors of one theme. Gradient stops must stay readable under white. */
private class ThemeSeed(
    val start: Color,
    val end: Color,
    // Dark mode.
    val title: List<Color>,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    // Light mode.
    val lightPrimary: Color,
    val lightSecondary: Color,
    val lightText: Color,
    val lightMuted: Color
)

/** Theme keys as stored in settings (the old "wallpaper" preference). */
val MarkasThemeKeys = listOf("aurora", "sunset", "ocean", "emerald", "rose", "mono")

private fun seedFor(key: String): ThemeSeed = when (key) {
    "sunset" -> ThemeSeed(
        start = Color(0xFFC2410C), end = Color(0xFFE11D48),
        title = listOf(Color(0xFFFDBA74), Color(0xFFFB923C), Color(0xFFFB7185)),
        primary = Color(0xFFFB7185), onPrimary = Color(0xFF3F0712),
        secondary = Color(0xFFFB923C), surface = Color(0xFF251012),
        text = Color(0xFFFFF3EE), muted = Color(0xFFE0B3A6),
        lightPrimary = Color(0xFFE11D48), lightSecondary = Color(0xFFC2410C),
        lightText = Color(0xFF2A0E08), lightMuted = Color(0xFF7A4536)
    )
    "ocean" -> ThemeSeed(
        start = Color(0xFF0369A1), end = Color(0xFF4F46E5),
        title = listOf(Color(0xFF67E8F9), Color(0xFF38BDF8), Color(0xFF818CF8)),
        primary = Color(0xFF38BDF8), onPrimary = Color(0xFF032438),
        secondary = Color(0xFF818CF8), surface = Color(0xFF0A1C2E),
        text = Color(0xFFEEF7FF), muted = Color(0xFFA3BFDB),
        lightPrimary = Color(0xFF0369A1), lightSecondary = Color(0xFF4F46E5),
        lightText = Color(0xFF08223A), lightMuted = Color(0xFF3E5B78)
    )
    "emerald" -> ThemeSeed(
        start = Color(0xFF047857), end = Color(0xFF0F766E),
        title = listOf(Color(0xFF6EE7B7), Color(0xFF34D399), Color(0xFF2DD4BF)),
        primary = Color(0xFF34D399), onPrimary = Color(0xFF022C22),
        secondary = Color(0xFF2DD4BF), surface = Color(0xFF08211B),
        text = Color(0xFFEDFDF6), muted = Color(0xFFA5D3C4),
        lightPrimary = Color(0xFF047857), lightSecondary = Color(0xFF0F766E),
        lightText = Color(0xFF062A20), lightMuted = Color(0xFF3B6256)
    )
    "rose" -> ThemeSeed(
        start = Color(0xFFDB2777), end = Color(0xFFC026D3),
        title = listOf(Color(0xFFF9A8D4), Color(0xFFF472B6), Color(0xFFE879F9)),
        primary = Color(0xFFF472B6), onPrimary = Color(0xFF3B0621),
        secondary = Color(0xFFE879F9), surface = Color(0xFF251020),
        text = Color(0xFFFFF0F7), muted = Color(0xFFE3B3CD),
        lightPrimary = Color(0xFFBE185D), lightSecondary = Color(0xFFA21CAF),
        lightText = Color(0xFF2E0A1D), lightMuted = Color(0xFF7C3D5E)
    )
    "mono" -> ThemeSeed(
        start = Color(0xFF52525B), end = Color(0xFF71717A),
        title = listOf(Color(0xFFFFFFFF), Color(0xFFD4D4D8), Color(0xFFA1A1AA)),
        primary = Color(0xFFE4E4E7), onPrimary = Color(0xFF18181B),
        secondary = Color(0xFFA1A1AA), surface = Color(0xFF17171A),
        text = Color(0xFFF4F4F5), muted = Color(0xFFA1A1AA),
        lightPrimary = Color(0xFF27272A), lightSecondary = Color(0xFF52525B),
        lightText = Color(0xFF18181B), lightMuted = Color(0xFF52525B)
    )
    // "aurora": the original Markas violet and pink.
    else -> ThemeSeed(
        start = Color(0xFF7C3AED), end = Color(0xFFDB2777),
        title = listOf(Color(0xFF8B5CF6), Color(0xFFD946EF), Color(0xFFF472B6)),
        primary = Color(0xFFF472B6), onPrimary = Color(0xFF3F0A24),
        secondary = Color(0xFFA78BFA), surface = Color(0xFF180D2A),
        text = Color(0xFFF6F1FF), muted = Color(0xFFB9A8D6),
        lightPrimary = Color(0xFFDB2777), lightSecondary = Color(0xFF7C3AED),
        lightText = Color(0xFF1D0F24), lightMuted = Color(0xFF5B4266)
    )
}

private fun schemeFor(seed: ThemeSeed, dark: Boolean): ColorScheme = if (dark) {
    val base = seed.surface
    val tint = seed.secondary
    darkColorScheme(
        primary = seed.primary,
        onPrimary = seed.onPrimary,
        primaryContainer = lerp(Color.Black, seed.start, 0.55f),
        onPrimaryContainer = lerp(Color.White, seed.primary, 0.2f),
        secondary = tint,
        onSecondary = lerp(Color.Black, tint, 0.2f),
        secondaryContainer = lerp(Color.Black, tint, 0.3f),
        onSecondaryContainer = lerp(Color.White, tint, 0.35f),
        background = lerp(Color.Black, base, 0.6f),
        onBackground = seed.text,
        surface = base,
        onSurface = seed.text,
        surfaceVariant = lerp(base, tint, 0.14f),
        onSurfaceVariant = seed.muted,
        surfaceContainerLowest = lerp(base, Color.Black, 0.45f),
        surfaceContainerLow = lerp(base, Color.Black, 0.2f),
        surfaceContainer = lerp(base, tint, 0.04f),
        surfaceContainerHigh = lerp(base, tint, 0.09f),
        surfaceContainerHighest = lerp(base, tint, 0.15f),
        outline = lerp(base, tint, 0.45f),
        outlineVariant = lerp(base, tint, 0.25f),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410)
    )
} else {
    val tint = seed.lightSecondary
    lightColorScheme(
        primary = seed.lightPrimary,
        onPrimary = Color.White,
        primaryContainer = lerp(Color.White, seed.lightPrimary, 0.22f),
        onPrimaryContainer = lerp(Color.Black, seed.lightPrimary, 0.35f),
        secondary = tint,
        onSecondary = Color.White,
        secondaryContainer = lerp(Color.White, tint, 0.14f),
        onSecondaryContainer = lerp(Color.Black, tint, 0.4f),
        background = lerp(Color.White, seed.lightPrimary, 0.03f),
        onBackground = seed.lightText,
        surface = Color.White,
        onSurface = seed.lightText,
        surfaceVariant = lerp(Color.White, tint, 0.11f),
        onSurfaceVariant = seed.lightMuted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = lerp(Color.White, tint, 0.03f),
        surfaceContainer = lerp(Color.White, tint, 0.05f),
        surfaceContainerHigh = lerp(Color.White, tint, 0.07f),
        surfaceContainerHighest = lerp(Color.White, tint, 0.1f),
        outline = lerp(Color.White, tint, 0.55f),
        outlineVariant = lerp(Color.White, tint, 0.22f),
        error = Color(0xFFBA1A1A),
        onError = Color.White
    )
}

private fun accentFor(seed: ThemeSeed, dark: Boolean): MarkasAccent = if (dark) {
    MarkasAccent(
        start = seed.start,
        end = seed.end,
        title = seed.title,
        heading = lerp(Color.White, seed.secondary, 0.5f),
        navBar = lerp(seed.surface, Color.Black, 0.1f).copy(alpha = 0.9f),
        navEdge = seed.secondary.copy(alpha = 0.28f),
        navPill = lerp(Color.White, seed.secondary, 0.2f),
        navOnPill = lerp(Color.Black, seed.secondary, 0.25f)
    )
} else {
    MarkasAccent(
        start = seed.start,
        end = seed.end,
        title = listOf(seed.lightSecondary, lerp(seed.start, seed.end, 0.5f), seed.lightPrimary),
        heading = lerp(Color.Black, seed.lightPrimary, 0.62f),
        navBar = Color.White.copy(alpha = 0.9f),
        navEdge = seed.lightSecondary.copy(alpha = 0.25f),
        navPill = lerp(Color.Black, seed.lightPrimary, 0.4f),
        navOnPill = Color.White
    )
}

/** Two stops that stand for a theme in the picker. */
fun themeSwatch(key: String): List<Color> = seedFor(key).let { listOf(it.start, it.end) }

val LocalMarkasAccent = compositionLocalOf { accentFor(seedFor("aurora"), dark = true) }

/** How theme colors move: a short crossfade, or a snap on first load. */
val LocalThemeSpec = compositionLocalOf<FiniteAnimationSpec<Color>> { MarkasMotion.themeFade }

/** The one accent gradient of the current theme: buttons, chips, highlights. */
val MarkasGradient: Brush
    @Composable
    @ReadOnlyComposable
    get() = LocalMarkasAccent.current.gradient

private val MarkasShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

/**
 * @param theme color theme key, see [MarkasThemeKeys].
 * @param animate false while settings are still loading, so the app does not
 * visibly fade from the default theme to the saved one on every start.
 */
@Composable
fun MarkasTheme(
    darkTheme: Boolean,
    theme: String = "aurora",
    animate: Boolean = true,
    content: @Composable () -> Unit
) {
    val spec: FiniteAnimationSpec<Color> = if (animate) MarkasMotion.themeFade else snap()
    val target = remember(theme, darkTheme) { schemeFor(seedFor(theme), darkTheme) }
    val targetAccent = remember(theme, darkTheme) { accentFor(seedFor(theme), darkTheme) }
    // Crossfade the palette on theme switch instead of snapping.
    val animated = animatedColorScheme(target, spec)
    val accent = animatedAccent(targetAccent, spec)
    SystemBars(darkTheme, theme)
    MaterialTheme(
        colorScheme = animated,
        typography = Typography(),
        shapes = MarkasShapes
    ) {
        // Default content color follows the palette, so a Text without an
        // explicit color is light on dark glass and dark on light glass
        // instead of falling back to black in both themes.
        CompositionLocalProvider(
            LocalContentColor provides animated.onBackground,
            LocalMarkasAccent provides accent,
            LocalThemeSpec provides spec
        ) {
            content()
        }
    }
}

/** Status and navigation bar icons that stay visible in light mode. */
@Composable
private fun SystemBars(darkTheme: Boolean, theme: String) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val wallpaper = wallpaperColors(theme, darkTheme)
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !darkTheme
        bars.isAppearanceLightNavigationBars = !darkTheme
        // Before Android 15 the bars are solid: tint them like the wallpaper.
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = lerp(wallpaper[0], wallpaper[3], 0.12f).toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = lerp(wallpaper[2], wallpaper[4], 0.1f).toArgb()
        }
    }
}

@Composable
private fun animatedAccent(target: MarkasAccent, spec: FiniteAnimationSpec<Color>): MarkasAccent {
    val start by animateColorAsState(target.start, spec, label = "accentStart")
    val end by animateColorAsState(target.end, spec, label = "accentEnd")
    val title0 by animateColorAsState(target.title[0], spec, label = "title0")
    val title1 by animateColorAsState(target.title[1], spec, label = "title1")
    val title2 by animateColorAsState(target.title[2], spec, label = "title2")
    val heading by animateColorAsState(target.heading, spec, label = "heading")
    val navBar by animateColorAsState(target.navBar, spec, label = "navBar")
    val navEdge by animateColorAsState(target.navEdge, spec, label = "navEdge")
    val navPill by animateColorAsState(target.navPill, spec, label = "navPill")
    val navOnPill by animateColorAsState(target.navOnPill, spec, label = "navOnPill")
    return MarkasAccent(
        start = start,
        end = end,
        title = listOf(title0, title1, title2),
        heading = heading,
        navBar = navBar,
        navEdge = navEdge,
        navPill = navPill,
        navOnPill = navOnPill
    )
}

@Composable
private fun animatedColorScheme(
    target: ColorScheme,
    spec: FiniteAnimationSpec<Color>
): ColorScheme {
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "onPrimary")
    val primaryContainer by animateColorAsState(
        target.primaryContainer, spec, label = "primaryContainer"
    )
    val onPrimaryContainer by animateColorAsState(
        target.onPrimaryContainer, spec, label = "onPrimaryContainer"
    )
    val secondary by animateColorAsState(target.secondary, spec, label = "secondary")
    val onSecondary by animateColorAsState(
        target.onSecondary, spec, label = "onSecondary"
    )
    val secondaryContainer by animateColorAsState(
        target.secondaryContainer, spec, label = "secondaryContainer"
    )
    val onSecondaryContainer by animateColorAsState(
        target.onSecondaryContainer, spec, label = "onSecondaryContainer"
    )
    val background by animateColorAsState(
        target.background, spec, label = "background"
    )
    val onBackground by animateColorAsState(
        target.onBackground, spec, label = "onBackground"
    )
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val surfaceVariant by animateColorAsState(
        target.surfaceVariant, spec, label = "surfaceVariant"
    )
    val onSurfaceVariant by animateColorAsState(
        target.onSurfaceVariant, spec, label = "onSurfaceVariant"
    )
    val outline by animateColorAsState(target.outline, spec, label = "outline")
    val outlineVariant by animateColorAsState(
        target.outlineVariant, spec, label = "outlineVariant"
    )
    val error by animateColorAsState(target.error, spec, label = "error")
    val onError by animateColorAsState(target.onError, spec, label = "onError")
    val errorContainer by animateColorAsState(
        target.errorContainer, spec, label = "errorContainer"
    )
    val onErrorContainer by animateColorAsState(
        target.onErrorContainer, spec, label = "onErrorContainer"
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
