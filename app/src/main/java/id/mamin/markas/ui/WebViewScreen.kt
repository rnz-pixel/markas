package id.mamin.markas.ui

import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import id.mamin.markas.data.AppInfo
import id.mamin.markas.data.Slot
import id.mamin.markas.data.WebProfiles

/**
 * Full-screen muse.ai inside one slot.
 *
 * The WebView gets the slot's isolated profile before any page loads. With
 * keep-alive on, the WebView instance is cached by the caller and reused, so
 * returning to the slot does not reload the page. Nothing here automates
 * sending, clicking, or approving anything inside the page.
 */
@Composable
fun WebViewScreen(
    slot: Slot,
    strings: Strings,
    keepAlive: Boolean,
    webViewCache: MutableMap<String, WebView>,
    onWorkingChange: (Boolean) -> Unit,
    onExit: (durationMs: Long) -> Unit
) {
    val startedAt = remember(slot.id) { System.currentTimeMillis() }
    var progress by remember(slot.id) { mutableIntStateOf(0) }
    var pageTitle by remember(slot.id) { mutableStateOf("") }
    var webViewRef by remember(slot.id) { mutableStateOf<WebView?>(null) }
    var firstPageLoaded by remember(slot.id) { mutableStateOf(webViewCache.containsKey(slot.id)) }
    val isolated = remember(slot.id) { WebProfiles.isolationSupported() }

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
            .background(MaterialTheme.colorScheme.background)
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
            TextButton(onClick = { webViewRef?.reload() }) {
                Text(strings.reload)
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { context ->
                    val cached = webViewCache[slot.id]
                    if (cached != null) {
                        (cached.parent as? ViewGroup)?.removeView(cached)
                        cached
                    } else {
                        WebView(context).also { webView ->
                            webView.setBackgroundColor(0xFF071410.toInt())
                            webView.settings.javaScriptEnabled = true
                            webView.settings.domStorageEnabled = true
                            webView.settings.databaseEnabled = true
                            webView.settings.loadWithOverviewMode = true
                            webView.settings.useWideViewPort = true
                            webView.settings.builtInZoomControls = true
                            webView.settings.displayZoomControls = false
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
                            }
                            webViewCache[slot.id] = webView
                            webView.loadUrl(AppInfo.HOME_URL)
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
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Branded loading state instead of a white flash.
            AnimatedVisibility(
                visible = !firstPageLoaded,
                enter = fadeIn(MarkasMotion.fade),
                exit = fadeOut(MarkasMotion.fade),
                modifier = Modifier.fillMaxSize()
            ) {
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
    }
}
