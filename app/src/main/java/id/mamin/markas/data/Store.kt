package com.markas.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "markas_store")

/**
 * Local persistence via DataStore Preferences.
 * Slots and drafts are stored as JSON strings (org.json, no extra dependency).
 */
class MarkasStore(context: Context) {

    private val appContext = context.applicationContext

    private object Keys {
        val SLOTS = stringPreferencesKey("slots_json")
        val DRAFTS = stringPreferencesKey("drafts_json")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val KEEP_ALIVE = booleanPreferencesKey("keep_alive")
        val WALLPAPER = stringPreferencesKey("wallpaper")
        val GLOBAL_PROXY = stringPreferencesKey("global_proxy")
        val WARM_WEBVIEWS = intPreferencesKey("warm_webviews")
        val TEAM_SESSION = stringPreferencesKey("team_session_json")
        val PENDING_PROFILE_DELETIONS = stringPreferencesKey("pending_profile_deletions")
    }

    val slots: Flow<List<Slot>> = appContext.dataStore.data.map { prefs ->
        decodeSlots(prefs[Keys.SLOTS])
    }

    val drafts: Flow<List<BroadcastDraft>> = appContext.dataStore.data.map { prefs ->
        decodeDrafts(prefs[Keys.DRAFTS])
    }

    val settings: Flow<AppSettings> = appContext.dataStore.data.map { prefs ->
        AppSettings(
            language = prefs[Keys.LANGUAGE] ?: "id",
            theme = prefs[Keys.THEME] ?: "dark",
            keepAlive = prefs[Keys.KEEP_ALIVE] ?: true,
            wallpaper = prefs[Keys.WALLPAPER] ?: "aurora",
            globalProxy = prefs[Keys.GLOBAL_PROXY] ?: "",
            warmWebViews = (prefs[Keys.WARM_WEBVIEWS] ?: 3).let { if (it in listOf(1, 3, 5)) it else if (it == 0) 0 else 3 }
        )
    }

    /** Supabase team session, or null when signed out of the team feature. */
    val teamSession: Flow<TeamSession?> = appContext.dataStore.data.map { prefs ->
        decodeTeamSession(prefs[Keys.TEAM_SESSION])
    }

    suspend fun saveTeamSession(session: TeamSession) {
        appContext.dataStore.edit { it[Keys.TEAM_SESSION] = encodeTeamSession(session) }
    }

    suspend fun clearTeamSession() {
        appContext.dataStore.edit { it.remove(Keys.TEAM_SESSION) }
    }

    /** Slot IDs whose WebView profile must be deleted next launch. */
    val pendingProfileDeletions: Flow<List<String>> =
        appContext.dataStore.data.map { prefs ->
            prefs[Keys.PENDING_PROFILE_DELETIONS]
                ?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        }

    suspend fun addPendingProfileDeletion(slotId: String) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_PROFILE_DELETIONS]
                ?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            if (slotId !in current) {
                prefs[Keys.PENDING_PROFILE_DELETIONS] =
                    (current + slotId).joinToString(",")
            }
        }
    }

    suspend fun clearPendingProfileDeletions() {
        appContext.dataStore.edit { it.remove(Keys.PENDING_PROFILE_DELETIONS) }
    }

    suspend fun saveSlots(slots: List<Slot>) {
        appContext.dataStore.edit { it[Keys.SLOTS] = encodeSlots(slots) }
    }

    /**
     * Read-modify-write slots inside one DataStore edit, so back-to-back
     * updates (e.g. proxy then name from the edit dialog) cannot clobber
     * each other by both computing from a stale list.
     */
    suspend fun updateSlots(transform: (List<Slot>) -> List<Slot>) {
        appContext.dataStore.edit { prefs ->
            val current = decodeSlots(prefs[Keys.SLOTS])
            prefs[Keys.SLOTS] = encodeSlots(transform(current))
        }
    }

    suspend fun saveDrafts(drafts: List<BroadcastDraft>) {
        appContext.dataStore.edit { it[Keys.DRAFTS] = encodeDrafts(drafts) }
    }

    suspend fun saveSettings(settings: AppSettings) {
        appContext.dataStore.edit {
            it[Keys.LANGUAGE] = settings.language
            it[Keys.THEME] = settings.theme
            it[Keys.KEEP_ALIVE] = settings.keepAlive
            it[Keys.WALLPAPER] = settings.wallpaper
            it[Keys.GLOBAL_PROXY] = settings.globalProxy
            it[Keys.WARM_WEBVIEWS] = settings.warmWebViews
        }
    }

    // --- JSON codecs (defensive: bad data decodes to empty, never crashes) ---

    private fun encodeSlots(slots: List<Slot>): String {
        val array = JSONArray()
        for (slot in slots) {
            array.put(
                JSONObject()
                    .put("id", slot.id)
                    .put("name", slot.name)
                    .put("colorIndex", slot.colorIndex)
                    .put("createdAt", slot.createdAt)
                    .put("lastOpenedAt", slot.lastOpenedAt)
                    .put("openCount", slot.openCount)
                    .put("totalDurationMs", slot.totalDurationMs)
                    .put("sessionActive", slot.sessionActive)
                    .put("proxy", slot.proxy)
                    .put("avatarShape", slot.avatarShape)
                    .put("icon", slot.icon)
                    .put("usagePercent", slot.usagePercent)
                    .put("usageReset", slot.usageReset)
                    .put("usageCheckedAt", slot.usageCheckedAt)
            )
        }
        return array.toString()
    }

    private fun decodeSlots(json: String?): List<Slot> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Slot(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    colorIndex = o.optInt("colorIndex", 0),
                    createdAt = o.optLong("createdAt", 0L),
                    lastOpenedAt = o.optLong("lastOpenedAt", 0L),
                    openCount = o.optInt("openCount", 0),
                    totalDurationMs = o.optLong("totalDurationMs", 0L),
                    sessionActive = o.optBoolean("sessionActive", false),
                    proxy = o.optString("proxy", ""),
                    avatarShape = o.optInt("avatarShape", 0),
                    icon = o.optString("icon", ""),
                    usagePercent = o.optInt("usagePercent", -1),
                    usageReset = o.optString("usageReset", ""),
                    usageCheckedAt = o.optLong("usageCheckedAt", 0L)
                )
            }.filter { it.id.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun encodeDrafts(drafts: List<BroadcastDraft>): String {
        val array = JSONArray()
        for (draft in drafts) {
            array.put(
                JSONObject()
                    .put("id", draft.id)
                    .put("slotId", draft.slotId)
                    .put("message", draft.message)
                    .put("createdAt", draft.createdAt)
                    .put("status", draft.status.name)
            )
        }
        return array.toString()
    }

    private fun decodeDrafts(json: String?): List<BroadcastDraft> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                BroadcastDraft(
                    id = o.optString("id"),
                    slotId = o.optString("slotId"),
                    message = o.optString("message"),
                    createdAt = o.optLong("createdAt", 0L),
                    status = try {
                        DraftStatus.valueOf(o.optString("status", "QUEUED"))
                    } catch (e: Exception) {
                        DraftStatus.QUEUED
                    }
                )
            }.filter { it.id.isNotBlank() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun encodeTeamSession(session: TeamSession): String =
        JSONObject()
            .put("userId", session.userId)
            .put("email", session.email)
            .put("displayName", session.displayName)
            .put("accessToken", session.accessToken)
            .put("refreshToken", session.refreshToken)
            .put("expiresAtEpochSeconds", session.expiresAtEpochSeconds)
            .toString()

    private fun decodeTeamSession(json: String?): TeamSession? {
        if (json.isNullOrBlank()) return null
        return try {
            val o = JSONObject(json)
            val session = TeamSession(
                userId = o.optString("userId"),
                email = o.optString("email"),
                displayName = o.optString("displayName"),
                accessToken = o.optString("accessToken"),
                refreshToken = o.optString("refreshToken"),
                expiresAtEpochSeconds = o.optLong("expiresAtEpochSeconds", 0L)
            )
            session.takeIf { it.userId.isNotBlank() && it.accessToken.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }
}
