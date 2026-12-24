package com.markas.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class IpInfo(
    val ip: String,
    val city: String,
    val country: String,
    val isp: String,
    val vpnActive: Boolean
)

/** Public IP lookup + whether Android currently routes through a VPN. */
object IpChecker {

    fun isVpnActive(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    suspend fun fetch(context: Context, globalProxy: String = ""): IpInfo? = withContext(Dispatchers.IO) {
        val vpn = isVpnActive(context)
        var connection: HttpURLConnection? = null
        try {
            val proxy = ProxyManager.javaProxy(globalProxy)
            val url = URL("https://ipapi.co/json/")
            connection = ((if (proxy != null) {
                url.openConnection(proxy)
            } else {
                url.openConnection()
            }) as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "Markas/${AppInfo.VERSION_NAME}")
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader().readText()
            val json = JSONObject(body)
            val ip = json.optString("ip")
            if (ip.isBlank()) return@withContext null
            IpInfo(
                ip = ip,
                city = json.optString("city"),
                country = json.optString("country_name"),
                isp = json.optString("org"),
                vpnActive = vpn
            )
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
