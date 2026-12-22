package id.mamin.markas.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Minimal Supabase REST client (GoTrue Auth + PostgREST) over
 * HttpURLConnection, matching the app's lightweight no-SDK style.
 *
 * Only the publishable key is ever sent as the apikey header. A signed-in
 * user's access token travels as the Bearer token, and every table is
 * protected by row level security on the server.
 */
class SupabaseClient(
    baseUrl: String,
    private val publishableKey: String
) {
    private val baseUrl: String = baseUrl.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && publishableKey.isNotBlank()

    data class Response(
        val statusCode: Int,
        val body: String,
        val headers: Map<String, String> = emptyMap()
    ) {
        val isSuccess: Boolean get() = statusCode in 200..299

        fun jsonObject(): JSONObject? = try {
            if (body.isBlank()) null else JSONObject(body)
        } catch (e: Exception) {
            null
        }

        fun jsonArray(): JSONArray? = try {
            if (body.isBlank()) null else JSONArray(body)
        } catch (e: Exception) {
            null
        }

        /** Best readable message from a GoTrue or PostgREST error body. */
        fun errorMessage(): String {
            val obj = jsonObject()
            if (obj != null) {
                for (field in listOf("msg", "message", "error_description", "error", "hint")) {
                    val value = obj.optString(field).trim()
                    if (value.isNotBlank()) return value
                }
            }
            return "HTTP $statusCode"
        }
    }

    suspend fun authPost(path: String, payload: JSONObject, accessToken: String? = null): Response =
        request(method = "POST", path = "/auth/v1$path", payload = payload, accessToken = accessToken)

    suspend fun restGet(pathAndQuery: String, accessToken: String): Response =
        request(method = "GET", path = "/rest/v1$pathAndQuery", payload = null, accessToken = accessToken)

    /** Exact row count via PostgREST Content-Range, fetching one row max. */
    suspend fun restCount(pathAndQuery: String, accessToken: String): Response =
        request(
            method = "GET",
            path = "/rest/v1$pathAndQuery",
            payload = null,
            accessToken = accessToken,
            prefer = "count=exact"
        )

    suspend fun restPost(
        pathAndQuery: String,
        payload: JSONObject,
        accessToken: String,
        prefer: String
    ): Response = request(
        method = "POST",
        path = "/rest/v1$pathAndQuery",
        payload = payload,
        accessToken = accessToken,
        prefer = prefer
    )

    suspend fun restPatch(
        pathAndQuery: String,
        payload: JSONObject,
        accessToken: String,
        prefer: String
    ): Response = request(
        method = "PATCH",
        path = "/rest/v1$pathAndQuery",
        payload = payload,
        accessToken = accessToken,
        prefer = prefer
    )

    suspend fun restDelete(pathAndQuery: String, accessToken: String): Response =
        request(
            method = "DELETE",
            path = "/rest/v1$pathAndQuery",
            payload = null,
            accessToken = accessToken,
            prefer = "return=minimal"
        )

    private suspend fun request(
        method: String,
        path: String,
        payload: JSONObject?,
        accessToken: String?,
        prefer: String? = null
    ): Response = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("apikey", publishableKey)
                setRequestProperty(
                    "Authorization",
                    "Bearer ${accessToken?.takeIf { it.isNotBlank() } ?: publishableKey}"
                )
                setRequestProperty("Accept", "application/json")
                if (prefer != null) setRequestProperty("Prefer", prefer)
                if (payload != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            if (payload != null) {
                connection.outputStream.use { out ->
                    out.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            } ?: ""
            val headers = connection.headerFields.entries
                .filter { it.key != null }
                .associate { it.key.lowercase() to it.value.joinToString(",") }
            Response(statusCode = status, body = body, headers = headers)
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 20_000

        fun encode(value: String): String =
            URLEncoder.encode(value, Charsets.UTF_8.name())
    }
}
