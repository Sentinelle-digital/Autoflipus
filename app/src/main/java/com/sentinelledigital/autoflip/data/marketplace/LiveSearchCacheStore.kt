package com.sentinelledigital.autoflip.data.marketplace

import android.content.Context
import android.util.Log
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/** Filters and timestamp of the last sourcing page the user visited. */
data class CachedLiveView(
    val savedAtMs: Long = 0L,
    val rawQuery: String = "",
    val countryFilter: String = "Tous",
    val maxBudget: String = "",
    val includeCommercial: Boolean = true,
    val category: String = VehicleCategory.TOUTES.name,
    val minBudget: String = "",
    val euroFilter: String = EuroFilter.TOUTES.name,
    val sort: String = SourcingSort.PERTINENCE.name,
    val sourceKind: String = SourceKind.TOUTES.name,
    val language: String = SourcingLanguage.AUTO.name,
    val fuel: String = "Tous",
    val gearbox: String = "Toutes",
    val sellerFilter: String = "Tous",
    val minYear: String = "",
    val maxMileage: String = ""
)

/** Last saved sourcing page: raw scan result plus the filters shown on screen. */
data class CachedLiveSearch(
    val view: CachedLiveView = CachedLiveView(),
    val result: LiveWebSearchResult
)

/**
 * Local cache of the last live sourcing search. Reopening the app shows the cached listings
 * immediately while a fresh scan runs silently in the background.
 */
class LiveSearchCacheStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val resultAdapter = moshi.adapter(LiveWebSearchResult::class.java)
    private val viewAdapter = moshi.adapter(CachedLiveView::class.java)

    fun load(): CachedLiveSearch? {
        val rawResult = prefs.getString(KEY_RESULT, null) ?: return null
        val rawView = prefs.getString(KEY_VIEW, null)
        val result = runCatching { resultAdapter.fromJson(rawResult) }.getOrNull() ?: return null
        val view = rawView?.let { runCatching { viewAdapter.fromJson(it) }.getOrNull() } ?: CachedLiveView()
        return CachedLiveSearch(view = view, result = result)
    }

    fun save(result: LiveWebSearchResult, view: CachedLiveView) {
        runCatching {
            prefs.edit()
                .putString(KEY_RESULT, resultAdapter.toJson(result))
                .putString(KEY_VIEW, viewAdapter.toJson(view))
                .apply()
        }.onFailure { Log.w(TAG, "Cache save failed: ${it.javaClass.simpleName}") }
    }

    fun saveView(view: CachedLiveView) {
        runCatching {
            prefs.edit().putString(KEY_VIEW, viewAdapter.toJson(view)).apply()
        }.onFailure { Log.w(TAG, "Cache view save failed: ${it.javaClass.simpleName}") }
    }

    private companion object {
        const val TAG = "LiveSearchCache"
        const val PREF_NAME = "autoflip_live_search_cache"
        const val KEY_RESULT = "last_result_v1"
        const val KEY_VIEW = "last_view_v1"
    }
}
