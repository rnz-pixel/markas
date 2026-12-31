package com.markas.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.markas.app.data.AppSettings
import com.markas.app.data.MarkasStore
import com.markas.app.data.ResetReminder
import com.markas.app.data.Shortcuts
import com.markas.app.ui.MarkasBackground
import com.markas.app.ui.MarkasTheme
import com.markas.app.ui.WebViewScreen
import com.markas.app.ui.stringsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * One slot in its own Android task, like a separate app window in Recents.
 * The WebView (and its isolated profile) lives here, not in a browser tab,
 * so the AI chat stays inside Markas while each slot is its own task.
 */
class SlotActivity : ComponentActivity() {

    // What the "finished" alert needs once this window is no longer visible.
    private var watchName = ""
    private var watchLanguage = "id"

    override fun onStart() {
        super.onStart()
        WatchService.unwatch(intent.getStringExtra(EXTRA_SLOT_ID).orEmpty())
    }

    override fun onStop() {
        super.onStop()
        val slotId = intent.getStringExtra(EXTRA_SLOT_ID).orEmpty()
        val webView = webViewCache[slotId] ?: return
        // Also after Back: the page stays alive unless keep-alive is off, and
        // the service drops it when the WebView is gone.
        if (!isChangingConfigurations && watchName.isNotEmpty()) {
            WatchService.watch(applicationContext, slotId, watchName, watchLanguage, webView)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val slotId = intent.getStringExtra(EXTRA_SLOT_ID).orEmpty()
        val store = MarkasStore(applicationContext)
        // A home screen shortcut skips the list, so count the open here.
        if (savedInstanceState == null &&
            intent.getBooleanExtra(Shortcuts.EXTRA_FROM_SHORTCUT, false)
        ) {
            CoroutineScope(Dispatchers.IO).launch {
                store.updateSlots { current ->
                    current.map {
                        if (it.id == slotId) {
                            it.copy(
                                lastOpenedAt = System.currentTimeMillis(),
                                openCount = it.openCount + 1,
                                sessionActive = true
                            )
                        } else {
                            it
                        }
                    }
                }
            }
        }
        setContent {
            val slots by store.slots.collectAsState(initial = emptyList())
            val loadedSettings by store.settings.collectAsState(initial = null)
            val settings = loadedSettings ?: AppSettings()
            // Theme changes animate only after the saved theme has been applied.
            var themeSettled by remember { mutableStateOf(false) }
            LaunchedEffect(loadedSettings != null) {
                if (loadedSettings != null) themeSettled = true
            }
            val slot = slots.firstOrNull { it.id == slotId }
            androidx.compose.runtime.SideEffect {
                watchName = slot?.name.orEmpty()
                watchLanguage = settings.language
            }
            val darkTheme = when (settings.theme) {
                "light" -> false
                "system" -> androidx.compose.foundation.isSystemInDarkTheme()
                else -> true
            }
            MarkasTheme(
                darkTheme = darkTheme,
                theme = settings.wallpaper,
                animate = themeSettled
            ) {
                MarkasBackground(
                    modifier = Modifier.fillMaxSize(),
                    wallpaper = settings.wallpaper
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                    ) {
                    if (slot != null) {
                        WebViewScreen(
                            slot = slot,
                            strings = stringsFor(settings.language),
                            keepAlive = settings.keepAlive,
                            globalProxy = settings.globalProxy,
                            // Until the saved value loads, evict nothing.
                            warmWebViews = loadedSettings?.warmWebViews ?: 0,
                            webViewCache = webViewCache,
                            onWorkingChange = { working ->
                                com.markas.app.ui.WorkingSlots
                                    .set(slot.id, working)
                            },
                            otherSlots = slots
                                .filter { it.id != slot.id }
                                .sortedByDescending { it.lastOpenedAt }
                                .take(3)
                                .sortedBy { it.name.lowercase() },
                            onOpenSlot = { other ->
                                CoroutineScope(Dispatchers.IO).launch {
                                    store.updateSlots { current ->
                                        current.map {
                                            if (it.id == other.id) {
                                                it.copy(
                                                    lastOpenedAt =
                                                        System.currentTimeMillis(),
                                                    openCount =
                                                        it.openCount + 1,
                                                    sessionActive = true
                                                )
                                            } else {
                                                it
                                            }
                                        }
                                    }
                                }
                                launch(this@SlotActivity, other.id, other.name)
                            },
                            onLeaveSlot = { durationMs ->
                                CoroutineScope(Dispatchers.IO).launch {
                                    store.updateSlots { current ->
                                        current.map {
                                            if (it.id == slot.id) {
                                                it.copy(
                                                    totalDurationMs =
                                                        it.totalDurationMs +
                                                            durationMs
                                                )
                                            } else {
                                                it
                                            }
                                        }
                                    }
                                }
                            },
                            onUsage = { percent, reset ->
                                val now = System.currentTimeMillis()
                                val stale = now - slot.usageCheckedAt > 60_000L
                                if (stale || percent != slot.usagePercent ||
                                    reset != slot.usageReset
                                ) {
                                    ResetReminder.schedule(applicationContext, reset, now)
                                    CoroutineScope(Dispatchers.IO).launch {
                                        store.updateSlots { current ->
                                            current.map {
                                                if (it.id == slot.id) {
                                                    it.copy(
                                                        usagePercent = percent,
                                                        usageReset = reset,
                                                        usageCheckedAt = now
                                                    )
                                                } else {
                                                    it
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            onExit = { durationMs ->
                                CoroutineScope(Dispatchers.IO).launch {
                                    store.updateSlots { current ->
                                        current.map {
                                            if (it.id == slot.id) {
                                                it.copy(
                                                    totalDurationMs =
                                                        it.totalDurationMs + durationMs
                                                )
                                            } else {
                                                it
                                            }
                                        }
                                    }
                                }
                                com.markas.app.ui.WorkingSlots
                                    .clear(slot.id)
                                finish()
                            }
                        )
                    } else {
                        // Slot was deleted while its Recents window
                        // lived on: explain instead of a blank screen.
                        // Grace period first, slots load async.
                        var gone by androidx.compose.runtime.remember {
                            androidx.compose.runtime.mutableStateOf(false)
                        }
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            kotlinx.coroutines.delay(900)
                            gone = true
                        }
                        Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = androidx.compose.ui
                                .Alignment.Center
                        ) {
                            if (gone) {
                                androidx.compose.foundation.layout.Column(
                                    horizontalAlignment =
                                        androidx.compose.ui.Alignment
                                            .CenterHorizontally
                                ) {
                                    androidx.compose.material3.Text(
                                        "Slot ini sudah tidak ada"
                                    )
                                    androidx.compose.material3.Button(
                                        onClick = { finishAndRemoveTask() },
                                        modifier = Modifier.padding(top = 16.dp)
                                    ) {
                                        androidx.compose.material3.Text(
                                            "Tutup"
                                        )
                                    }
                                }
                            } else {
                                androidx.compose.material3
                                    .CircularProgressIndicator()
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_SLOT_ID = "slot_id"

        /** Warm WebViews shared across slot tasks in this process. */
        val webViewCache = LinkedHashMap<String, WebView>()

        fun launch(context: Context, slotId: String, slotName: String) {
            val intent = Intent(context, SlotActivity::class.java).apply {
                // Unique data URI per slot: one Recents task per slot,
                // reopening the same slot reuses its existing task.
                data = android.net.Uri.parse("markas://slot/$slotId")
                putExtra(EXTRA_SLOT_ID, slotId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
            }
            context.startActivity(intent)
        }
    }
}
