package com.markas.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.markas.app.data.AppSettings
import com.markas.app.data.BroadcastDraft
import com.markas.app.data.DraftStatus
import com.markas.app.data.MarkasStore
import com.markas.app.data.Slot
import com.markas.app.data.TeamRepository
import com.markas.app.data.WebProfiles
import com.markas.app.data.inOrderOf
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChangedBy
import com.markas.app.data.Shortcuts

private enum class Tab { ACCOUNTS, MONITOR, SESSIONS, SETTINGS }

/** Full-screen destinations opened from the Accounts header pills. */
private enum class Overlay { NONE, BROADCAST, TEAM }

@Composable
fun MarkasApp(store: MarkasStore) {
    val context = LocalContext.current
    val notifLauncher = androidx.activity.compose
        .rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts
                .RequestPermission()
        ) { }
    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(
                android.Manifest.permission.POST_NOTIFICATIONS
            )
        }
    }
    val scope = rememberCoroutineScope()

    val slots by store.slots.collectAsState(initial = emptyList())
    val drafts by store.drafts.collectAsState(initial = emptyList())
    val loadedSettings by store.settings.collectAsState(initial = null)
    val settings = loadedSettings ?: AppSettings()
    // Theme changes animate only after the saved theme has been applied.
    var themeSettled by remember { mutableStateOf(false) }
    LaunchedEffect(loadedSettings != null) {
        if (loadedSettings != null) themeSettled = true
    }
    // Home screen shortcuts follow the most recently opened accounts.
    LaunchedEffect(Unit) {
        store.slots
            .distinctUntilChangedBy { Shortcuts.key(it) }
            .collect { Shortcuts.publish(context, it) }
    }
    val strings = stringsFor(settings.language)

    val darkTheme = when (settings.theme) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    var tabOrdinal by rememberSaveable { mutableStateOf(Tab.ACCOUNTS.ordinal) }
    val tab = Tab.entries[tabOrdinal.coerceIn(0, Tab.entries.lastIndex)]
    // Swipeable tab pages: the pager is the source of truth while swiping,
    // the bottom bar animates it on tap, and both stay in sync.
    val pagerState = rememberPagerState(
        initialPage = tabOrdinal.coerceIn(0, Tab.entries.lastIndex)
    ) { Tab.entries.size }
    LaunchedEffect(pagerState.currentPage) {
        tabOrdinal = pagerState.currentPage
    }
    var overlayOrdinal by rememberSaveable { mutableStateOf(Overlay.NONE.ordinal) }
    val overlay = Overlay.entries[overlayOrdinal]

    // Hardware back closes the overlay instead of leaving the app.
    // Deeper handlers (team chat/detail) are registered later and win.
    androidx.activity.compose.BackHandler(
        enabled = overlay != Overlay.NONE
    ) {
        overlayOrdinal = Overlay.NONE.ordinal
    }
    var openSlotId by rememberSaveable { mutableStateOf<String?>(null) }
    val teamRepository = remember(store) { TeamRepository(store) }
    val workingIds = WorkingSlots.ids
    // Insertion-ordered so the oldest keep-alive WebView can be evicted.
    val webViewCache = remember { LinkedHashMap<String, WebView>() }

    fun updateSlots(transform: (List<Slot>) -> List<Slot>) {
        scope.launch { store.updateSlots(transform) }
    }

    fun updateDrafts(transform: (List<BroadcastDraft>) -> List<BroadcastDraft>) {
        val updated = transform(drafts)
        scope.launch { store.saveDrafts(updated) }
    }

    fun destroyCachedWebView(slotId: String) {
        // The live WebView lives in SlotActivity's cache, not this one.
        com.markas.app.SlotActivity.webViewCache.remove(slotId)?.let { webView ->
            webView.clearCache(true)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        webViewCache.remove(slotId)?.let { webView ->
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        // Close the slot's Recents task so it cannot reopen logged in.
        try {
            val manager = context.getSystemService(
                android.app.ActivityManager::class.java
            )
            manager?.appTasks?.forEach { task ->
                val data = task.taskInfo.baseIntent.data?.toString()
                if (data == "markas://slot/$slotId") {
                    task.finishAndRemoveTask()
                }
            }
        } catch (e: Exception) {
            // Task cleanup is best-effort; data clearing already ran.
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
        com.markas.app.SlotActivity.launch(context, slot.id, slot.name)
    }

    fun closeSession(slot: Slot) {
        destroyCachedWebView(slot.id)
        WebProfiles.clearSlot(slot.id)
        workingIds.remove(slot.id)
        updateSlots { list ->
            list.map {
                if (it.id == slot.id) {
                    // Signed out: the old account's token reading goes too.
                    it.copy(
                        sessionActive = false,
                        usagePercent = -1,
                        usageReset = "",
                        usageCheckedAt = 0L
                    )
                } else {
                    it
                }
            }
        }
    }

    MarkasTheme(
        darkTheme = darkTheme,
        theme = settings.wallpaper,
        animate = themeSettled
    ) {
        MarkasBackground(modifier = Modifier.fillMaxSize(), wallpaper = settings.wallpaper) {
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
                        globalProxy = settings.globalProxy,
                        warmWebViews = settings.warmWebViews,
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
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        bottomBar = {
                            if (overlay == Overlay.NONE) MarkasBottomBar(
                                tab = tab,
                                pagePosition = pagerState.currentPage +
                                    pagerState.currentPageOffsetFraction,
                                strings = strings,
                                onTabChange = { target ->
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            target.ordinal,
                                            animationSpec = MarkasMotion.snappy
                                        )
                                    }
                                }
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
                                AnimatedContent(
                                    targetState = overlay,
                                    transitionSpec = {
                                        if (targetState != Overlay.NONE) {
                                            (slideInVertically(MarkasMotion.snappyOffset) { it / 10 } +
                                                fadeIn(MarkasMotion.fade))
                                                .togetherWith(fadeOut(MarkasMotion.fadeFast))
                                        } else {
                                            fadeIn(MarkasMotion.fade).togetherWith(
                                                slideOutVertically(MarkasMotion.snappyOffset) { it / 10 } +
                                                    fadeOut(MarkasMotion.fadeFast)
                                            )
                                        }
                                    },
                                    label = "overlayTransition"
                                ) { currentOverlay ->
                                    when (currentOverlay) {
                                        Overlay.BROADCAST -> BroadcastScreen(
                                            slots = slots,
                                            drafts = drafts,
                                            strings = s,
                                            onBack = { overlayOrdinal = Overlay.NONE.ordinal },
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
                                        Overlay.TEAM -> TeamScreen(
                                            strings = s,
                                            repository = teamRepository,
                                            onBack = { overlayOrdinal = Overlay.NONE.ordinal }
                                        )
                                        Overlay.NONE -> {
                                // Swipe left/right between tabs; the pager
                                // fling settles with the same spring language
                                // as the rest of the app.
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxSize(),
                                    beyondViewportPageCount = 1
                                ) { page ->
                                    when (Tab.entries[page]) {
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
                                                scope.launch {
                                                    store.addPendingProfileDeletion(slot.id)
                                                }
                                                workingIds.remove(slot.id)
                                                updateSlots { list ->
                                                    list.filter { it.id != slot.id }
                                                }
                                                updateDrafts { list ->
                                                    list.filter { it.slotId != slot.id }
                                                }
                                            },
                                            onResetSlot = { slot -> closeSession(slot) },
                                            onMoveSlot = { slot, direction ->
                                                updateSlots { list ->
                                                    val from = list.indexOfFirst {
                                                        it.id == slot.id
                                                    }
                                                    val to = from + direction
                                                    if (from < 0 || to !in list.indices) {
                                                        list
                                                    } else {
                                                        list.toMutableList().apply {
                                                            val moved = removeAt(from)
                                                            add(to, moved)
                                                        }
                                                    }
                                                }
                                            },
                                            onSlotColor = { slot, colorIndex ->
                                                updateSlots { list ->
                                                    list.map {
                                                        if (it.id == slot.id) {
                                                            it.copy(colorIndex = colorIndex)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            },
                                            onSlotProxy = { slot, proxy ->
                                                updateSlots { list ->
                                                    list.map {
                                                        if (it.id == slot.id) {
                                                            it.copy(proxy = proxy)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            },
                                            onReorderSlots = { ids ->
                                                updateSlots { list -> list.inOrderOf(ids) }
                                            },
                                            onSlotIcon = { slot, icon ->
                                                updateSlots { list ->
                                                    list.map {
                                                        if (it.id == slot.id) {
                                                            it.copy(icon = icon)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            },
                                            onSlotShape = { slot, shape ->
                                                updateSlots { list ->
                                                    list.map {
                                                        if (it.id == slot.id) {
                                                            it.copy(avatarShape = shape)
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                }
                                            },
                                            onOpenBroadcast = {
                                                overlayOrdinal = Overlay.BROADCAST.ordinal
                                            },
                                            onOpenTeam = {
                                                overlayOrdinal = Overlay.TEAM.ordinal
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
                                            onCloseSession = { slot -> closeSession(slot) }
                                        )

                                        Tab.SETTINGS -> SettingsScreen(
                                            settings = settings,
                                            strings = s,
                                            onSettingsChange = { updated ->
                                                if (updated.warmWebViews != settings.warmWebViews) {
                                                    WarmSlots.trim(
                                                        com.markas.app.SlotActivity.webViewCache,
                                                        updated.warmWebViews,
                                                        null
                                                    )
                                                }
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
        }
    }
}

/**
 * Floating glass pill bar. One solid pill slides and settles between the
 * four tabs, pale on the dark bar and deep on the light bar (both tinted by
 * the color theme) so the selected shape stays visible. The selected tab shows the
 * inverse icon + label on the pill, the rest stay quiet line icons with
 * grey labels.
 */
@Composable
private fun MarkasBottomBar(
    tab: Tab,
    pagePosition: Float,
    strings: Strings,
    onTabChange: (Tab) -> Unit
) {
    val tabs = listOf(
        Triple(Tab.ACCOUNTS, strings.tabAccounts, MarkasIconKind.PERSON),
        Triple(Tab.MONITOR, strings.tabMonitor, MarkasIconKind.PULSE),
        Triple(Tab.SESSIONS, strings.tabSessions, MarkasIconKind.GRID),
        Triple(Tab.SETTINGS, strings.tabSettings, MarkasIconKind.GEAR)
    )
    val accent = LocalMarkasAccent.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(accent.navBar)
                .border(1.dp, accent.navEdge, RoundedCornerShape(32.dp))
                .padding(6.dp)
        ) {
            val itemWidth = maxWidth / tabs.size
            // Pill tracks the pager position, so it follows the finger
            // during a swipe and settles with the page.
            val pillOffset = itemWidth * pagePosition.coerceIn(
                0f, (tabs.size - 1).toFloat()
            )
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(itemWidth)
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(accent.navPill)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                for ((itemTab, label, icon) in tabs) {
                    val selected = itemTab == tab
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.12f else 1f,
                        animationSpec = MarkasMotion.pop,
                        label = "navIconScale"
                    )
                    val tint = if (selected) accent.navOnPill
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .width(itemWidth)
                            .height(52.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .clickable { onTabChange(itemTab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        MarkasIcon(
                            kind = icon,
                            tint = tint,
                            size = 21.dp,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = tint,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
