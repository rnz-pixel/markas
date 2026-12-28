package com.markas.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** The app mark: a hexagon "base" around an M, on the theme gradient. */
@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier) {
    val gradient = LocalMarkasAccent.current.gradient
    Canvas(modifier.size(size)) {
        // Same 108-unit grid as the launcher icon, cropped to its visible 72.
        val unit = this.size.minDimension / 72f
        fun at(x: Float, y: Float) = Offset((x - 18f) * unit, (y - 18f) * unit)
        fun path(points: List<Offset>) = Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
        }
        drawRoundRect(gradient, cornerRadius = CornerRadius(20f * unit))
        val hexagon = path(
            listOf(
                at(54f, 23f), at(80.8f, 38.5f), at(80.8f, 69.5f),
                at(54f, 85f), at(27.2f, 69.5f), at(27.2f, 38.5f)
            )
        ).apply { close() }
        drawPath(hexagon, Color.White, style = Stroke(4.6f * unit, join = StrokeJoin.Round))
        val letter = path(
            listOf(
                at(40.6f, 66.6f), at(40.6f, 46.5f), at(54f, 59f),
                at(67.4f, 46.5f), at(67.4f, 66.6f)
            )
        )
        drawPath(
            letter, Color.White,
            style = Stroke(7.1f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/*
 * "MARKAS" as geometric strokes, so it looks the same on every phone. Each
 * glyph is 100 units high; a stroke starts with a point, then each entry is a
 * line (x, y) or a cubic curve (six numbers).
 */
private class Glyph(val width: Float, vararg val strokes: List<FloatArray>)

private fun xy(vararg v: Float) = v

private val GlyphM = Glyph(
    90f,
    listOf(xy(0f, 100f), xy(0f, 0f), xy(45f, 58f), xy(90f, 0f), xy(90f, 100f))
)
private val GlyphA = Glyph(80f, listOf(xy(0f, 100f), xy(40f, 0f), xy(80f, 100f)))
private val GlyphR = Glyph(
    68f,
    listOf(
        xy(0f, 100f), xy(0f, 0f), xy(40f, 0f),
        xy(74f, 0f, 74f, 54f, 40f, 54f), xy(0f, 54f)
    ),
    listOf(xy(32f, 54f), xy(68f, 100f))
)
private val GlyphK = Glyph(
    68f,
    listOf(xy(0f, 0f), xy(0f, 100f)),
    listOf(xy(66f, 0f), xy(2f, 58f)),
    listOf(xy(25f, 39f), xy(68f, 100f))
)
private val GlyphS = Glyph(
    64f,
    listOf(
        xy(60f, 13f),
        xy(46f, -5f, 4f, -4f, 4f, 24f),
        xy(4f, 52f, 62f, 46f, 62f, 76f),
        xy(62f, 105f, 16f, 106f, 0f, 89f)
    )
)

private val Letters = listOf(GlyphM, GlyphA, GlyphR, GlyphK, GlyphA, GlyphS)
private const val WEIGHT = 22f
private const val GAP = 34f
private const val SLANT = 0.21f // about 12 degrees

@Composable
fun BrandWordmark(height: Dp, modifier: Modifier = Modifier) {
    val colors = LocalMarkasAccent.current.title
    val unitsWide = Letters.sumOf { it.width.toDouble() }.toFloat() +
        GAP * (Letters.size - 1) + 100f * SLANT + WEIGHT
    Canvas(
        modifier
            .size(height * (unitsWide / 100f), height * ((100f + WEIGHT) / 100f))
            .semantics { contentDescription = "MARKAS" }
    ) {
        val k = size.height / (100f + WEIGHT)
        val brush = Brush.horizontalGradient(colors)
        val style = Stroke(WEIGHT * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        var left = WEIGHT / 2
        for (glyph in Letters) {
            fun px(x: Float, y: Float) = (left + x + (100f - y) * SLANT) * k
            fun py(y: Float) = (y + WEIGHT / 2) * k
            val path = Path()
            for (stroke in glyph.strokes) {
                stroke.forEachIndexed { i, v ->
                    when {
                        i == 0 -> path.moveTo(px(v[0], v[1]), py(v[1]))
                        v.size == 2 -> path.lineTo(px(v[0], v[1]), py(v[1]))
                        else -> path.cubicTo(
                            px(v[0], v[1]), py(v[1]),
                            px(v[2], v[3]), py(v[3]),
                            px(v[4], v[5]), py(v[5])
                        )
                    }
                }
            }
            drawPath(path, brush, style = style)
            left += glyph.width + GAP
        }
    }
}
