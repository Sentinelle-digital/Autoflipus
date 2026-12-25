package com.sentinelledigital.autoflip.ui.screens

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.sentinelledigital.autoflip.ui.theme.BorderStrong
import com.sentinelledigital.autoflip.data.location.NearMeStore
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Groups
import androidx.compose.foundation.verticalScroll
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.data.security.SafeLinks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import com.sentinelledigital.autoflip.domain.engine.QualityRemoval
import androidx.compose.material.icons.automirrored.filled.List
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.VehiclePickerDialog
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.engine.VehicleModelCatalog
import com.sentinelledigital.autoflip.domain.engine.VehicleFilters
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.MarketplaceRegistry
import com.sentinelledigital.autoflip.domain.marketplace.SearchFilters
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.ui.components.ActiveSourcesSheet
import com.sentinelledigital.autoflip.ui.components.AutoFlipFilterChip
import com.sentinelledigital.autoflip.ui.components.AutoFlipIconButton
import com.sentinelledigital.autoflip.ui.components.AutoFlipPrimaryButton
import com.sentinelledigital.autoflip.ui.components.AutoFlipSearchBar
import com.sentinelledigital.autoflip.ui.components.EmptyTerminalState
import com.sentinelledigital.autoflip.ui.components.LiveWebListingCard
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.NearMeSheet
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.components.VehicleCardSkeleton
import com.sentinelledigital.autoflip.ui.components.autoFlipFieldColors
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.Background
import com.sentinelledigital.autoflip.ui.theme.Border
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.PrimaryMuted
import com.sentinelledigital.autoflip.ui.theme.Surface
import com.sentinelledigital.autoflip.ui.theme.SurfaceElevated
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.TextTertiary
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import com.sentinelledigital.autoflip.ui.viewmodel.LiveScanProgress

private data class QuickSearchPreset(
    val label: String,
    val query: String,
    val country: String = "Tous",
    val maxBudget: String = "",
    val includeCommercial: Boolean = true,
    val category: VehicleCategory = VehicleCategory.TOUTES,
    val euroFilter: EuroFilter = EuroFilter.TOUTES,
    val sourceKind: SourceKind = SourceKind.TOUTES,
    val language: SourcingLanguage = SourcingLanguage.AUTO
)

private val quickPresets = listOf(
    QuickSearchPreset("Bonnes affaires", "voitures occasion bonnes affaires", "Tous", "", true),
    QuickSearchPreset("Pépites < 1k", "voiture occasion", "Tous", "1000", true),
    QuickSearchPreset("Citadines < 10k", "citadine essence diesel occasion", "Tous", "10000", false, VehicleCategory.CITADINE),
    QuickSearchPreset("Électriques / hybrides", "voiture électrique hybride occasion", "Tous", "", true, VehicleCategory.ELECTRIQUE_HYBRIDE),
    QuickSearchPreset("Utilitaires / Pro", "utilitaire fourgon camionnette trafic transit berlingo", "Tous", "", true, VehicleCategory.UTILITAIRE),
    QuickSearchPreset("Euro 6 Pro", "voiture occasion pro", "Tous", "", true, VehicleCategory.TOUTES, EuroFilter.EURO_6_PLUS),
    QuickSearchPreset("Belgique Car-Pass", "voiture occasion Belgique Car-Pass", "BE", "", true),
    QuickSearchPreset("Benelux", "auto occasion Benelux", "BENELUX", "", true),
    QuickSearchPreset("Pays-Bas", "occasion auto bedrijfswagen Nederland", "NL", "", true, language = SourcingLanguage.NL),
    QuickSearchPreset("Luxembourg", "voiture occasion Luxembourg", "LU", "", true),
    QuickSearchPreset("France", "voiture occasion France controle technique", "FR", "", true),
    QuickSearchPreset("Allemagne", "Gebrauchtwagen occasion Allemagne", "DE", "", true, language = SourcingLanguage.DE),
    QuickSearchPreset("Espagne", "coche de segunda mano ocasión", "ES", "", true, language = SourcingLanguage.ES),
    QuickSearchPreset("Groupes Facebook", "voiture occasion groupe", "Tous", "", true, sourceKind = SourceKind.FACEBOOK_GROUPE),
    QuickSearchPreset("WhatsApp public", "voiture occasion", "Tous", "", true, sourceKind = SourceKind.WHATSAPP)
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceSearchScreen(
    query: String,
    countryFilter: String,
    maxBudget: String,
    includeCommercial: Boolean,
    liveListingsState: AiTaskState<LiveWebSearchResult>,
    scanProgress: LiveScanProgress? = null,
    isSaving: Boolean,
    onQueryChange: (String) -> Unit,
    onCountryChange: (String) -> Unit,
    onMaxBudgetChange: (String) -> Unit,
    onIncludeCommercialChange: (Boolean) -> Unit,
    onRunSearch: (query: String, country: String, maxBudget: String, includeCommercial: Boolean) -> Unit,
    onFollowListing: (LiveWebListing) -> Unit,
    onGoToAnalyzer: () -> Unit,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false,
    isLiveWatchEnabled: Boolean = false,
    lastLiveSyncLabel: String = "En attente",
    onToggleLiveWatch: (Boolean) -> Unit = {},
    minBudget: String = "",
    category: VehicleCategory = VehicleCategory.TOUTES,
    euroFilter: EuroFilter = EuroFilter.TOUTES,
    sort: SourcingSort = SourcingSort.PERTINENCE,
    sourceKind: SourceKind = SourceKind.TOUTES,
    language: SourcingLanguage = SourcingLanguage.AUTO,
    fuel: String = "Tous",
    gearbox: String = "Toutes",
    sellerFilter: String = "Tous",
    minYear: String = "",
    maxYear: String = "",
    maxMileage: String = "",
    onMinBudgetChange: (String) -> Unit = {},
    onCategoryChange: (VehicleCategory) -> Unit = {},
    onEuroFilterChange: (EuroFilter) -> Unit = {},
    onSortChange: (SourcingSort) -> Unit = {},
    onSourceKindChange: (SourceKind) -> Unit = {},
    onLanguageChange: (SourcingLanguage) -> Unit = {},
    onFuelChange: (String) -> Unit = {},
    onGearboxChange: (String) -> Unit = {},
    onSellerFilterChange: (String) -> Unit = {},
    onMinYearChange: (String) -> Unit = {},
    onMaxYearChange: (String) -> Unit = {},
    onMaxMileageChange: (String) -> Unit = {},
    onOpenCatalog: () -> Unit = {},
    isAutoWatchSaveEnabled: Boolean = false,
    onToggleAutoWatchSave: (Boolean) -> Unit = {},
    isOnlyRealDealsAlerts: Boolean = true,
    onToggleOnlyRealDeals: (Boolean) -> Unit = {},
    onImportSharedAds: (ads: List<String>, onOneImported: () -> Unit) -> Unit = { _, _ -> },
    maxSavedSearches: Int = 0,
    serverAlertUserId: String = "",
    serverAlertsAllowed: Boolean = true,
    qualityRemoved: List<QualityRemoval> = emptyList(),
    /** Résultats visibles par recherche (0 = illimité, plan payant). */
    resultsLimit: Int = 0,
    /** Filtres « vraies affaires » et « baisses de prix » inclus dans le plan. */
    proFiltersAllowed: Boolean = true,
    /** Ouvre l'invitation à passer Pro pour les filtres réservés. */
    onUpgradeRequest: () -> Unit = {},
    /** Ouvre l'invitation à passer Pro pour voir les résultats masqués. */
    onLockedResults: () -> Unit = onUpgradeRequest,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAdvancedOptions by remember { mutableStateOf(false) }
    var showDirectPortals by remember { mutableStateOf(false) }
    var showCommunityDirectory by remember { mutableStateOf(false) }
    var showSavedSearches by remember { mutableStateOf(false) }
    // Bumped when "M'alerter" saves a search, so the open list below shows it.
    val quickAlert = rememberQuickAlertState()
    var savedSearchesVersion by remember { mutableIntStateOf(0) }
    var showSourcesSheet by remember { mutableStateOf(false) }
    var selectedSiteFilter by remember { mutableStateOf<String?>(null) }
    var onlyRealDealsFilter by rememberSaveable { mutableStateOf(false) }
    var onlyPriceDropsFilter by rememberSaveable { mutableStateOf(false) }
    var disabledSourceIds by remember { mutableStateOf(setOf<String>()) }

    var showMoreFilters by remember { mutableStateOf(false) }
    var showNearMe by remember { mutableStateOf(false) }
    var showUnplaced by remember { mutableStateOf(false) }
    val nearMe by remember { NearMeStore.observe(context) }.collectAsState()
    val foundListings = (liveListingsState as? AiTaskState.Success)?.data?.listings.orEmpty()
    // Null while it is being computed: nothing is hidden before the distances are known.
    val distances by produceState<Map<String, Int?>?>(null, foundListings, nearMe) {
        value = nearMe?.let { near ->
            withContext(Dispatchers.Default) {
                foundListings.associate { it.id to near.distanceKm(it.location, it.originCountry) }
            }
        }
    }
    val activeFilters = listOf(
        minBudget.isNotBlank() || maxBudget.isNotBlank(), minYear.isNotBlank() || maxYear.isNotBlank(),
        maxMileage.isNotBlank(), !countryFilter.equals("Tous", ignoreCase = true), fuel != "Tous", gearbox != "Toutes",
        sellerFilter != "Tous", category != VehicleCategory.TOUTES, euroFilter != EuroFilter.TOUTES,
        sourceKind != SourceKind.TOUTES, language != SourcingLanguage.AUTO
    ).count { it }
    val resetFilters: () -> Unit = {
        onMinBudgetChange("")
        onMaxBudgetChange("")
        onMinYearChange("")
        onMaxYearChange("")
        onMaxMileageChange("")
        onCountryChange("Tous")
        onFuelChange("Tous")
        onGearboxChange("Toutes")
        onSellerFilterChange("Tous")
        onCategoryChange(VehicleCategory.TOUTES)
        onEuroFilterChange(EuroFilter.TOUTES)
        onSourceKindChange(SourceKind.TOUTES)
        onLanguageChange(SourcingLanguage.AUTO)
    }

    val focusManager = LocalFocusManager.current
    val runSearch: () -> Unit = {
        focusManager.clearFocus()
        selectedSiteFilter = null
        onRunSearch(query, countryFilter, maxBudget, includeCommercial)
    }

    val searchSuggestions = remember(query) { VehicleModelCatalog.suggestions(query, limit = 12) }
    var showVehiclePicker by remember { mutableStateOf(false) }
    if (showVehiclePicker) {
        VehiclePickerDialog(
            onDismiss = { showVehiclePicker = false },
            initialCategory = when (category) {
                VehicleCategory.MOTO -> "moto"
                VehicleCategory.UTILITAIRE -> "utilitaire"
                VehicleCategory.CAMION -> "camion"
                VehicleCategory.CAMPING_CAR -> "camping-car"
                else -> ""
            },
            onPick = { pick ->
                showVehiclePicker = false
                focusManager.clearFocus()
                selectedSiteFilter = null
                // Exact product: brand + model in the box, the generation's years and the fuel as filters.
                onQueryChange(pick.query)
                pickedCategory(pick.category)?.let { if (it != category) onCategoryChange(it) }
                onMinYearChange(pick.minYear?.toString().orEmpty())
                onMaxYearChange(pick.maxYear?.toString().orEmpty())
                onFuelChange(pickedFuel(pick.fuel))
                onRunSearch(pick.query, countryFilter, maxBudget, includeCommercial)
            }
        )
    }

    val quickFilters = remember(
        query, countryFilter, minBudget, maxBudget, minYear, maxMileage, fuel, gearbox,
        sellerFilter, includeCommercial, category, euroFilter, sort, sourceKind, language
    ) {
        SearchFilters(
            brandAndModel = query,
            minPrice = minBudget,
            maxPrice = maxBudget,
            minYear = minYear,
            maxMileageKm = maxMileage,
            fuel = fuel,
            gearbox = gearbox,
            regionOrCountry = countryFilter,
            sellerFilter = sellerFilter,
            includeCommercial = includeCommercial,
            category = category,
            euroFilter = euroFilter,
            sort = sort,
            sourceKind = sourceKind,
            language = language
        )
    }

    PullToRefreshBox(
        isRefreshing = liveListingsState is AiTaskState.Loading,
        onRefresh = runSearch,
        modifier = modifier.fillMaxSize()
    ) {
        // What the saved searches keep, on top of the text, country and maximum price.
        val vehicleFilters = VehicleFilters(minBudget, minYear, maxYear, maxMileage, fuel, gearbox)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // Search first: title, box, one row of choices.
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = "Trouver une voiture", subtitle = "23 sites, 6 pays, en direct")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AutoFlipSearchBar(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = "Marque ou modèle : Audi, RS3, Golf…",
                        onSearch = runSearch,
                        modifier = Modifier.weight(1f),
                        testTag = "search_brand_input"
                    )
                    AutoFlipPrimaryButton(
                        text = "Trouver",
                        onClick = runSearch,
                        testTag = "search_run_button"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AutoFlipFilterChip(
                        text = if (activeFilters > 0) "Filtres · $activeFilters" else "Filtres",
                        selected = activeFilters > 0,
                        onClick = { showAdvancedOptions = true },
                        leadingIcon = Icons.Filled.Tune,
                        testTag = "open_filters"
                    )
                    AutoFlipFilterChip(
                        text = nearMe?.let { "${tr(it.label)} · ${it.radiusKm} km" } ?: "Près de moi",
                        selected = nearMe != null,
                        onClick = { showNearMe = true },
                        leadingIcon = Icons.Filled.Place,
                        testTag = "open_near_me"
                    )
                    AutoFlipFilterChip(
                        text = "Marques et modèles",
                        selected = false,
                        leadingIcon = Icons.AutoMirrored.Filled.List,
                        onClick = { showVehiclePicker = true },
                        modifier = Modifier.testTag("open_vehicle_picker")
                    )
                }
            }
        }

        // Ready-made keywords: "Audi" → Audi A1, A3, RS3, Q2…; a tap on a model runs the search.
        if (searchSuggestions.isNotEmpty()) {
            item {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_suggestions"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    searchSuggestions.forEach { suggestion ->
                        AutoFlipFilterChip(
                            text = suggestion,
                            selected = false,
                            onClick = {
                                if (VehicleModelCatalog.brands.any { it.name == suggestion }) {
                                    onQueryChange("$suggestion ")
                                } else {
                                    focusManager.clearFocus()
                                    selectedSiteFilter = null
                                    onQueryChange(suggestion)
                                    onRunSearch(suggestion, countryFilter, maxBudget, includeCommercial)
                                }
                            }
                        )
                    }
                }
            }
        }

        // One tap to watch the current search: the full form stays behind "Mes alertes".
        item {
            QuickAlertCard(
                state = quickAlert,
                query = query,
                countryFilter = countryFilter,
                maxBudget = maxBudget,
                includeCommercial = includeCommercial,
                vehicleFilters = vehicleFilters,
                hasOtherFilters = sellerFilter != "Tous" || category != VehicleCategory.TOUTES ||
                    euroFilter != EuroFilter.TOUTES || nearMe != null,
                maxSavedSearches = maxSavedSearches,
                serverAlertUserId = serverAlertUserId,
                serverAlertsAllowed = serverAlertsAllowed,
                alertsListOpen = showSavedSearches,
                onToggleAlertsList = { showSavedSearches = !showSavedSearches },
                onSaved = { savedSearchesVersion++ }
            )
        }

        if (showSavedSearches) {
            item {
                key(savedSearchesVersion) {
                    SavedSearchesSection(
                        query = query,
                        countryFilter = countryFilter,
                        maxBudget = maxBudget,
                        includeCommercial = includeCommercial,
                        vehicleFilters = vehicleFilters,
                        maxSavedSearches = maxSavedSearches,
                        serverAlertUserId = serverAlertUserId,
                        serverAlertsAllowed = serverAlertsAllowed
                    )
                }
            }
        }

        // Ideas for a first search; they step aside once the person knows what to look for.
        if (query.isBlank()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPresets.forEach { preset ->
                        AutoFlipFilterChip(
                            text = preset.label,
                            selected = false,
                            onClick = {
                                selectedSiteFilter = null
                                onCategoryChange(preset.category)
                                onEuroFilterChange(preset.euroFilter)
                                onSourceKindChange(preset.sourceKind)
                                onLanguageChange(preset.language)
                                onQueryChange(preset.query)
                                onCountryChange(preset.country)
                                onMaxBudgetChange(preset.maxBudget)
                                onIncludeCommercialChange(preset.includeCommercial)
                                onRunSearch(preset.query, preset.country, preset.maxBudget, preset.includeCommercial)
                            }
                        )
                    }
                }
            }
        }

        // Live listings feed.
        when (liveListingsState) {
            is AiTaskState.Idle -> Unit
            is AiTaskState.Loading -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = Primary,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Recherche en cours sur les sites partenaires…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        repeat(3) { VehicleCardSkeleton() }
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    EmptyTerminalState(
                        icon = Icons.Filled.Public,
                        title = "Recherche web indisponible",
                        subtitle = liveListingsState.message,
                        actionLabel = "Réessayer",
                        onAction = runSearch
                    )
                }
            }
            is AiTaskState.Success -> {
                val result = liveListingsState.data
                val allListings = result.listings
                val disabledReports = result.sourceReports.filter { it.sourceId in disabledSourceIds }
                val disabledKeys = disabledReports.flatMap { listOf(it.label.lowercase(), it.sourceId.lowercase()) }.toSet()
                val enabledListings = allListings.filter { listing ->
                    val platform = listing.sourcePlatform.lowercase()
                    val domain = listing.sourceDomain.lowercase()
                    platform !in disabledKeys && domain !in disabledKeys
                }
                val siteCounts = enabledListings.groupingBy { it.sourcePlatform }.eachCount()
                val realDealIds = enabledListings.filter { RealDealEngine.isRealDeal(it) }.map { it.id }.toSet()
                val priceDropIds = enabledListings.filter { ListingHistoryEngine.totalDrop(it) != null }.map { it.id }.toSet()
                val matchingListings = enabledListings
                    .filter { selectedSiteFilter == null || it.sourcePlatform == selectedSiteFilter }
                    .filter { !onlyRealDealsFilter || it.id in realDealIds }
                    .filter { !onlyPriceDropsFilter || it.id in priceDropIds }
                val near = nearMe
                val km = distances.takeIf { near != null }
                val unplaced = if (km == null) emptyList() else matchingListings.filter { km[it.id] == null }
                val visibleListings = if (near == null || km == null) matchingListings else {
                    matchingListings.filter { (km[it.id] ?: Int.MAX_VALUE) <= near.radiusKm }.sortedBy { km[it.id] } +
                        if (showUnplaced) unplaced else emptyList()
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (scanProgress != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = Primary,
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = if (scanProgress.sourcesCount > 0) {
                                        "Scan en cours… ${scanProgress.listingsCount} annonce(s) déjà reçue(s) sur ${scanProgress.sourcesCount} site(s)"
                                    } else {
                                        "Scan en cours sur les sites partenaires…"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Primary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = "${enabledListings.size} annonces • ${siteCounts.size} sites",
                                textColor = Primary,
                                containerColor = PrimaryMuted
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (result.sourceReports.isNotEmpty()) {
                                    Surface(
                                        onClick = { showSourcesSheet = true },
                                        shape = RoundedCornerShape(50),
                                        color = Surface,
                                        border = BorderStroke(1.dp, Border),
                                        modifier = Modifier.testTag("open_sources_sheet")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(Modifier.size(6.dp).background(Primary, CircleShape))
                                            Text("Sources actives", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        }
                                    }
                                }
                                AutoFlipIconButton(
                                    icon = Icons.Filled.Refresh,
                                    description = "Actualiser les annonces",
                                    onClick = runSearch,
                                    modifier = Modifier.testTag("refresh_results_button")
                                )
                            }
                        }

                        if (disabledReports.isNotEmpty()) {
                            Text(
                                text = "${disabledReports.size} source(s) désactivée(s) : ${disabledReports.joinToString(", ") { it.label }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextTertiary
                            )
                        }
                        if (qualityRemoved.isNotEmpty()) {
                            var showQualityReport by remember { mutableStateOf(false) }
                            Text(
                                text = "🛡️ Agent qualité : ${qualityRemoved.size} annonce(s) hors sujet retirée(s) — voir",
                                style = MaterialTheme.typography.bodySmall,
                                color = Primary,
                                modifier = Modifier
                                    .clickable { showQualityReport = true }
                                    .testTag("quality_agent_report")
                            )
                            if (showQualityReport) {
                                AlertDialog(
                                    onDismissRequest = { showQualityReport = false },
                                    confirmButton = { TextButton(onClick = { showQualityReport = false }) { Text("OK") } },
                                    title = { Text("Retirées par l'agent qualité") },
                                    text = {
                                        LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(qualityRemoved) { removal ->
                                                Column {
                                                    Text(removal.title.ifBlank { "(sans titre)" }, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 2)
                                                    Text(
                                                        "${removal.reason} • ${removal.source}" + if (removal.by == "AI") " • vérifié par l'IA" else "",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        if (result.duplicatesMerged > 0) {
                            Text(
                                text = "${result.duplicatesMerged} doublon(s) fusionné(s) entre sources (même annonce ou véhicule similaire)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextTertiary
                            )
                        }
                        // Nearest first replaces the chosen order.
                        if (near == null) Text(
                            text = listOfNotNull(
                                SourcingMarkets.labelFor(countryFilter),
                                category.label,
                                euroFilter.shortLabel.takeIf { euroFilter != EuroFilter.TOUTES },
                                "Tri : ${sort.label}"
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (near != null && km != null) {
                            val closeCount = visibleListings.count { km[it.id] != null }
                            Text(
                                text = "$closeCount annonce(s) à moins de ${near.radiusKm} km",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                modifier = Modifier.testTag("near_me_count")
                            )
                            if (unplaced.isNotEmpty()) {
                                Text(
                                    text = if (showUnplaced) {
                                        "Cacher les ${unplaced.size} annonce(s) sans ville connue"
                                    } else {
                                        "Voir aussi ${unplaced.size} annonce(s) sans ville connue"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Primary,
                                    modifier = Modifier.clickable { showUnplaced = !showUnplaced }.testTag("near_me_unplaced")
                                )
                            }
                        }

                        if (siteCounts.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AutoFlipFilterChip(
                                    text = "Vraies affaires (${realDealIds.size})",
                                    selected = onlyRealDealsFilter,
                                    onClick = { if (proFiltersAllowed || onlyRealDealsFilter) onlyRealDealsFilter = !onlyRealDealsFilter else onUpgradeRequest() },
                                    testTag = "filter_real_deals"
                                )
                                if (priceDropIds.isNotEmpty() || onlyPriceDropsFilter) {
                                    AutoFlipFilterChip(
                                        text = "Prix en baisse (${priceDropIds.size})",
                                        selected = onlyPriceDropsFilter,
                                        onClick = { if (proFiltersAllowed || onlyPriceDropsFilter) onlyPriceDropsFilter = !onlyPriceDropsFilter else onUpgradeRequest() },
                                        testTag = "filter_price_drops"
                                    )
                                }
                                AutoFlipFilterChip(
                                    text = "Tous (${enabledListings.size})",
                                    selected = selectedSiteFilter == null,
                                    onClick = { selectedSiteFilter = null }
                                )
                                siteCounts.forEach { (platform, count) ->
                                    AutoFlipFilterChip(
                                        text = "$platform ($count)",
                                        selected = selectedSiteFilter == platform,
                                        onClick = {
                                            selectedSiteFilter = if (selectedSiteFilter == platform) null else platform
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (visibleListings.isEmpty()) {
                    item {
                        EmptyTerminalState(
                            icon = Icons.Filled.Search,
                            title = when {
                                allListings.isEmpty() -> "Aucune annonce trouvée"
                                enabledListings.isEmpty() -> "Toutes les sources sont désactivées"
                                near != null && matchingListings.isNotEmpty() -> "Rien à moins de ${near.radiusKm} km"
                                onlyRealDealsFilter -> "Pas de vraie bonne affaire dans ce scan"
                                else -> "Aucune annonce pour ce filtre"
                            },
                            subtitle = when {
                                allListings.isEmpty() -> "Essaie un mot-clé plus large ou change de marché."
                                enabledListings.isEmpty() -> "Réactive une source dans « Sources actives » ou relance la recherche."
                                near != null && matchingListings.isNotEmpty() -> "Agrandis la distance dans « Près de moi » ou regarde les annonces sans ville."
                                onlyRealDealsFilter -> "Aucune annonce n'est 10 % sous le prix courant, import compris. Active les alertes pour être prévenu."
                                else -> "Sélectionne « Tous » les sites ou relance la recherche."
                            },
                            actionLabel = "Relancer la recherche",
                            onAction = runSearch
                        )
                    }
                } else {
                    val shownListings = if (resultsLimit > 0) visibleListings.take(resultsLimit) else visibleListings
                    val hiddenCount = visibleListings.size - shownListings.size
                    items(shownListings, key = { it.id }) { listing ->
                        LiveWebListingCard(
                            listing = listing,
                            isSaving = isSaving,
                            onFollow = onFollowListing,
                            targetMarginPercent = targetMarginPercent,
                            isDiscreetClientMode = isDiscreetClientMode
                        )
                    }
                    if (hiddenCount > 0) {
                        item(key = "locked_results") {
                            TerminalCardContainer(
                                borderColor = Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("locked_results_card")
                                    .clickable(onClick = onLockedResults)
                            ) {
                                Text(
                                    "🔒 $hiddenCount autre(s) annonce(s) trouvée(s)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    "Le forfait Gratuit montre $resultsLimit résultats par recherche. " +
                                        "Passe à Pro pour tout voir.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Text("Voir les offres →", style = MaterialTheme.typography.labelLarge, color = Primary)
                            }
                        }
                    }
                }
            }
        }

        // Less common tools, below the results.
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AutoFlipFilterChip(
                    text = if (BuildConfig.AI_ENABLED) "Analyse IA" else "Analyser une annonce",
                    selected = false,
                    onClick = onGoToAnalyzer,
                    leadingIcon = Icons.Filled.AutoAwesome
                )
                AutoFlipFilterChip(
                    text = "Groupes",
                    selected = showCommunityDirectory,
                    onClick = { showCommunityDirectory = !showCommunityDirectory },
                    leadingIcon = Icons.Filled.Groups
                )
                AutoFlipFilterChip(
                    text = "Catalogue",
                    selected = false,
                    onClick = onOpenCatalog,
                    leadingIcon = Icons.Filled.Public
                )
                AutoFlipFilterChip(
                    text = "Sources actives",
                    selected = showSourcesSheet,
                    onClick = { showSourcesSheet = true },
                    leadingIcon = Icons.Filled.Tune,
                    testTag = "open_sources_chip"
                )
            }
        }

        if (showCommunityDirectory) {
            item {
                CommunityGroupsSection(onImportSharedAds = onImportSharedAds)
            }
        }

        // Compact collapsible direct access to all sites (including public Facebook Groups).
        item {
            TerminalCardContainer {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Ouvrir un site directement (${MarketplaceRegistry.adapters.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            "AutoScout24, 2ememain, Leboncoin, La Centrale, Gocar, mobile.de, Kleinanzeigen, Marktplaats…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showDirectPortals = !showDirectPortals }) {
                        Icon(
                            if (showDirectPortals) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = tr("Afficher les sites"),
                            tint = Primary
                        )
                    }
                }

                AnimatedVisibility(visible = showDirectPortals) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MarketplaceRegistry.adapters
                            .groupBy { it.platformId.countryTag }
                            .forEach { (countryTag, adapters) ->
                                Text(
                                    text = when (countryTag) {
                                        "EU" -> "Réseaux & Europe"
                                        "BE" -> "Belgique"
                                        "NL" -> "Pays-Bas"
                                        "LU" -> "Luxembourg"
                                        "FR" -> "France"
                                        "DE" -> "Allemagne"
                                        "ES" -> "Espagne"
                                        else -> countryTag
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    adapters.forEach { adapter ->
                                        OutlinedButton(
                                            onClick = {
                                                val url = adapter.buildSearchUrl(quickFilters)
                                                runCatching {
                                                    SafeLinks.open(context, url)
                                                }
                                            },
                                            border = BorderStroke(1.dp, Border),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceElevated, contentColor = TextPrimary),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("open_marketplace_${adapter.platformId.name}")
                                        ) {
                                            Text(adapter.platformId.displayName, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp), tint = TextSecondary)
                                        }
                                    }
                                }
                            }
                    }
                }
            }
        }
        }
    }

    if (showNearMe) NearMeSheet(current = nearMe, onDismiss = { showNearMe = false })

    if (showAdvancedOptions) {
        ModalBottomSheet(
            onDismissRequest = { showAdvancedOptions = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Surface,
            contentColor = TextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = BorderStrong) }
        ) {
            Column(Modifier.fillMaxWidth().testTag("filters_sheet")) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Filtres", style = MaterialTheme.typography.headlineSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                        if (activeFilters > 0) {
                            TextButton(onClick = resetFilters, modifier = Modifier.testTag("reset_filters")) {
                                Text("Tout effacer", color = TextSecondary)
                            }
                        }
                    }
                    Text("Budget", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minBudget,
                            onValueChange = onMinBudgetChange,
                            label = { Text("Min (€)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = autoFlipFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxBudget,
                            onValueChange = onMaxBudgetChange,
                            label = { Text("Max (€)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = autoFlipFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("Année & kilométrage", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minYear,
                            onValueChange = onMinYearChange,
                            label = { Text("Année min") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = autoFlipFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMileage,
                            onValueChange = onMaxMileageChange,
                            label = { Text("Km max") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = autoFlipFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("Pays", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SourcingMarkets.options.forEach { market ->
                            AutoFlipFilterChip(
                                text = market.shortLabel,
                                selected = countryFilter.equals(market.code, ignoreCase = true),
                                onClick = { onCountryChange(market.code) },
                                testTag = "market_chip_${market.code}"
                            )
                        }
                    }

                    Text("Carburant", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Tous", "Essence", "Diesel", "Hybride", "Électrique", "GPL").forEach { option ->
                            AutoFlipFilterChip(
                                text = option,
                                selected = fuel == option,
                                onClick = { onFuelChange(option) }
                            )
                        }
                    }

                    Text("Boîte de vitesses", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Toutes", "Manuelle", "Automatique").forEach { option ->
                            AutoFlipFilterChip(
                                text = option,
                                selected = gearbox == option,
                                onClick = { onGearboxChange(option) }
                            )
                        }
                    }

                    Text("Vendeur", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Tous", "Particulier", "Professionnel").forEach { option ->
                            AutoFlipFilterChip(
                                text = option,
                                selected = sellerFilter == option,
                                onClick = { onSellerFilterChange(option) }
                            )
                        }
                    }

                    Text("Tri des résultats", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SourcingSort.entries.forEach { option ->
                            AutoFlipFilterChip(
                                text = option.shortLabel,
                                selected = sort == option,
                                onClick = { onSortChange(option) },
                                testTag = "sort_chip_${option.name}"
                            )
                        }
                    }

                    Text("Type de véhicule", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutoFlipFilterChip(
                            text = "Toutes",
                            selected = category == VehicleCategory.TOUTES,
                            onClick = { onCategoryChange(VehicleCategory.TOUTES) },
                            testTag = "category_chip_TOUTES"
                        )
                        VehicleCategory.entries.filter { it != VehicleCategory.TOUTES }.forEach { cat ->
                            AutoFlipFilterChip(
                                text = cat.label,
                                selected = category == cat,
                                onClick = { onCategoryChange(cat) },
                                testTag = "category_chip_${cat.name}"
                            )
                        }
                    }

                    TextButton(onClick = { showMoreFilters = !showMoreFilters }, modifier = Modifier.testTag("more_filters")) {
                        Text(if (showMoreFilters) "Moins de filtres" else "Plus de filtres", color = Primary)
                    }
                    if (showMoreFilters) {
                        Text("Norme Euro", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EuroFilter.entries.forEach { option ->
                                AutoFlipFilterChip(
                                    text = option.shortLabel,
                                    selected = euroFilter == option,
                                    onClick = { onEuroFilterChange(option) }
                                )
                            }
                        }

                        Text("Langue de recherche", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourcingLanguage.entries.forEach { lang ->
                                AutoFlipFilterChip(
                                    text = lang.label,
                                    selected = language == lang,
                                    onClick = { onLanguageChange(lang) }
                                )
                            }
                        }

                        Text("Provenance", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourceKind.entries.forEach { option ->
                                AutoFlipFilterChip(
                                    text = option.label,
                                    selected = sourceKind == option,
                                    onClick = { onSourceKindChange(option) }
                                )
                            }
                        }

                        SwitchRow(
                            title = "Inclure utilitaires & commerce",
                            checked = includeCommercial,
                            onCheckedChange = onIncludeCommercialChange
                        )
                        SwitchRow(
                            title = "Alertes en direct",
                            subtitle = if (isLiveWatchEnabled) "Actif • $lastLiveSyncLabel" else "Off • Dernière vérif : $lastLiveSyncLabel",
                            checked = isLiveWatchEnabled,
                            onCheckedChange = onToggleLiveWatch,
                            testTag = "search_live_watch_switch"
                        )
                        SwitchRow(
                            title = "Seulement les vraies bonnes affaires",
                            subtitle = if (isOnlyRealDealsAlerts) "Alerte si 10 % sous le prix courant, import compris, avec au moins 3 annonces comparables" else "Off • alerte pour chaque nouvelle annonce",
                            checked = isOnlyRealDealsAlerts,
                            onCheckedChange = onToggleOnlyRealDeals,
                            testTag = "search_only_real_deals_switch"
                        )
                        SwitchRow(
                            title = "Veille auto → Stock",
                            subtitle = if (isAutoWatchSaveEnabled) "Actif • chaque nouvelle annonce part dans ton stock" else "Off • les nouvelles annonces restent dans Sourcing",
                            checked = isAutoWatchSaveEnabled,
                            onCheckedChange = onToggleAutoWatchSave,
                            testTag = "search_auto_watch_save_switch"
                        )
                    }
                }
                AutoFlipPrimaryButton(
                    text = "Voir les annonces",
                    onClick = {
                        showAdvancedOptions = false
                        runSearch()
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    testTag = "apply_filters"
                )
            }
        }
    }

    if (showSourcesSheet) {
        val reports = (liveListingsState as? AiTaskState.Success)?.data?.sourceReports.orEmpty()
        ActiveSourcesSheet(
            reports = reports,
            lastSyncLabel = lastLiveSyncLabel,
            isRefreshing = liveListingsState is AiTaskState.Loading,
            disabledSourceIds = disabledSourceIds,
            onToggleSource = { report, enabled ->
                disabledSourceIds = if (enabled) disabledSourceIds - report.sourceId else disabledSourceIds + report.sourceId
                if (!enabled && selectedSiteFilter == report.label) selectedSiteFilter = null
            },
            onRefresh = {
                showSourcesSheet = false
                runSearch()
            },
            onDismiss = { showSourcesSheet = false }
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Background,
                checkedTrackColor = Primary,
                uncheckedThumbColor = TextTertiary,
                uncheckedTrackColor = SurfaceElevated,
                uncheckedBorderColor = Border
            ),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}


/** Picker category → search family ("" or "auto" keeps the current one). */
private fun pickedCategory(key: String): VehicleCategory? = when (key) {
    "moto", "quad" -> VehicleCategory.MOTO
    "utilitaire" -> VehicleCategory.UTILITAIRE
    "camion" -> VehicleCategory.CAMION
    "camping-car" -> VehicleCategory.CAMPING_CAR
    "auto", "voiture-sans-permis" -> VehicleCategory.TOUTES
    else -> null
}

/** Catalogue fuel → fuel filter of the search screen. */
private fun pickedFuel(fuel: String?): String = when (fuel) {
    null -> "Tous"
    "Hybride rechargeable" -> "Hybride"
    "Essence", "Diesel", "Hybride", "Électrique", "GPL" -> fuel
    else -> "Tous"
}
