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
    /** One-time tokens for app-initiated blob downloads. */
    val pendingBlobTokens: MutableSet<String> =
        java.util.Collections.synchronizedSet(mutableSetOf())
}

/** Receives blob: downloads as base64 from injected JS. */
class BlobDownloadBridge(private val holder: SlotChooserHolder) {
    @android.webkit.JavascriptInterface
    fun saveBase64(
        token: String,
        name: String,
        mime: String,
        base64: String
    ) {
        // Only app-initiated blob downloads carry a one-time token;
        // arbitrary pages/iframes cannot trigger a save.
        if (!holder.pendingBlobTokens.remove(token)) return
        val safeName = java.io.File(name).name.ifBlank { "download" }
        val ctx = holder.context ?: return
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.Dispatchers.IO
        ).launch {
            try {
                val bytes = android.util.Base64.decode(
                    base64, android.util.Base64.DEFAULT
                )
                val ok = com.markas.app.data.Downloads.saveBytes(
                    ctx, safeName, mime, bytes
                )
                toast(ctx, ok, safeName)
            } catch (e: Exception) {
                toast(ctx, false, safeName)
            }
        }
    }

    companion object {
        fun toast(ctx: android.content.Context, ok: Boolean, name: String) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(
                    ctx,
                    if (ok) "Terunduh: $name" else "Download gagal: $name",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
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
    onLeaveSlot: (Long) -> Unit = {}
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
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                startedAt = System.currentTimeMillis()
                // Evicted while another slot was in front: recreate.
                if (!webViewCache.containsKey(slot.id)) {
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

    fun exit() {
        onWorkingChange(false)
        onExit(System.currentTimeMillis() - startedAt)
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
        webView.addJavascriptInterface(
            BlobDownloadBridge(chooserHolder),
            "MarkasDownloads"
        )
        webView.setDownloadListener {
                url, userAgent, contentDisposition,
                mime, _ ->
            val ctx = chooserHolder.context
            if (ctx != null && url != null) {
                chooserHolder.requestStorage()
                when {
                    url.startsWith("blob:") -> {
                        val name = com.markas.app.data
                            .Downloads.fileName(
                                url, contentDisposition,
                                mime
                            )
                        // One-time token: only this app-initiated
                        // blob download may call saveBase64.
                        val token = java.util.UUID
                            .randomUUID().toString()
                        chooserHolder.pendingBlobTokens.add(token)
                        webView.evaluateJavascript(
                            "(async()=>{try{" +
                                "const r=await fetch(" +
                                org.json.JSONObject
                                    .quote(url) +
                                ");const b=await " +
                                "r.blob();const rd=" +
                                "new FileReader();" +
                                "rd.onloadend=()=>{" +
                                "const s=rd.result;" +
                                "MarkasDownloads" +
                                ".saveBase64(" +
                                org.json.JSONObject
                                    .quote(token) +
                                "," +
                                org.json.JSONObject
                                    .quote(name) +
                                "," +
                                org.json.JSONObject
                                    .quote(mime ?: "") +
                                ",s.substring(" +
                                "s.indexOf(',')+1));" +
                                "};rd.readAsDataURL(b);" +
                                "}catch(e){}})()",
                            null
                        )
                    }
                    url.startsWith("data:") -> {
                        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.Dispatchers.IO
        ).launch {
                            try {
                                val comma = url.indexOf(',')
                                val meta = url.substring(
                                    5, comma
                                )
                                val payload =
                                    url.substring(comma + 1)
                                val bytes = if (
                                    meta.endsWith(";base64")
                                ) {
                                    android.util.Base64
                                        .decode(
                                            payload,
                                            android.util
                                                .Base64
                                                .DEFAULT
                                        )
                                } else {
                                    java.net.URLDecoder
                                        .decode(
                                            payload,
                                            "UTF-8"
                                        ).toByteArray()
                                }
                                val name = com.markas.app
                                    .data.Downloads
                                    .fileName(
                                        url,
                                        contentDisposition,
                                        mime
                                    )
                                val ok = com.markas.app
                                    .data.Downloads
                                    .saveBytes(
                                        ctx, name, mime,
                                        bytes
                                    )
                                BlobDownloadBridge.toast(
                                    ctx, ok, name
                                )
                            } catch (e: Exception) {
                                BlobDownloadBridge.toast(
                                    ctx, false, "file"
                                )
                            }
                        }
                    }
                    else -> {
                    // Never DownloadManager: it bypasses the slot
                    // proxy. Cookie (ProfileStore) must be read on
                    // the UI thread, before starting the Thread.
                    val cookie = try {
                            if (androidx.webkit
                                    .WebViewFeature
                                    .isFeatureSupported(
                                        androidx
                                            .webkit
                                            .WebViewFeature
                                            .MULTI_PROFILE
                                    )
                            ) {
                                androidx.webkit
                                    .ProfileStore
                                    .getInstance()
                                    .getProfile(
                                        WebProfiles
                                            .profileName(
                                                chooserHolder
                                                    .slotId
                                            )
                                    )?.cookieManager
                                    ?.getCookie(url)
                            } else {
                                CookieManager
                                    .getInstance()
                                    .getCookie(url)
                            }
                        } catch (e: Exception) {
                            null
                        }
                    kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.Dispatchers.IO
        ).launch {
                            val name = com.markas.app.data
                                .Downloads.fileName(
                                    url,
                                    contentDisposition,
                                    mime
                                )
                            val ok = com.markas.app.data
                                .Downloads.downloadHttp(
                                    ctx, url, userAgent,
                                    contentDisposition,
                                    mime, cookie,
                                    chooserHolder.proxyRule
                                )
                            BlobDownloadBridge.toast(
                                ctx, ok, name
                            )
                        }
                    }
                }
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
                            webView.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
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
                            installClients(webView)
                            webViewCache[slot.id] = webView
                            // Keep-alive cap from Settings (warmWebViews).
                            // Evict (destroy) the least recently used ones
                            // so RAM stays bounded however many slots exist.
                            while (warmWebViews > 0 && webViewCache.size > warmWebViews) {
                                val eldestId = webViewCache.keys.first()
                                if (eldestId == slot.id) break
                                webViewCache.remove(eldestId)?.let { evicted ->
                                    (evicted.parent as? ViewGroup)?.removeView(evicted)
                                    evicted.destroy()
                                }
                                SlotWebViewGenerations.bump(eldestId)
                            }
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

@Composable
private fun androidx.compose.foundation.layout.BoxScope.FloatingSlotButton(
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
    val initials = slotInitials(slot.name)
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
    val spinAngle = spinAnim.value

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
                // Items, staggered from p.
                val labels = listOf("back", "reload", "home")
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
                if (otherSlots.isNotEmpty()) {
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
                        .pointerInput(menuOpen) {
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
                                        if (!menuOpen) {
                                            haptic.performHapticFeedback(
                                                androidx.compose.ui.hapticfeedback
                                                    .HapticFeedbackType.LongPress
                                            )
                                        }
                                        onMenuOpenChange(!menuOpen)
                                    }
                                )
                        }
                        .pointerInput(containerW, containerH, menuOpen) {
                            var vx = 0f; var vy = 0f
                            var lastT = 0L
                            detectDragGestures(
                                onDragStart = {
                                    wake(); vx = 0f; vy = 0f
                                    lastT = System.currentTimeMillis()
                                    if (menuOpen) onMenuOpenChange(false)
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
                                color = slotFg, startAngle = spinAngle,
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
                                listOf(
                                    Color(0xFF6D28D9), Color(0xFFDB2777),
                                    Color(0xFF050505)
                                )
                            ),
                            radius = r, center = center,
                            alpha = (1f - pv).coerceIn(0f, 1f)
                        )
                        drawCircle(
                            slotFg, r - 1.8f * unit, center,
                            style = Stroke(3.6f * unit)
                        )
                        val mPts = listOf(
                            30f to 36f, 40f to 36f, 54f to 56f, 68f to 36f,
                            78f to 36f, 78f to 54f, 78f to 72f, 67f to 72f,
                            67f to 50f, 54f to 68f, 41f to 50f, 41f to 72f,
                            30f to 72f, 30f to 54f
                        )
                        val xPts = listOf(
                            35.3f to 41.6f, 41.6f to 35.3f, 54f to 47.6f,
                            66.4f to 35.3f, 72.7f to 41.6f, 60.4f to 54f,
                            72.7f to 66.4f, 66.4f to 72.7f, 54f to 60.4f,
                            54f to 60.4f, 54f to 60.4f, 41.6f to 72.7f,
                            35.3f to 66.4f, 47.6f to 54f
                        )
                        val path = Path()
                        mPts.forEachIndexed { i, m ->
                            val x = pt(m.first + (xPts[i].first - m.first) * pv)
                            val y = pt(m.second + (xPts[i].second - m.second) * pv)
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close()
                        drawPath(path, slotFg)
                        drawPath(
                            path, slotFg,
                            style = Stroke(1.4f * unit, join = StrokeJoin.Round)
                        )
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
private fun androidx.compose.foundation.layout.BoxScope.CapsuleItem(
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

@Composable
private fun ApprovalDialog(strings: Strings) {
    val item = ApprovalInbox.pending.firstOrNull() ?: return
    var awaitingRuntime by remember(item.id) { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (awaitingRuntime) {
            awaitingRuntime = false
            val granted = results.values.all { it }
            finishApproval(item, granted)
        }
    }
    AnimatedDialog(onDismiss = { finishApproval(item, false) }) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = strings.approvalTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = String.format(
                    strings.approvalBody,
                    item.origin.ifBlank { item.slotName },
                    item.resources.joinToString(", ") { friendlyResource(it) }
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Row {
                TextButton(onClick = { finishApproval(item, false) }) {
                    Text(strings.deny)
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    val runtime = runtimePermissionsFor(item)
                    if (runtime.isEmpty()) {
                        finishApproval(item, true)
                    } else {
                        awaitingRuntime = true
                        launcher.launch(runtime.toTypedArray())
                    }
                }) {
                    Text(strings.approve, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun finishApproval(item: ApprovalInbox.Pending, approved: Boolean) {
    when (item) {
        is ApprovalInbox.Pending.Web ->
            if (approved) item.request.grant(item.request.resources)
            else item.request.deny()
        is ApprovalInbox.Pending.Geo ->
            item.callback.invoke(item.origin, approved, false)
    }
    ApprovalInbox.resolve(item, approved)
}

private fun runtimePermissionsFor(item: ApprovalInbox.Pending): List<String> {
    val perms = mutableListOf<String>()
    item.resources.forEach { resource ->
        when (resource) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> perms.add(Manifest.permission.CAMERA)
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> perms.add(Manifest.permission.RECORD_AUDIO)
            "geolocation" -> {
                // Android 12+ ignores a lone FINE request.
                perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
                perms.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
    }
    return perms.distinct()
}

private fun friendlyResource(resource: String): String = when (resource) {
    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "kamera / camera"
    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "mikrofon / microphone"
    PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "media terproteksi / protected media"
    PermissionRequest.RESOURCE_MIDI_SYSEX -> "MIDI"
    "geolocation" -> "lokasi / location"
    else -> resource
}


