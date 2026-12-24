package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.data.security.SafeLinks

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.data.alerts.SavedSearchAlertRunner
import com.sentinelledigital.autoflip.data.alerts.SavedSearchStore
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.domain.engine.AlertEvent
import com.sentinelledigital.autoflip.domain.engine.AlertFrequency
import com.sentinelledigital.autoflip.domain.engine.AlertType
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchAlertEngine
import com.sentinelledigital.autoflip.domain.engine.SearchAlertState
import com.sentinelledigital.autoflip.domain.engine.VehicleFilters
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.i18n.Text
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
import com.sentinelledigital.autoflip.worker.LiveOffersScheduler
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SavedSearchesSection(
    query: String,
    countryFilter: String,
    maxBudget: String,
    includeCommercial: Boolean,
    vehicleFilters: VehicleFilters = VehicleFilters(),
    maxSavedSearches: Int = 0,
    serverAlertUserId: String = "",
    serverAlertsAllowed: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searches by remember { mutableStateOf(emptyList<SavedSearch>()) }
    var states by remember { mutableStateOf<Map<String, SearchAlertState>>(emptyMap()) }
    var history by remember { mutableStateOf(emptyList<AlertEvent>()) }
    var showForm by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var runningSearchId by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var hasNotifPermission by remember {
        mutableStateOf(OfferNotificationManager.hasNotificationPermission(context))
    }

    var formName by remember { mutableStateOf("") }
    var formFrequency by remember { mutableStateOf(AlertFrequency.HORAIRE) }
    var formNewListing by remember { mutableStateOf(true) }
    var formPriceDrop by remember { mutableStateOf(true) }
    var formPriceDropPercent by remember { mutableStateOf("3") }
    var formBelowMarket by remember { mutableStateOf(true) }
    var formBelowMarketPercent by remember { mutableStateOf("10") }
    var formOnlyRealDeals by remember { mutableStateOf(false) }
    var formBudget by remember { mutableStateOf(true) }
    var formTargetBudget by remember { mutableStateOf("") }
    var formTargetMargin by remember { mutableStateOf("15") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        feedback = if (granted) {
            "Notifications Android autorisées : les alertes arriveront en arrière-plan."
        } else {
            "Notifications refusées : les alertes restent visibles dans l'historique de l'app."
        }
    }

    fun reload() {
        searches = SavedSearchStore.loadSearches(context)
        states = searches.associate { it.id to SavedSearchStore.loadState(context, it.id) }
        history = SavedSearchStore.loadHistory(context)
        hasNotifPermission = OfferNotificationManager.hasNotificationPermission(context)
        LiveOffersScheduler.scheduleIfNeeded(context)
    }

    fun syncServerAlerts() {
        scope.launch {
            runCatching {
                ServerAlertSync.sync(
                    context = context,
                    userId = serverAlertUserId,
                    serverAlertsAllowed = serverAlertsAllowed
                )
            }
        }
    }

    fun resetForm() {
        editingId = null
        formName = ""
        formFrequency = AlertFrequency.HORAIRE
        formNewListing = true
        formPriceDrop = true
        formPriceDropPercent = "3"
        formBelowMarket = true
        formBelowMarketPercent = "10"
        formOnlyRealDeals = false
        formBudget = true
        formTargetBudget = maxBudget.takeIf { it.isNotBlank() }.orEmpty()
        formTargetMargin = "15"
    }

    fun openEditForm(search: SavedSearch) {
        editingId = search.id
        formName = search.name
        formFrequency = if (search.frequency == AlertFrequency.DESACTIVEE) AlertFrequency.HORAIRE else search.frequency
        formNewListing = search.alertOnNewListing
        formPriceDrop = search.alertOnPriceDrop
        formPriceDropPercent = search.priceDropMinPercent.toString().removeSuffix(".0")
        formBelowMarket = search.alertOnBelowMarket
        formBelowMarketPercent = search.belowMarketMinPercent.toString().removeSuffix(".0")
        formOnlyRealDeals = search.onlyRealDeals
        formBudget = search.alertOnBudget
        formTargetBudget = search.targetBudgetEur?.toLong()?.toString().orEmpty()
        formTargetMargin = search.targetMarginPercent.toString().removeSuffix(".0")
        showForm = true
    }

    LaunchedEffect(Unit) { reload() }

    TerminalCardContainer(modifier = modifier, borderColor = MarketCyan.copy(alpha = 0.45f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recherches sauvegardées & alertes",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = (if (maxSavedSearches > 0) "${searches.size}/$maxSavedSearches recherche(s) (Gratuit)" else "${searches.size} recherche(s)") +
                        " • ${history.count { !it.read }} alerte(s) non lue(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            IconButton(onClick = { reload() }, modifier = Modifier.testTag("saved_searches_refresh")) {
                Icon(Icons.Filled.Refresh, contentDescription = tr("Actualiser"), tint = SignalOrange)
            }
        }

        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(16.dp))
                Text(
                    text = "Notifications Android désactivées : les alertes seront seulement enregistrées dans l'historique.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalOrange,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text("Autoriser", color = SignalOrange)
                }
            }
        }

        if (!showForm) {
            OutlinedButton(
                onClick = {
                    resetForm()
                    showForm = true
                },
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("saved_search_add_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Sauvegarder la recherche actuelle",
                    color = SignalOrange
                )
            }
            if (query.isBlank() && maxBudget.isBlank() && countryFilter == "Tous") {
                Text(
                    text = "Astuce : saisissez une marque, un modèle ou un budget avant de sauvegarder.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (editingId == null) "Nouvelle recherche surveillée" else "Modifier la recherche",
                    style = MaterialTheme.typography.labelLarge,
                    color = MarketCyan
                )
                val editingExisting = searches.firstOrNull { it.id == editingId }
                val formFilters = SavedSearchAlertEngine.filtersForSave(
                    existing = editingExisting,
                    screenQuery = query,
                    screenCountryFilter = countryFilter,
                    screenMaxBudget = maxBudget,
                    screenIncludeCommercial = includeCommercial,
                    screenVehicleFilters = vehicleFilters
                )
                Text(
                    text = "Requête : ${formFilters.query.ifBlank { "Toutes opportunités auto" }} • Pays : ${formFilters.countryFilter}" +
                        (if (formFilters.maxBudget.isNotBlank()) " • Filtre max : ${formFilters.maxBudget} €" else "") +
                        (if (formFilters.vehicleFilters.isEmpty) "" else " • ${formFilters.vehicleFilters.label()}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                if (editingExisting != null) {
                    Text(
                        text = "Les filtres enregistrés de cette recherche sont conservés. Seuls son nom et ses règles d'alerte changent ici.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MarketCyan
                    )
                }
                OutlinedTextField(
                    value = formName,
                    onValueChange = { formName = it.take(60) },
                    label = { Text("Nom de la recherche") },
                    placeholder = { Text("Ex: Golf 7 diesel < 12k") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_search_name_input")
                )

                Text("Fréquence de vérification", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlertFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = formFrequency == freq,
                            onClick = { formFrequency = freq },
                            label = { Text(freq.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MarketCyanContainer,
                                selectedLabelColor = MarketCyan
                            )
                        )
                    }
                }
                Text(
                    text = "Android groupe les vérifications en arrière-plan (minimum 15 min) et peut les décaler pour économiser la batterie.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                ToggleLine("Seulement les vraies bonnes affaires", formOnlyRealDeals) { formOnlyRealDeals = it }
                if (formOnlyRealDeals) {
                    Text(
                        text = "Tu ne reçois une alerte que si l'annonce est au moins 10 % sous le prix d'au moins 3 annonces similaires de ton pays de revente, frais d'import compris, avec un bénéfice estimé positif et sans signal d'arnaque. Les nouvelles annonces et baisses de prix seules ne déclenchent rien.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                ToggleLine("Nouvelle annonce détectée", formNewListing) { formNewListing = it }
                ToggleLine("Baisse de prix", formPriceDrop) { formPriceDrop = it }
                if (formPriceDrop) {
                    OutlinedTextField(
                        value = formPriceDropPercent,
                        onValueChange = { formPriceDropPercent = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                        label = { Text("Baisse minimale (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                ToggleLine("Opportunité sous le prix du marché", formBelowMarket) { formBelowMarket = it }
                if (formBelowMarket) {
                    OutlinedTextField(
                        value = formBelowMarketPercent,
                        onValueChange = { formBelowMarketPercent = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                        label = { Text("Écart minimal sous le marché (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Compare l'annonce aux véhicules similaires (marque, modèle, année et kilométrage proches) trouvés dans la même recherche. Il faut au moins 3 comparables, sinon aucune alerte marché n'est envoyée.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                ToggleLine("Prix dans un budget cible", formBudget) { formBudget = it }
                if (formBudget) {
                    OutlinedTextField(
                        value = formTargetBudget,
                        onValueChange = { formTargetBudget = it.filter(Char::isDigit).take(7) },
                        label = { Text("Budget cible (€)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = formTargetMargin,
                    onValueChange = { formTargetMargin = it.filter { c -> c.isDigit() || c == '.' }.take(4) },
                    label = { Text("Objectif de marge pour l'estimation (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val existing = searches.firstOrNull { it.id == editingId }
                            if (existing == null && maxSavedSearches > 0 && searches.size >= maxSavedSearches) {
                                feedback = "Limite du plan Gratuit atteinte : $maxSavedSearches recherches sauvegardées. " +
                                    "Passe à Pro pour en ajouter plus."
                            } else {
                            val targetBudget = formTargetBudget.toDoubleOrNull()?.takeIf { it > 0 }
                            // Keep the stored filters when editing; do not overwrite them with
                            // whatever is currently typed in the search screen.
                            val savedFilters = SavedSearchAlertEngine.filtersForSave(
                                existing = existing,
                                screenQuery = query,
                                screenCountryFilter = countryFilter,
                                screenMaxBudget = maxBudget,
                                screenIncludeCommercial = includeCommercial,
                                screenVehicleFilters = vehicleFilters
                            )
                            val search = SavedSearch(
                                id = editingId ?: SavedSearchStore.newSearchId(),
                                name = formName,
                                query = savedFilters.query,
                                countryFilter = savedFilters.countryFilter,
                                maxBudget = savedFilters.maxBudget,
                                includeCommercial = savedFilters.includeCommercial,
                                vehicleFilters = savedFilters.vehicleFilters,
                                enabled = true,
                                frequency = formFrequency,
                                alertOnNewListing = formNewListing,
                                alertOnPriceDrop = formPriceDrop,
                                priceDropMinPercent = formPriceDropPercent.toDoubleOrNull() ?: 3.0,
                                alertOnBelowMarket = formBelowMarket,
                                belowMarketMinPercent = formBelowMarketPercent.toDoubleOrNull() ?: 10.0,
                                onlyRealDeals = formOnlyRealDeals,
                                alertOnBudget = formBudget && targetBudget != null,
                                targetBudgetEur = targetBudget,
                                targetMarginPercent = formTargetMargin.toDoubleOrNull() ?: 15.0,
                                createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis()
                            ).normalized()
                            SavedSearchStore.upsertSearch(context, search)
                            LiveOffersScheduler.scheduleIfNeeded(context)
                            syncServerAlerts()
                            feedback = "Recherche « ${search.name} » enregistrée. Active les notifs pour recevoir les alertes."
                            reload()
                            showForm = false
                            resetForm()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SignalOrange, contentColor = TerminalObsidian),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("saved_search_save_button")
                    ) {
                        Text("Sauvegarder")
                    }
                    OutlinedButton(
                        onClick = {
                            showForm = false
                            resetForm()
                        },
                        border = BorderStroke(1.dp, TerminalBorder)
                    ) {
                        Text("Annuler", color = TextSecondary)
                    }
                }
            }
        }

        if (searches.isNotEmpty()) {
            Spacer(Modifier.size(6.dp))
            searches.forEach { search ->
                val state = states[search.id] ?: SearchAlertState(search.id)
                val isRunning = runningSearchId == search.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .padding(12.dp)
                        .testTag("saved_search_row_${search.id}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = search.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${search.query.ifBlank { "Toutes opportunités" }} • ${search.countryFilter}" +
                                    (if (search.maxBudget.isNotBlank()) " • ≤ ${search.maxBudget} €" else "") +
                                    (if (search.vehicleFilters.isEmpty) "" else " • ${search.vehicleFilters.label()}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = search.isActive,
                            onCheckedChange = { checked ->
                                SavedSearchStore.upsertSearch(context, search.copy(enabled = checked))
                                LiveOffersScheduler.scheduleIfNeeded(context)
                                syncServerAlerts()
                                reload()
                            },
                            modifier = Modifier.testTag("saved_search_switch_${search.id}")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = search.frequency.label,
                            textColor = MarketCyan,
                            containerColor = MarketCyanContainer
                        )
                        if (search.onlyRealDeals) StatusPill("VRAIES AFFAIRES", BullishGreen, BullishGreenContainer)
                        if (search.alertOnNewListing) StatusPill("NOUVEAU", BullishGreen, BullishGreenContainer)
                        if (search.alertOnPriceDrop) StatusPill("BAISSE ≥ ${search.priceDropMinPercent.toInt()} %", SignalOrange, SignalOrangeContainer)
                        if (search.alertOnBelowMarket) StatusPill("MARCHÉ ≥ ${search.belowMarketMinPercent.toInt()} %", MarketCyan, MarketCyanContainer)
                        if (search.alertOnBudget && search.targetBudgetEur != null) {
                            StatusPill("BUDGET ≤ ${search.targetBudgetEur.toInt()} €", BullishGreen, BullishGreenContainer)
                        }
                    }

                    val range = androidx.compose.ui.text.AnnotatedString(
                        when {
                            !search.enabled -> "Surveillance en pause."
                            search.frequency == AlertFrequency.DESACTIVEE -> "Fréquence désactivée."
                            state.lastError.isNotBlank() -> "Dernier essai en échec : ${state.lastError}"
                            state.lastSuccessAtMs > 0L -> "Dernière vérification : ${formatAlertTime(state.lastSuccessAtMs)} • ${state.lastStatusMessage}"
                            else -> "Pas encore lancée. Lance-la une première fois pour démarrer le suivi."
                        }
                    )
                    Text(
                        text = range,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.lastError.isNotBlank()) AlertRed else TextSecondary
                    )
                    if (state.lastError.isNotBlank() && search.enabled) {
                        Text(
                            text = "La vérification sera retentée automatiquement au prochain passage.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isRunning) {
                            Text("Vérification...", style = MaterialTheme.typography.labelSmall, color = SignalOrange)
                            Spacer(Modifier.width(8.dp))
                        }
                        TextButton(
                            onClick = {
                                runningSearchId = search.id
                                feedback = null
                                scope.launch {
                                    val outcome = runCatching {
                                        SavedSearchAlertRunner.runNow(context, search.id)
                                    }.getOrNull()
                                    runningSearchId = null
                                    reload()
                                    feedback = when {
                                        outcome == null -> "Recherche introuvable."
                                        outcome.success -> "${outcome.searchName} : ${outcome.statusMessage}"
                                        else -> "${outcome.searchName} : ${outcome.error}"
                                    }
                                }
                            },
                            enabled = runningSearchId == null,
                            modifier = Modifier.testTag("saved_search_run_${search.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Lancer")
                        }
                        TextButton(onClick = { openEditForm(search) }, enabled = runningSearchId == null) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Modifier")
                        }
                        TextButton(
                            onClick = {
                                SavedSearchStore.deleteSearch(context, search.id)
                                LiveOffersScheduler.scheduleIfNeeded(context)
                                syncServerAlerts()
                                feedback = "Recherche « ${search.name} » supprimée."
                                reload()
                            },
                            enabled = runningSearchId == null
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = tr("Supprimer"), tint = AlertRed, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        } else if (!showForm) {
            Text(
                text = "Aucune recherche sauvegardée. Sauvegardez la recherche actuelle pour recevoir des alertes en arrière-plan : nouvelle annonce, baisse de prix, opportunité sous le marché ou budget cible.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (feedback != null) {
            Text(
                text = feedback.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MarketCyan,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("saved_search_feedback")
            )
        }

        // Alert history
        if (history.isNotEmpty()) {
            Spacer(Modifier.size(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Historique des alertes (${history.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Row {
                    if (history.any { !it.read }) {
                        TextButton(onClick = {
                            SavedSearchStore.markHistoryRead(context, eventId = null, all = true)
                            reload()
                        }) {
                            Text("Tout lu", color = MarketCyan)
                        }
                    }
                    TextButton(onClick = {
                        SavedSearchStore.clearHistory(context)
                        reload()
                    }) {
                        Text("Effacer", color = TextSecondary)
                    }
                }
            }
            history.take(20).forEach { event ->
                HistoryRow(
                    event = event,
                    onOpen = {
                        if (event.listingUrl.startsWith("http")) {
                            runCatching {
                                SafeLinks.open(context, event.listingUrl)
                            }
                            if (!event.read) {
                                SavedSearchStore.markHistoryRead(context, event.id)
                                reload()
                            }
                        }
                    },
                    onMarkRead = {
                        SavedSearchStore.markHistoryRead(context, event.id)
                        reload()
                    }
                )
            }
            if (history.size > 20) {
                Text(
                    text = "Les ${history.size - 20} alertes plus anciennes sont aussi conservées dans l'historique local.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun HistoryRow(event: AlertEvent, onOpen: () -> Unit, onMarkRead: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .padding(10.dp)
            .testTag("alert_history_row")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (!event.read) {
                    StatusPill("NOUVEAU", SignalOrange, SignalOrangeContainer)
                }
                val color = when {
                    AlertType.PRICE_DROP in event.types -> BullishGreen
                    AlertType.BELOW_MARKET in event.types -> MarketCyan
                    AlertType.BUDGET_MATCH in event.types -> SignalOrange
                    else -> TextPrimary
                }
                Text(
                    text = event.types.joinToString(" + ") { it.label },
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatAlertTime(event.createdAtMs),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Text(
            text = event.listingTitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
        Text(
            text = event.message,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.padding(top = 2.dp)
        )
        Text(
            text = "${event.searchName} • ${event.sourcePlatform.ifBlank { "Source inconnue" }}" +
                (if (event.originCountry.isNotBlank()) " (${event.originCountry})" else ""),
            style = MaterialTheme.typography.labelSmall,
            color = MarketCyan,
            modifier = Modifier.padding(top = 2.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!event.read) {
                TextButton(onClick = onMarkRead) {
                    Text("Marquer lu", color = TextSecondary)
                }
            }
            if (event.listingUrl.startsWith("http")) {
                TextButton(onClick = onOpen) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp), tint = SignalOrange)
                    Spacer(Modifier.width(3.dp))
                    Text("Ouvrir l'annonce", color = SignalOrange)
                }
            }
        }
    }
}

private fun formatAlertTime(epochMs: Long): String = runCatching {
    SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(epochMs))
}.getOrDefault("-")
