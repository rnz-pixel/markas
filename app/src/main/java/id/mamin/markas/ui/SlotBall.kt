package com.markas.app.ui

import android.Manifest
import android.net.Uri
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.PermissionRequest
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.markas.app.R
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.markas.app.data.AppInfo
import com.markas.app.data.ApprovalInbox
import com.markas.app.data.ProxyManager
import com.markas.app.data.Slot
import com.markas.app.data.WebProfiles

/**
 * Full-screen muse.ai inside one slot.
 *
 * The WebView gets the slot's isolated profile before any page loads. With
 * keep-alive on, the WebView instance is cached by the caller and reused, so
 * returning to the slot does not reload the page. Nothing here automates
 * sending, clicking, or approving anything inside the page.
 */
/**
 * Per-slot WebView generation. Evicting/destroying a slot's WebView bumps
 * its generation; the slot window keys its AndroidView by it, so coming
 * back via Recents recreates a fresh WebView instead of showing blank.
 */

@Composable
fun androidx.compose.foundation.layout.BoxScope.FloatingSlotButton(
    slot: Slot,
    otherSlots: List<Slot>,
    strings: Strings,
    loading: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onOpenSlot: (Slot) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val prefs = remember {
        context.getSharedPreferences("floating_slot_button", 0)
    }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    var containerW by remember {
        mutableIntStateOf(with(density) { config.screenWidthDp.dp.roundToPx() })
    }
    var containerH by remember {
        mutableIntStateOf(with(density) { config.screenHeightDp.dp.roundToPx() })
    }
    val touchPx = with(density) { 48.dp.roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val cellPx = with(density) { 36.dp.roundToPx() }
    val sepPx = with(density) { 9.dp.roundToPx() }
    val itemCount = 3 + otherSlots.size
    val fullW = touchPx + 3 * cellPx +
        if (otherSlots.isEmpty()) 0 else sepPx + otherSlots.size * cellPx
    // One Animatable drives every open/close motion.
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    val press = remember { androidx.compose.animation.core.Animatable(0f) }
    val idle = remember { androidx.compose.animation.core.Animatable(0f) }
    val posX = remember { androidx.compose.animation.core.Animatable(0f) }
    val posY = remember { androidx.compose.animation.core.Animatable(0f) }
    val reloadSpin = remember {
        androidx.compose.animation.core.Animatable(0f)
    }
    var placed by remember { mutableStateOf(false) }
    var sideRight by remember {
        mutableStateOf(prefs.getFloat("fx_" + slot.id, prefs.getFloat("fx", 1f)) > 0.5f)
    }
    var lastTouch by remember { mutableStateOf(System.currentTimeMillis()) }
    var reloadToken by remember { mutableIntStateOf(0) }
    val springSpec = androidx.compose.animation.core.spring<Float>(
        dampingRatio = 0.75f, stiffness = 320f
    )
    fun wake() { lastTouch = System.currentTimeMillis() }
    val currentOpen by androidx.compose.runtime.rememberUpdatedState(menuOpen)
    val currentOpenChange by androidx.compose.runtime.rememberUpdatedState(onMenuOpenChange)
    LaunchedEffect(menuOpen, lastTouch) {
        scope.launch { idle.animateTo(0f, springSpec) }
        if (!menuOpen) {
            kotlinx.coroutines.delay(3000)
            idle.animateTo(1f, springSpec)
        }
    }
    LaunchedEffect(menuOpen) {
        p.animateTo(if (menuOpen) 1f else 0f, springSpec)
    }
    LaunchedEffect(containerW, containerH) {
        if (placed && menuOpen) onMenuOpenChange(false)
        if (containerW > 0 && containerH > 0 && !placed) {
            val fx = prefs.getFloat("fx_" + slot.id, prefs.getFloat("fx", 1f))
            val fy = prefs.getFloat("fy_" + slot.id, prefs.getFloat("fy", 0.45f))
            val maxX = (containerW - touchPx - marginPx)
                .coerceAtLeast(marginPx)
            val maxY = (containerH - touchPx - marginPx)
                .coerceAtLeast(marginPx)
            posX.snapTo(marginPx + fx * (maxX - marginPx))
            posY.snapTo(marginPx + fy * (maxY - marginPx))
            sideRight = fx > 0.5f
            placed = true
        } else if (placed && containerW > 0 && containerH > 0) {
            // Keyboard shrink/grow: reapply saved fractions so the
            // ball returns to its spot when the keyboard closes.
            val maxX = (containerW - touchPx - marginPx)
                .coerceAtLeast(marginPx)
            val maxY = (containerH - touchPx - marginPx)
                .coerceAtLeast(marginPx)
            val fx = prefs.getFloat("fx_" + slot.id, prefs.getFloat("fx", 1f))
            val fy = prefs.getFloat("fy_" + slot.id, prefs.getFloat("fy", 0.45f))
            posX.snapTo(marginPx + fx * (maxX - marginPx))
            posY.snapTo(marginPx + fy * (maxY - marginPx))
            sideRight = fx > 0.5f
        }
    }
    val (slotBg, slotFg) = avatarColors(slot.colorIndex)
    val initials = slotGlyph(slot)
    val spinAnim = remember {
        androidx.compose.animation.core.Animatable(0f)
    }
    LaunchedEffect(loading) {
        if (loading) {
            while (true) {
                spinAnim.snapTo(0f)
                spinAnim.animateTo(
                    360f,
                    tween(800, easing =
                        androidx.compose.animation.core.LinearEasing)
                )
            }
        }
    }
    Box(
        modifier = Modifier.fillMaxSize()
            .onSizeChanged { containerW = it.width; containerH = it.height }
    ) {
        if (menuOpen) {
            Box(
                modifier = Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onMenuOpenChange(false) }
            )
        }
        if (placed) {
            Box(
                modifier = Modifier
                    .offset {
                        val x = if (sideRight) {
                            posX.value - (fullW - touchPx)
                        } else posX.value
                        IntOffset(x.roundToInt(), posY.value.roundToInt())
                    }
                    .size(with(density) { fullW.toDp() }, 48.dp)
                    .graphicsLayer {
                        val pv = p.value.coerceIn(0f, 1f)
                        val s = 1f - 0.1f * press.value -
                            0.14f * idle.value * (1f - pv)
                        scaleX = s; scaleY = s
                        // Shrink toward the wall it sticks to, not center.
                        transformOrigin = androidx.compose.ui.graphics
                            .TransformOrigin(
                                if (sideRight) 1f else 0f, 0.5f
                            )
                        alpha = 1f - 0.45f * idle.value * (1f - pv)
                    }
            ) {
                // Capsule background, width from p in layout phase.
                Box(
                    modifier = Modifier
                        .align(
                            if (sideRight) Alignment.CenterEnd
                            else Alignment.CenterStart
                        )
                        .height(48.dp)
                        .layout { measurable, constraints ->
                            val w = (touchPx + (fullW - touchPx) *
                                p.value.coerceIn(0f, 1.15f)).roundToInt()
                                .coerceAtLeast(touchPx)
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = w, maxWidth = w)
                            )
                            layout(w, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        }
                        .graphicsLayer {
                            scaleY = 1f - minOf(
                                0.12f,
                                kotlin.math.abs(p.velocity) * 0.014f
                            )
                        }
                        .shadow(8.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                // Items, staggered from p. They are composed only while the
                // capsule is open or still animating: even invisible, a
                // clickable would swallow taps meant for the web page.
                val animating by remember {
                    androidx.compose.runtime.derivedStateOf { p.value > 0.001f }
                }
                val showItems = menuOpen || animating
                val labels = if (showItems) listOf("back", "reload", "home") else emptyList()
                labels.forEachIndexed { i, kind ->
                    CapsuleItem(
                        index = i, total = itemCount, p = p,
                        sideRight = sideRight, cellPx = cellPx,
                        touchPx = touchPx, enabled = menuOpen,
                        label = kind,
                        onClick = {
                            wake()
                            when (kind) {
                                "back" -> {
                                    onMenuOpenChange(false); onBack()
                                }
                                "reload" -> {
                                    onReload()
                                    val token = ++reloadToken
                                    scope.launch {
                                        reloadSpin.snapTo(0f)
                                        reloadSpin.animateTo(
                                            360f, tween(450)
                                        )
                                        if (token == reloadToken) {
                                            onMenuOpenChange(false)
                                        }
                                    }
                                }
                                else -> {
                                    onMenuOpenChange(false); onHome()
                                }
                            }
                        }
                    ) {
                        Canvas(modifier = Modifier.size(19.dp)
                            .graphicsLayer {
                                if (kind == "reload") {
                                    rotationZ = reloadSpin.value
                                }
                            }) {
                            val sw = 2.dp.toPx()
                            val c = slotFg
                            when (kind) {
                                "back" -> {
                                    drawLine(c, Offset(size.width * .8f, size.height / 2),
                                        Offset(size.width * .2f, size.height / 2), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * .45f, size.height * .2f),
                                        Offset(size.width * .2f, size.height / 2), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * .45f, size.height * .8f),
                                        Offset(size.width * .2f, size.height / 2), sw,
                                        cap = StrokeCap.Round)
                                }
                                "reload" -> {
                                    drawArc(c, 40f, 290f, false,
                                        topLeft = Offset(size.width * .15f, size.height * .15f),
                                        size = Size(size.width * .7f, size.height * .7f),
                                        style = Stroke(sw, cap = StrokeCap.Round))
                                    drawLine(c, Offset(size.width * .85f, size.height * .12f),
                                        Offset(size.width * .85f, size.height * .38f), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * .85f, size.height * .38f),
                                        Offset(size.width * .6f, size.height * .38f), sw,
                                        cap = StrokeCap.Round)
                                }
                                else -> {
                                    drawLine(c, Offset(size.width * .15f, size.height * .45f),
                                        Offset(size.width / 2, size.height * .15f), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width / 2, size.height * .15f),
                                        Offset(size.width * .85f, size.height * .45f), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * .28f, size.height * .38f),
                                        Offset(size.width * .28f, size.height * .85f), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * .72f, size.height * .38f),
                                        Offset(size.width * .72f, size.height * .85f), sw,
                                        cap = StrokeCap.Round)
                                    drawLine(c, Offset(size.width * .28f, size.height * .85f),
                                        Offset(size.width * .72f, size.height * .85f), sw,
                                        cap = StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
                if (showItems && otherSlots.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .offset {
                                val fromKnob = touchPx + 3 * cellPx + sepPx / 2
                                val x = if (sideRight) {
                                    fullW - fromKnob
                                } else fromKnob
                                IntOffset(x, with(density) { 13.dp.roundToPx() })
                            }
                            .size(1.dp, 22.dp)
                            .graphicsLayer { alpha = p.value.coerceIn(0f, 1f) }
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                    otherSlots.forEachIndexed { j, other ->
                        CapsuleItem(
                            index = 3 + j, total = itemCount, p = p,
                            sideRight = sideRight, cellPx = cellPx,
                            touchPx = touchPx, enabled = menuOpen,
                            extraPx = sepPx,
                            label = other.name,
                            onClick = {
                                wake(); onMenuOpenChange(false)
                                onOpenSlot(other)
                            }
                        ) {
                            SlotAvatar(other, size = 30.dp)
                        }
                    }
                }
                // Knob: 48dp touch, 42dp ball.
                Box(
                    modifier = Modifier
                        .align(
                            if (sideRight) Alignment.CenterEnd
                            else Alignment.CenterStart
                        )
                        .size(48.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                    onPress = {
                                        wake()
                                        scope.launch {
                                            press.animateTo(1f, springSpec)
                                        }
                                        tryAwaitRelease()
                                        scope.launch {
                                            press.animateTo(0f, springSpec)
                                        }
                                    },
                                    onTap = {
                                        wake(); reloadToken++
                                        if (!currentOpen) {
                                            haptic.performHapticFeedback(
                                                androidx.compose.ui.hapticfeedback
                                                    .HapticFeedbackType.LongPress
                                            )
                                        }
                                        currentOpenChange(!currentOpen)
                                    }
                                )
                        }
                        .pointerInput(containerW, containerH) {
                            var vx = 0f; var vy = 0f
                            var lastT = 0L
                            detectDragGestures(
                                onDragStart = {
                                    wake(); vx = 0f; vy = 0f
                                    lastT = System.currentTimeMillis()
                                    if (currentOpen) currentOpenChange(false)
                                },
                                onDragEnd = {
                                    val maxX = (containerW - touchPx - marginPx)
                                        .coerceAtLeast(marginPx)
                                    val maxY = (containerH - touchPx - marginPx)
                                        .coerceAtLeast(marginPx)
                                    val targetX = when {
                                        vx < -600f -> marginPx.toFloat()
                                        vx > 600f -> maxX.toFloat()
                                        posX.value + touchPx / 2 <
                                            containerW / 2 ->
                                            marginPx.toFloat()
                                        else -> maxX.toFloat()
                                    }
                                    sideRight = targetX > containerW / 2
                                    val targetY = posY.value.coerceIn(
                                        marginPx.toFloat(), maxY.toFloat()
                                    )
                                    val fx = if (maxX > marginPx) {
                                        (targetX - marginPx) / (maxX - marginPx)
                                    } else 1f
                                    val fy = if (maxY > marginPx) {
                                        (targetY - marginPx) / (maxY - marginPx)
                                    } else 0.45f
                                    prefs.edit()
                                        .putFloat("fx_" + slot.id, fx)
                                        .putFloat("fy_" + slot.id, fy)
                                        .apply()
                                    scope.launch {
                                        posX.animateTo(
                                            targetX, springSpec,
                                            initialVelocity = vx
                                        )
                                    }
                                    scope.launch {
                                        posY.animateTo(
                                            targetY, springSpec,
                                            initialVelocity = vy
                                        )
                                    }
                                    wake()
                                },
                                onDrag = { change, drag ->
                                    change.consume()
                                    val now = System.currentTimeMillis()
                                    val dt = (now - lastT).coerceAtLeast(1)
                                    vx = vx * 0.7f +
                                        drag.x / dt * 1000f * 0.3f
                                    vy = vy * 0.7f +
                                        drag.y / dt * 1000f * 0.3f
                                    lastT = now
                                    scope.launch(
                                        kotlinx.coroutines.Dispatchers
                                            .Main.immediate
                                    ) {
                                        posX.snapTo(posX.value + drag.x)
                                        posY.snapTo(posY.value + drag.y)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (loading) {
                        Canvas(modifier = Modifier.size(50.dp)) {
                            drawArc(
                                color = slotFg, startAngle = spinAnim.value,
                                sweepAngle = 100f, useCenter = false,
                                style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    Canvas(modifier = Modifier.size(42.dp)) {
                        val pv = p.value
                        val unit = size.minDimension / 72f
                        fun pt(v: Float) = (v - 18f) * unit
                        val r = (36f - 5f * pv) * unit
                        val center = Offset(size.width / 2, size.height / 2)
                        drawCircle(slotBg, r, center)
                        drawCircle(
                            brush = Brush.linearGradient(
                                listOf(Color(0xFF7C3AED), Color(0xFFDB2777))
                            ),
                            radius = r, center = center,
                            alpha = (1f - pv).coerceIn(0f, 1f)
                        )
                        drawCircle(
                            slotFg, r - 1.8f * unit, center,
                            style = Stroke(3.6f * unit)
                        )
                        // Hexagon around the M; it fades while the M folds into an X.
                        val hexagon = Path().apply {
                            moveTo(pt(54f), pt(29f))
                            lineTo(pt(75.7f), pt(41.5f))
                            lineTo(pt(75.7f), pt(66.5f))
                            lineTo(pt(54f), pt(79f))
                            lineTo(pt(32.3f), pt(66.5f))
                            lineTo(pt(32.3f), pt(41.5f))
                            close()
                        }
                        drawPath(
                            hexagon, slotFg,
                            alpha = (1f - pv).coerceIn(0f, 1f),
                            style = Stroke(3.6f * unit, join = StrokeJoin.Round)
                        )
                        // Four strokes of the M as x1, y1, x2, y2, then where
                        // each one ends up in the X (the middle two shrink away).
                        val strokes = listOf(
                            floatArrayOf(43f, 64f, 43f, 48f, 42f, 66f, 66f, 42f),
                            floatArrayOf(43f, 48f, 54f, 58f, 54f, 54f, 54f, 54f),
                            floatArrayOf(54f, 58f, 65f, 48f, 54f, 54f, 54f, 54f),
                            floatArrayOf(65f, 48f, 65f, 64f, 42f, 42f, 66f, 66f)
                        )
                        for (line in strokes) {
                            fun at(i: Int) = pt(line[i] + (line[i + 4] - line[i]) * pv)
                            drawLine(
                                color = slotFg,
                                start = Offset(at(0), at(1)),
                                end = Offset(at(2), at(3)),
                                strokeWidth = (5.6f + 1.4f * pv) * unit,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    // Initial badge on the outer bottom corner.
                    Box(
                        modifier = Modifier
                            .align(
                                if (sideRight) Alignment.BottomEnd
                                else Alignment.BottomStart
                            )
                            .offset(
                                x = if (sideRight) 2.dp else (-2).dp,
                                y = 2.dp
                            )
                            .graphicsLayer {
                                alpha = (1f - p.value).coerceIn(0f, 1f)
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(slotBg)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials, color = slotFg,
                            fontSize = 9.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun androidx.compose.foundation.layout.BoxScope.CapsuleItem(
    index: Int,
    total: Int,
    p: androidx.compose.animation.core.Animatable<Float, *>,
    sideRight: Boolean,
    cellPx: Int,
    touchPx: Int,
    enabled: Boolean,
    extraPx: Int = 0,
    label: String = "",
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        modifier = Modifier
            .align(
                if (sideRight) Alignment.CenterEnd
                else Alignment.CenterStart
            )
            .offset {
                val fromKnob = touchPx + index * cellPx + extraPx
                val dir = if (sideRight) 1 else -1
                val gap = 0.45f / maxOf(1, total - 1)
                val raw = ((p.value - 0.15f - index * gap) / 0.4f)
                    .coerceIn(0f, 1f)
                val q = raw * raw * (3f - 2f * raw)
                val shift = dir * with(density) { 18.dp.roundToPx() } *
                    (1f - q)
                IntOffset(
                    (if (sideRight) -fromKnob else fromKnob) +
                        shift.roundToInt(),
                    0
                )
            }
            .size(36.dp)
            .graphicsLayer {
                val gap = 0.45f / maxOf(1, total - 1)
                val raw = ((p.value - 0.15f - index * gap) / 0.4f)
                    .coerceIn(0f, 1f)
                val q = raw * raw * (3f - 2f * raw)
                alpha = q
                scaleX = 0.4f + 0.6f * q
                scaleY = 0.4f + 0.6f * q
            }
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

