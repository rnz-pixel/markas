package com.markas.app.data

import android.content.Context
import android.os.Build
import java.io.BufferedReader
import java.io.File
import java.security.MessageDigest
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Latest GitHub Release of the Markas repo, for the in-app update check. */
data class LatestRelease(
    val tagName: String,
    val htmlUrl: String,
    val isNewer: Boolean,
    /** Direct APK asset for this device ABI, when the release carries one. */
    val apkUrl: String? = null,
    val apkName: String? = null,
    val checksumsUrl: String? = null
)

/**
 * Checks GitHub Releases for a newer Markas version. Read-only, no account
 * data leaves the device; the user decides whether to open the release.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/rnz-pixel/markas/releases/latest"

    suspend fun check(): LatestRelease? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val body = connection.inputStream.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            val url = json.optString("html_url").trim()
            if (tag.isBlank() || url.isBlank()) return@withContext null
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            var apkName: String? = null
            var checksumsUrl: String? = null
            val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val download = asset.optString("browser_download_url")
                    when {
                        name == "checksums.txt" -> checksumsUrl = download
                        name.endsWith("-$abi-release.apk") -> {
                            apkUrl = download
                            apkName = name
                        }
                        name.endsWith("-universal-release.apk") && apkUrl == null -> {
                            apkUrl = download
                            apkName = name
                        }
                    }
                }
            }
            LatestRelease(
                tagName = tag,
                htmlUrl = url,
                isNewer = compareVersions(tag, AppInfo.VERSION_NAME) > 0,
                apkUrl = apkUrl,
                apkName = apkName,
                checksumsUrl = checksumsUrl
            )
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Download the release APK into cache and verify its SHA-256 against
     * the release checksums.txt when available. Returns the verified file,
     * or null on any failure (nothing is installed automatically).
     */
    suspend fun downloadApk(
        context: Context,
        release: LatestRelease,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val apkUrl = release.apkUrl ?: return@withContext null
        val apkName = release.apkName ?: "markas-update.apk"
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Keep only the newest update file; older APKs are dead
            // weight once a newer release exists.
            dir.listFiles()?.forEach { old ->
                if (old.name != apkName) old.delete()
            }
            val target = File(dir, apkName)
            downloadTo(apkUrl, target, onProgress) ?: return@withContext null
            val checksumsUrl = release.checksumsUrl
            if (!checksumsUrl.isNullOrBlank()) {
                val expected = fetchText(checksumsUrl)
                    ?.lineSequence()
                    ?.firstOrNull { it.trim().endsWith(apkName) }
                    ?.trim()
                    ?.substringBefore(' ')
                    ?.lowercase()
                if (!expected.isNullOrBlank() && sha256(target) != expected) {
                    target.delete()
                    return@withContext null
                }
            }
            target
        } catch (e: Exception) {
            null
        }
    }

    private fun downloadTo(url: String, target: File, onProgress: (Float) -> Unit): File? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            if (connection.responseCode !in 200..299) return null
            val total = connection.contentLengthLong
            var copied = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) onProgress(copied.toFloat() / total)
                    }
                }
            }
            if (copied == 0L) null else target
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun fetchText(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Numeric dotted-version compare; a leading v on either side is ignored. */
    internal fun compareVersions(a: String, b: String): Int {
        fun parts(version: String): List<Int> =
            version.trim().removePrefix("v").removePrefix("V")
                .split(".")
                .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val left = parts(a)
        val right = parts(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = (left.getOrElse(i) { 0 }) - (right.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }
}
