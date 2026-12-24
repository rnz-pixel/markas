package com.markas.app.data

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Per-slot WebView profile isolation via androidx.webkit multi-profile.
 *
 * When the device WebView supports MULTI_PROFILE, each slot gets its own
 * profile (cookies, storage, cache fully separated). On older WebViews the
 * app falls back to the shared default profile and the UI says so honestly.
 */
object WebProfiles {

    fun profileName(slotId: String): String = "markas-slot-$slotId"

    fun isolationSupported(): Boolean = try {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    } catch (e: Exception) {
        false
    }

    /** Applies the slot profile to a fresh WebView. Returns true if isolated. */
    fun applyProfile(webView: WebView, slotId: String): Boolean {
        if (!isolationSupported()) return false
        return try {
            val name = profileName(slotId)
            WebViewCompat.setProfile(webView, name)
            ProfileStore.getInstance()
                .getOrCreateProfile(name)
                .cookieManager
                .setAcceptThirdPartyCookies(webView, true)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Clears one slot's web data in place. deleteProfile() throws
     * IllegalStateException while the profile is in use or was loaded
     * this process, so logout clears cookies/storage/geolocation on the
     * live profile instead; profile deletion is deferred to next launch.
     */
    fun clearSlot(slotId: String): Boolean {
        if (isolationSupported()) {
            return try {
                val profile = ProfileStore.getInstance()
                    .getProfile(profileName(slotId)) ?: return true
                profile.cookieManager.removeAllCookies(null)
                profile.cookieManager.flush()
                profile.webStorage.deleteAllData()
                profile.geolocationPermissions.clearAll()
                true
            } catch (e: Exception) {
                false
            }
        }
        return try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            false
        } catch (e: Exception) {
            false
        }
    }

    /** Deletes a profile; only safe before any slot opens this launch. */
    fun deleteProfile(slotId: String): Boolean {
        if (!isolationSupported()) return true
        return try {
            ProfileStore.getInstance().deleteProfile(profileName(slotId))
            true
        } catch (e: Exception) {
            false
        }
    }
}
