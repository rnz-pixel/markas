package id.mamin.markas.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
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
            keepAlive = prefs[Keys.KEEP_ALIVE] ?: true
        )
    }

    suspend fun saveSlots(slots: List<Slot>) {
        appContext.dataStore.edit { it[Keys.SLOTS] = encodeSlots(slots) }
    }

    suspend fun saveDrafts(drafts: List<BroadcastDraft>) {
        appContext.dataStore.edit { it[Keys.DRAFTS] = encodeDrafts(drafts) }
    }

    suspend fun saveSettings(settings: AppSettings) {
        appContext.dataStore.edit {
            it[Keys.LANGUAGE] = settings.language
            it[Keys.THEME] = settings.theme
            it[Keys.KEEP_ALIVE] = settings.keepAlive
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
                    sessionActive = o.optBoolean("sessionActive", false)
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
}
