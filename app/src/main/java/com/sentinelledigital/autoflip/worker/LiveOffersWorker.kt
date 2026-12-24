package com.sentinelledigital.autoflip.worker

import com.sentinelledigital.autoflip.data.catalog.VehicleCatalogLoader
import com.sentinelledigital.autoflip.data.groups.CommunityGroupStore
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sentinelledigital.autoflip.data.alerts.SavedSearchAlertRunner
import com.sentinelledigital.autoflip.data.alerts.SavedSearchStore
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.data.repository.AutoFlipDataSource
import com.sentinelledigital.autoflip.data.repository.AutoFlipRepository
import com.sentinelledigital.autoflip.data.repository.LocalAutoFlipDataSource
import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.BelgianRegion
import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import com.sentinelledigital.autoflip.domain.engine.LiveListingStockBuilder
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Legacy single "Veille Live" watch kept for backward compatibility. */
object LiveWatchPrefs {
    private const val PREF_NAME = "autoflip_live_watch"
    private const val KEY_ENABLED = "watch_enabled"
    private const val KEY_QUERY = "watch_query"
    private const val KEY_COUNTRY = "watch_country"
    private const val KEY_BUDGET = "watch_budget"
    private const val KEY_COMMERCIAL = "watch_commercial"
    private const val KEY_SEEN_URLS = "seen_urls"
    private const val KEY_AUTO_SAVE = "auto_save_stock"
    private const val KEY_ONLY_REAL_DEALS = "only_real_deals"
    private const val KEY_TARGET_MARKET = "target_market"
    private const val KEY_BE_REGION = "be_region"

    fun saveConfig(
        context: Context,
        query: String,
        country: String,
        maxBudget: String,
        includeCommercial: Boolean,
        enabled: Boolean,
        seenUrls: Set<String>
    ) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val mergedSeen = if (seenUrls.isNotEmpty()) {
            seenUrls.take(300).toSet()
        } else {
            prefs.getStringSet(KEY_SEEN_URLS, emptySet()).orEmpty()
        }
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_QUERY, query.ifBlank { "voitures occasion et utilitaires bonnes affaires" })
            .putString(KEY_COUNTRY, country.ifBlank { "Tous" })
            .putString(KEY_BUDGET, maxBudget)
            .putBoolean(KEY_COMMERCIAL, includeCommercial)
            .putStringSet(KEY_SEEN_URLS, mergedSeen)
            .apply()
    }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun readQuery(context: Context): String =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_QUERY, "voitures occasion et utilitaires bonnes affaires")
            .orEmpty()

    fun readCountry(context: Context): String =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_COUNTRY, "Tous")
            .orEmpty()

    fun readBudget(context: Context): String =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BUDGET, "")
            .orEmpty()

    fun readIncludeCommercial(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_COMMERCIAL, true)

    /** When on, the live watch adds fresh listings to the stock automatically. */
    fun isAutoSaveEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_SAVE, false)

    fun saveAutoSave(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_SAVE, enabled)
            .apply()
    }

    /** When on (default), alerts only fire for "vraies bonnes affaires" (≥ 10 % under real comparables). */
    fun isOnlyRealDeals(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ONLY_REAL_DEALS, true)

    fun saveOnlyRealDeals(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ONLY_REAL_DEALS, enabled).apply()
    }

    fun readTargetMarket(context: Context): String =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_TARGET_MARKET, "BE").orEmpty().ifBlank { "BE" }

    fun saveTargetMarket(context: Context, market: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_TARGET_MARKET, market).apply()
    }

    fun readRegion(context: Context): BelgianRegion = BelgianRegion.fromName(
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_BE_REGION, null)
    )

    fun saveRegion(context: Context, region: BelgianRegion) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString(KEY_BE_REGION, region.name).apply()
    }

    fun readSeenUrls(context: Context): Set<String> =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_SEEN_URLS, emptySet())
            .orEmpty()

    fun saveSeenUrls(context: Context, urls: Set<String>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_SEEN_URLS, urls.take(300).toSet())
            .apply()
    }
}

object LiveOffersScheduler {
    private const val UNIQUE_WORK_NAME = "autoflip_background_live_watch"

    /** Keeps the periodic worker in sync with the legacy watch and saved searches. */
    fun scheduleBackgroundWatch(context: Context, legacyEnabled: Boolean) {
        if (legacyEnabled || SavedSearchStore.hasActiveSearches(context)) {
            enqueuePeriodic(context)
        } else {
            cancel(context)
        }
    }

    /** Call after saving, editing, enabling or deleting a saved search. */
    fun scheduleIfNeeded(context: Context) {
        if (LiveWatchPrefs.isEnabled(context) || SavedSearchStore.hasActiveSearches(context)) {
            enqueuePeriodic(context)
        } else {
            cancel(context)
        }
    }

    private fun enqueuePeriodic(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // 15 min is the Android minimum for periodic work. Each saved search has its own
        // frequency timer checked inside the worker (15 min / 1 h / 6 h / 24 h).
        val request = PeriodicWorkRequestBuilder<LiveOffersWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    private fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}

class LiveOffersWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        var shouldRetry = false
        VehicleCatalogLoader.ensureLoaded(applicationContext)
        // The user's Telegram channels are searched too.
        CommunityGroupStore.loadGroups(applicationContext)

        if (LiveWatchPrefs.isEnabled(applicationContext)) {
            val legacyRetry = runCatching { runLegacyWatch() }.getOrDefault(true)
            if (legacyRetry) shouldRetry = true
        }

        val summary = runCatching {
            SavedSearchAlertRunner.runDue(applicationContext, System.currentTimeMillis())
        }.getOrNull()
        if (summary == null || summary.hasRetryableFailure) shouldRetry = true

        // Keeps the backend alert rules (FCM token, filters, enabled state) in sync.
        runCatching { ServerAlertSync.sync(applicationContext) }

        return if (shouldRetry && runAttemptCount < 3) Result.retry() else Result.success()
    }

    private suspend fun runLegacyWatch(): Boolean {
        val result = LiveMarketplaceFetcher.fetchMultiSiteListings(
            query = LiveWatchPrefs.readQuery(applicationContext),
            countryFilter = LiveWatchPrefs.readCountry(applicationContext),
            maxBudget = LiveWatchPrefs.readBudget(applicationContext),
            includeCommercial = LiveWatchPrefs.readIncludeCommercial(applicationContext)
        )

        val searchResult = result.getOrNull() ?: return true
        val seen = LiveWatchPrefs.readSeenUrls(applicationContext).toMutableSet()
        // Score against the resale market so "vraie bonne affaire" can be checked offline.
        val listings = CommercialOpportunityEngine.annotateAll(
            searchResult.listings,
            targetMarket = LiveWatchPrefs.readTargetMarket(applicationContext),
            region = LiveWatchPrefs.readRegion(applicationContext)
        )

        if (seen.isEmpty()) {
            LiveWatchPrefs.saveSeenUrls(
                applicationContext,
                listings.map { it.listingUrl.substringBefore("?").lowercase() }.toSet()
            )
            return false
        }

        val fresh = listings.filter {
            it.listingUrl.substringBefore("?").lowercase() !in seen
        }
        if (fresh.isNotEmpty()) {
            seen.addAll(fresh.map { it.listingUrl.substringBefore("?").lowercase() })
            LiveWatchPrefs.saveSeenUrls(applicationContext, seen)

            // Veille auto : ajoute les nouvelles annonces au stock (local ou compte cloud).
            val autoSaved = if (LiveWatchPrefs.isAutoSaveEnabled(applicationContext)) {
                runCatching { autoSaveFreshListings(fresh) }.getOrDefault(0)
            } else {
                0
            }

            val alertable = if (LiveWatchPrefs.isOnlyRealDeals(applicationContext)) RealDealEngine.filter(fresh) else fresh
            if (alertable.isEmpty()) return false
            val top = alertable.maxByOrNull { RealDealEngine.landedGapPercent(it) ?: -100.0 } ?: alertable.first()
            val dealSuffix = RealDealEngine.landedGapPercent(top)
                ?.takeIf { RealDealEngine.isRealDeal(top) }
                ?.let { " • ${it.toInt()} % sous le marché" }.orEmpty()
            val priceLabel = if (top.askingPrice > 0) {
                "${ProfitabilityEngine.formatEuroInt(top.askingPrice)} €"
            } else {
                "Prix à voir"
            }
            val title = when {
                dealSuffix.isNotEmpty() && alertable.size == 1 -> "Vraie bonne affaire ${top.sourcePlatform}"
                dealSuffix.isNotEmpty() -> "${alertable.size} vraies bonnes affaires"
                alertable.size == 1 -> "Nouvelle offre ${top.sourcePlatform}"
                else -> "${alertable.size} nouvelles offres auto"
            }
            val savedSuffix = if (autoSaved > 0) " • $autoSaved ajoutée(s) au stock" else ""
            val body = "${top.title} ($priceLabel) • ${top.originCountry}$dealSuffix$savedSuffix — appuie pour voir si ça vaut le coup."
            OfferNotificationManager.showNewOfferPopup(
                context = applicationContext,
                title = title,
                message = body,
                listingUrl = top.listingUrl
            )
        }
        return false
    }

    /**
     * Adds fresh listings to the active stock from the background. Uses the signed-in cloud account
     * when available, otherwise the local stock file. Duplicates are skipped.
     */
    private suspend fun autoSaveFreshListings(fresh: List<LiveWebListing>): Int {
        if (fresh.isEmpty()) return 0
        val signedInUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val dataSource: AutoFlipDataSource
        val userId: String
        if (signedInUser != null) {
            val cloud = runCatching { AutoFlipRepository(applicationContext) as AutoFlipDataSource }.getOrNull()
            if (cloud != null) {
                dataSource = cloud
                userId = signedInUser.uid
            } else {
                dataSource = LocalAutoFlipDataSource(applicationContext)
                userId = "local_open_user"
            }
        } else {
            dataSource = LocalAutoFlipDataSource(applicationContext)
            userId = "local_open_user"
        }

        val existing = runCatching { dataSource.observeVehicles(userId).first() }.getOrElse { emptyList() }
        val knownUrls = existing.mapNotNull { it.listingUrl.trim().ifBlank { null } }.toMutableSet()
        val knownFingerprints = existing.map(LiveListingStockBuilder::fingerprint).toMutableSet()
        var saved = 0
        fresh.take(5).forEach { listing ->
            val url = listing.listingUrl.trim()
            if (url.isNotBlank() && url in knownUrls) return@forEach
            val built = LiveListingStockBuilder.build(listing, targetMarginPercent = 15.0)
            val fingerprint = LiveListingStockBuilder.fingerprint(built.vehicle)
            if (fingerprint in knownFingerprints) return@forEach
            val flags = AntiScamRadarEngine.autoDetectFlags(
                vehicle = built.vehicle,
                marketMedianPrice = null,
                rawListingText = "${built.rawSummary} ${listing.scamFlags.joinToString(" ")}"
            )
            dataSource.saveAnalyzedVehicleBundle(
                vehicle = built.vehicle,
                rawListingText = built.rawSummary,
                sourceFormat = ListingSourceFormat.TEXT,
                extractionMode = "AUTO_WATCH",
                initialFlags = flags
            ).onSuccess {
                saved++
                knownFingerprints += fingerprint
                if (url.isNotBlank()) knownUrls += url
            }
        }
        return saved
    }
}
