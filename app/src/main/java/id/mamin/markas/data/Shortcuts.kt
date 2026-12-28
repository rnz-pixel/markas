package com.markas.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.markas.app.ui.avatarGradient
import com.markas.app.ui.slotGlyph

/** Long-press the app icon to jump into one of the most recent accounts. */
object Shortcuts {
    const val EXTRA_FROM_SHORTCUT = "from_shortcut"
    private const val MAX = 4
    private const val ICON_PX = 216

    /** What a shortcut shows; publish again only when this changes. */
    fun key(slots: List<Slot>): List<List<Any>> =
        recent(slots).map { listOf(it.id, it.name, it.icon, it.colorIndex) }

    fun publish(context: Context, slots: List<Slot>) {
        val max = minOf(MAX, ShortcutManagerCompat.getMaxShortcutCountPerActivity(context))
        val shortcuts = recent(slots).take(max).mapIndexed { rank, slot ->
            val open = Intent(Intent.ACTION_VIEW, Uri.parse("markas://slot/${slot.id}")).apply {
                setClassName(context, "com.markas.app.SlotActivity")
                putExtra("slot_id", slot.id)
                putExtra(EXTRA_FROM_SHORTCUT, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ShortcutInfoCompat.Builder(context, "slot-${slot.id}")
                .setShortLabel(slot.name.ifBlank { "Muse" })
                .setIcon(IconCompat.createWithAdaptiveBitmap(icon(slot)))
                .setIntent(open)
                .setRank(rank)
                .build()
        }
        // Some launchers throw instead of ignoring shortcuts.
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }

    private fun recent(slots: List<Slot>) =
        slots.sortedByDescending { it.lastOpenedAt }.take(MAX)

    private fun icon(slot: Slot): Bitmap {
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val size = ICON_PX.toFloat()
        val gradient = avatarGradient(slot.colorIndex)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, size, size,
            gradient.first().toArgb(), gradient.last().toArgb(), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, size, size, paint)
        paint.shader = null
        paint.color = android.graphics.Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * 0.34f
        paint.isFakeBoldText = true
        // Centered on the text's own middle, inside the adaptive safe zone.
        val baseline = size / 2 - (paint.ascent() + paint.descent()) / 2
        canvas.drawText(slotGlyph(slot), size / 2, baseline, paint)
        return bitmap
    }
}
