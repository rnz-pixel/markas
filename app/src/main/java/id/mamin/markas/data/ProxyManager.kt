package com.markas.app.data

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import android.content.Context
import androidx.core.content.ContextCompat
import java.net.InetSocketAddress
import java.net.Proxy

/**
 * Manual proxy support for slot WebViews.
 *
 * AndroidX ProxyController applies one override to the whole app process,
 * so the effective proxy is (re)applied whenever a slot is opened: the
 * slot's own proxy wins, otherwise the global proxy, otherwise direct.
 * Accepted forms: host:port, http://host:port, https://host:port,
 * socks5://host:port. No credentials in the proxy string.
 */
object ProxyManager {

    /** Effective proxy rule each live slot WebView was created under. */
    val liveSlotRules = mutableMapOf<String, String?>()

    fun isValid(raw: String): Boolean = raw.isBlank() || parse(raw) != null

    fun parse(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val scheme = when {
            value.startsWith("socks5://") -> "socks5"
            value.startsWith("https://") -> "https"
            value.startsWith("http://") -> "http"
            value.contains("://") -> return null
            else -> "http"
        }
        val hostPort = value.substringAfter("://", value)
        if (hostPort.contains('@') || hostPort.contains('/') || hostPort.contains(' ')) {
            return null
        }
        val host = hostPort.substringBeforeLast(':')
        val port = hostPort.substringAfterLast(':', "").toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return "$scheme://$host:$port"
    }

    fun effectiveRule(slotProxy: String, globalProxy: String): String? =
        parse(slotProxy) ?: parse(globalProxy)

    fun isSupported(): Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    /**
     * Applies the slot's effective proxy process-wide and calls [onReady]
     * only after the override listener fires, so callers load/reload
     * strictly after the proxy is in place. Returns false when a proxy is
     * configured but PROXY_OVERRIDE is unsupported (caller must warn and
     * not load, never silently connect direct).
     */
    fun applyForSlot(
        context: Context,
        slotProxy: String,
        globalProxy: String,
        onReady: () -> Unit
    ): Boolean {
        val rule = effectiveRule(slotProxy, globalProxy)
        if (rule != null && !isSupported()) return false
        if (!isSupported()) {
            onReady()
            return true
        }
        val executor = ContextCompat.getMainExecutor(context)
        val controller = ProxyController.getInstance()
        if (rule == null) {
            controller.clearProxyOverride(executor) { onReady() }
        } else {
            val config = ProxyConfig.Builder()
                .addProxyRule(rule)
                .build()
            controller.setProxyOverride(config, executor) { onReady() }
        }
        return true
    }

    /** java.net proxy matching a configured rule, for plain HTTP checks. */
    fun javaProxy(raw: String): Proxy? {
        val rule = parse(raw) ?: return null
        val scheme = rule.substringBefore("://")
        val hostPort = rule.substringAfter("://")
        val host = hostPort.substringBeforeLast(':')
        val port = hostPort.substringAfterLast(':').toIntOrNull() ?: return null
        val type = if (scheme == "socks5") Proxy.Type.SOCKS else Proxy.Type.HTTP
        return Proxy(type, InetSocketAddress(host, port))
    }
}
