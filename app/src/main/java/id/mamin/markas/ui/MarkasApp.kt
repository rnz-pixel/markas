package id.mamin.markas.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.mamin.markas.data.AppSettings
import id.mamin.markas.data.BroadcastDraft
import id.mamin.markas.data.DraftStatus
import id.mamin.markas.data.MarkasStore
import id.mamin.markas.data.Slot
import id.mamin.markas.data.WebProfiles
import java.util.UUID
import kotlinx.coroutines.launch

private enum class Tab { ACCOUNTS, BROADCAST, MONITOR, SESSIONS, SETTINGS }

@Composable
fun MarkasApp(store: MarkasStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val slots by store.slots.collectAsState(initial = emptyList())
    val drafts by store.drafts.collectAsState(initial = emptyList())
    val settings by store.settings.collectAsState(initial = AppSettings())
    val strings = stringsFor(settings.language)

    val darkTheme = when (settings.theme) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    var tabOrdinal by rememberSaveable { mutableStateOf(Tab.ACCOUNTS.ordinal) }
    val tab = Tab.entries[tabOrdinal]
    var openSlotId by rememberSaveable { mutableStateOf<String?>(null) }
    val workingIds = remember { mutableStateListOf<String>() }
    val webViewCache = remember { mutableMapOf<String, WebView>() }

    fun updateSlots(transform: (List<Slot>) -> List<Slot>) {
        val updated = transform(slots)
        scope.launch { store.saveSlots(updated) }
    }

    fun updateDrafts(transform: (List<BroadcastDraft>) -> List<BroadcastDraft>) {
        val updated = transform(drafts)
        scope.launch { store.saveDrafts(updated) }
    }

    fun destroyCachedWebView(slotId: String) {
        webViewCache.remove(slotId)?.let { webView ->
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
    }

    fun openSlot(slot: Slot) {
        updateSlots { list ->
            list.map {
                if (it.id == slot.id) {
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
        openSlotId = slot.id
    }

    MarkasTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            // Container morph between the tab UI and a slot's WebView screen.
            AnimatedContent(
                targetState = openSlotId,
                transitionSpec = {
                    if (targetState != null) {
                        // Opening a slot: rise + scale morph in, fade out behind.
                        (slideInVertically(MarkasMotion.snappyOffset) { it / 8 } +
                            fadeIn(MarkasMotion.fade) +
                            scaleIn(MarkasMotion.morph, initialScale = 0.97f))
                            .togetherWith(fadeOut(MarkasMotion.fadeFast))
                    } else {
                        // Closing: settle back down into the list.
                        fadeIn(MarkasMotion.fade).togetherWith(
                            slideOutVertically(MarkasMotion.snappyOffset) { it / 8 } +
                                fadeOut(MarkasMotion.fadeFast) +
                                scaleOut(MarkasMotion.morph, targetScale = 0.97f)
                        )
                    }
                },
                label = "slotContainerMorph"
            ) { currentOpenSlotId ->
                val openSlot = slots.firstOrNull { it.id == currentOpenSlotId }
                if (openSlot != null) {
                    WebViewScreen(
                        slot = openSlot,
                        strings = strings,
                        keepAlive = settings.keepAlive,
                        webViewCache = webViewCache,
                        onWorkingChange = { working ->
                            if (working) {
                                if (openSlot.id !in workingIds) workingIds.add(openSlot.id)
                            } else {
                                workingIds.remove(openSlot.id)
                            }
                        },
                        onExit = { durationMs ->
                            updateSlots { list ->
                                list.map {
                                    if (it.id == openSlot.id) {
                                        it.copy(
                                            totalDurationMs = it.totalDurationMs + durationMs
                                        )
                                    } else {
                                        it
                                    }
                                }
                            }
                            openSlotId = null
                        }
                    )
                } else {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            MarkasBottomBar(
                                tab = tab,
                                strings = strings,
                                onTabChange = { tabOrdinal = it.ordinal }
                            )
                        }
                    ) { padding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                        ) {
                            // Language switch crossfades the whole content.
                            Crossfade(
                                targetState = settings.language,
                                animationSpec = MarkasMotion.fade,
                                label = "languageCrossfade"
                            ) { language ->
                                val s = stringsFor(language)
                                // Direction-aware tab transition.
                                AnimatedContent(
                                    targetState = tab,
                                    transitionSpec = {
                                        val forward = targetState.ordinal > initialState.ordinal
                                        val direction = if (forward) 1 else -1
                                        (slideInHorizontally(MarkasMotion.snappyOffset) {
                                            direction * it / 5
                                        } + fadeIn(MarkasMotion.fade)).togetherWith(
                                            slideOutHorizontally(MarkasMotion.snappyOffset) {
                                                -direction * it / 5
                                            } + fadeOut(MarkasMotion.fadeFast)
                                        )
                                    },
                                    label = "tabTransition"
                                ) { currentTab ->
                                    when (currentTab) {
                                        Tab.ACCOUNTS -> AccountsScreen(
                                            slots = slots,
                                            workingIds = workingIds.toSet(),
                                            strings = s,
                                            language = language,
                                            onOpenSlot = { openSlot(it) },
                                            onAddSlot = { name ->
                                                updateSlots { list ->
                                                    list + Slot(
                                                        id = UUID.randomUUID().toString(),
                                                        name = name,
                                                        colorIndex = list.size,
                                                        createdAt = System.currentTimeMillis()
                                                    )
                                                }
                                            },
                                            onRenameSlot = { slot, name ->
                                                updateSlots { list ->
                                                    list.map {
                                                        if (it.id == slot.id) {
                                                            it.copy(name = name)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            },
                                            onDeleteSlot = { slot ->
                                                destroyCachedWebView(slot.id)
                                                WebProfiles.clearSlot(slot.id)
                                                workingIds.remove(slot.id)
                                                updateSlots { list ->
                                                    list.filter { it.id != slot.id }
                                                }
                                                updateDrafts { list ->
                                                    list.filter { it.slotId != slot.id }
                                                }
                                            }
                                        )

                                        Tab.BROADCAST -> BroadcastScreen(
                                            slots = slots,
                                            drafts = drafts,
                                            strings = s,
                                            onCreateDrafts = { message, slotIds ->
                                                val now = System.currentTimeMillis()
                                                updateDrafts { list ->
                                                    list + slotIds.map { slotId ->
                                                        BroadcastDraft(
                                                            id = UUID.randomUUID().toString(),
                                                            slotId = slotId,
                                                            message = message,
                                                            createdAt = now
                                                        )
                                                    }
                                                }
                                            },
                                            onOpenDraft = { draft ->
                                                val slot = slots.firstOrNull {
                                                    it.id == draft.slotId
                                                }
                                                if (slot != null) {
                                                    val clipboard = context.getSystemService(
                                                        Context.CLIPBOARD_SERVICE
                                                    ) as ClipboardManager
                                                    clipboard.setPrimaryClip(
                                                        ClipData.newPlainText(
                                                            "markas-broadcast",
                                                            draft.message
                                                        )
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        s.copiedToast,
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    updateDrafts { list ->
                                                        list.map {
                                                            if (it.id == draft.id) {
                                                                it.copy(
                                                                    status = DraftStatus.OPENED
                                                                )
                                                            } else {
                                                                it
                                                            }
                                                        }
                                                    }
                                                    openSlot(slot)
                                                }
                                            },
                                            onMarkDone = { draft ->
                                                updateDrafts { list ->
                                                    list.map {
                                                        if (it.id == draft.id) {
                                                            it.copy(status = DraftStatus.DONE)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            },
                                            onDeleteDraft = { draft ->
                                                updateDrafts { list ->
                                                    list.filter { it.id != draft.id }
                                                }
                                            }
                                        )

                                        Tab.MONITOR -> MonitorScreen(
                                            slots = slots,
                                            workingIds = workingIds.toSet(),
                                            strings = s,
                                            language = language
                                        )

                                        Tab.SESSIONS -> SessionsScreen(
                                            slots = slots,
                                            workingIds = workingIds.toSet(),
                                            strings = s,
                                            language = language,
                                            keepAlive = settings.keepAlive,
                                            onKeepAliveChange = { keepAlive ->
                                                scope.launch {
                                                    store.saveSettings(
                                                        settings.copy(keepAlive = keepAlive)
                                                    )
                                                }
                                            },
                                            onOpenSlot = { openSlot(it) },
                                            onCloseSession = { slot ->
                                                destroyCachedWebView(slot.id)
                                                WebProfiles.clearSlot(slot.id)
                                                workingIds.remove(slot.id)
                                                updateSlots { list ->
                                                    list.map {
                                                        if (it.id == slot.id) {
                                                            it.copy(sessionActive = false)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            }
                                        )

                                        Tab.SETTINGS -> SettingsScreen(
                                            settings = settings,
                                            strings = s,
                                            onSettingsChange = { updated ->
                                                scope.launch { store.saveSettings(updated) }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bottom bar with one morphing pill that slides and settles between tabs.
 * The pill is a single element that travels, not five that blink.
 */
@Composable
private fun MarkasBottomBar(
    tab: Tab,
    strings: Strings,
    onTabChange: (Tab) -> Unit
) {
    val tabs = listOf(
        Tab.ACCOUNTS to strings.tabAccounts,
        Tab.BROADCAST to strings.tabBroadcast,
        Tab.MONITOR to strings.tabMonitor,
        Tab.SESSIONS to strings.tabSessions,
        Tab.SETTINGS to strings.tabSettings
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val itemWidth = maxWidth / tabs.size
            val pillOffset by animateDpAsState(
                targetValue = itemWidth * tab.ordinal,
                animationSpec = MarkasMotion.snappyDp,
                label = "navPillOffset"
            )
            // Traveling pill indicator.
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(itemWidth)
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                for ((itemTab, label) in tabs) {
                    val selected = itemTab == tab
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.15f else 1f,
                        animationSpec = MarkasMotion.pop,
                        label = "navIconScale"
                    )
                    Column(
                        modifier = Modifier
                            .width(itemWidth)
                            .height(52.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .clickable { onTabChange(itemTab) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(26.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label.first().toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
