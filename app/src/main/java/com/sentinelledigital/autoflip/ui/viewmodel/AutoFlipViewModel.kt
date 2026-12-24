package com.sentinelledigital.autoflip.ui.viewmodel

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sentinelledigital.autoflip.data.ai.AiGateway
import com.sentinelledigital.autoflip.data.ai.AiTelemetry
import com.sentinelledigital.autoflip.data.ai.BilingualNegotiationDraft
import com.sentinelledigital.autoflip.data.ai.LiveSearchParser
import com.sentinelledigital.autoflip.data.marketplace.AdvertPage
import com.sentinelledigital.autoflip.data.marketplace.AdvertPageReader
import com.sentinelledigital.autoflip.data.marketplace.ListingHistoryStore
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEvent
import com.sentinelledigital.autoflip.data.marketplace.FollowedListingTracker
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.BelgianRegion
import com.sentinelledigital.autoflip.data.marketplace.LiveSearchCacheStore
import com.sentinelledigital.autoflip.data.monetization.MonetizationRepository
import com.sentinelledigital.autoflip.domain.monetization.Feature
import com.sentinelledigital.autoflip.domain.monetization.PaywallPrompt
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.data.repository.AutoFlipDataSource
import com.sentinelledigital.autoflip.data.repository.AutoFlipRepository
import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.AdvertInput
import com.sentinelledigital.autoflip.domain.engine.GroupReaderEngine
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.LiveListingStockBuilder
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityReport
import com.sentinelledigital.autoflip.domain.engine.SharedListingAnalyzer
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.SearchFilters
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.data.repository.AutoFlipBackupImporter
import com.sentinelledigital.autoflip.data.repository.AutoFlipBackupReader
import com.sentinelledigital.autoflip.domain.model.DocumentItem
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Listing
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Note
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.NotificationItem
import com.sentinelledigital.autoflip.domain.model.RiskAssessment
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.Transaction
import com.sentinelledigital.autoflip.domain.model.TransactionType
import com.sentinelledigital.autoflip.domain.model.UserProfile
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AutoFlipViewModel"
private const val SCREENSHOT_HINT = "Fais une capture d'écran de l'annonce et envoie-la avec le bouton juste en dessous."
private const val PASTE_TEXT_HINT = "Copie le texte de l'annonce et colle-le ici."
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

/**
 * État et actions de l'écran principal : stock/CRM via [AutoFlipDataSource], sourcing live,
 * analyse IA (quota quotidien via [monetization]), négociation, sauvegarde et alertes.
 * Les flux sont exposés en [StateFlow] et les échecs Firestore deviennent des [StreamState.Error].
 */
class AutoFlipViewModel(
    private val repository: AutoFlipDataSource,
    private val aiService: AiGateway,
    val currentUserId: String,
    private val onNewListingsPopup: (List<LiveWebListing>) -> Unit = {},
    private val onSyncWatchPrefs: (
        query: String,
        country: String,
        maxBudget: String,
        includeCommercial: Boolean,
        enabled: Boolean,
        seenUrls: Set<String>
    ) -> Unit = { _, _, _, _, _, _ -> },
    initialAutoWatchSave: Boolean = false,
    private val onSyncAutoWatchSave: (Boolean) -> Unit = {},
    /** The app passes the saved switch (on by default); tests keep the old "every new advert" popup. */
    initialOnlyRealDeals: Boolean = false,
    /** Saves the "vraies bonnes affaires only" switch and the resale market for background alerts. */
    private val onSyncRealDealAlerts: (onlyRealDeals: Boolean, targetMarket: String) -> Unit = { _, _ -> },
    private val listingHistory: ListingHistoryStore? = null,
    initialRegion: BelgianRegion = BelgianRegion.WALLONIE_BRUXELLES,
    private val onSyncRegion: (BelgianRegion) -> Unit = {},
    /** Followed adverts (in the stock) whose price just dropped. */
    private val onFollowedPriceDrops: (List<LiveWebListing>) -> Unit = {},
    /** Re-opens followed adverts (stock vehicles); null in tests. Second arg = force all. */
    private val followedChecker: (suspend (List<Vehicle>, Boolean) -> List<FollowedListingEvent>)? = null,
    private val onFollowedEvents: (List<FollowedListingEvent>) -> Unit = {},
    initialFollowedTracking: Boolean = true,
    private val onSyncFollowedTracking: (Boolean) -> Unit = {},
    /** Loads backend-scraped listings from the Firestore mirror; null = not available. */
    private val backendListingLoader: (suspend () -> List<LiveWebListing>)? = null,
    /** Plan et compteurs d'usage ; null = quotas non appliqués (tests et anciens appels). */
    private val monetization: MonetizationRepository? = null,
    /** Cache local de la dernière recherche sourcing ; null = pas de cache (tests). */
    private val liveSearchCache: LiveSearchCacheStore? = null,
    /** Opens the page of a pasted advert link. */
    private val readAdvertPage: suspend (String) -> AdvertPage = AdvertPageReader::read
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

    private val monetizationController = MonetizationController(monetization)

    val entitlementState: StateFlow<UserEntitlement> get() = monetizationController.entitlementState
    val usageTodayState: StateFlow<UsageCounters> get() = monetizationController.usageTodayState
    val entitlementLoadedState: StateFlow<Boolean> get() = monetizationController.loadedState
    val liveSearchesTodayState: StateFlow<Int> get() = monetizationController.liveSearchesToday

    private val _paywall = MutableStateFlow<PaywallPrompt?>(null)
    /** Invitation à changer de forfait (fonction réservée ou limite atteinte), affichée par l'UI. */
    val paywallState: StateFlow<PaywallPrompt?> = _paywall.asStateFlow()

    /** Relit le plan et les crédits, par exemple au retour de la page de paiement. */
    suspend fun refreshPlan() = monetizationController.load()

    fun dismissPaywall() {
        _paywall.value = null
    }

    /** Vrai si la fonction est incluse ; sinon affiche l'invitation et renvoie faux. */
    fun requireFeature(feature: Feature): Boolean {
        val block = monetizationController.featureBlock(feature) ?: return true
        _paywall.value = block
        return false
    }

    fun showPaywall(prompt: PaywallPrompt) {
        _paywall.value = prompt
    }

    /** Résultats visibles par recherche selon le plan (0 = illimité). */
    fun resultsLimit(): Int = monetizationController.resultsLimit()

    private fun stockCount(): Int = (vehiclesState.value as? StreamState.Success)?.data?.size ?: 0

    private fun requireStockRoom(adding: Int = 1): Boolean {
        val block = monetizationController.stockBlock(stockCount() + adding - 1) ?: return true
        _paywall.value = block
        return false
    }

    private fun currentTargetMarket(): String =
        (userProfileState.value as? StreamState.Success)?.data?.defaultMarket ?: "BE"

    private val _isFollowedTrackingEnabled = MutableStateFlow(initialFollowedTracking)
    val isFollowedTrackingEnabled: StateFlow<Boolean> = _isFollowedTrackingEnabled.asStateFlow()

    private val _isCheckingFollowed = MutableStateFlow(false)
    val isCheckingFollowed: StateFlow<Boolean> = _isCheckingFollowed.asStateFlow()

    fun setFollowedTrackingEnabled(enabled: Boolean) {
        _isFollowedTrackingEnabled.value = enabled
        onSyncFollowedTracking(enabled)
        _feedbackMessage.value = if (enabled) {
            "Suivi activé : l'app revérifie chaque jour les annonces de ton stock (prix, annonce retirée)."
        } else {
            "Suivi des annonces du stock désactivé."
        }
    }

    /**
     * Re-checks the adverts of stock vehicles not bought yet. [force] = manual button: every
     * advert is checked now and a summary is shown even when nothing changed.
     */
    fun checkFollowedListings(force: Boolean) {
        val checker = followedChecker ?: return
        if (!_isFollowedTrackingEnabled.value && !force) return
        if (_isCheckingFollowed.value) return
        viewModelScope.launch {
            _isCheckingFollowed.value = true
            try {
                val vehicles = (vehiclesState.value as? StreamState.Success)?.data.orEmpty()
                val tracked = FollowedListingTracker.trackable(vehicles).size
                val events = runCatching { checker(vehicles, force) }.getOrElse { emptyList() }
                if (events.isNotEmpty()) {
                    onFollowedEvents(events)
                    _feedbackMessage.value = "${events.size} changement(s) sur tes annonces suivies : regarde les rappels dans ton stock."
                } else if (force) {
                    _feedbackMessage.value = if (tracked == 0) {
                        "Aucune annonce à suivre : ajoute des annonces à ton stock (avant achat)."
                    } else {
                        "$tracked annonce(s) vérifiée(s) : pas de changement (certains sites bloquent la vérification)."
                    }
                }
            } finally {
                _isCheckingFollowed.value = false
            }
        }
    }

    private val _belgianRegion = MutableStateFlow(initialRegion)
    val belgianRegion: StateFlow<BelgianRegion> = _belgianRegion.asStateFlow()

    fun setBelgianRegion(region: BelgianRegion) {
        if (_belgianRegion.value == region) return
        _belgianRegion.value = region
        onSyncRegion(region)
        liveMarketplace.onScoringSettingsChanged()
    }

    /** Keeps only price drops on adverts already in the stock (same canonical URL). */
    private fun handlePriceDrops(drops: List<LiveWebListing>) {
        val vehicles = (vehiclesState.value as? StreamState.Success)?.data.orEmpty()
        val followed = vehicles.mapNotNull { v -> v.listingUrl.takeIf { it.isNotBlank() }?.let(ListingDedupEngine::canonicalUrl) }.toSet()
        if (followed.isEmpty()) return
        val hits = drops.filter { ListingDedupEngine.canonicalUrl(it.listingUrl) in followed }
        if (hits.isEmpty()) return
        val top = hits.first()
        _feedbackMessage.value = "Baisse de prix sur ${hits.size} annonce(s) suivie(s) : ${top.title.take(40)} passe à ${ProfitabilityEngine.formatEuroInt(top.askingPrice)} €."
        onFollowedPriceDrops(hits)
    }

    private val _isOnlyRealDealsAlerts = MutableStateFlow(initialOnlyRealDeals)
    val isOnlyRealDealsAlerts: StateFlow<Boolean> = _isOnlyRealDealsAlerts.asStateFlow()

    fun setOnlyRealDealsAlerts(enabled: Boolean) {
        if (enabled && !requireFeature(Feature.REAL_DEAL_ALERTS)) return
        _isOnlyRealDealsAlerts.value = enabled
        onSyncRealDealAlerts(enabled, currentTargetMarket())
        _feedbackMessage.value = if (enabled) {
            "Alertes uniquement pour les vraies bonnes affaires (au moins 10 % sous le marché, import compris)."
        } else {
            "Alertes pour toutes les nouvelles annonces."
        }
    }

    private val liveMarketplace = LiveMarketplaceController(
        scope = viewModelScope,
        aiService = aiService,
        backendListingLoader = backendListingLoader,
        searchCache = liveSearchCache,
        historyStore = listingHistory,
        onlyRealDealsProvider = { _isOnlyRealDealsAlerts.value },
        regionProvider = { _belgianRegion.value },
        onPriceDrops = { drops -> handlePriceDrops(drops) },
        targetMarketProvider = ::currentTargetMarket,
        facebookAllowedProvider = { monetizationController.canUse(Feature.FACEBOOK_SOURCES) },
        onSyncWatchPrefs = { q, country, budget, commercial, enabled, seen ->
            onSyncWatchPrefs(q, country, budget, commercial, enabled, seen)
            onSyncRealDealAlerts(_isOnlyRealDealsAlerts.value, currentTargetMarket())
        },
        onNewListingsPopup = onNewListingsPopup,
        onFreshListingsDetected = { fresh ->
            if (_isAutoWatchSaveEnabled.value) autoSaveFreshListings(fresh)
        },
        onMessage = { message -> _feedbackMessage.value = message }
    )

    val liveSearchQuery: StateFlow<String> get() = liveMarketplace.liveSearchQuery
    val qualityRemoved: StateFlow<List<com.sentinelledigital.autoflip.domain.engine.QualityRemoval>> get() = liveMarketplace.qualityRemoved
    val liveCountryFilter: StateFlow<String> get() = liveMarketplace.liveCountryFilter
    val liveMaxBudget: StateFlow<String> get() = liveMarketplace.liveMaxBudget
    val liveIncludeCommercial: StateFlow<Boolean> get() = liveMarketplace.liveIncludeCommercial
    val liveMinBudget: StateFlow<String> get() = liveMarketplace.liveMinBudget
    val liveCategory: StateFlow<VehicleCategory> get() = liveMarketplace.liveCategory
    val liveEuroFilter: StateFlow<EuroFilter> get() = liveMarketplace.liveEuroFilter
    val liveSort: StateFlow<SourcingSort> get() = liveMarketplace.liveSort
    val liveSourceKind: StateFlow<SourceKind> get() = liveMarketplace.liveSourceKind
    val liveLanguage: StateFlow<SourcingLanguage> get() = liveMarketplace.liveLanguage
    val liveFuel: StateFlow<String> get() = liveMarketplace.liveFuel
    val liveGearbox: StateFlow<String> get() = liveMarketplace.liveGearbox
    val liveSellerFilter: StateFlow<String> get() = liveMarketplace.liveSellerFilter
    val liveMinYear: StateFlow<String> get() = liveMarketplace.liveMinYear
    val liveMaxYear: StateFlow<String> get() = liveMarketplace.liveMaxYear
    val liveMaxMileage: StateFlow<String> get() = liveMarketplace.liveMaxMileage
    val liveListingsState: StateFlow<AiTaskState<LiveWebSearchResult>> get() = liveMarketplace.liveListingsState
    val liveScanProgress: StateFlow<LiveScanProgress?> get() = liveMarketplace.liveScanProgress
    val isLiveWatchEnabled: StateFlow<Boolean> get() = liveMarketplace.isLiveWatchEnabled
    val lastLiveSyncLabel: StateFlow<String> get() = liveMarketplace.lastLiveSyncLabel
    val newDealsCount: StateFlow<Int> get() = liveMarketplace.newDealsCount

    private val _isDiscreetClientMode = MutableStateFlow(false)
    val isDiscreetClientMode: StateFlow<Boolean> = _isDiscreetClientMode.asStateFlow()

    /** When on, fresh listings found by the live watch are added to the stock automatically. */
    private val _isAutoWatchSaveEnabled = MutableStateFlow(initialAutoWatchSave)
    val isAutoWatchSaveEnabled: StateFlow<Boolean> = _isAutoWatchSaveEnabled.asStateFlow()

    init {
        if (repository is AutoFlipRepository) {
            Firebase.auth.currentUser?.let { user ->
                viewModelScope.launch {
                    repository.ensureUserProfile(user)
                }
            }
        }
        viewModelScope.launch { monetizationController.load() }
        // Safe to launch AFTER all MutableStateFlow properties are initialized.
        // With a cached last search, the cached page is shown at once and refreshed silently.
        if (liveMarketplace.restoreCachedSearch()) {
            fetchLiveWebListings(isAutoPoll = true)
        } else {
            // Started by the app, not by the person: it must not use one of the free daily searches.
            liveMarketplace.fetchLiveWebListings(
                query = "voitures occasion et utilitaires bonnes affaires",
                countryFilter = "Tous",
                maxBudget = "",
                includeCommercial = true
            )
        }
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
        aiExtractionJob?.cancel()
        _aiExtractionState.value = AiTaskState.Idle
    }

    fun clearNegotiationDraft() {
        _negotiationDraftState.value = AiTaskState.Idle
    }

    fun updateLiveQuery(query: String) = liveMarketplace.updateLiveQuery(query)
    fun updateLiveCountryFilter(country: String) = liveMarketplace.updateLiveCountryFilter(country)
    fun updateLiveMaxBudget(budget: String) = liveMarketplace.updateLiveMaxBudget(budget)
    fun updateLiveMinBudget(budget: String) = liveMarketplace.updateLiveMinBudget(budget)
    fun updateLiveIncludeCommercial(include: Boolean) = liveMarketplace.updateLiveIncludeCommercial(include)
    fun updateLiveCategory(category: VehicleCategory) = liveMarketplace.updateLiveCategory(category)
    fun updateLiveEuroFilter(filter: EuroFilter) = liveMarketplace.updateLiveEuroFilter(filter)
    fun updateLiveSort(sort: SourcingSort) = liveMarketplace.updateLiveSort(sort)
    fun updateLiveSourceKind(kind: SourceKind) = liveMarketplace.updateLiveSourceKind(kind)
    fun updateLiveLanguage(language: SourcingLanguage) = liveMarketplace.updateLiveLanguage(language)
    fun updateLiveFuel(fuel: String) = liveMarketplace.updateLiveFuel(fuel)
    fun updateLiveGearbox(gearbox: String) = liveMarketplace.updateLiveGearbox(gearbox)
    fun updateLiveSellerFilter(seller: String) = liveMarketplace.updateLiveSellerFilter(seller)
    fun updateLiveMinYear(year: String) = liveMarketplace.updateLiveMinYear(year)
    fun updateLiveMaxYear(year: String) = liveMarketplace.updateLiveMaxYear(year)
    fun updateLiveMaxMileage(km: String) = liveMarketplace.updateLiveMaxMileage(km)

    fun toggleDiscreetClientMode() {
        val next = !_isDiscreetClientMode.value
        _isDiscreetClientMode.value = next
        _feedbackMessage.value = if (next) {
            "Marges cachées : tu peux montrer ton écran à un vendeur ou un acheteur, tes prix d'achat et marges sont masqués."
        } else {
            "Marges visibles : prix d'achat, marges et seuils de négociation affichés."
        }
    }

    fun setAutoWatchSaveEnabled(enabled: Boolean) {
        if (enabled && !requireFeature(Feature.AUTO_STOCK_SAVE)) return
        _isAutoWatchSaveEnabled.value = enabled
        onSyncAutoWatchSave(enabled)
        _feedbackMessage.value = if (enabled) {
            "Veille auto activée : chaque nouvelle annonce trouvée part directement dans ton stock."
        } else {
            "Veille auto désactivée : les nouvelles annonces restent dans les résultats."
        }
    }

    fun setLiveWatchEnabled(enabled: Boolean) {
        if (enabled && !requireFeature(Feature.LIVE_WATCH)) return
        liveMarketplace.setLiveWatchEnabled(enabled)
    }

    /** Coupe la veille et les options Pro restées actives après un passage en Gratuit. */
    fun enforcePlanOptions() {
        if (!monetizationController.canUse(Feature.LIVE_WATCH) && isLiveWatchEnabled.value) {
            liveMarketplace.setLiveWatchEnabled(false)
        }
        if (!monetizationController.canUse(Feature.AUTO_STOCK_SAVE) && _isAutoWatchSaveEnabled.value) {
            _isAutoWatchSaveEnabled.value = false
            onSyncAutoWatchSave(false)
        }
    }

    fun fetchLiveWebListings(
        query: String = liveSearchQuery.value,
        countryFilter: String = liveCountryFilter.value,
        maxBudget: String = liveMaxBudget.value,
        includeCommercial: Boolean = liveIncludeCommercial.value,
        category: VehicleCategory = liveCategory.value,
        isAutoPoll: Boolean = false
    ) {
        if (isAutoPoll) {
            liveMarketplace.fetchLiveWebListings(query, countryFilter, maxBudget, includeCommercial, category, true)
            return
        }
        viewModelScope.launch {
            val block = monetizationController.consumeLiveSearch()
            if (block != null) {
                _paywall.value = block
            } else {
                liveMarketplace.fetchLiveWebListings(query, countryFilter, maxBudget, includeCommercial, category, false)
            }
        }
    }

    internal fun applyLiveSearchSuccess(result: LiveWebSearchResult) =
        liveMarketplace.applyLiveSearchSuccess(result)

    private fun buildVehicleFromListing(listing: LiveWebListing, targetMargin: Double): Pair<Vehicle, String> {
        val built = LiveListingStockBuilder.build(listing, targetMargin)
        return built.vehicle to built.rawSummary
    }

    private fun vehicleFingerprint(vehicle: Vehicle): String = LiveListingStockBuilder.fingerprint(vehicle)

    fun followLiveListing(listing: LiveWebListing, onSaved: (String) -> Unit = {}) {
        val targetMargin = (userProfileState.value as? StreamState.Success)?.data?.targetMarginPercent ?: 15.0
        val (vehicle, rawSummary) = buildVehicleFromListing(listing, targetMargin)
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

    /**
     * Adds ads shared from WhatsApp / Facebook groups (or pasted in the group watch screen)
     * straight into the active stock (local file or Firestore account). Duplicates are skipped.
     */
    fun importSharedAds(rawTexts: List<String>, onImported: (listingId: String, vehicleId: String) -> Unit = { _, _ -> }) {
        if (rawTexts.isEmpty()) return
        val adCount = rawTexts.flatMap { GroupWatchEngine.splitAds(it) }.size
        if (adCount > 1 && !requireFeature(Feature.GROUP_IMPORT)) return
        if (!requireStockRoom(adCount.coerceAtLeast(1))) return
        viewModelScope.launch {
            _isSaving.value = true
            val targetMargin = (userProfileState.value as? StreamState.Success)?.data?.targetMarginPercent ?: 15.0
            val ads = rawTexts
                .flatMap { GroupWatchEngine.splitAds(it) }
                .distinctBy { GroupWatchEngine.fingerprint(it) }
                .take(GroupWatchEngine.MAX_ADS)
            val existing = runCatching { repository.observeVehicles(currentUserId).first() }
                .getOrElse { (vehiclesState.value as? StreamState.Success)?.data.orEmpty() }
            val knownUrls = existing.mapNotNull { it.listingUrl.trim().ifBlank { null } }.toMutableSet()
            val knownFingerprints = existing.map(::vehicleFingerprint).toMutableSet()
            var imported = 0
            var failures = 0
            ads.forEach { raw ->
                val assessment = SharedListingAnalyzer.assess(raw)
                val listing = assessment.listing
                val url = listing.listingUrl.trim()
                if (url.isNotBlank() && url in knownUrls) return@forEach
                val (vehicle, rawSummary) = buildVehicleFromListing(listing, targetMargin)
                val fingerprint = vehicleFingerprint(vehicle)
                if (fingerprint in knownFingerprints) return@forEach
                val flags = AntiScamRadarEngine.autoDetectFlags(
                    vehicle = vehicle,
                    marketMedianPrice = null,
                    rawListingText = "$raw ${listing.scamFlags.joinToString(" ")}"
                )
                val res = repository.saveAnalyzedVehicleBundle(
                    vehicle = vehicle,
                    rawListingText = rawSummary,
                    sourceFormat = ListingSourceFormat.TEXT,
                    extractionMode = "GROUP_WATCH",
                    initialFlags = flags
                )
                res.onSuccess { vehicleId ->
                    imported++
                    knownFingerprints += fingerprint
                    if (url.isNotBlank()) knownUrls += url
                    _selectedVehicleId.value = vehicleId
                    onImported(listing.id, vehicleId)
                }.onFailure { failures++ }
            }
            _feedbackMessage.value = when {
                imported == 0 && failures > 0 -> "Impossible d'ajouter ces annonces au stock ($failures erreur(s))."
                imported == 0 -> "Aucune nouvelle annonce à ajouter (doublon ou texte sans prix)."
                imported == 1 -> "1 annonce ajoutée au stock depuis le groupe."
                else -> "$imported annonces ajoutées au stock depuis les groupes."
            }
            _isSaving.value = false
        }
    }

    /** Auto-import used by the live watch: keeps the best new listings without user taps. */
    private fun autoSaveFreshListings(listings: List<LiveWebListing>) {
        val candidates = listings.take(5)
        if (candidates.isEmpty()) return
        viewModelScope.launch {
            val targetMargin = (userProfileState.value as? StreamState.Success)?.data?.targetMarginPercent ?: 15.0
            val existing = runCatching { repository.observeVehicles(currentUserId).first() }
                .getOrElse { (vehiclesState.value as? StreamState.Success)?.data.orEmpty() }
            val knownUrls = existing.mapNotNull { it.listingUrl.trim().ifBlank { null } }.toMutableSet()
            val knownFingerprints = existing.map(::vehicleFingerprint).toMutableSet()
            var saved = 0
            candidates.forEach { listing ->
                val url = listing.listingUrl.trim()
                if (url.isNotBlank() && url in knownUrls) return@forEach
                val (vehicle, rawSummary) = buildVehicleFromListing(listing, targetMargin)
                val fingerprint = vehicleFingerprint(vehicle)
                if (fingerprint in knownFingerprints) return@forEach
                val flags = AntiScamRadarEngine.autoDetectFlags(
                    vehicle = vehicle,
                    marketMedianPrice = null,
                    rawListingText = "$rawSummary ${listing.scamFlags.joinToString(" ")}"
                )
                repository.saveAnalyzedVehicleBundle(
                    vehicle = vehicle,
                    rawListingText = rawSummary,
                    sourceFormat = ListingSourceFormat.TEXT,
                    extractionMode = "AUTO_WATCH",
                    initialFlags = flags
                ).onSuccess { vehicleId ->
                    saved++
                    knownFingerprints += fingerprint
                    if (url.isNotBlank()) knownUrls += url
                    _selectedVehicleId.value = vehicleId
                }
            }
            if (saved > 0) {
                _feedbackMessage.value = if (saved == 1) {
                    "1 nouvelle annonce ajoutée au stock automatiquement."
                } else {
                    "$saved nouvelles annonces ajoutées au stock automatiquement."
                }
            }
        }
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
        launchAiExtraction { extractWithAi(rawText, sourcePlatform) }
    }

    private var aiExtractionJob: Job? = null

    /** Runs one analysis at a time: a new one replaces the one still running. */
    private fun launchAiExtraction(block: suspend () -> AiTaskState<ParsedListingDraft>) {
        aiExtractionJob?.cancel()
        aiExtractionJob = viewModelScope.launch {
            _aiExtractionState.value = AiTaskState.Loading
            _aiExtractionState.value = block()
        }
    }

    /** What to do when an advert cannot be opened. */
    private val otherWayHint: String get() = if (aiService.isEnabled) SCREENSHOT_HINT else PASTE_TEXT_HINT

    private suspend fun extractWithAi(rawText: String, sourcePlatform: String): AiTaskState<ParsedListingDraft> {
        if (!aiService.isEnabled) {
            return AiTaskState.Success(ListingParserEngine.parseFromTextHeuristic(rawText, sourcePlatform))
        }
        monetizationController.checkAiQuotaMessage()?.let { return AiTaskState.Error(it) }
        return aiService.extractListingDetails(rawText, sourcePlatform).fold(
            onSuccess = { draft ->
                monetizationController.recordAiAnalysis(negotiationDraft = false)
                AiTaskState.Success(draft)
            },
            onFailure = { err ->
                // The AI can be missing (no Firebase config) or unreachable: never leave the user
                // with a raw technical error, run the local analysis instead and say so.
                Log.w(TAG, "AI extraction unavailable, local fallback: ${err.javaClass.simpleName}")
                val local = ListingParserEngine.parseFromTextHeuristic(rawText, sourcePlatform)
                AiTaskState.Success(
                    local.copy(extractionSource = "Analyse locale — l'IA n'a pas répondu : ${AiTelemetry.userReason(err)}")
                )
            }
        )
    }

    /** Analyses whatever the user pasted or shared: the link of an advert, or its text. */
    fun analyzeAdvert(raw: String) {
        if (raw.isBlank()) {
            _aiExtractionState.value = AiTaskState.Error("Colle d'abord le lien ou le texte de l'annonce.")
            return
        }
        launchAiExtraction {
            when (val input = AdvertInput.parse(raw)) {
                is AdvertInput.FacebookLink -> AiTaskState.Error(
                    "Facebook ne montre ses annonces qu'aux membres connectés. $otherWayHint"
                )
                is AdvertInput.Text -> extractAdvert(input.text, input.url, raw)
                is AdvertInput.Link -> when (val page = readAdvertPage(input.url)) {
                    is AdvertPage.Read -> extractAdvert("${input.note}\n${page.text}".trim(), input.url, raw)
                    is AdvertPage.Unreadable ->
                        if (GroupWatchEngine.isLikelyVehicleAd(input.note)) {
                            extractAdvert(input.note, input.url, raw)
                        } else {
                            AiTaskState.Error("${page.reason} $otherWayHint")
                        }
                }
            }
        }
    }

    private suspend fun extractAdvert(text: String, url: String, raw: String): AiTaskState<ParsedListingDraft> {
        val domain = GroupReaderEngine.hostOf(url).orEmpty()
        val platform = if (domain.isBlank()) "Annonce collée" else LiveSearchParser.prettyPlatformName(domain)
        val state = if (aiService.isEnabled && AdvertInput.isFromTelegram(raw)) {
            AiTaskState.Success(
                ListingParserEngine.parseFromTextHeuristic(text, platform)
                    .copy(extractionSource = "Analyse locale — Telegram interdit d'envoyer ses annonces à une IA")
            )
        } else {
            extractWithAi(text, platform)
        }
        return state.withAdvert { it.copy(vehicle = it.vehicle.copy(listingUrl = url)) }
    }

    /** Analyses the screenshot of an advert; [load] returns null when the image cannot be opened. */
    fun analyzeAdvertScreenshot(load: suspend () -> Bitmap?) {
        if (!aiService.isEnabled) {
            _aiExtractionState.value = AiTaskState.Error("Flipus ne lit pas les images. $PASTE_TEXT_HINT")
            return
        }
        launchAiExtraction {
            val quotaMessage = monetizationController.checkAiQuotaMessage()
            val screenshot = if (quotaMessage == null) load() else null
            when {
                quotaMessage != null -> AiTaskState.Error(quotaMessage)
                screenshot == null -> AiTaskState.Error("Impossible d'ouvrir cette image. Essaie avec une autre capture.")
                else -> aiService.extractListingFromScreenshot(screenshot).fold(
                    onSuccess = { draft ->
                        monetizationController.recordAiAnalysis(negotiationDraft = false)
                        AiTaskState.Success(draft).withAdvert { it }
                    },
                    onFailure = { err ->
                        AiTaskState.Error("L'IA n'a pas pu lire la capture : ${AiTelemetry.userReason(err)}.")
                    }
                )
            }
        }
    }

    /** Never shows an empty sheet as a success: without a make and a price, no advert was found. */
    private fun AiTaskState<ParsedListingDraft>.withAdvert(
        transform: (ParsedListingDraft) -> ParsedListingDraft
    ): AiTaskState<ParsedListingDraft> {
        if (this !is AiTaskState.Success) return this
        val noVehicle = data.vehicle.brand.isBlank() || data.vehicle.brand == "À préciser"
        return if (noVehicle && data.vehicle.askingPrice <= 0.0) {
            AiTaskState.Error("Je n'ai pas trouvé d'annonce de véhicule ici. $otherWayHint")
        } else {
            AiTaskState.Success(transform(data))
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
        if (!requireStockRoom()) return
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
        if (!requireFeature(Feature.GROUP_IMPORT)) return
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
                "Annonce similaire ajoutée pour le marché ${comparable.market}."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Impossible d'ajouter l'annonce."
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
                    _feedbackMessage.value = "Aucune annonce valide trouvée dans le fichier."
                } else {
                    val res = repository.importComparables(items)
                    _feedbackMessage.value = if (res.isSuccess) {
                        "${res.getOrNull()} annonce(s) importée(s) pour $market."
                    } else {
                        res.exceptionOrNull()?.localizedMessage ?: "Impossible d'importer le fichier."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedbackMessage.value = "Impossible de lire le fichier : ${e.localizedMessage}"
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
                _feedbackMessage.value = "Statut : ${status.label}"
            } else {
                _feedbackMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Impossible de changer le statut."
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
                "Fiche mise à jour."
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
        if (!requireFeature(Feature.AI_NEGOTIATION)) {
            _negotiationDraftState.value = AiTaskState.Error(PaywallPrompt.forFeature(Feature.AI_NEGOTIATION).message)
            return
        }
        viewModelScope.launch {
            val blocked = monetizationController.checkAiQuotaMessage()
            if (blocked != null) {
                _negotiationDraftState.value = AiTaskState.Error(blocked)
                return@launch
            }
            _negotiationDraftState.value = AiTaskState.Loading
            val res = aiService.generateNegotiationMessages(vehicle, targetPrice, notesContext)
            res.onSuccess { draft ->
                monetizationController.recordAiAnalysis(negotiationDraft = true)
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
            if (res.isSuccess) {
                // The profile flow may lag behind: re-score with the market just saved.
                onSyncRealDealAlerts(_isOnlyRealDealsAlerts.value, defaultMarket)
                liveMarketplace.onScoringSettingsChanged(defaultMarket)
            }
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
