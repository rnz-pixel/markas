package com.markas.app.ui

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.WebView

/**
 * Which warm account views to let go of. The one being used and any whose Muse
 * task still looks busy are never picked; the rest go oldest first.
 * Main thread only.
 */
object WarmSlots {
    /** A busy mark lapses by itself, so a missed "done" cannot pin a view. */
    private const val BUSY_TTL_MS = 60_000L
    private const val RELIEF_GAP_MS = 30_000L

    private val busyUntil = mutableMapOf<String, Long>()
    private var lastRelief = -RELIEF_GAP_MS

    fun setBusy(slotId: String, busy: Boolean) {
        if (busy) {
            busyUntil[slotId] = SystemClock.elapsedRealtime() + BUSY_TTL_MS
        } else {
            busyUntil.remove(slotId)
        }
    }

    private fun isBusy(slotId: String): Boolean =
        (busyUntil[slotId] ?: 0L) > SystemClock.elapsedRealtime()

    /**
     * Ids to drop so at most [limit] stay (0 = no limit). [ids] is least
     * recently used first; kept ones are skipped even if that leaves more.
     */
    fun pick(ids: List<String>, limit: Int, keep: (String) -> Boolean): List<String> {
        if (limit <= 0 || ids.size <= limit) return emptyList()
        return ids.filterNot(keep).take(ids.size - limit)
    }

    /** Applies the warm limit from Settings. [cache] keeps use order. */
    fun trim(cache: MutableMap<String, WebView>, limit: Int, current: String?) {
        pick(cache.keys.toList(), limit) { it == current || isBusy(it) }
            .forEach { release(cache, it) }
    }

    /**
     * When Android says memory is low, lets go of the longest idle account that
     * is not on screen, at most one per half minute.
     */
    fun relieve(context: Context, cache: MutableMap<String, WebView>, current: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRelief < RELIEF_GAP_MS) return
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE)
            as? ActivityManager ?: return
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        if (!info.lowMemory) return
        val idle = cache.keys.firstOrNull {
            it != current && !isBusy(it) && cache[it]?.isShown != true
        } ?: return
        lastRelief = now
        release(cache, idle)
    }

    private fun release(cache: MutableMap<String, WebView>, slotId: String) {
        cache.remove(slotId)?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        SlotWebViewGenerations.bump(slotId)
    }
}
