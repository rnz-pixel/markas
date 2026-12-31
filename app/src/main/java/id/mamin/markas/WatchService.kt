package com.markas.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebView
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.markas.app.data.Alerts
import com.markas.app.ui.WarmSlots
import com.markas.app.ui.stringsFor
import java.lang.ref.WeakReference

/**
 * Keeps the app alive after you leave a busy account window and says when the
 * page settles. muse.ai gives no "finished" signal, so this is an estimate: a
 * Stop button or changing content means busy, and a quiet spell after that
 * means done. It only looks at the page; nothing is clicked or sent.
 */
class WatchService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            watches.keys.toList().forEach { inspect(it) }
            if (watches.isEmpty()) stopSelf() else handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val strings = stringsFor(watches.values.firstOrNull()?.language ?: "id")
        ServiceCompat.startForeground(
            this,
            Alerts.WATCH_ID,
            Alerts.watching(this, strings.alert, watches.values.joinToString { it.name }),
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun inspect(slotId: String) {
        val watch = watches[slotId] ?: return
        val webView = watch.webView.get()
        val elapsed = SystemClock.elapsedRealtime() - watch.since
        // Stop when the page is gone, was idle all along, or runs very long.
        if (webView == null || SlotActivity.webViewCache[slotId] !== webView ||
            elapsed > MAX_MS || (!watch.sawBusy && elapsed > IDLE_MS)
        ) {
            watches.remove(slotId)
            WarmSlots.setBusy(slotId, false)
            return
        }
        webView.evaluateJavascript(QUIET_SCRIPT) { result ->
            val quiet = result?.toLongOrNull()
            if (quiet == null || watches[slotId] !== watch) return@evaluateJavascript
            if (quiet in 0 until BUSY_MS) {
                watch.sawBusy = true
            } else if (watch.sawBusy && quiet >= DONE_MS) {
                watches.remove(slotId)
                WarmSlots.setBusy(slotId, false)
                Alerts.done(this, slotId, watch.name, stringsFor(watch.language).alert)
                return@evaluateJavascript
            }
            // Still working: the warm limit must not close this account.
            if (watch.sawBusy) WarmSlots.setBusy(slotId, true)
        }
    }

    companion object {
        private const val TICK_MS = 3_000L
        private const val BUSY_MS = 4_000L
        private const val DONE_MS = 20_000L

        // Below the 10 s Android waits before showing a service notification,
        // so leaving an idle page shows nothing at all.
        private const val IDLE_MS = 8_000L
        private const val MAX_MS = 20 * 60_000L

        private class Watch(
            val name: String,
            val language: String,
            val webView: WeakReference<WebView>
        ) {
            val since = SystemClock.elapsedRealtime()
            var sawBusy = false
        }

        private val watches = mutableMapOf<String, Watch>()

        /** Milliseconds since the page last changed, 0 while a Stop button shows. */
        private const val QUIET_SCRIPT = """
(function () {
  var w = window.__markas || (window.__markas = { t: 0 });
  if (!w.o && document.body) {
    w.o = new MutationObserver(function () { w.t = Date.now(); });
    w.o.observe(document.body, { subtree: true, childList: true, characterData: true });
  }
  var stop = document.querySelector('button[aria-label*="Stop" i]');
  if (stop && stop.getClientRects().length) return 0;
  return w.t ? Date.now() - w.t : -1;
})()
"""

        fun watch(
            context: Context,
            slotId: String,
            name: String,
            language: String,
            webView: WebView
        ) {
            watches[slotId] = Watch(name, language, WeakReference(webView))
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, WatchService::class.java)
                )
            } catch (e: IllegalStateException) {
                // Android refused a background start: no alert this time.
                watches.remove(slotId)
            }
        }

        fun unwatch(slotId: String) {
            watches.remove(slotId)
        }
    }
}
