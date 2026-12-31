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
object SlotWebViewGenerations {
    private val generations = mutableMapOf<String, Int>()
    fun of(slotId: String): Int = generations[slotId] ?: 0
    fun bump(slotId: String) {
        generations[slotId] = of(slotId) + 1
    }
}

/** Mutable references refreshed every composition for reused WebViews. */
class SlotChooserHolder {
    var launchChooser: (
        android.content.Intent,
        android.webkit.ValueCallback<Array<Uri>>
    ) -> Unit = { _, callback -> callback.onReceiveValue(null) }
    var context: android.content.Context? = null
    var slotId: String = ""
    var proxyRule: String? = null
    var requestStorage: () -> Unit = {}
    var texts: AlertStrings = stringsFor("id").alert

    /** Drops everything that belongs to a window that is going away. */
    fun detach(app: android.content.Context) {
        context = app
        launchChooser = { _, callback -> callback.onReceiveValue(null) }
        requestStorage = {}
    }
}

/**
 * Slots whose page is currently loading. Shared object so SlotActivity
 * can write it and MarkasApp can read it across activities.
 */
object WorkingSlots {
    val ids = androidx.compose.runtime.mutableStateListOf<String>()
    fun set(slotId: String, working: Boolean) {
        if (working) {
            if (slotId !in ids) ids.add(slotId)
        } else {
            ids.remove(slotId)
        }
    }
    fun clear(slotId: String) {
        ids.remove(slotId)
    }
}

/** True while muse.ai shows its Stop button, meaning a task is running. */
private const val BUSY_SCRIPT = """
(function () {
  var stop = document.querySelector('button[aria-label*="Stop" i]');
  return !!(stop && stop.getClientRects().length);
})()
"""

/** Returns "62|Dec 29" when the usage card is on the page, else "". */
private const val USAGE_SCRIPT = """
(function () {
  var body = document.body;
  if (!body) return '';
  // Runs every 2 s: do nothing until the page has changed since last time,
  // so an idle page allocates no copies of its text.
  var w = window.__markasUsage || (window.__markasUsage = { dirty: true });
  if (!w.o) {
    w.o = new MutationObserver(function () { w.dirty = true; });
    w.o.observe(body, { subtree: true, childList: true, characterData: true });
  }
  if (!w.dirty) return '';
  w.dirty = false;
  // Cheap check first: innerText forces a layout.
  if (body.textContent.indexOf('resets') < 0) return '';
  var lines = body.innerText.split('\n')
    .map(function (s) { return s.replace(/\s+/g, ' ').trim(); })
    .filter(Boolean);
  // The card is a few short lines; longer lines are chat text, not the meter.
  for (var i = 0; i < lines.length; i++) {
    var reset = lines[i].length <= 80 &&
      lines[i].match(/Weekly limit resets (?:on )?([^"\\|]{1,30}?)(?: Upgrade)?$/);
    if (!reset) continue;
    for (var j = Math.max(0, i - 4); j <= Math.min(lines.length - 1, i + 4); j++) {
      var used = lines[j].length <= 80 && lines[j].match(/(?:^| )(\d{1,3})% used\b/);
      if (used && +used[1] <= 100) return used[1] + '|' + reset[1];
    }
  }
  return '';
})()
"""

@Composable
fun WebViewScreen(
    slot: Slot,
    strings: Strings,
    keepAlive: Boolean,
    globalProxy: String,
    warmWebViews: Int,
    webViewCache: MutableMap<String, WebView>,
    onWorkingChange: (Boolean) -> Unit,
    onExit: (durationMs: Long) -> Unit,
    otherSlots: List<Slot> = emptyList(),
    onOpenSlot: (Slot) -> Unit = {},
    onLeaveSlot: (Long) -> Unit = {},
    onUsage: (percent: Int, reset: String) -> Unit = { _, _ -> }
) {
    var startedAt by remember(slot.id) { mutableStateOf(System.currentTimeMillis()) }
    var progress by remember(slot.id) { mutableIntStateOf(0) }
    var loadError by remember(slot.id) { mutableStateOf<String?>(null) }
    var webViewRef by remember(slot.id) { mutableStateOf<WebView?>(null) }
    var firstPageLoaded by remember(slot.id) { mutableStateOf(webViewCache.containsKey(slot.id)) }
    val isolated = remember(slot.id) { WebProfiles.isolationSupported() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var proxyUnsupported by remember(slot.id) { mutableStateOf(false) }
    var generation by remember(slot.id) {
        mutableIntStateOf(SlotWebViewGenerations.of(slot.id))
    }

    // ProxyController is process-wide: live WebViews must all share one
    // proxy. On open/resume, destroy other slots' WebViews whose proxy
    // differs (they recreate automatically next time their slot opens),
    // then apply this slot's proxy and only then load/reload.
    fun enforceProxyThen(action: () -> Unit) {
        val rule = ProxyManager.effectiveRule(slot.proxy, globalProxy)
        val others = webViewCache.keys.filter { it != slot.id }
        others.forEach { otherId ->
            if (ProxyManager.liveSlotRules[otherId] != rule) {
                webViewCache.remove(otherId)?.let { other ->
                    (other.parent as? ViewGroup)?.removeView(other)
                    other.destroy()
                }
                SlotWebViewGenerations.bump(otherId)
                ProxyManager.liveSlotRules.remove(otherId)
            }
        }
        ProxyManager.liveSlotRules[slot.id] = rule
        val ok = ProxyManager.applyForSlot(
            context, slot.proxy, globalProxy
        ) { action() }
        proxyUnsupported = !ok
    }

    // File chooser + download plumbing. The WebView is reused across
    // compositions, so its clients capture this holder and every
    // composition refreshes the references inside it.
    val chooserHolder = remember(slot.id) { SlotChooserHolder() }
    var fileCallback by remember(slot.id) {
        mutableStateOf<android.webkit.ValueCallback<Array<Uri>>?>(null)
    }
    val fileLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts
            .StartActivityForResult()
    ) { result ->
        val callback = fileCallback
        fileCallback = null
        if (callback != null) {
            val uris = mutableListOf<Uri>()
            val data = result.data
            if (result.resultCode == android.app.Activity.RESULT_OK &&
                data != null
            ) {
                data.data?.let { uris.add(it) }
                val clip = data.clipData
                if (clip != null) {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i).uri?.let { uri ->
                            if (uri !in uris) uris.add(uri)
                        }
                    }
                }
            }
            callback.onReceiveValue(
                if (uris.isEmpty()) null else uris.toTypedArray()
            )
        }
    }
    val storageLauncher = rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts
            .RequestPermission()
    ) { }
    chooserHolder.launchChooser = { intent, callback ->
        fileCallback?.onReceiveValue(null)
        fileCallback = callback
        try {
            fileLauncher.launch(intent)
        } catch (e: Exception) {
            fileCallback = null
            callback.onReceiveValue(null)
        }
    }
    chooserHolder.context = context
    chooserHolder.texts = strings.alert
    DownloadBridge.texts = strings.alert
    chooserHolder.slotId = slot.id
    chooserHolder.proxyRule =
        ProxyManager.effectiveRule(slot.proxy, globalProxy)
    chooserHolder.requestStorage = {
        if (android.os.Build.VERSION.SDK_INT <= 28) {
            storageLauncher.launch(
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val rule = ProxyManager.effectiveRule(slot.proxy, globalProxy)
    androidx.compose.runtime.DisposableEffect(
        lifecycleOwner, slot.id, rule
    ) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            // Record each foreground stretch; otherwise time spent before
            // switching to another app or window is lost.
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                val now = System.currentTimeMillis()
                onLeaveSlot(now - startedAt)
                startedAt = now
            }
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                startedAt = System.currentTimeMillis()
                // Evicted while another slot was in front: recreate.
                // Otherwise mark it most recently used, so the warm limit
                // drops the slot that really has been idle longest.
                val warm = webViewCache.remove(slot.id)
                if (warm != null) {
                    webViewCache[slot.id] = warm
                } else {
                    generation = SlotWebViewGenerations.of(slot.id)
                }
                val previousRule = ProxyManager.liveSlotRules[slot.id]
                val hadRule = ProxyManager.liveSlotRules
                    .containsKey(slot.id)
                enforceProxyThen {
                    webViewRef?.let { webView ->
                        when {
                            webView.url == null ->
                                webView.loadUrl(AppInfo.HOME_URL)
                            hadRule && previousRule != rule ->
                                webView.reload()
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // A lowered warm limit takes effect now, not at the next new account.
    LaunchedEffect(slot.id, warmWebViews) {
        WarmSlots.trim(webViewCache, warmWebViews, slot.id)
    }

    // Weekly usage: muse.ai shows it under Settings > General. Only read the
    // text already on screen; nothing is clicked, requested or sent anywhere.
    val currentOnUsage by androidx.compose.runtime.rememberUpdatedState(onUsage)
    LaunchedEffect(slot.id, lifecycleOwner) {
        while (true) {
            kotlinx.coroutines.delay(2000)
            val visible = lifecycleOwner.lifecycle.currentState
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
            val webView = webViewRef ?: continue
            if (!visible) continue
            WarmSlots.relieve(webView.context, webViewCache, slot.id)
            val host = webView.url?.let { android.net.Uri.parse(it).host } ?: continue
            if (!(host == "muse.ai" || host.endsWith(".muse.ai"))) continue
            webView.evaluateJavascript(BUSY_SCRIPT) { result ->
                WarmSlots.setBusy(slot.id, result == "true")
            }
            webView.evaluateJavascript(USAGE_SCRIPT) { result ->
                val parts = result.trim('"').split('|')
                val percent = parts.firstOrNull()?.toIntOrNull()
                if (parts.size == 2 && percent != null && percent in 0..100) {
                    currentOnUsage(percent, parts[1])
                }
            }
        }
    }

    fun exit() {
        onWorkingChange(false)
        val now = System.currentTimeMillis()
        onExit(now - startedAt)
        startedAt = now
    }

    BackHandler {
        val webView = webViewRef
        if (webView != null && webView.canGoBack()) {
            webView.goBack()
        } else {
            exit()
        }
    }

    // (Re)install both clients every time the WebView is used, including
    // from cache, so callbacks point at this screen's state, not a dead one.
    fun installClients(webView: WebView) {
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(
                view: WebView?,
                url: String?,
                favicon: Bitmap?
            ) {
                progress = 10
                onWorkingChange(true)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progress = 100
                firstPageLoaded = true
                onWorkingChange(false)
                // No-op where the document-start script already ran.
                view?.evaluateJavascript(DOWNLOAD_HOOK, null)
                // muse.ai hero renders blank in some
                // WebViews: force light color scheme and
                // keep popups in this same WebView.
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                // Renderer died (e.g. OOM): drop the
                // dead WebView, never reuse it, and
                // show a reload message instead of
                // crashing the whole app.
                com.markas.app.SlotActivity
                    .webViewCache.remove(slot.id)
                webViewCache.remove(slot.id)
                (view?.parent as? ViewGroup)
                    ?.removeView(view)
                view?.destroy()
                SlotWebViewGenerations.bump(slot.id)
                webViewRef = null
                loadError = "Proses render WebView " +
                    "berhenti (memori habis). " +
                    "Ketuk Muat ulang."
                firstPageLoaded = true
                onWorkingChange(false)
                return true
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    loadError = error?.description?.toString()
                        ?: "error"
                    firstPageLoaded = true
                    onWorkingChange(false)
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(
                view: WebView?,
                newProgress: Int
            ) {
                progress = newProgress
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback:
                    android.webkit.ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                return try {
                    val intent = fileChooserParams.createIntent()
                    if (fileChooserParams.mode ==
                        FileChooserParams.MODE_OPEN_MULTIPLE
                    ) {
                        intent.putExtra(
                            android.content.Intent.EXTRA_ALLOW_MULTIPLE,
                            true
                        )
                    }
                    chooserHolder.launchChooser(intent, filePathCallback)
                    true
                } catch (e: Exception) {
                    filePathCallback.onReceiveValue(null)
                    false
                }
            }

            // Manual approval inbox: never auto-grant.
            override fun onPermissionRequest(request: PermissionRequest) {
                val item = ApprovalInbox.enqueueWeb(slot.name, request)
                chooserHolder.context?.let { ctx ->
                    com.markas.app.data.ApprovalNotifier
                        .notifyPending(ctx, item, slot.id)
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                val item = ApprovalInbox.enqueueGeo(
                    slot.name, origin, callback
                )
                chooserHolder.context?.let { ctx ->
                    com.markas.app.data.ApprovalNotifier
                        .notifyPending(ctx, item, slot.id)
                }
            }
        }
        webView.setDownloadListener {
                url, userAgent, contentDisposition,
                mime, _ ->
            val ctx = chooserHolder.context?.applicationContext
            if (ctx != null && url != null) {
                chooserHolder.requestStorage()
                startDownload(
                    webView, ctx, chooserHolder.texts,
                    chooserHolder.slotId, chooserHolder.proxyRule,
                    url, userAgent, contentDisposition, mime
                )
            }
        }
    }

    fun reloadSlot() {
        loadError = null
        if (webViewRef == null || !webViewCache.containsKey(slot.id)) {
            SlotWebViewGenerations.bump(slot.id)
            generation = SlotWebViewGenerations.of(slot.id)
        } else {
            webViewRef?.reload()
        }
    }
    var menuOpen by remember(slot.id) { mutableStateOf(false) }
    LaunchedEffect(ApprovalInbox.pending.isNotEmpty()) {
        if (ApprovalInbox.pending.isNotEmpty()) menuOpen = false
    }
    BackHandler(enabled = menuOpen) { menuOpen = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            androidx.compose.runtime.key(generation) {
            AndroidView(
                factory = { context ->
                    val cached = webViewCache.remove(slot.id)
                    if (cached != null) {
                        // Re-insert as most-recently-used and wake it up.
                        webViewCache[slot.id] = cached
                        (cached.parent as? ViewGroup)?.removeView(cached)
                        (cached.context as?
                            android.content.MutableContextWrapper)
                            ?.baseContext = context
                        installClients(cached)
                        progress = cached.progress
                        cached.onResume()
                        cached
                    } else {
                        // Short of memory: make room before adding a page.
                        WarmSlots.relieve(context, webViewCache, slot.id)
                        WebView(
                            android.content.MutableContextWrapper(context)
                        ).also { webView ->
                            // Without MATCH_PARENT, AndroidView gives the
                            // WebView WRAP_CONTENT and 100vh/100dvh pages
                            // (muse.ai) collapse to a blank hero.
                            webView.layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            webView.setBackgroundColor(android.graphics.Color.WHITE)
                            webView.settings.allowContentAccess = true
                            webView.settings.allowFileAccess = true
                            webView.settings.javaScriptEnabled = true
                            webView.settings.domStorageEnabled = true
                            webView.settings.databaseEnabled = true
                            webView.settings.loadWithOverviewMode = true
                            webView.settings.useWideViewPort = true
                            webView.settings.textZoom = 100
                            webView.settings.layoutAlgorithm =
                                WebSettings.LayoutAlgorithm.NORMAL
                            webView.settings.builtInZoomControls = true
                            webView.settings.displayZoomControls = false
                            webView.settings.setGeolocationEnabled(true)
                            webView.settings.javaScriptCanOpenWindowsAutomatically = true
                            webView.settings.setSupportMultipleWindows(false)
                            webView.settings.mediaPlaybackRequiresUserGesture = true
                            webView.settings.mixedContentMode =
                                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            // muse.ai renders blank with the default WebView
                            // user agent (contains "; wv"); present as Chrome.
                            // Desktop UA: the mobile landing hero renders
                            // blank in WebView; desktop layout shows login.
                            // Default mobile UA with WebView tokens
                            // stripped, so it reads as mobile Chrome.
                            val defaultUa = webView.settings.userAgentString
                            if (defaultUa != null) {
                                webView.settings.userAgentString = defaultUa
                                    .replace("; wv", "")
                                    .replace("Version/4.0 ", "")
                            }
                            if (androidx.webkit.WebViewFeature.isFeatureSupported(
                                    androidx.webkit.WebViewFeature.FORCE_DARK
                                )
                            ) {
                                androidx.webkit.WebSettingsCompat.setForceDark(
                                    webView.settings,
                                    androidx.webkit.WebSettingsCompat.FORCE_DARK_OFF
                                )
                            }
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(webView, true)
                            }
                            // Profile must be set before the first load.
                            WebProfiles.applyProfile(webView, slot.id)
                            installDownloadBridge(webView)
                            installClients(webView)
                            webViewCache[slot.id] = webView
                            // Keep-alive cap from Settings (warmWebViews):
                            // RAM stays bounded however many slots exist,
                            // except that a running task is not cut off.
                            WarmSlots.trim(webViewCache, warmWebViews, slot.id)
                            webView.clearCache(true)
                            enforceProxyThen {
                                webView.loadUrl(AppInfo.HOME_URL)
                            }
                        }
                    }
                },
                update = { webView -> webViewRef = webView },
                onRelease = { webView ->
                    // A recreated WebView may already be installed;
                    // only clear references that still point at this one.
                    if (webViewRef === webView) webViewRef = null
                    if (!keepAlive) {
                        if (webViewCache[slot.id] === webView) {
                            webViewCache.remove(slot.id)
                        }
                        (webView.parent as? ViewGroup)?.removeView(webView)
                        webView.destroy()
                    } else {
                        // Warm but asleep: pause JS timers/rendering so a
                        // background slot costs RAM, not CPU/battery.
                        webView.onPause()
                        // The window is closing: a cached view must not keep
                        // it (and its whole screen) in memory.
                        if (webViewCache[slot.id] === webView &&
                            !webView.isAttachedToWindow
                        ) {
                            val app = webView.context.applicationContext
                            (webView.context as?
                                android.content.MutableContextWrapper)
                                ?.baseContext = app
                            chooserHolder.detach(app)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            }

            if (loadError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Text(
                        text = strings.pageLoadFailed,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = loadError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    Button(onClick = {
                        loadError = null
                        if (webViewRef == null ||
                            !webViewCache.containsKey(slot.id)
                        ) {
                            generation =
                                SlotWebViewGenerations.of(slot.id)
                        }
                        webViewRef?.reload()
                    }) { Text(strings.reload, fontWeight = FontWeight.Bold) }
                }
            }

            // Branded loading state instead of a white flash.
            if (!firstPageLoaded) {
                val pulse = rememberInfiniteTransition(label = "logoPulse")
                val pulseScale by pulse.animateFloat(
                    initialValue = 0.94f,
                    targetValue = 1.04f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 800),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "logoPulseScale"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier.graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                            }
                        ) {
                            SlotAvatar(slot, size = 84.dp)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Markas",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = slot.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (!isolated) {
                Text(
                    text = strings.sharedProfileWarning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            if (proxyUnsupported) {
                Text(
                    text = "Proxy tidak didukung WebView perangkat ini. " +
                        "Halaman tidak dimuat agar tidak konek langsung " +
                        "tanpa proxy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(16.dp)
                )
            }
        }

        FloatingSlotButton(
            slot = slot,
            otherSlots = otherSlots,
            strings = strings,
            loading = progress in 1..99,
            menuOpen = menuOpen,
            onMenuOpenChange = { menuOpen = it },
            onBack = { exit() },
            onReload = { reloadSlot() },
            onHome = {
                if (webViewRef == null) {
                    SlotWebViewGenerations.bump(slot.id)
                    generation = SlotWebViewGenerations.of(slot.id)
                }
                enforceProxyThen {
                    webViewRef?.loadUrl(AppInfo.HOME_URL)
                }
            },
            onOpenSlot = { other ->
                onWorkingChange(false)
                onLeaveSlot(System.currentTimeMillis() - startedAt)
                startedAt = System.currentTimeMillis()
                onOpenSlot(other)
            }
        )
    }

    ApprovalDialog(strings)
}

