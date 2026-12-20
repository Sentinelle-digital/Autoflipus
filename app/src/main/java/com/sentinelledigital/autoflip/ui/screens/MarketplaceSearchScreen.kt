package com.sentinelledigital.autoflip.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.sentinelledigital.autoflip.domain.model.SourceStatus
import com.sentinelledigital.autoflip.ui.components.EmptyTerminalState
import com.sentinelledigital.autoflip.ui.components.LiveWebListingCard
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarketplaceSearchScreen(
    query: String,
    countryFilter: String,
    maxBudget: String,
    includeCommercial: Boolean,
    liveListingsState: AiTaskState<LiveWebSearchResult>,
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
    onMaxMileageChange: (String) -> Unit = {},
    onOpenCatalog: () -> Unit = {},
    isAutoWatchSaveEnabled: Boolean = false,
    onToggleAutoWatchSave: (Boolean) -> Unit = {},
    onImportSharedAds: (ads: List<String>, onOneImported: () -> Unit) -> Unit = { _, _ -> },
    maxSavedSearches: Int = 0,
    serverAlertUserId: String = "",
    serverAlertsAllowed: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAdvancedOptions by remember { mutableStateOf(false) }
    var showDirectPortals by remember { mutableStateOf(false) }
    var showCommunityDirectory by remember { mutableStateOf(false) }
    var showSavedSearches by remember { mutableStateOf(false) }
    var showSourceDetails by remember { mutableStateOf(false) }
    var selectedSiteFilter by remember { mutableStateOf<String?>(null) }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Les annonces en direct",
                subtitle = "BE · NL · LU · FR · DE · ES • français, néerlandais, allemand, espagnol"
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenCatalog,
                    border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(17.dp), tint = MarketCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Catalogue", color = MarketCyan, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onGoToAnalyzer,
                    border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(17.dp), tint = SignalOrange)
                    Spacer(Modifier.width(6.dp))
                    Text("Analyser", color = SignalOrange, maxLines = 1)
                }
            }
        }

        // Ultra-simple 1-bar search card
        item {
            TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("Golf 7, BMW 320d, Trafic…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SignalOrange) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                selectedSiteFilter = null
                                onRunSearch(query, countryFilter, maxBudget, includeCommercial)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_brand_input")
                    )
                    Button(
                        onClick = {
                            selectedSiteFilter = null
                            onRunSearch(query, countryFilter, maxBudget, includeCommercial)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("search_run_button")
                    ) {
                        Text("Trouver")
                    }
                }

                // Market selector first: the user chooses where to buy before the category.
                Text("Marché", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourcingMarkets.options.forEach { market ->
                        FilterChip(
                            selected = countryFilter.equals(market.code, ignoreCase = true),
                            onClick = { onCountryChange(market.code) },
                            label = { Text(market.shortLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalOrangeContainer,
                                selectedLabelColor = SignalOrange
                            ),
                            modifier = Modifier.testTag("market_chip_${market.code}")
                        )
                    }
                }

                // Category selector: one tap narrows the search and the local filter.
                Text("Catégorie", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VehicleCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { onCategoryChange(cat) },
                            label = { Text("${cat.icon} ${cat.label}", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MarketCyanContainer,
                                selectedLabelColor = MarketCyan
                            ),
                            modifier = Modifier.testTag("category_chip_${cat.name}")
                        )
                    }
                }

                // 1-tap preset chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPresets.forEach { preset ->
                        AssistChip(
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
                            },
                            label = { Text(preset.label) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = TerminalCard,
                                labelColor = TextPrimary
                            ),
                            border = BorderStroke(1.dp, TerminalBorder)
                        )
                    }
                }

                // Single clean toggle for optional Pays / Budget filters
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showAdvancedOptions = !showAdvancedOptions },
                        border = BorderStroke(1.dp, TerminalBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(15.dp), tint = SignalOrange)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (showAdvancedOptions) "Masquer options" else "Pays & budget (${countryFilter}${if (maxBudget.isNotBlank()) " • <= $maxBudget €" else ""})",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            if (showAdvancedOptions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = TextSecondary
                        )
                    }

                    IconButton(
                        onClick = {
                            selectedSiteFilter = null
                            onRunSearch(query, countryFilter, maxBudget, includeCommercial)
                        }
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Actualiser les annonces", tint = SignalOrange)
                    }
                }

                AnimatedVisibility(visible = showAdvancedOptions) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Langue de recherche", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourcingLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = language == lang,
                                    onClick = { onLanguageChange(lang) },
                                    label = { Text(lang.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MarketCyanContainer,
                                        selectedLabelColor = MarketCyan
                                    )
                                )
                            }
                        }

                        Text("Budget", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = minBudget,
                                onValueChange = onMinBudgetChange,
                                label = { Text("Min (€)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = maxBudget,
                                onValueChange = onMaxBudgetChange,
                                label = { Text("Max (€)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Année & kilométrage", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = minYear,
                                onValueChange = onMinYearChange,
                                label = { Text("Année min") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = maxMileage,
                                onValueChange = onMaxMileageChange,
                                label = { Text("Km max") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Carburant", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Tous", "Essence", "Diesel", "Hybride", "Électrique", "GPL").forEach { option ->
                                FilterChip(
                                    selected = fuel == option,
                                    onClick = { onFuelChange(option) },
                                    label = { Text(option, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MarketCyanContainer, selectedLabelColor = MarketCyan)
                                )
                            }
                        }

                        Text("Boîte de vitesses", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Toutes", "Manuelle", "Automatique").forEach { option ->
                                FilterChip(
                                    selected = gearbox == option,
                                    onClick = { onGearboxChange(option) },
                                    label = { Text(option, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MarketCyanContainer, selectedLabelColor = MarketCyan)
                                )
                            }
                        }

                        Text("Vendeur", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Tous", "Particulier", "Professionnel").forEach { option ->
                                FilterChip(
                                    selected = sellerFilter == option,
                                    onClick = { onSellerFilterChange(option) },
                                    label = { Text(option, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SignalOrangeContainer, selectedLabelColor = SignalOrange)
                                )
                            }
                        }

                        Text("Norme Euro (filtre pro)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EuroFilter.entries.forEach { option ->
                                FilterChip(
                                    selected = euroFilter == option,
                                    onClick = { onEuroFilterChange(option) },
                                    label = { Text(option.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BullishGreenContainer, selectedLabelColor = BullishGreen)
                                )
                            }
                        }

                        Text("Provenance", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SourceKind.entries.forEach { option ->
                                FilterChip(
                                    selected = sourceKind == option,
                                    onClick = { onSourceKindChange(option) },
                                    label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MarketCyanContainer, selectedLabelColor = MarketCyan)
                                )
                            }
                        }

                        Text("Tri des résultats", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SourcingSort.entries.forEach { option ->
                                FilterChip(
                                    selected = sort == option,
                                    onClick = { onSortChange(option) },
                                    label = { Text(option.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SignalOrangeContainer, selectedLabelColor = SignalOrange),
                                    modifier = Modifier.testTag("sort_chip_${option.name}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Inclure utilitaires & commerce", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Switch(
                                checked = includeCommercial,
                                onCheckedChange = onIncludeCommercialChange
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Alertes en direct",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isLiveWatchEnabled) "Actif • $lastLiveSyncLabel" else "Off • Dernière vérif : $lastLiveSyncLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLiveWatchEnabled) BullishGreen else TextSecondary
                        )
                    }
                    Switch(
                        checked = isLiveWatchEnabled,
                        onCheckedChange = onToggleLiveWatch,
                        modifier = Modifier.testTag("search_live_watch_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Veille auto → Stock",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isAutoWatchSaveEnabled) "Actif • chaque nouvelle annonce trouvée part dans ton stock" else "Off • les nouvelles annonces restent dans Sourcing",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAutoWatchSaveEnabled) BullishGreen else TextSecondary
                        )
                    }
                    Switch(
                        checked = isAutoWatchSaveEnabled,
                        onCheckedChange = onToggleAutoWatchSave,
                        modifier = Modifier.testTag("search_auto_watch_save_switch")
                    )
                }
            }
        }

        // Saved searches are useful, but secondary to a first sourcing pass.
        item {
            OutlinedButton(
                onClick = { showSavedSearches = !showSavedSearches },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, TerminalBorder)
            ) {
                Text(if (showSavedSearches) "Cacher mes recherches" else "Mes recherches & alertes", color = TextSecondary)
            }
            AnimatedVisibility(visible = showSavedSearches) {
                SavedSearchesSection(
                    query = query,
                    countryFilter = countryFilter,
                    maxBudget = maxBudget,
                    includeCommercial = includeCommercial,
                    maxSavedSearches = maxSavedSearches,
                    serverAlertUserId = serverAlertUserId,
                    serverAlertsAllowed = serverAlertsAllowed
                )
            }
        }

        // Keep the community directory out of the main sourcing flow until requested.
        item {
            OutlinedButton(
                onClick = { showCommunityDirectory = !showCommunityDirectory },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, TerminalBorder)
            ) {
                Text(if (showCommunityDirectory) "Cacher les groupes" else "Mes groupes Facebook & WhatsApp", color = TextSecondary)
            }
            AnimatedVisibility(visible = showCommunityDirectory) {
                CommunityGroupsSection(onImportSharedAds = onImportSharedAds)
            }
        }

        // Live Listings Feed
        when (liveListingsState) {
            is AiTaskState.Idle -> Unit
            is AiTaskState.Loading -> {
                item {
                    TerminalCardContainer {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = SignalOrange,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                            Column {
                                Text(
                                    text = "Je fouille les sites pour toi…",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "AutoScout24, 2ememain, Leboncoin, La Centrale, mobile.de, Kleinanzeigen, Marktplaats, AutoScout24 LU, Luxauto, Wallapop, Milanuncios, Coches.net, Facebook, WhatsApp public...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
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
                        onAction = { onRunSearch(query, countryFilter, maxBudget, includeCommercial) }
                    )
                }
            }
            is AiTaskState.Success -> {
                val result = liveListingsState.data
                val allListings = result.listings
                val siteCounts = allListings.groupingBy { it.sourcePlatform }.eachCount()
                val visibleListings = if (selectedSiteFilter == null) {
                    allListings
                } else {
                    allListings.filter { it.sourcePlatform == selectedSiteFilter }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = "${allListings.size} annonces trouvées sur ${siteCounts.size} sites",
                                textColor = BullishGreen,
                                containerColor = BullishGreenContainer
                            )
                            Text(
                                text = "Web Live",
                                style = MaterialTheme.typography.labelSmall,
                                color = MarketCyan
                            )
                        }

                        if (result.duplicatesMerged > 0) {
                            Text(
                                text = "${result.duplicatesMerged} doublon(s) fusionné(s) entre sources (même annonce ou véhicule similaire)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "Filtres actifs : ${SourcingMarkets.labelFor(countryFilter)} • ${category.label} • ${euroFilter.shortLabel} • Tri : ${sort.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )

                        if (siteCounts.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSiteFilter == null,
                                    onClick = { selectedSiteFilter = null },
                                    label = { Text("Tous (${allListings.size})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SignalOrangeContainer,
                                        selectedLabelColor = SignalOrange
                                    )
                                )
                                siteCounts.forEach { (platform, count) ->
                                    FilterChip(
                                        selected = selectedSiteFilter == platform,
                                        onClick = {
                                            selectedSiteFilter = if (selectedSiteFilter == platform) null else platform
                                        },
                                        label = { Text("$platform ($count)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MarketCyanContainer,
                                            selectedLabelColor = MarketCyan
                                        )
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
                            title = "Aucune annonce pour ce filtre",
                            subtitle = "Essayez un mot-clé plus large ou sélectionnez « Tous » les sites.",
                            actionLabel = "Relancer la recherche",
                            onAction = {
                                selectedSiteFilter = null
                                onRunSearch(query, countryFilter, maxBudget, includeCommercial)
                            }
                        )
                    }
                } else {
                    items(visibleListings, key = { it.id }) { listing ->
                        LiveWebListingCard(
                            listing = listing,
                            isSaving = isSaving,
                            onFollow = onFollowListing,
                            targetMarginPercent = targetMarginPercent,
                            isDiscreetClientMode = isDiscreetClientMode
                        )
                    }
                }

                if (result.sourceReports.isNotEmpty()) {
                    item {
                        val okCount = result.sourceReports.count { it.status == SourceStatus.OK }
                        val failed = result.sourceReports.filter { it.status != SourceStatus.OK && it.status != SourceStatus.EMPTY }
                        val empty = result.sourceReports.filter { it.status == SourceStatus.EMPTY }
                        TerminalCardContainer(borderColor = if (failed.isNotEmpty()) AlertRed.copy(alpha = 0.45f) else TerminalBorder) {
                            val sourceSummary = buildString {
                                append("État des sources : $okCount/${result.sourceReports.size} avec résultats")
                                if (failed.isNotEmpty()) append(" • ${failed.size} en échec")
                                if (empty.isNotEmpty()) append(" • ${empty.size} sans résultat")
                            }
                            Text(
                                text = sourceSummary,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (failed.isNotEmpty()) AlertRed else TextSecondary
                            )
                            TextButton(
                                onClick = { showSourceDetails = !showSourceDetails },
                                modifier = Modifier.testTag("toggle_source_details")
                            ) {
                                Text(if (showSourceDetails) "Masquer le détail technique" else "Détail des sources", color = MarketCyan)
                            }
                            if (showSourceDetails) result.sourceReports.forEach { report ->
                                val color = when (report.status) {
                                    SourceStatus.OK -> BullishGreen
                                    SourceStatus.EMPTY -> TextSecondary
                                    else -> AlertRed
                                }
                                Text(
                                    text = buildString {
                                        append("• ").append(report.label).append(" [").append(report.country).append("] — ")
                                        append(report.status.label)
                                        if (report.status == SourceStatus.OK || report.status == SourceStatus.EMPTY) {
                                            append(" (${report.resultCount})")
                                        }
                                        report.httpCode?.let { append(" HTTP ").append(it) }
                                        if (report.message.isNotBlank()) append(" — ").append(report.message.take(90))
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                            Text(
                                text = "Les sources en échec n'empêchent pas l'affichage des autres résultats. La date de récupération et la confiance de chaque annonce figurent sur sa carte.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (showSourceDetails && result.verifiedWebSources.isNotEmpty()) {
                    item {
                        TerminalCardContainer {
                            Text(
                                text = "Sources web consultées (${result.verifiedWebSources.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = result.verifiedWebSources.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MarketCyan
                            )
                        }
                    }
                }
            }
        }

        // Compact collapsible direct access to all sites (including public Facebook Groups)
        item {
            TerminalCardContainer {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ouvrir un site directement (${MarketplaceRegistry.adapters.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("AutoScout24, 2ememain, Leboncoin, La Centrale, Gocar, Vroom, mobile.de, Kleinanzeigen, Marktplaats...", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { showDirectPortals = !showDirectPortals }) {
                        Icon(
                            if (showDirectPortals) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Afficher les sites",
                            tint = SignalOrange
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
                                    color = MarketCyan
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
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                }
                                            },
                                            border = BorderStroke(1.dp, TerminalBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("open_marketplace_${adapter.platformId.name}")
                                        ) {
                                            Text(adapter.platformId.displayName, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp), tint = SignalOrange)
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
