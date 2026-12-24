package com.markas.app.ui

import android.Manifest
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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

@Composable
fun WebViewScreen(
    slot: Slot,
    strings: Strings,
    keepAlive: Boolean,
    globalProxy: String,
    warmWebViews: Int,
    webViewCache: MutableMap<String, WebView>,
    onWorkingChange: (Boolean) -> Unit,
    onExit: (durationMs: Long) -> Unit
) {
    val startedAt = remember(slot.id) { System.currentTimeMillis() }
    var progress by remember(slot.id) { mutableIntStateOf(0) }
    var pageTitle by remember(slot.id) { mutableStateOf("") }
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

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, slot.id) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                // Evicted while another slot was in front: recreate.
                if (!webViewCache.containsKey(slot.id)) {
                    generation = SlotWebViewGenerations.of(slot.id)
                }
                val previousRule = ProxyManager.liveSlotRules[slot.id]
                val rule = ProxyManager.effectiveRule(slot.proxy, globalProxy)
                enforceProxyThen {
                    webViewRef?.let { webView ->
                        when {
                            webView.url == null ->
                                webView.loadUrl(AppInfo.HOME_URL)
                            previousRule != null && previousRule != rule ->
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

    Column(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { exit() }) {
                Text(text = "<  ${strings.back}", fontWeight = FontWeight.Bold)
            }
            SlotAvatar(slot, size = 36.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = slot.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = if (isolated) strings.isolatedProfile
                    else strings.sharedProfileWarning,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isolated) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                    maxLines = 2
                )
                if (pageTitle.isNotBlank()) {
                    Text(
                        text = pageTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            val headerContext = androidx.compose.ui.platform.LocalContext.current
            TextButton(onClick = { openCustomTab(headerContext) }) {
                Text(strings.openInBrowser)
            }
            TextButton(onClick = {
                loadError = null
                if (webViewRef == null || !webViewCache.containsKey(slot.id)) {
                    SlotWebViewGenerations.bump(slot.id)
                    generation = SlotWebViewGenerations.of(slot.id)
                } else {
                    webViewRef?.reload()
                }
            }) {
                Text(strings.reload)
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (proxyUnsupported) {
            Text(
                text = "Proxy tidak didukung WebView perangkat ini. " +
                    "Halaman tidak dimuat agar tidak konek langsung " +
                    "tanpa proxy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            androidx.compose.runtime.key(generation) {
            AndroidView(
                factory = { context ->
                    val cached = webViewCache.remove(slot.id)
                    if (cached != null) {
                        // Re-insert as most-recently-used and wake it up.
                        webViewCache[slot.id] = cached
                        (cached.parent as? ViewGroup)?.removeView(cached)
                        cached.onResume()
                        cached
                    } else {
                        WebView(context).also { webView ->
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
                                    pageTitle = title ?: ""
                                }

                                // Manual approval inbox: never auto-grant.
                                override fun onPermissionRequest(request: PermissionRequest) {
                                    ApprovalInbox.enqueueWeb(slot.name, request)
                                }

                                override fun onGeolocationPermissionsShowPrompt(
                                    origin: String,
                                    callback: GeolocationPermissions.Callback
                                ) {
                                    ApprovalInbox.enqueueGeo(slot.name, origin, callback)
                                }
                            }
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
                    webViewRef = null
                    if (!keepAlive) {
                        webViewCache.remove(slot.id)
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
                        .fillMaxSize(),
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
    }

    ApprovalDialog(strings)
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
            "geolocation" -> perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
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


private fun openCustomTab(context: android.content.Context) {
    try {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(context, Uri.parse(AppInfo.HOME_URL))
    } catch (e: Exception) {
        context.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                Uri.parse(AppInfo.HOME_URL)
            )
        )
    }
}
