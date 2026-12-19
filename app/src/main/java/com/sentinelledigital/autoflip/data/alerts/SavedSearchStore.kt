package com.sentinelledigital.autoflip.data.alerts

import android.content.Context
import com.sentinelledigital.autoflip.domain.engine.AlertEvent
import com.sentinelledigital.autoflip.domain.engine.SearchAlertState
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Local durable store for saved searches, alert states and alert history.
 * Stored as JSON in SharedPreferences so the WorkManager worker can run
 * while the app is closed or the user is not signed in.
 */
object SavedSearchStore {
    private const val PREF_NAME = "autoflip_saved_searches"
    private const val KEY_SEARCHES = "saved_searches_v1"
    private const val KEY_HISTORY = "alert_history_v1"
    private const val STATE_PREFIX = "alert_state_"
    const val MAX_HISTORY = 200

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun loadSearches(context: Context): List<SavedSearch> {
        val raw = prefs(context).getString(KEY_SEARCHES, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedSearch>>(raw) }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveSearches(context: Context, searches: List<SavedSearch>) {
        prefs(context).edit().putString(KEY_SEARCHES, json.encodeToString(searches.take(50))).apply()
    }

    @Synchronized
    fun upsertSearch(context: Context, search: SavedSearch): List<SavedSearch> {
        val normalized = search.normalized()
        val current = loadSearches(context)
        val next = if (current.any { it.id == normalized.id }) {
            current.map { if (it.id == normalized.id) normalized else it }
        } else {
            current + normalized
        }
        saveSearches(context, next)
        return next
    }

    @Synchronized
    fun deleteSearch(context: Context, searchId: String): List<SavedSearch> {
        val next = loadSearches(context).filterNot { it.id == searchId }
        saveSearches(context, next)
        prefs(context).edit()
            .remove(STATE_PREFIX + searchId)
            .putString(KEY_HISTORY, json.encodeToString(loadHistory(context).filterNot { it.searchId == searchId }))
            .apply()
        return next
    }

    fun hasActiveSearches(context: Context): Boolean = loadSearches(context).any { it.isActive }

    @Synchronized
    fun loadState(context: Context, searchId: String): SearchAlertState {
        val raw = prefs(context).getString(STATE_PREFIX + searchId, null)
            ?: return SearchAlertState(searchId = searchId)
        return runCatching { json.decodeFromString<SearchAlertState>(raw) }
            .getOrDefault(SearchAlertState(searchId = searchId))
    }

    @Synchronized
    fun saveState(context: Context, state: SearchAlertState) {
        prefs(context).edit()
            .putString(STATE_PREFIX + state.searchId, json.encodeToString(state))
            .apply()
    }

    @Synchronized
    fun loadHistory(context: Context): List<AlertEvent> {
        val raw = prefs(context).getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AlertEvent>>(raw) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.createdAtMs }
    }

    @Synchronized
    fun appendHistory(context: Context, events: List<AlertEvent>): List<AlertEvent> {
        if (events.isEmpty()) return loadHistory(context)
        val current = loadHistory(context)
        val existingIds = current.map { it.id }.toSet()
        val merged = (events.filterNot { it.id in existingIds } + current)
            .sortedByDescending { it.createdAtMs }
            .take(MAX_HISTORY)
        prefs(context).edit().putString(KEY_HISTORY, json.encodeToString(merged)).apply()
        return merged
    }

    @Synchronized
    fun markHistoryRead(context: Context, eventId: String?, all: Boolean = false): List<AlertEvent> {
        val updated = loadHistory(context).map { event ->
            if (all || event.id == eventId) event.copy(read = true) else event
        }
        prefs(context).edit().putString(KEY_HISTORY, json.encodeToString(updated)).apply()
        return updated
    }

    @Synchronized
    fun clearHistory(context: Context) {
        prefs(context).edit().remove(KEY_HISTORY).apply()
    }

    fun newSearchId(): String = "srch_${UUID.randomUUID().toString().take(8)}"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
