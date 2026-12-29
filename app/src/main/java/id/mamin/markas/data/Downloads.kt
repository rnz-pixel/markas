package com.markas.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves slot downloads to the public Download folder. Downloads run over
 * HttpURLConnection (never DownloadManager) so the slot's proxy and its
 * profile cookies apply and the real IP cannot leak around the proxy.
 */
object Downloads {

    /** A file being written to Download. Call [finish] exactly once. */
    class Sink(
        val name: String,
        val mime: String,
        /** Content URI for "open"; null on Android 9 and older. */
        val uri: Uri?,
        val out: OutputStream,
        private val commit: (Boolean) -> Unit
    ) {
        fun finish(ok: Boolean): Boolean {
            val closed = runCatching { out.close() }.isSuccess
            val success = ok && closed
            return runCatching { commit(success) }.isSuccess && success
        }
    }

    fun fileName(url: String, contentDisposition: String?, mime: String?): String =
        dispositionName(contentDisposition)
            ?: URLUtil.guessFileName(url, contentDisposition, mime)

    /** The name a Content-Disposition header asks for, if any. */
    fun dispositionName(header: String?): String? {
        if (header == null) return null
        val encoded = Regex(
            "filename\\*\\s*=\\s*[\\w-]*'[\\w-]*'([^;]+)",
            RegexOption.IGNORE_CASE
        ).find(header)?.groupValues?.get(1)
        if (encoded != null) {
            val decoded = runCatching {
                URLDecoder.decode(encoded.trim().replace("+", "%2B"), "UTF-8")
            }.getOrNull()
            if (decoded != null) return clean(decoded)
        }
        val plain = Regex(
            "filename\\s*=\\s*(?:\"([^\"]*)\"|([^;]+))",
            RegexOption.IGNORE_CASE
        ).find(header) ?: return null
        return clean(plain.groups[1]?.value ?: plain.groups[2]?.value)
    }

    /** Name for a blob:/data: file: the link's own, else a dated one. */
    fun blobName(asked: String?, mime: String?): String {
        clean(asked)?.let { return it }
        val extension = mime?.substringBefore(';')
            ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?: "bin"
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return "muse-$stamp.$extension"
    }

    private fun clean(name: String?): String? =
        name?.substringAfterLast('/')
            ?.replace(Regex("[\\\\:*?\"<>|\\p{Cntrl}]"), "_")
            ?.trim()?.trim('.')
            ?.ifBlank { null }

    /**
     * A MIME type that agrees with the name. Android renames a file whose
     * type does not match its extension (app.apk would become app.apk.zip).
     */
    private fun mimeFor(name: String, fallback: String?): String {
        val extension = name.substringAfterLast('.', "").lowercase(Locale.US)
        val type = if (extension.isEmpty()) {
            fallback?.substringBefore(';')?.trim()?.ifEmpty { null }
        } else {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        }
        return type ?: "application/octet-stream"
    }

    /** Opens a new file in the public Download folder, or null. */
    fun open(context: Context, name: String, mime: String?): Sink? = try {
        val type = mimeFor(name, mime)
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, type)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS
                )
                // Hidden until complete, so a half file is never opened.
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
            )
            val out = uri?.let { resolver.openOutputStream(it) }
            if (uri == null || out == null) {
                null
            } else {
                Sink(name, type, uri, out) { ok ->
                    if (ok) {
                        val done = ContentValues().apply {
                            put(MediaStore.Downloads.IS_PENDING, 0)
                        }
                        resolver.update(uri, done, null, null)
                    } else {
                        resolver.delete(uri, null, null)
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
            )
            dir.mkdirs()
            var file = File(dir, name)
            var copy = 1
            while (file.exists()) {
                file = File(dir, "${copy++}-$name")
            }
            val target = file
            Sink(target.name, type, null, target.outputStream()) { ok ->
                if (!ok) target.delete()
            }
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Downloads http(s) [url] with slot cookies + proxy. Blocking. Returns
     * the finished file, or a short reason on failure.
     */
    fun downloadHttp(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mime: String?,
        cookie: String?,
        referer: String?,
        proxyRule: String?,
        onProgress: (name: String, done: Long, total: Long) -> Unit
    ): Result<Sink> {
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
                    if (!referer.isNullOrBlank()) {
                        setRequestProperty("Referer", referer)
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
                    if (location == null || ++redirects > 5) {
                        error("redirect")
                    }
                    target = URL(target, location)
                    continue
                }
                if (code !in 200..299) error("HTTP $code")
                break
            }
            val disposition = contentDisposition?.ifBlank { null }
                ?: connection.getHeaderField("Content-Disposition")
            val type = mime?.ifBlank { null } ?: connection.contentType
            val name = fileName(target.toString(), disposition, type)
            val sink = open(context, name, type) ?: error("storage")
            val total = connection.contentLengthLong
            var complete = false
            try {
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        onProgress(sink.name, done, total)
                        val read = input.read(buffer)
                        if (read < 0) break
                        sink.out.write(buffer, 0, read)
                        done += read
                    }
                    if (total > 0 && done < total) error("incomplete")
                }
                complete = true
            } finally {
                if (!sink.finish(complete) && complete) error("storage")
            }
            Result.success(sink)
        } catch (e: Exception) {
            val reason = (e as? IllegalStateException)?.message
                ?: e.javaClass.simpleName
            Result.failure(IllegalStateException(reason))
        } finally {
            connection?.disconnect()
        }
    }
}
