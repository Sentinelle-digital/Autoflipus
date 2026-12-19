package com.example.ui.viewmodel

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AutoFlipAiService
import com.example.data.ai.BilingualNegotiationDraft
import com.example.data.repository.AutoFlipDataSource
import com.example.data.repository.AutoFlipRepository
import com.example.domain.engine.AntiScamRadarEngine
import com.example.domain.engine.CommercialOpportunityEngine
import com.example.domain.engine.ListingDedupEngine
import com.example.domain.engine.ListingFreshness
import com.example.domain.engine.ListingParserEngine
import com.example.domain.engine.OpportunityDossierEngine
import com.example.domain.engine.ParsedListingDraft
import com.example.domain.engine.ProfitabilityEngine
import com.example.domain.engine.ProfitabilityReport
import com.example.domain.marketplace.EuroFilter
import com.example.domain.marketplace.SearchFilters
import com.example.domain.marketplace.SourceKind
import com.example.domain.marketplace.SourcingCatalogEngine
import com.example.domain.marketplace.SourcingCriteria
import com.example.domain.marketplace.SourcingLanguage
import com.example.domain.marketplace.SourcingSort
import com.example.domain.marketplace.VehicleCategory
import com.example.domain.model.CrmStatus
import com.example.data.repository.AutoFlipBackupImporter
import com.example.data.repository.AutoFlipBackupReader
import com.example.domain.model.DocumentItem
import com.example.domain.model.DocumentType
import com.example.domain.model.Expense
import com.example.domain.model.Listing
import com.example.domain.model.ListingSourceFormat
import com.example.domain.model.LiveWebListing
import com.example.domain.model.LiveWebSearchResult
import com.example.domain.model.MarketComparable
import com.example.domain.model.Note
import com.example.domain.model.NoteType
import com.example.domain.model.NotificationItem
import com.example.domain.model.RiskAssessment
import com.example.domain.model.RiskLevel
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import com.example.domain.model.UserProfile
import com.example.domain.model.Vehicle
import com.example.domain.model.VehicleCheck
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "AutoFlipViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface StreamState<out T> {
    data object Loading : StreamState<Nothing>
    data class Success<T>(val data: T) : StreamState<T>
    data class Error(val message: String) : StreamState<Nothing>
}

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

data class DashboardKpis(
    val analyzedCount: Int = 0,
    val opportunitiesCount: Int = 0,
    val riskyCount: Int = 0,
    val negotiatingCount: Int = 0,
    val purchasedCount: Int = 0,
    val soldCount: Int = 0,
    /** REALIZED net profit: only SOLD vehicles with an actual sale price. */
    val cumulativeNetProfit: Double = 0.0,
    /** ESTIMATED net margin of open opportunities (never realized profit). */
    val estimatedPipelinePotential: Double = 0.0,
    val estimatedPipelineIsHypothetical: Boolean = true,
    val visitsPlannedCount: Int = 0,
    val inPreparationCount: Int = 0,
    val forSaleCount: Int = 0,
    val averageMarginPercent: Double = 0.0,
    val bestOpportunities: List<Pair<Vehicle, ProfitabilityReport>> = emptyList(),
    val recentVehicles: List<Vehicle> = emptyList()
)

class AutoFlipViewModel(
    private val repository: AutoFlipDataSource,
    private val aiService: AutoFlipAiService,
    val currentUserId: String,
    private val onNewListingsPopup: (List<LiveWebListing>) -> Unit = {},
    private val onSyncWatchPrefs: (
        query: String,
        country: String,
        maxBudget: String,
        includeCommercial: Boolean,
        enabled: Boolean,
        seenUrls: Set<String>
    ) -> Unit = { _, _, _, _, _, _ -> }
) : ViewModel() {

    private fun <T> Flow<T>.toSafeStateFlow(initial: StreamState<T>): StateFlow<StreamState<T>> =
        this.map<T, StreamState<T>> { StreamState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error", root)
                emit(StreamState.Error(root.localizedMessage ?: "Erreur de chargement Firestore"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initial
            )

    val userProfileState: StateFlow<StreamState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toSafeStateFlow(StreamState.Loading)

    val vehiclesState: StateFlow<StreamState<List<Vehicle>>> =
        repository.observeVehicles(currentUserId)
            .map { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    val listingsState: StateFlow<StreamState<List<Listing>>> =
        repository.observeListings(currentUserId).toSafeStateFlow(StreamState.Loading)

    val comparablesState: StateFlow<StreamState<List<MarketComparable>>> =
        repository.observeComparables(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    val riskAssessmentsState: StateFlow<StreamState<List<RiskAssessment>>> =
        repository.observeRiskAssessments(currentUserId).toSafeStateFlow(StreamState.Loading)

    val vehicleChecksState: StateFlow<StreamState<List<VehicleCheck>>> =
        repository.observeVehicleChecks(currentUserId).toSafeStateFlow(StreamState.Loading)

    val expensesState: StateFlow<StreamState<List<Expense>>> =
        repository.observeExpenses(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    val transactionsState: StateFlow<StreamState<List<Transaction>>> =
        repository.observeTransactions(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    val documentsState: StateFlow<StreamState<List<DocumentItem>>> =
        repository.observeDocuments(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    val notesState: StateFlow<StreamState<List<Note>>> =
        repository.observeNotes(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    val notificationsState: StateFlow<StreamState<List<NotificationItem>>> =
        repository.observeNotifications(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
            .toSafeStateFlow(StreamState.Loading)

    private val _selectedVehicleId = MutableStateFlow<String?>(null)
    val selectedVehicleId: StateFlow<String?> = _selectedVehicleId.asStateFlow()

    private val _searchFilters = MutableStateFlow(SearchFilters())
    val searchFilters: StateFlow<SearchFilters> = _searchFilters.asStateFlow()

    private val _aiExtractionState = MutableStateFlow<AiTaskState<ParsedListingDraft>>(AiTaskState.Idle)
    val aiExtractionState: StateFlow<AiTaskState<ParsedListingDraft>> = _aiExtractionState.asStateFlow()

    private val _negotiationDraftState = MutableStateFlow<AiTaskState<BilingualNegotiationDraft>>(AiTaskState.Idle)
    val negotiationDraftState: StateFlow<AiTaskState<BilingualNegotiationDraft>> = _negotiationDraftState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _liveSearchQuery = MutableStateFlow("")
    val liveSearchQuery: StateFlow<String> = _liveSearchQuery.asStateFlow()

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

    private val _liveMaxMileage = MutableStateFlow("")
    val liveMaxMileage: StateFlow<String> = _liveMaxMileage.asStateFlow()

    private val _liveListingsState = MutableStateFlow<AiTaskState<LiveWebSearchResult>>(AiTaskState.Loading)
    val liveListingsState: StateFlow<AiTaskState<LiveWebSearchResult>> = _liveListingsState.asStateFlow()
    /** Last unfiltered fetch result, so filter/sort changes apply instantly without a new network call. */
    private var lastRawSearchResult: LiveWebSearchResult? = null

    private val _isDiscreetClientMode = MutableStateFlow(false)
    val isDiscreetClientMode: StateFlow<Boolean> = _isDiscreetClientMode.asStateFlow()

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

    init {
        if (repository is AutoFlipRepository) {
            Firebase.auth.currentUser?.let { user ->
                viewModelScope.launch {
                    repository.ensureUserProfile(user)
                }
            }
        }
        // Safe to launch AFTER all MutableStateFlow properties are initialized
        fetchLiveWebListings(
            query = "voitures occasion et utilitaires bonnes affaires",
            countryFilter = "Tous",
            maxBudget = "",
            includeCommercial = true
        )
    }

    fun selectVehicle(vehicleId: String?) {
        _selectedVehicleId.value = vehicleId
    }

    fun updateSearchFilters(filters: SearchFilters) {
        _searchFilters.value = filters
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun setFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun clearAiExtraction() {
        _aiExtractionState.value = AiTaskState.Idle
    }

    fun clearNegotiationDraft() {
        _negotiationDraftState.value = AiTaskState.Idle
    }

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
        _liveCategory.value = category
        reapplyLiveFilters()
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

    fun updateLiveMaxMileage(km: String) {
        _liveMaxMileage.value = km.filter(Char::isDigit)
        reapplyLiveFilters()
    }

    /**
     * Re-applies local filters and sorting on the last fetched result, without a network call.
     * Keeps "NOUVEAU / expirée" flags already attached to visible listings.
     */
    internal fun reapplyLiveFilters() {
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
    }

    private fun currentSourcingCriteria(): SourcingCriteria = SourcingCriteria(
        query = _liveSearchQuery.value,
        country = _liveCountryFilter.value,
        language = _liveLanguage.value,
        category = _liveCategory.value,
        minPrice = _liveMinBudget.value,
        maxPrice = _liveMaxBudget.value,
        minYear = _liveMinYear.value,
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

    fun toggleDiscreetClientMode() {
        val next = !_isDiscreetClientMode.value
        _isDiscreetClientMode.value = next
        _feedbackMessage.value = if (next) {
            "Vue client activée : tes marges et tes prix d'achat sont cachés."
        } else {
            "Mode Pro activé : affichage des marges et seuils de négociation."
        }
    }

    fun setLiveWatchEnabled(enabled: Boolean) {
        _isLiveWatchEnabled.value = enabled
        liveWatchJob?.cancel()
        liveWatchJob = null
        syncWatchPrefs()
        if (enabled) {
            _feedbackMessage.value = "Alertes activées : je regarde chaque minute et je te préviens dès qu'une annonce sort."
            liveWatchJob = viewModelScope.launch {
                while (isActive) {
                    delay(60_000L)
                    fetchLiveWebListings(isAutoPoll = true)
                }
            }
        } else {
            _feedbackMessage.value = "Alertes en pause."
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
        isAutoPoll: Boolean = false
    ) {
        viewModelScope.launch {
            if (!isAutoPoll || _liveListingsState.value !is AiTaskState.Success) {
                _liveListingsState.value = AiTaskState.Loading
            }
            try {
                val expandedQuery = SourcingCatalogEngine.expandedQuery(
                    rawQuery = query,
                    category = _liveCategory.value,
                    language = _liveLanguage.value,
                    country = countryFilter
                )
                val res = aiService.searchLiveWebListings(
                    query = expandedQuery,
                    countryFilter = countryFilter,
                    maxBudget = maxBudget,
                    includeCommercial = includeCommercial
                )
                res.onSuccess { result ->
                    val targetMarket = (userProfileState.value as? StreamState.Success)?.data?.defaultMarket ?: "BE"
                    val marketScored = result.copy(
                        listings = CommercialOpportunityEngine.annotateAll(result.listings, targetMarket = targetMarket)
                    )
                    lastRawSearchResult = marketScored
                    applyLiveSearchSuccess(applySourcingFilters(marketScored))
                }.onFailure { err ->
                    if (!isAutoPoll || _liveListingsState.value !is AiTaskState.Success) {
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
            }
        }
    }

    internal fun applyLiveSearchSuccess(result: LiveWebSearchResult) {
        val timeLabel = runCatching {
            SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date())
        }.getOrDefault("à l'instant")
        _lastLiveSyncLabel.value = "MàJ $timeLabel"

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
            onNewListingsPopup(freshDrops)
            _feedbackMessage.value = "${freshDrops.size} nouvelle(s) offre(s) détectée(s) !"
        }
    }

    fun followLiveListing(listing: LiveWebListing, onSaved: (String) -> Unit = {}) {
        val targetMargin = (userProfileState.value as? StreamState.Success)?.data?.targetMarginPercent ?: 15.0
        val dossier = OpportunityDossierEngine.build(listing, targetMargin)
        val vehicle = listing.toVehicle(targetMarginPercent = targetMargin).copy(
            negotiatedPrice = dossier.negotiationTarget ?: 0.0,
            resalePrudent = dossier.profitability?.pessimistic?.resalePrice ?: 0.0,
            resaleRealistic = dossier.profitability?.realistic?.resalePrice ?: 0.0,
            resaleAmbitious = dossier.profitability?.optimistic?.resalePrice ?: 0.0,
            riskScore = listing.scamScore.coerceIn(0, 100),
            riskLevel = listing.scamRiskLevel.ifBlank { "MODERATE" },
            missingFields = (listing.toVehicle(targetMargin).missingFields + buildList {
                if (dossier.profitability == null) add("Prix de revente fiable : comparables insuffisants")
                if (listing.scamFlags.isNotEmpty()) addAll(listing.scamFlags.map { "Vigilance : $it" })
            }).distinct(),
            // Short, actionable reminder only: source, scores and URL already live in the listing record.
            reminderText = when {
                listing.scamFlags.isNotEmpty() -> "Vérifier avant contact : ${listing.scamFlags.take(2).joinToString(" ; ")}"
                listing.comparableCount < 3 -> "Ajouter des comparables avant de fixer l'offre"
                else -> ""
            }.take(160)
        )
        val rawSummary = "${listing.title} | ${listing.sourcePlatform} | ${listing.askingPrice.toInt()} EUR | ${listing.mileageKm} km | ${listing.location} | Score commercial ${listing.commercialScore}/100 | anti-arnaque ${listing.scamScore}/100 ${listing.scamFlags.joinToString("; ")} | Comparables ${listing.comparableCount} | ${listing.summary} | ${listing.listingUrl}"
        saveVehicleFromAnalyzer(
            vehicle = vehicle,
            rawListingText = rawSummary,
            sourceFormat = ListingSourceFormat.TEXT,
            extractionMode = "LIVE_WEB_GROUNDED",
            scamHintLabels = listing.scamFlags,
            attachedDocs = emptyList(),
            onSaved = onSaved
        )
    }

    fun computeDashboardKpis(
        vehicles: List<Vehicle>,
        expenses: List<Expense>,
        targetMarginPercent: Double
    ): DashboardKpis {
        val reports = vehicles.map { v ->
            val vExpenses = expenses.filter { it.vehicleId == v.id }
            v to ProfitabilityEngine.calculate(v, vExpenses)
        }

        val opportunities = reports.filter { (v, r) ->
            v.statusEnum != CrmStatus.ABANDONED &&
                v.riskLevelEnum != RiskLevel.HIGH &&
                r.realistic.netMargin > 0.0 &&
                r.realistic.roiPercent >= targetMarginPercent.coerceAtLeast(5.0)
        }.sortedByDescending { it.second.realistic.netMargin }

        val riskyCount = vehicles.count { it.riskLevelEnum == RiskLevel.HIGH || it.riskScore < 50 }
        val negotiatingCount = vehicles.count { it.statusEnum == CrmStatus.NEGOTIATING }
        val purchasedCount = vehicles.count {
            it.statusEnum in listOf(CrmStatus.PURCHASED, CrmStatus.IN_PREP, CrmStatus.FOR_SALE)
        }
        val visitsPlannedCount = vehicles.count { it.statusEnum == CrmStatus.VISIT_PLANNED }
        val inPreparationCount = vehicles.count { it.statusEnum == CrmStatus.IN_PREP || it.statusEnum == CrmStatus.PURCHASED }
        val forSaleCount = vehicles.count { it.statusEnum == CrmStatus.FOR_SALE }
        // Only vehicles with a REAL recorded sale price count as realized profit.
        val realizedSales = reports.filter { (v, _) ->
            v.statusEnum == CrmStatus.SOLD && v.salePrice != null && (v.salePrice ?: 0.0) > 0.0
        }
        val cumulativeNet = realizedSales.sumOf { (v, r) ->
            val actualSale = v.salePrice ?: 0.0
            actualSale - r.totalCost - r.sellingFees
        }
        val soldCount = reports.count { it.first.statusEnum == CrmStatus.SOLD }
        val pipelinePotential = opportunities
            .filterNot { it.first.statusEnum == CrmStatus.SOLD || it.first.statusEnum == CrmStatus.ABANDONED }
            .sumOf { it.second.realistic.netMargin }
        val avgMargin = if (realizedSales.isNotEmpty()) {
            realizedSales.map { (v, r) ->
                val actualSale = v.salePrice ?: 0.0
                val net = actualSale - r.totalCost - r.sellingFees
                if (r.totalCost > 0) (net / r.totalCost) * 100.0 else 0.0
            }.average()
        } else if (reports.isNotEmpty()) {
            reports.map { it.second.realistic.roiPercent }.average()
        } else {
            0.0
        }

        return DashboardKpis(
            analyzedCount = vehicles.size,
            opportunitiesCount = opportunities.size,
            riskyCount = riskyCount,
            negotiatingCount = negotiatingCount,
            purchasedCount = purchasedCount,
            soldCount = soldCount,
            cumulativeNetProfit = cumulativeNet,
            estimatedPipelinePotential = pipelinePotential,
            visitsPlannedCount = visitsPlannedCount,
            inPreparationCount = inPreparationCount,
            forSaleCount = forSaleCount,
            averageMarginPercent = avgMargin,
            bestOpportunities = opportunities.take(5),
            recentVehicles = vehicles.take(8)
        )
    }

    fun analyzeListingWithGemini(rawText: String, sourcePlatform: String) {
        if (rawText.isBlank()) {
            _aiExtractionState.value = AiTaskState.Error("Colle d'abord le texte de l'annonce, puis lance l'analyse.")
            return
        }
        viewModelScope.launch {
            _aiExtractionState.value = AiTaskState.Loading
            val res = aiService.extractListingDetails(rawText, sourcePlatform)
            res.onSuccess { draft ->
                _aiExtractionState.value = AiTaskState.Success(draft)
            }.onFailure { err ->
                _aiExtractionState.value = AiTaskState.Error(
                    err.localizedMessage ?: "Échec de l'analyse IA."
                )
            }
        }
    }

    fun analyzeListingLocally(rawText: String, sourcePlatform: String) {
        if (rawText.isBlank()) {
            _aiExtractionState.value = AiTaskState.Error("Colle d'abord le texte de l'annonce, puis lance l'analyse.")
            return
        }
        val draft = ListingParserEngine.parseFromTextHeuristic(rawText, sourcePlatform)
        _aiExtractionState.value = AiTaskState.Success(draft)
    }

    fun saveVehicleFromAnalyzer(
        vehicle: Vehicle,
        rawListingText: String?,
        sourceFormat: ListingSourceFormat,
        extractionMode: String,
        scamHintLabels: List<String>,
        attachedDocs: List<Triple<DocumentType, String, String>>,
        onSaved: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val autoFlags = AntiScamRadarEngine.autoDetectFlags(
                vehicle = vehicle,
                marketMedianPrice = null,
                rawListingText = (rawListingText.orEmpty() + " " + scamHintLabels.joinToString(" "))
            )
            val res = repository.saveAnalyzedVehicleBundle(
                vehicle = vehicle,
                rawListingText = rawListingText,
                sourceFormat = sourceFormat,
                extractionMode = extractionMode,
                initialFlags = autoFlags
            )
            res.onSuccess { vehicleId ->
                attachedDocs.forEach { (docType, title, uriStr) ->
                    repository.addDocument(vehicleId, docType, title, uriStr, "")
                }
                _selectedVehicleId.value = vehicleId
                _feedbackMessage.value = "Véhicule enregistré dans le terminal (${vehicle.displayTitle})."
                onSaved(vehicleId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Erreur lors de la sauvegarde."
            }
            _isSaving.value = false
        }
    }

    fun importBatchVehiclesFromCsvOrJson(rawContent: String, format: ListingSourceFormat) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val vehicles = ListingParserEngine.parseVehiclesFromJsonOrCsv(rawContent)
                if (vehicles.isEmpty()) {
                    _feedbackMessage.value = "Aucun véhicule valide détecté dans le fichier importé."
                } else {
                    var imported = 0
                    vehicles.take(25).forEach { v ->
                        val flags = AntiScamRadarEngine.autoDetectFlags(v, null, rawContent)
                        val res = repository.saveAnalyzedVehicleBundle(
                            vehicle = v,
                            rawListingText = rawContent.take(5000),
                            sourceFormat = format,
                            extractionMode = format.name,
                            initialFlags = flags
                        )
                        if (res.isSuccess) {
                            imported++
                            res.getOrNull()?.let { _selectedVehicleId.value = it }
                        }
                    }
                    _feedbackMessage.value = "$imported véhicule(s) importé(s) et analysé(s)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedbackMessage.value = "Format CSV/JSON invalide : ${e.localizedMessage}"
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun updateVehicleProfitability(
        vehicle: Vehicle,
        askingPrice: Double,
        negotiatedPrice: Double,
        travelCost: Double,
        transportCost: Double,
        registrationCost: Double,
        inspectionCost: Double,
        carPassCost: Double,
        repairCost: Double,
        cleaningCost: Double,
        adminCost: Double,
        sellingFees: Double,
        otherCost: Double,
        resalePrudent: Double,
        resaleRealistic: Double,
        resaleAmbitious: Double
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateVehicleFields(
                vehicle.id,
                mapOf(
                    "askingPrice" to askingPrice.coerceAtLeast(0.0),
                    "negotiatedPrice" to negotiatedPrice.coerceAtLeast(0.0),
                    "travelCost" to travelCost.coerceAtLeast(0.0),
                    "transportCost" to transportCost.coerceAtLeast(0.0),
                    "registrationCost" to registrationCost.coerceAtLeast(0.0),
                    "inspectionCost" to inspectionCost.coerceAtLeast(0.0),
                    "carPassCost" to carPassCost.coerceAtLeast(0.0),
                    "repairCost" to repairCost.coerceAtLeast(0.0),
                    "cleaningCost" to cleaningCost.coerceAtLeast(0.0),
                    "adminCost" to adminCost.coerceAtLeast(0.0),
                    "sellingFees" to sellingFees.coerceAtLeast(0.0),
                    "otherCost" to otherCost.coerceAtLeast(0.0),
                    "resalePrudent" to resalePrudent.coerceAtLeast(0.0),
                    "resaleRealistic" to resaleRealistic.coerceAtLeast(0.0),
                    "resaleAmbitious" to resaleAmbitious.coerceAtLeast(0.0)
                )
            )
            _feedbackMessage.value = if (res.isSuccess) {
                "Paramètres de rentabilité enregistrés."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Échec de la mise à jour."
            }
            _isSaving.value = false
        }
    }

    fun applyMarketEstimateToVehicle(
        vehicle: Vehicle,
        prudent: Double,
        realistic: Double,
        ambitious: Double
    ) {
        viewModelScope.launch {
            val res = repository.updateVehicleFields(
                vehicle.id,
                mapOf(
                    "resalePrudent" to prudent.coerceAtLeast(0.0),
                    "resaleRealistic" to realistic.coerceAtLeast(0.0),
                    "resaleAmbitious" to ambitious.coerceAtLeast(0.0)
                )
            )
            _feedbackMessage.value = if (res.isSuccess) {
                "Prix de revente (Prudent / Conseillé / Ambitieux) appliqués au calculateur."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur lors de l'application."
            }
        }
    }

    fun addComparable(comparable: MarketComparable) {
        viewModelScope.launch {
            val res = repository.addComparable(comparable)
            _feedbackMessage.value = if (res.isSuccess) {
                "Comparable ajouté au marché ${comparable.market}."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur d'ajout comparable."
            }
        }
    }

    fun importComparablesFromFile(rawContent: String, vehicleId: String, market: String) {
        viewModelScope.launch {
            try {
                val items = ListingParserEngine.parseComparablesFromCsvOrJson(
                    rawContent = rawContent,
                    vehicleId = vehicleId,
                    defaultMarket = market,
                    todayIso = "2026-12-13"
                )
                if (items.isEmpty()) {
                    _feedbackMessage.value = "Aucun comparable valide trouvé dans le fichier."
                } else {
                    val res = repository.importComparables(items)
                    _feedbackMessage.value = if (res.isSuccess) {
                        "${res.getOrNull()} comparable(s) importé(s) sur $market."
                    } else {
                        res.exceptionOrNull()?.localizedMessage ?: "Erreur d'import comparables."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedbackMessage.value = "Erreur lecture comparables : ${e.localizedMessage}"
            }
        }
    }

    fun deleteComparable(comparableId: String) {
        viewModelScope.launch {
            repository.deleteComparable(comparableId)
        }
    }

    fun toggleScamFlag(
        vehicleId: String,
        currentFlags: List<String>,
        flagKey: String,
        vehicleChecks: List<VehicleCheck>
    ) {
        viewModelScope.launch {
            val nextSet = currentFlags.toMutableSet()
            if (flagKey in nextSet) nextSet.remove(flagKey) else nextSet.add(flagKey)
            val evaluation = AntiScamRadarEngine.evaluate(nextSet, vehicleChecks)
            val res = repository.saveRiskEvaluation(vehicleId, evaluation)
            if (res.isFailure) {
                _feedbackMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Erreur mise à jour radar."
            }
        }
    }

    fun toggleVerificationCheck(
        vehicleId: String,
        checkKey: String,
        label: String,
        newCompleted: Boolean,
        currentFlags: List<String>,
        currentChecks: List<VehicleCheck>
    ) {
        viewModelScope.launch {
            val res = repository.toggleVehicleCheck(vehicleId, checkKey, label, newCompleted)
            if (res.isSuccess) {
                val updatedChecks = AntiScamRadarEngine.standardChecklist.map { tpl ->
                    val existing = currentChecks.firstOrNull { it.checkKey == tpl.key }
                    val done = if (tpl.key == checkKey) newCompleted else (existing?.completed ?: false)
                    VehicleCheck(
                        vehicleId = vehicleId,
                        checkKey = tpl.key,
                        label = tpl.label,
                        completed = done
                    )
                }
                val evaluation = AntiScamRadarEngine.evaluate(currentFlags.toSet(), updatedChecks)
                repository.saveRiskEvaluation(vehicleId, evaluation)
            } else {
                _feedbackMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Erreur checklist."
            }
        }
    }

    fun updateCrmStatus(vehicle: Vehicle, status: CrmStatus) {
        viewModelScope.launch {
            val res = repository.updateCrmStatus(vehicle, status)
            if (res.isSuccess) {
                _feedbackMessage.value = "Statut CRM : ${status.label}"
            } else {
                _feedbackMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Erreur statut CRM."
            }
        }
    }

    fun updateCrmFinancialsAndSpecs(
        vehicleId: String,
        offeredPrice: Double?,
        finalPurchasePrice: Double?,
        salePrice: Double?,
        reminderText: String,
        vin: String,
        euroStandard: String,
        sellerPhone: String = "",
        sellerName: String = ""
    ) {
        viewModelScope.launch {
            val updates = mutableMapOf<String, Any>()
            offeredPrice?.let { updates["offeredPrice"] = it.coerceAtLeast(0.0) }
            finalPurchasePrice?.let { updates["finalPurchasePrice"] = it.coerceAtLeast(0.0) }
            salePrice?.let { updates["salePrice"] = it.coerceAtLeast(0.0) }
            if (reminderText.isNotBlank()) updates["reminderText"] = reminderText.take(300)
            if (vin.isNotBlank()) updates["vin"] = vin.trim().uppercase().take(40)
            if (euroStandard.isNotBlank()) updates["euroStandard"] = euroStandard.trim().take(30)
            if (sellerPhone.isNotBlank()) updates["sellerPhone"] = sellerPhone.trim().take(40)
            if (sellerName.isNotBlank()) updates["sellerName"] = sellerName.trim().take(120)

            val res = repository.updateVehicleFields(vehicleId, updates)
            _feedbackMessage.value = if (res.isSuccess) {
                "Fiche CRM mise à jour."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur mise à jour fiche."
            }
        }
    }

    fun addExpense(vehicleId: String, category: String, label: String, amount: Double, country: String) {
        viewModelScope.launch {
            val res = repository.addExpense(vehicleId, category, label, amount, country)
            _feedbackMessage.value = if (res.isSuccess) {
                "Dépense ajoutée (${amount.toInt()} €)."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur ajout dépense."
            }
        }
    }

    fun addTransaction(vehicleId: String, txType: TransactionType, amount: Double, counterparty: String, reference: String) {
        viewModelScope.launch {
            val res = repository.addTransaction(vehicleId, txType, amount, counterparty, reference)
            _feedbackMessage.value = if (res.isSuccess) {
                "Transaction ${txType.label} enregistrée."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur transaction."
            }
        }
    }

    fun addDocument(vehicleId: String, docType: DocumentType, title: String, uriString: String, mimeType: String) {
        viewModelScope.launch {
            val res = repository.addDocument(vehicleId, docType, title, uriString, mimeType)
            _feedbackMessage.value = if (res.isSuccess) {
                "${docType.label} ajouté(e) au dossier."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur ajout pièce."
            }
        }
    }

    fun addNote(vehicleId: String, noteType: NoteType, content: String) {
        viewModelScope.launch {
            val res = repository.addNote(vehicleId, noteType, content)
            _feedbackMessage.value = if (res.isSuccess) {
                "Note enregistrée."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur enregistrement note."
            }
        }
    }

    fun generateNegotiationMessages(vehicle: Vehicle, targetPrice: Double, notesContext: String) {
        viewModelScope.launch {
            _negotiationDraftState.value = AiTaskState.Loading
            val res = aiService.generateNegotiationMessages(vehicle, targetPrice, notesContext)
            res.onSuccess { draft ->
                _negotiationDraftState.value = AiTaskState.Success(draft)
            }.onFailure { err ->
                _negotiationDraftState.value = AiTaskState.Error(
                    err.localizedMessage ?: "Échec génération messages FR/NL."
                )
            }
        }
    }

    fun deleteVehicle(vehicleId: String) {
        viewModelScope.launch {
            val res = repository.deleteVehicle(vehicleId)
            if (res.isSuccess) {
                if (_selectedVehicleId.value == vehicleId) _selectedVehicleId.value = null
                _feedbackMessage.value = "Véhicule supprimé."
            } else {
                _feedbackMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Erreur suppression."
            }
        }
    }

    fun updateSettings(displayName: String, defaultMarket: String, targetMarginPercent: Double) {
        viewModelScope.launch {
            val res = repository.updateUserSettings(displayName, defaultMarket, targetMarginPercent)
            _feedbackMessage.value = if (res.isSuccess) {
                "Paramètres enregistrés."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erreur paramètres."
            }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun buildBackupJson(
        profile: UserProfile?,
        vehicles: List<Vehicle>,
        listings: List<Listing>,
        comparables: List<MarketComparable>,
        riskAssessments: List<RiskAssessment>,
        vehicleChecks: List<VehicleCheck>,
        expenses: List<Expense>,
        transactions: List<Transaction>,
        documents: List<DocumentItem>,
        notes: List<Note>,
        notifications: List<NotificationItem>
    ): String = repository.buildBackupJson(
        profile, vehicles, listings, comparables, riskAssessments, vehicleChecks,
        expenses, transactions, documents, notes, notifications
    )

    /** Restores a JSON export into the active store (local or cloud account). */
    fun importBackupJson(json: String) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            _feedbackMessage.value = try {
                val backup = withContext(Dispatchers.Default) { AutoFlipBackupReader.parse(json) }
                // The duplicate check needs the real stock: never compare against a list that is still loading.
                val loaded = withTimeoutOrNull(15_000) {
                    vehiclesState.first { it !is StreamState.Loading }
                }
                val existingVehicles = (loaded as? StreamState.Success)?.data
                    ?: throw IllegalArgumentException("Stock pas encore chargé : réessayez dans quelques secondes.")
                val summary = AutoFlipBackupImporter.import(repository, backup, existingVehicles)
                "Import terminé : ${summary.label}."
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                e.message ?: "Sauvegarde invalide."
            } catch (e: Exception) {
                "Import impossible : ${e.localizedMessage ?: "erreur inconnue"}"
            } finally {
                _isSaving.value = false
            }
        }
    }
}
