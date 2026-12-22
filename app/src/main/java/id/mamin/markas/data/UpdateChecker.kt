package id.mamin.markas.data

import java.io.BufferedReader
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
    val isNewer: Boolean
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
            LatestRelease(
                tagName = tag,
                htmlUrl = url,
                isNewer = compareVersions(tag, AppInfo.VERSION_NAME) > 0
            )
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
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
