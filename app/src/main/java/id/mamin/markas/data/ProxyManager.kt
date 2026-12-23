package com.markas.app.data

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.util.concurrent.Executor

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

    private val directExecutor = Executor { it.run() }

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

    /** Apply the effective proxy for a slot; returns the applied rule or null for direct. */
    fun applyForSlot(slotProxy: String, globalProxy: String): String? {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            return null
        }
        val rule = parse(slotProxy) ?: parse(globalProxy)
        val controller = ProxyController.getInstance()
        if (rule == null) {
            controller.clearProxyOverride(directExecutor) {}
        } else {
            val config = ProxyConfig.Builder()
                .addProxyRule(rule)
                .build()
            controller.setProxyOverride(config, directExecutor) {}
        }
        return rule
    }
}
