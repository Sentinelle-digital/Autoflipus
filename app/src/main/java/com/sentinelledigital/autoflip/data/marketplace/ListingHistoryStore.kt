package com.sentinelledigital.autoflip.data.marketplace

import android.content.Context
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEntry
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Persists [ListingHistoryEntry] per advert so price drops and days online survive restarts. */
class ListingHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), ListingHistoryEntry.serializer())
    private val lock = Any()
    private var cache: Map<String, ListingHistoryEntry>? = null

    private fun load(): Map<String, ListingHistoryEntry> = cache ?: run {
        val raw = prefs.getString(KEY_HISTORY, null)
        val loaded = raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
        cache = loaded
        loaded
    }

    /** Records [listings] (new prices, first sightings) and returns them enriched with their history. */
    fun observe(listings: List<LiveWebListing>, nowMs: Long = System.currentTimeMillis()): List<LiveWebListing> =
        synchronized(lock) {
            val (updated, enriched) = ListingHistoryEngine.observe(load(), listings, nowMs)
            cache = updated
            prefs.edit().putString(KEY_HISTORY, json.encodeToString(serializer, updated)).apply()
            enriched
        }

    /** Applies known history without recording a new sighting (cached results). */
    fun enrich(listings: List<LiveWebListing>): List<LiveWebListing> = synchronized(lock) {
        val history = load()
        val speeds = ListingHistoryEngine.modelSpeeds(history)
        listings.map { listing -> history[ListingHistoryEngine.key(listing)]?.let { ListingHistoryEngine.apply(listing, it, speeds) } ?: listing }
    }

    private companion object {
        const val PREF_NAME = "autoflip_listing_history"
        const val KEY_HISTORY = "history_v1"
    }
}
