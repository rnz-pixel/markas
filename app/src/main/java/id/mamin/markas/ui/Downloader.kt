package com.markas.app.ui

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.markas.app.data.Downloads
import com.markas.app.data.WebProfiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Page side of downloads, meant to run before any page script in every frame.
 * It keeps the Blob behind each blob: URL (pages revoke the URL right after
 * clicking, and a strict CSP blocks fetching it) and remembers the name in the
 * link's download attribute, which WebView does not pass on.
 */
internal const val DOWNLOAD_HOOK = """
(function () {
  if (window.__markasDl) return;
  var blobs = new Map(), names = new Map();
  var create = URL.createObjectURL, revoke = URL.revokeObjectURL;
  URL.createObjectURL = function (object) {
    var url = create.call(URL, object);
    if (object instanceof Blob) blobs.set(url, object);
    return url;
  };
  URL.revokeObjectURL = function (url) {
    setTimeout(function () { blobs.delete(url); revoke.call(URL, url); }, 60000);
  };
  function key(url) {
    return url.slice(0, 5) === 'data:' ? url.slice(0, 80) + url.length : url;
  }
  function remember(a) {
    if (a && a.href && a.download) names.set(key(a.href), a.download);
  }
  document.addEventListener('click', function (e) {
    var t = e.composedPath ? e.composedPath()[0] : e.target;
    remember(t && t.closest && t.closest('a[download]'));
  }, true);
  var anchor = HTMLAnchorElement.prototype;
  var click = anchor.click, dispatch = anchor.dispatchEvent;
  anchor.click = function () { remember(this); return click.apply(this, arguments); };
  anchor.dispatchEvent = function (event) {
    if (event && event.type === 'click') remember(this);
    return dispatch.apply(this, arguments);
  };
  function part(blob) {
    return new Promise(function (resolve, reject) {
      var reader = new FileReader();
      reader.onload = function () {
        resolve(reader.result.slice(reader.result.indexOf(',') + 1));
      };
      reader.onerror = reject;
      reader.readAsDataURL(blob);
    });
  }
  async function write(blob, url, token) {
    var app = window.MarkasDownloads;
    if (!app.start(token, names.get(url) || '', blob.type || '')) return;
    try {
      for (var i = 0; i < blob.size; i += 393216) {
        if (!app.chunk(token, await part(blob.slice(i, i + 393216)))) return;
      }
      app.end(token);
    } catch (e) {
      app.fail(token);
    }
  }
  function send(url, token) {
    var blob = blobs.has(url)
      ? Promise.resolve(blobs.get(url))
      : fetch(url).then(function (r) { return r.blob(); });
    blob.then(function (b) { return write(b, url, token); }, function () {});
  }
  // A download from an inner frame: offer it to every frame below the top,
  // delivered only where the origin matches the blob's.
  function ask(win, url, token, origin) {
    for (var i = 0; i < win.length; i++) {
      win[i].postMessage({ markasDl: url, token: token }, origin);
      ask(win[i], url, token, origin);
    }
  }
  window.addEventListener('message', function (e) {
    var data = e.data;
    if (window === window.top || e.source !== window.top) return;
    if (data && data.markasDl && blobs.has(data.markasDl)) {
      send(data.markasDl, data.token);
    }
  });
  window.__markasDl = {
    get: function (url, token) {
      if (!blobs.has(url)) {
        var origin = new URL(url).origin;
        ask(window, url, token, origin === 'null' ? '*' : origin);
      }
      send(url, token);
    },
    name: function (k) { return names.get(k) || ''; }
  };
})()
"""

private const val BLOB_WAIT_MS = 10_000L

/**
 * Receives a blob from the page in pieces. Only tokens issued for a download
 * the WebView itself reported are accepted, so a page cannot save on its own.
 */
object DownloadBridge {
    private class Job(
        val context: Context,
        val texts: AlertStrings,
        val mime: String?
    ) {
        @Volatile
        var sink: Downloads.Sink? = null
    }

    private val waiting = ConcurrentHashMap<String, Job>()
    private val writing = ConcurrentHashMap<String, Job>()

    fun expect(token: String, context: Context, texts: AlertStrings, mime: String?) {
        waiting[token] = Job(context, texts, mime)
    }

    /** True if no frame picked the download up. */
    fun abandon(token: String): Boolean = waiting.remove(token) != null

    @JavascriptInterface
    fun start(token: String, asked: String, type: String): Boolean {
        val job = waiting.remove(token) ?: return false
        val mime = type.ifBlank { job.mime.orEmpty() }
        val sink = Downloads.open(job.context, Downloads.blobName(asked, mime), mime)
        if (sink == null) {
            toast(job.context, job.texts.downloadFailed.format("storage"))
            return false
        }
        job.sink = sink
        writing[token] = job
        return true
    }

    @JavascriptInterface
    fun chunk(token: String, data: String): Boolean {
        val sink = writing[token]?.sink ?: return false
        return try {
            sink.out.write(Base64.decode(data, Base64.DEFAULT))
            true
        } catch (e: Exception) {
            fail(token)
            false
        }
    }

    @JavascriptInterface
    fun end(token: String) {
        val job = writing.remove(token) ?: return
        val sink = job.sink ?: return
        val text = if (sink.finish(true)) {
            job.texts.downloaded.format(sink.name)
        } else {
            job.texts.downloadFailed.format("storage")
        }
        toast(job.context, text)
    }

    @JavascriptInterface
    fun fail(token: String) {
        val job = writing.remove(token) ?: return
        job.sink?.finish(false)
        toast(job.context, job.texts.downloadFailed.format("blob"))
    }
}

/** Call once on a new WebView, before its first load. */
fun installDownloadBridge(webView: WebView) {
    webView.addJavascriptInterface(DownloadBridge, "MarkasDownloads")
    // Without it the hook still loads in onPageFinished, main frame only.
    runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(webView, DOWNLOAD_HOOK, setOf("*"))
        }
    }
}

/** Handles one WebView download event. [context] must outlive the screen. */
fun startDownload(
    webView: WebView,
    context: Context,
    texts: AlertStrings,
    slotId: String,
    proxyRule: String?,
    url: String,
    userAgent: String?,
    disposition: String?,
    mime: String?
) {
    toast(context, texts.downloading)
    when {
        url.startsWith("blob:") -> {
            val token = UUID.randomUUID().toString()
            DownloadBridge.expect(token, context, texts, mime)
            webView.evaluateJavascript(
                "window.__markasDl && window.__markasDl.get(" +
                    JSONObject.quote(url) + "," + JSONObject.quote(token) + ")",
                null
            )
            Handler(Looper.getMainLooper()).postDelayed({
                if (DownloadBridge.abandon(token)) {
                    toast(context, texts.downloadFailed.format("blob"))
                }
            }, BLOB_WAIT_MS)
        }
        url.startsWith("data:") -> {
            val key = url.take(80) + url.length
            webView.evaluateJavascript(
                "window.__markasDl ? window.__markasDl.name(" +
                    JSONObject.quote(key) + ") : ''"
            ) { json ->
                val asked = runCatching {
                    JSONTokener(json).nextValue() as? String
                }.getOrNull()
                CoroutineScope(Dispatchers.IO).launch {
                    saveDataUrl(context, texts, url, asked, mime)
                }
            }
        }
        else -> {
            // Cookie (ProfileStore) and page URL are read on the UI thread.
            val cookie = slotCookie(slotId, url)
            val referer = webView.url?.let { Uri.parse(it) }
                ?.takeIf { it.scheme == "https" }
                ?.let { "https://${it.authority}/" }
            CoroutineScope(Dispatchers.IO).launch {
                Downloads.downloadHttp(
                    context, url, userAgent, disposition, mime,
                    cookie, referer, proxyRule
                ).fold(
                    { toast(context, texts.downloaded.format(it)) },
                    { toast(context, texts.downloadFailed.format(it.message)) }
                )
            }
        }
    }
}

/** Cookies of this slot's own profile for [url]. UI thread only. */
private fun slotCookie(slotId: String, url: String): String? = try {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        ProfileStore.getInstance()
            .getProfile(WebProfiles.profileName(slotId))
            ?.cookieManager?.getCookie(url)
    } else {
        CookieManager.getInstance().getCookie(url)
    }
} catch (e: Exception) {
    null
}

private fun saveDataUrl(
    context: Context,
    texts: AlertStrings,
    url: String,
    asked: String?,
    mime: String?
) {
    val saved = runCatching {
        val comma = url.indexOf(',')
        val meta = url.substring(5, comma)
        val payload = url.substring(comma + 1)
        val bytes = if (meta.endsWith(";base64")) {
            Base64.decode(payload, Base64.DEFAULT)
        } else {
            URLDecoder.decode(payload.replace("+", "%2B"), "UTF-8").toByteArray()
        }
        val type = meta.substringBefore(';').ifEmpty { mime.orEmpty() }
        val sink = Downloads.open(context, Downloads.blobName(asked, type), type)
            ?: error("storage")
        val written = runCatching { sink.out.write(bytes) }.isSuccess
        check(sink.finish(written)) { "storage" }
        sink.name
    }
    toast(
        context,
        saved.fold(
            { texts.downloaded.format(it) },
            { texts.downloadFailed.format(it.message) }
        )
    )
}

private fun toast(context: Context, text: String) {
    Handler(Looper.getMainLooper()).post {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }
}
