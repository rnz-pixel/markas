package com.markas.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.URLUtil
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Saves slot downloads to the public Download folder. Downloads run over
 * HttpURLConnection (never DownloadManager) so the slot's proxy and its
 * profile cookies apply and the real IP cannot leak around the proxy.
 */
object Downloads {

    fun fileName(url: String, contentDisposition: String?, mime: String?): String =
        URLUtil.guessFileName(url, contentDisposition, mime)

    private fun openOutput(
        context: Context,
        name: String,
        mime: String?
    ): OutputStream? {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                if (!mime.isNullOrBlank()) {
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                }
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS
                )
            }
            val uri: Uri = context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            ) ?: return null
            return context.contentResolver.openOutputStream(uri)
        }
        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS
        )
        dir.mkdirs()
        return File(dir, name).outputStream()
    }

    /** Downloads http(s) [url] with slot cookies + proxy. Blocking. */
    fun downloadHttp(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mime: String?,
        cookie: String?,
        proxyRule: String?
    ): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val proxy = proxyRule?.let { ProxyManager.javaProxy(it) }
            var target = URL(url)
            val originalHost = target.host
            var redirects = 0
            while (true) {
                connection?.disconnect()
                connection = ((if (proxy != null) {
                    target.openConnection(proxy)
                } else {
                    target.openConnection()
                }) as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    instanceFollowRedirects = false
                    if (!userAgent.isNullOrBlank()) {
                        setRequestProperty("User-Agent", userAgent)
                    }
                    // Cookies never follow a redirect to another host.
                    if (!cookie.isNullOrBlank() &&
                        target.host.equals(originalHost, ignoreCase = true)
                    ) {
                        setRequestProperty("Cookie", cookie)
                    }
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return false
                    if (++redirects > 5) return false
                    target = URL(target, location)
                    continue
                }
                if (code !in 200..299) return false
                break
            }
            val name = fileName(url, contentDisposition, mime)
            val out = openOutput(context, name, mime) ?: return false
            out.use { output ->
                connection.inputStream.use { it.copyTo(output) }
            }
            true
        } catch (e: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    /** Saves already-decoded bytes (blob:/data: downloads). */
    fun saveBytes(
        context: Context,
        name: String,
        mime: String?,
        bytes: ByteArray
    ): Boolean = try {
        val out = openOutput(context, name, mime) ?: return false
        out.use { it.write(bytes) }
        true
    } catch (e: Exception) {
        false
    }
}
