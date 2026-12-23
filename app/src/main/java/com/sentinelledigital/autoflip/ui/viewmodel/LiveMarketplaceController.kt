package com.sentinelledigital.autoflip.ui.viewmodel

import com.sentinelledigital.autoflip.domain.engine.ListingAuditPlan
import com.sentinelledigital.autoflip.domain.engine.ListingQualityGuard
import com.sentinelledigital.autoflip.domain.engine.QualityRemoval
import android.util.Log
import com.sentinelledigital.autoflip.data.ai.AiGateway
import com.sentinelledigital.autoflip.data.marketplace.CachedLiveView
import com.sentinelledigital.autoflip.data.marketplace.ListingHistoryStore
import com.sentinelledigital.autoflip.data.marketplace.LiveSearchCacheStore
import com.sentinelledigital.autoflip.domain.engine.BackendListingMerger
import com.sentinelledigital.autoflip.domain.engine.BelgianRegion
import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.ListingFreshness
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.VehicleModelCatalog
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCriteria
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "LiveMarketplace"
private const val MAX_REFERENCE_SEARCHES = 2
private const val REFERENCE_TTL_MS = 6L * 60 * 60 * 1000

/** Progress of a live scan while sources are still answering. */
data class LiveScanProgress(
    val listingsCount: Int,
    val sourcesCount: Int
)

private inline fun <reified T : Enum<T>> cacheEnumOrDefault(name: String, default: T): T =
    runCatching { enumValueOf<T>(name) }.getOrDefault(default)

/**
 * État et logique du sourcing live : filtres, recherche IA + backend, filtrage local,
 * veille périodique et détection des nouvelles annonces.
 * Extrait d'[AutoFlipViewModel] pour garder le ViewModel centré sur le stock, le CRM et l'IA.
 */
internal class LiveMarketplaceController(
    private val scope: CoroutineScope,
    private val aiService: AiGateway,
    private val backendListingLoader: (suspend () -> List<LiveWebListing>)?,
    private val searchCache: LiveSearchCacheStore? = null,
    private val historyStore: ListingHistoryStore? = null,
    /** When true, the in-app popup only fires for "vraies bonnes affaires". */
    private val onlyRealDealsProvider: () -> Boolean = { true },
    /** Belgian region of the reseller, for the registration tax shown on cards. */
    private val regionProvider: () -> BelgianRegion = { BelgianRegion.WALLONIE_BRUXELLES },
    /** Adverts whose price just dropped (compared with the previous scan). */
    private val onPriceDrops: (List<LiveWebListing>) -> Unit = {},
    private val targetMarketProvider: () -> String,
    /** False when the plan does not include the server Facebook sources (Business only). */
    private val facebookAllowedProvider: () -> Boolean = { true },
    private val onSyncWatchPrefs: (
        query: String,
        country: String,
        maxBudget: String,
        includeCommercial: Boolean,
        enabled: Boolean,
        seenUrls: Set<String>
    ) -> Unit,
    private val onNewListingsPopup: (List<LiveWebListing>) -> Unit,
    private val onFreshListingsDetected: (List<LiveWebListing>) -> Unit,
    private val onMessage: (String) -> Unit
) {
    private val _liveSearchQuery = MutableStateFlow("")
    val liveSearchQuery: StateFlow<String> = _liveSearchQuery.asStateFlow()

    /** What the quality agent removed from the last search (rules + AI sample). */
    private val _qualityRemoved = MutableStateFlow<List<QualityRemoval>>(emptyList())
    val qualityRemoved: StateFlow<List<QualityRemoval>> = _qualityRemoved.asStateFlow()

    private val _liveCountryFilter = MutableStateFlow("Tous")
    val liveCountryFilter: StateFlow<String> = _liveCountryFilter.asStateFlow()

    private val _liveMaxBudget = MutableStateFlow("")
    val liveMaxBudget: StateFlow<String> = _liveMaxBudget.asStateFlow()

    private val _liveIncludeCommercial = MutableStateFlow(true)
    val liveIncludeCommercial: StateFlow<Boolean> = _liveIncludeCommercial.asStateFlow()

    private val _liveMinBudget = MutableStateFlow("")
    val liveMinBudget: StateFlow<String> = _liveMinBudget.asStateFlow()

    private val _liveCategory = MutableStateFlow(VehicleCategory.TOUTES)
    val liveCategory: StateFlow<VehicleCategory> = _liveCategory.asStateFlow()

    private val _liveEuroFilter = MutableStateFlow(EuroFilter.TOUTES)
    val liveEuroFilter: StateFlow<EuroFilter> = _liveEuroFilter.asStateFlow()

    private val _liveSort = MutableStateFlow(SourcingSort.PERTINENCE)
    val liveSort: StateFlow<SourcingSort> = _liveSort.asStateFlow()

    private val _liveSourceKind = MutableStateFlow(SourceKind.TOUTES)
    val liveSourceKind: StateFlow<SourceKind> = _liveSourceKind.asStateFlow()

    private val _liveLanguage = MutableStateFlow(SourcingLanguage.AUTO)
    val liveLanguage: StateFlow<SourcingLanguage> = _liveLanguage.asStateFlow()

    private val _liveFuel = MutableStateFlow("Tous")
    val liveFuel: StateFlow<String> = _liveFuel.asStateFlow()

    private val _liveGearbox = MutableStateFlow("Toutes")
    val liveGearbox: StateFlow<String> = _liveGearbox.asStateFlow()

    private val _liveSellerFilter = MutableStateFlow("Tous")
    val liveSellerFilter: StateFlow<String> = _liveSellerFilter.asStateFlow()

    private val _liveMinYear = MutableStateFlow("")
    val liveMinYear: StateFlow<String> = _liveMinYear.asStateFlow()
    private val _liveMaxYear = MutableStateFlow("")
    val liveMaxYear: StateFlow<String> = _liveMaxYear.asStateFlow()

    private val _liveMaxMileage = MutableStateFlow("")
    val liveMaxMileage: StateFlow<String> = _liveMaxMileage.asStateFlow()

    private val _liveListingsState = MutableStateFlow<AiTaskState<LiveWebSearchResult>>(AiTaskState.Loading)
    val liveListingsState: StateFlow<AiTaskState<LiveWebSearchResult>> = _liveListingsState.asStateFlow()

    /** Non-null while a scan is running; counts grow as each site answers. */
    private val _liveScanProgress = MutableStateFlow<LiveScanProgress?>(null)
    val liveScanProgress: StateFlow<LiveScanProgress?> = _liveScanProgress.asStateFlow()

    /** Dernier résultat non filtré : les changements de filtres/tri s'appliquent sans réseau. */
    private var lastRawSearchResult: LiveWebSearchResult? = null
    private var lastCacheQuery: String? = null
    private var lastCacheCountry: String? = null
    private var lastCacheMaxBudget: String? = null
    private var lastCacheIncludeCommercial: Boolean? = null
    private var lastCacheCategory: VehicleCategory? = null
    private var lastCacheSavedAtMs: Long = 0L

    private val _isLiveWatchEnabled = MutableStateFlow(false)
    val isLiveWatchEnabled: StateFlow<Boolean> = _isLiveWatchEnabled.asStateFlow()

    private val _lastLiveSyncLabel = MutableStateFlow("En attente")
    val lastLiveSyncLabel: StateFlow<String> = _lastLiveSyncLabel.asStateFlow()

    private val _newDealsCount = MutableStateFlow(0)
    val newDealsCount: StateFlow<Int> = _newDealsCount.asStateFlow()

    private val seenListingUrls = mutableSetOf<String>()
    private var hasBaselineListings = false
    private var lastAppliedQuery: String? = null
    private var liveWatchJob: Job? = null
    private var liveSearchGeneration = 0

    /** Same-model adverts from the resale country, keyed "market|search term", kept a few hours. */
    private data class ReferencePeers(val fetchedAtMs: Long, val listings: List<LiveWebListing>)
    private val referencePeerCache = mutableMapOf<String, ReferencePeers>()

    fun updateLiveQuery(query: String) {
        _liveSearchQuery.value = query
    }

    fun updateLiveCountryFilter(country: String) {
        _liveCountryFilter.value = country
    }

    fun updateLiveMaxBudget(budget: String) {
        _liveMaxBudget.value = budget.filter(Char::isDigit)
        reapplyLiveFilters()
    }

    fun updateLiveMinBudget(budget: String) {
        _liveMinBudget.value = budget.filter(Char::isDigit)
        reapplyLiveFilters()
    }

    fun updateLiveIncludeCommercial(include: Boolean) {
        _liveIncludeCommercial.value = include
        reapplyLiveFilters()
    }

    fun updateLiveCategory(category: VehicleCategory) {
        val changed = _liveCategory.value != category
        _liveCategory.value = category
        reapplyLiveFilters()
        // A new family needs its own sources (a Moto filter cannot reuse a car portal scan).
        if (changed && lastRawSearchResult != null) {
            fetchLiveWebListings(category = category)
        }
    }

    fun updateLiveEuroFilter(filter: EuroFilter) {
        _liveEuroFilter.value = filter
        reapplyLiveFilters()
    }

    fun updateLiveSort(sort: SourcingSort) {
        _liveSort.value = sort
        reapplyLiveFilters()
    }

    fun updateLiveSourceKind(kind: SourceKind) {
        _liveSourceKind.value = kind
        reapplyLiveFilters()
    }

    fun updateLiveLanguage(language: SourcingLanguage) {
        _liveLanguage.value = language
        reapplyLiveFilters()
    }

    fun updateLiveFuel(fuel: String) {
        _liveFuel.value = fuel
        reapplyLiveFilters()
    }

    fun updateLiveGearbox(gearbox: String) {
        _liveGearbox.value = gearbox
        reapplyLiveFilters()
    }

    fun updateLiveSellerFilter(seller: String) {
        _liveSellerFilter.value = seller
        reapplyLiveFilters()
    }

    fun updateLiveMinYear(year: String) {
        _liveMinYear.value = year.filter(Char::isDigit).take(4)
        reapplyLiveFilters()
    }

    fun updateLiveMaxYear(year: String) {
        _liveMaxYear.value = year.filter(Char::isDigit).take(4)
        reapplyLiveFilters()
    }

    fun updateLiveMaxMileage(km: String) {
        _liveMaxMileage.value = km.filter(Char::isDigit)
        reapplyLiveFilters()
    }

    /**
     * Réapplique filtres et tri sur le dernier résultat, sans appel réseau.
     * Conserve les indicateurs « NOUVEAU / expirée » déjà attachés aux annonces visibles.
     */
    private fun reapplyLiveFilters() {
        val raw = lastRawSearchResult ?: return
        val state = _liveListingsState.value as? AiTaskState.Success ?: return
        val filtered = applySourcingFilters(raw).listings
        val previous = state.data.listings.associateBy { it.id }
        val merged = filtered.map { item ->
            val prev = previous[item.id]
            if (prev != null) {
                item.copy(isFreshDrop = prev.isFreshDrop, isPossiblyExpired = prev.isPossiblyExpired)
            } else {
                item
            }
        }
        _liveListingsState.value = state.copy(data = state.data.copy(listings = merged))
        persistCacheView()
    }

    private fun currentSourcingCriteria(): SourcingCriteria = SourcingCriteria(
        query = _liveSearchQuery.value,
        country = _liveCountryFilter.value,
        language = _liveLanguage.value,
        category = _liveCategory.value,
        minPrice = _liveMinBudget.value,
        maxPrice = _liveMaxBudget.value,
        minYear = _liveMinYear.value,
        maxYear = _liveMaxYear.value,
        maxMileageKm = _liveMaxMileage.value,
        fuel = _liveFuel.value,
        gearbox = _liveGearbox.value,
        sellerFilter = _liveSellerFilter.value,
        euroFilter = _liveEuroFilter.value,
        sourceKind = _liveSourceKind.value,
        includeCommercial = _liveIncludeCommercial.value,
        sort = _liveSort.value
    )

    private fun applySourcingFilters(result: LiveWebSearchResult): LiveWebSearchResult {
        val filtered = SourcingCatalogEngine.filterAndSort(
            listings = result.listings,
            criteria = currentSourcingCriteria()
        )
        return result.copy(listings = filtered)
    }

    /**
     * Restores the last visited sourcing page (filters + results) so the app opens without a
     * loading screen. Returns true when cached data was found.
     */
    fun restoreCachedSearch(): Boolean {
        val cached = searchCache?.load() ?: return false
        val view = cached.view
        val category = cacheEnumOrDefault(view.category, VehicleCategory.TOUTES)
        _liveSearchQuery.value = view.rawQuery
        _liveCountryFilter.value = view.countryFilter
        _liveMaxBudget.value = view.maxBudget
        _liveIncludeCommercial.value = view.includeCommercial
        _liveCategory.value = category
        _liveMinBudget.value = view.minBudget
        _liveEuroFilter.value = cacheEnumOrDefault(view.euroFilter, EuroFilter.TOUTES)
        _liveSort.value = cacheEnumOrDefault(view.sort, SourcingSort.PERTINENCE)
        _liveSourceKind.value = cacheEnumOrDefault(view.sourceKind, SourceKind.TOUTES)
        _liveLanguage.value = cacheEnumOrDefault(view.language, SourcingLanguage.AUTO)
        _liveFuel.value = view.fuel
        _liveGearbox.value = view.gearbox
        _liveSellerFilter.value = view.sellerFilter
        _liveMinYear.value = view.minYear
        _liveMaxMileage.value = view.maxMileage
        // Results cached by an older version may hold near-miss models (A3 for an RS3 search).
        val models = VehicleModelCatalog.findModels(view.rawQuery)
        val kept = cached.result.listings.filter { SourcingCriteriaParser.matchesModels(it, models) }
        val restored = cached.result.copy(listings = historyStore?.enrich(kept) ?: kept)
        lastRawSearchResult = restored
        _liveListingsState.value = AiTaskState.Success(applySourcingFilters(restored))
        val stamp = runCatching {
            SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(view.savedAtMs))
        }.getOrDefault("")
        _lastLiveSyncLabel.value = if (stamp.isNotBlank()) "Dernier scan : $stamp" else "Dernier scan"
        // The next successful scan refreshes the baseline silently (no popup for old cached items).
        hasBaselineListings = false
        lastAppliedQuery = null
        seenListingUrls.clear()
        seenListingUrls.addAll(cached.result.listings.map { ListingDedupEngine.canonicalUrl(it.listingUrl) })
        lastCacheQuery = view.rawQuery
        lastCacheCountry = view.countryFilter
        lastCacheMaxBudget = view.maxBudget
        lastCacheIncludeCommercial = view.includeCommercial
        lastCacheCategory = category
        lastCacheSavedAtMs = view.savedAtMs
        Log.d(TAG, "Restored cached search: ${cached.result.listings.size} listings (savedAt=${view.savedAtMs})")
        return true
    }

    private fun buildCacheView(): CachedLiveView = CachedLiveView(
        savedAtMs = lastCacheSavedAtMs,
        rawQuery = lastCacheQuery ?: _liveSearchQuery.value,
        countryFilter = lastCacheCountry ?: _liveCountryFilter.value,
        maxBudget = lastCacheMaxBudget ?: _liveMaxBudget.value,
        includeCommercial = lastCacheIncludeCommercial ?: _liveIncludeCommercial.value,
        category = (lastCacheCategory ?: _liveCategory.value).name,
        minBudget = _liveMinBudget.value,
        euroFilter = _liveEuroFilter.value.name,
        sort = _liveSort.value.name,
        sourceKind = _liveSourceKind.value.name,
        language = _liveLanguage.value.name,
        fuel = _liveFuel.value,
        gearbox = _liveGearbox.value,
        sellerFilter = _liveSellerFilter.value,
        minYear = _liveMinYear.value,
        maxMileage = _liveMaxMileage.value
    )

    private fun publishLiveSearch(
        rawResult: LiveWebSearchResult,
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: VehicleCategory
    ) {
        lastRawSearchResult = rawResult
        lastCacheQuery = query
        lastCacheCountry = countryFilter
        lastCacheMaxBudget = maxBudget
        lastCacheIncludeCommercial = includeCommercial
        lastCacheCategory = category
        lastCacheSavedAtMs = System.currentTimeMillis()
        applyLiveSearchSuccess(applySourcingFilters(rawResult))
        persistCacheResult(rawResult)
    }

    /**
     * Publishes listings found so far while the scan is still running. No fresh-drop popup
     * and no cache write here: the final merged result does both.
     */
    private fun publishPartialLiveSearch(
        rawResult: LiveWebSearchResult,
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: VehicleCategory,
        mergePrevious: Boolean
    ) {
        lastRawSearchResult = rawResult
        lastCacheQuery = query
        lastCacheCountry = countryFilter
        lastCacheMaxBudget = maxBudget
        lastCacheIncludeCommercial = includeCommercial
        lastCacheCategory = category
        val previous = (_liveListingsState.value as? AiTaskState.Success)?.data
        val base = if (mergePrevious && previous != null) {
            val incomingKeys = rawResult.listings.map { ListingDedupEngine.canonicalUrl(it.listingUrl) }.toSet()
            val kept = previous.listings.filter {
                ListingDedupEngine.canonicalUrl(it.listingUrl) !in incomingKeys
            }
            rawResult.copy(listings = rawResult.listings + kept)
        } else {
            rawResult
        }
        val filtered = applySourcingFilters(base)
        val previousById = previous?.listings?.associateBy { it.id }.orEmpty()
        val withFlags = filtered.copy(listings = filtered.listings.map { item ->
            val prev = previousById[item.id]
            if (prev != null) item.copy(isFreshDrop = prev.isFreshDrop, isPossiblyExpired = prev.isPossiblyExpired) else item
        })
        _liveListingsState.value = AiTaskState.Success(withFlags)
        _liveScanProgress.value = LiveScanProgress(
            listingsCount = rawResult.listings.size,
            sourcesCount = rawResult.listings.map { it.sourceDomain.ifBlank { it.sourcePlatform } }.distinct().size
        )
    }

    private fun persistCacheResult(rawResult: LiveWebSearchResult) {
        val cache = searchCache ?: return
        val view = buildCacheView()
        scope.launch(Dispatchers.IO) { cache.save(rawResult, view) }
    }

    private fun persistCacheView() {
        val cache = searchCache ?: return
        if (lastCacheSavedAtMs <= 0L) return
        val view = buildCacheView()
        scope.launch(Dispatchers.IO) { cache.saveView(view) }
    }

    fun setLiveWatchEnabled(enabled: Boolean) {
        _isLiveWatchEnabled.value = enabled
        liveWatchJob?.cancel()
        liveWatchJob = null
        syncWatchPrefs()
        if (enabled) {
            onMessage("Alertes activées : je regarde chaque minute et je te préviens dès qu'une annonce sort.")
            liveWatchJob = scope.launch {
                while (isActive) {
                    delay(60_000L)
                    fetchLiveWebListings(isAutoPoll = true)
                }
            }
        } else {
            onMessage("Alertes en pause.")
        }
    }

    private fun syncWatchPrefs() {
        onSyncWatchPrefs(
            _liveSearchQuery.value,
            _liveCountryFilter.value,
            _liveMaxBudget.value,
            _liveIncludeCommercial.value,
            _isLiveWatchEnabled.value,
            seenListingUrls.toSet()
        )
    }

    fun fetchLiveWebListings(
        query: String = _liveSearchQuery.value,
        countryFilter: String = _liveCountryFilter.value,
        maxBudget: String = _liveMaxBudget.value,
        includeCommercial: Boolean = _liveIncludeCommercial.value,
        category: VehicleCategory = _liveCategory.value,
        isAutoPoll: Boolean = false
    ) {
        scope.launch {
            val generation = ++liveSearchGeneration
            val hadSuccess = _liveListingsState.value is AiTaskState.Success
            if (!isAutoPoll || !hadSuccess) {
                _liveListingsState.value = AiTaskState.Loading
            }
            _liveScanProgress.value = LiveScanProgress(0, 0)
            try {
                val expandedQuery = SourcingCatalogEngine.expandedQuery(
                    rawQuery = query,
                    category = category,
                    language = _liveLanguage.value,
                    country = countryFilter
                )
                val backendListings = loadBackendListings(query)
                val targetMarket = targetMarketProvider()
                val res = aiService.searchLiveWebListings(
                    query = expandedQuery,
                    countryFilter = countryFilter,
                    maxBudget = maxBudget,
                    includeCommercial = includeCommercial,
                    category = category,
                    onPartialResult = { partial ->
                        if (generation == liveSearchGeneration) {
                            val marketScored = partial.copy(
                                listings = CommercialOpportunityEngine.annotateAll(
                                    partial.listings,
                                    targetMarket = targetMarket,
                                    referencePeers = cachedReferencePeers(partial.listings, targetMarket),
                                    region = regionProvider()
                                )
                            )
                            withContext(Dispatchers.Main.immediate) {
                                if (generation == liveSearchGeneration) {
                                    publishPartialLiveSearch(
                                        rawResult = marketScored,
                                        query = query,
                                        countryFilter = countryFilter,
                                        maxBudget = maxBudget,
                                        includeCommercial = includeCommercial,
                                        category = category,
                                        mergePrevious = isAutoPoll && hadSuccess
                                    )
                                }
                            }
                        }
                    }
                )
                res.onSuccess { result ->
                    val combined = result.copy(
                        listings = BackendListingMerger.merge(result.listings, backendListings)
                    )
                    _qualityRemoved.value = (result.qualityRemoved + lastBackendRemovals).distinctBy { it.url.ifBlank { it.title } }
                    val cachedPeers = cachedReferencePeers(combined.listings, targetMarket)
                    val scored = CommercialOpportunityEngine.annotateAll(
                        combined.listings, targetMarket = targetMarket, referencePeers = cachedPeers,
                        region = regionProvider()
                    )
                    val observedAt = System.currentTimeMillis()
                    val withHistory = historyStore?.let { store -> withContext(Dispatchers.IO) { store.observe(scored, observedAt) } } ?: scored
                    val drops = withHistory.filter { it.lastPriceChangeAtMs == observedAt && it.previousAskingPrice > it.askingPrice && it.askingPrice > 0 }
                    if (drops.isNotEmpty()) onPriceDrops(drops)
                    val marketScored = combined.copy(listings = withHistory)
                    publishLiveSearch(marketScored, query, countryFilter, maxBudget, includeCommercial, category)
                    if (generation == liveSearchGeneration) {
                        refreshWithReferencePeers(generation, query, targetMarket, includeCommercial)
                        runQualityAudit(generation, marketScored.listings, result.qualitySuspectIds.toSet())
                    }
                }.onFailure { err ->
                    if (backendListings.isNotEmpty()) {
                        val fallback = LiveWebSearchResult(
                            queryUsed = query,
                            listings = backendListings,
                            verifiedWebSources = listOf("Serveur Flipus"),
                            searchQueriesExecuted = emptyList()
                        )
                        val scored = CommercialOpportunityEngine.annotateAll(fallback.listings, targetMarket = targetMarket, region = regionProvider())
                        val marketScored = fallback.copy(
                            listings = historyStore?.let { store -> withContext(Dispatchers.IO) { store.observe(scored) } } ?: scored
                        )
                        publishLiveSearch(marketScored, query, countryFilter, maxBudget, includeCommercial, category)
                    } else if (!isAutoPoll || _liveListingsState.value !is AiTaskState.Success) {
                        _liveListingsState.value = AiTaskState.Error(
                            err.localizedMessage ?: "Impossible de charger les annonces web en direct."
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Unexpected error during live web search", t)
                if (!isAutoPoll || _liveListingsState.value !is AiTaskState.Success) {
                    _liveListingsState.value = AiTaskState.Error(
                        t.localizedMessage ?: "Recherche web en direct indisponible pour le moment."
                    )
                }
            } finally {
                if (generation == liveSearchGeneration) {
                    _liveScanProgress.value = null
                }
            }
        }
    }

    private fun referenceTermsFor(listings: List<LiveWebListing>, query: String): List<String> {
        // Foreign adverts with too few comparables in the resale country; the model typed by the
        // user first, then the most frequent.
        val lacking = listings.filter {
            it.askingPrice > 0 && it.comparableCount < RealDealEngine.MIN_COMPARABLES &&
                !it.originCountry.equals(it.marketTargetCountry, ignoreCase = true)
        }
        val counts = lacking.mapNotNull { CommercialOpportunityEngine.referenceSearchTerm(it) }
            .groupingBy { it }.eachCount()
        val typed = VehicleModelCatalog.findModels(query).map { it.lowercase(Locale.ROOT) }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { entry ->
                typed.any { entry.key.lowercase(Locale.ROOT).endsWith(" $it") }
            }.thenByDescending { it.value })
            .map { it.key }
            .take(MAX_REFERENCE_SEARCHES)
    }

    private fun cachedReferencePeers(listings: List<LiveWebListing>, targetMarket: String): List<LiveWebListing> {
        val now = System.currentTimeMillis()
        referencePeerCache.entries.removeAll { now - it.value.fetchedAtMs > REFERENCE_TTL_MS }
        val terms = listings.mapNotNull { CommercialOpportunityEngine.referenceSearchTerm(it) }.toSet()
        return terms.flatMap { referencePeerCache["${targetMarket.uppercase(Locale.ROOT)}|$it"]?.listings.orEmpty() }
    }

    /**
     * Cross-border adverts only get a price estimate when the same car is also listed in the
     * resale country. This searches that country for the models still lacking comparables,
     * then re-scores the current results without touching the "Nouveau" badges.
     */
    private fun refreshWithReferencePeers(
        generation: Int,
        query: String,
        targetMarket: String,
        includeCommercial: Boolean
    ) {
        val current = lastRawSearchResult ?: return
        val market = targetMarket.uppercase(Locale.ROOT)
        val terms = referenceTermsFor(current.listings, query)
            .filter { "$market|$it" !in referencePeerCache }
        if (terms.isEmpty()) return
        scope.launch {
            var fetchedAny = false
            for (term in terms) {
                if (generation != liveSearchGeneration) return@launch
                val result = try {
                    aiService.searchLiveWebListings(
                        query = term,
                        countryFilter = market,
                        includeCommercial = includeCommercial
                    ).getOrNull()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (t: Throwable) {
                    Log.w(TAG, "Reference search failed for $term: ${t.javaClass.simpleName}")
                    null
                }
                // A failed search is not cached, so the next scan tries again.
                if (result == null) continue
                val peers = result.listings.filter { it.originCountry.equals(market, ignoreCase = true) }
                referencePeerCache["$market|$term"] = ReferencePeers(System.currentTimeMillis(), peers)
                if (peers.isNotEmpty()) fetchedAny = true
            }
            if (!fetchedAny || generation != liveSearchGeneration) return@launch
            val raw = lastRawSearchResult ?: return@launch
            val rescored = rescoreCurrent(market) ?: return@launch
            val gained = rescored.count { it.comparableCount >= RealDealEngine.MIN_COMPARABLES } -
                raw.listings.count { it.comparableCount >= RealDealEngine.MIN_COMPARABLES }
            if (gained > 0) onMessage("Prix de revente $market ajouté pour $gained annonce(s) étrangère(s).")
        }
    }

    /**
     * Re-scores the last results (new reference peers, new region or resale market) and
     * republishes them without touching the "Nouveau" badges. Returns the new raw listings.
     */
    private fun rescoreCurrent(market: String = targetMarketProvider().uppercase(Locale.ROOT)): List<LiveWebListing>? {
        val raw = lastRawSearchResult ?: return null
        val pool = cachedReferencePeers(raw.listings, market)
        val rescored = CommercialOpportunityEngine.annotateAll(
            raw.listings, targetMarket = market, referencePeers = pool, region = regionProvider()
        )
        val updated = raw.copy(listings = rescored)
        lastRawSearchResult = updated
        val previous = (_liveListingsState.value as? AiTaskState.Success)?.data
        val flagsById = previous?.listings?.associateBy { it.id }.orEmpty()
        val filtered = applySourcingFilters(updated)
        // Keep expired items and badges exactly as they were displayed.
        val shownIds = filtered.listings.map { it.id }.toSet()
        val expired = previous?.listings.orEmpty().filter { it.isPossiblyExpired && it.id !in shownIds }
        _liveListingsState.value = AiTaskState.Success(filtered.copy(listings = filtered.listings.map { item ->
            flagsById[item.id]?.let { item.copy(isFreshDrop = it.isFreshDrop, isPossiblyExpired = it.isPossiblyExpired) } ?: item
        } + expired))
        persistCacheResult(updated)
        return rescored
    }

    /** Call when the resale market or the Belgian region changes: cards are re-scored offline. */
    fun onScoringSettingsChanged(market: String = targetMarketProvider()) {
        rescoreCurrent(market.uppercase(Locale.ROOT))
    }

    @Volatile private var lastBackendRemovals: List<QualityRemoval> = emptyList()

    /**
     * Quality agent, AI part: checks the doubtful listings plus a random sample, then takes
     * out what it flags. Runs after the results are shown, so the search is never slowed down.
     */
    private fun runQualityAudit(generation: Int, listings: List<LiveWebListing>, suspectIds: Set<String>) {
        val sample = ListingAuditPlan.pick(listings, listings.filter { it.id in suspectIds })
        if (sample.isEmpty()) return
        scope.launch {
            val removals = aiService.auditListings(sample).getOrDefault(emptyList())
            if (removals.isEmpty() || generation != liveSearchGeneration) return@launch
            val urls = removals.map { ListingDedupEngine.canonicalUrl(it.url) }.toSet()
            fun keep(item: LiveWebListing) = ListingDedupEngine.canonicalUrl(item.listingUrl) !in urls
            lastRawSearchResult = lastRawSearchResult?.let { raw -> raw.copy(listings = raw.listings.filter(::keep)) }
            val state = _liveListingsState.value as? AiTaskState.Success
            if (state != null) {
                _liveListingsState.value = state.copy(data = state.data.copy(listings = state.data.listings.filter(::keep)))
            }
            _qualityRemoved.value = (_qualityRemoved.value + removals).distinctBy { it.url.ifBlank { it.title } }
            lastRawSearchResult?.let(::persistCacheResult)
        }
    }

    private suspend fun loadBackendListings(query: String): List<LiveWebListing> {
        val loader = backendListingLoader ?: return emptyList()
        val listings = try {
            loader()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            Log.w(TAG, "Backend listings unavailable: ${t.javaClass.simpleName}")
            emptyList()
        }
        val models = VehicleModelCatalog.findModels(query)
        // Server listings go through the same quality rules as the live ones.
        val quality = ListingQualityGuard.screen(listings)
        lastBackendRemovals = quality.removed
        val facebookAllowed = facebookAllowedProvider()
        return quality.kept.filter {
            (facebookAllowed || !it.sourceKind.startsWith("FACEBOOK")) &&
                BackendListingMerger.matchesQuery(it, query) && SourcingCriteriaParser.matchesModels(it, models)
        }
    }

    internal fun applyLiveSearchSuccess(result: LiveWebSearchResult) {
        val timeLabel = runCatching {
            SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date())
        }.getOrDefault("à l'instant")
        _lastLiveSyncLabel.value = "Mis à jour à $timeLabel"

        fun normUrl(url: String): String = ListingDedupEngine.canonicalUrl(url)

        val incoming = result.listings
        if (!hasBaselineListings) {
            seenListingUrls.addAll(incoming.map { normUrl(it.listingUrl) })
            hasBaselineListings = true
            lastAppliedQuery = result.queryUsed
            _liveListingsState.value = AiTaskState.Success(result)
            syncWatchPrefs()
            return
        }

        val previous = (_liveListingsState.value as? AiTaskState.Success)?.data
        val sameQuery = lastAppliedQuery == result.queryUsed
        val expiredFromPreviousScan = if (previous != null && sameQuery && incoming.isNotEmpty()) {
            val incomingKeys = incoming.map { normUrl(it.listingUrl) }.toSet()
            ListingFreshness.reconcileWithPreviousScan(previous.listings, incoming)
                .filter { it.isPossiblyExpired && normUrl(it.listingUrl) !in incomingKeys }
        } else {
            emptyList()
        }
        lastAppliedQuery = result.queryUsed

        val freshDrops = mutableListOf<LiveWebListing>()
        val existingList = mutableListOf<LiveWebListing>()
        incoming.forEach { item ->
            val key = normUrl(item.listingUrl)
            if (key !in seenListingUrls) {
                seenListingUrls.add(key)
                freshDrops += item.copy(isFreshDrop = true)
            } else {
                existingList += item.copy(isFreshDrop = false)
            }
        }

        val ordered = (freshDrops + existingList + expiredFromPreviousScan)
        _liveListingsState.value = AiTaskState.Success(result.copy(listings = ordered))
        syncWatchPrefs()

        if (freshDrops.isNotEmpty()) {
            _newDealsCount.value += freshDrops.size
            val popupDrops = if (onlyRealDealsProvider()) RealDealEngine.filter(freshDrops) else freshDrops
            if (popupDrops.isNotEmpty()) onNewListingsPopup(popupDrops)
            onMessage("${freshDrops.size} nouvelle(s) offre(s) détectée(s) !")
            onFreshListingsDetected(freshDrops)
        }
    }
}
