package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.R
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.ProfessionalValueEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.NotificationItem
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.ui.components.AutoFlipIconButton
import com.sentinelledigital.autoflip.ui.components.AutoFlipPrimaryButton
import com.sentinelledigital.autoflip.ui.components.CrmStatusBadge
import com.sentinelledigital.autoflip.ui.components.EmptyTerminalState
import com.sentinelledigital.autoflip.ui.components.LiveWebListingCard
import com.sentinelledigital.autoflip.ui.components.RiskBadge
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.components.VehicleCardSkeleton
import com.sentinelledigital.autoflip.ui.components.VehicleThumbnail
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalElevated
import com.sentinelledigital.autoflip.ui.theme.TerminalMonoNumberStyle
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState
import com.sentinelledigital.autoflip.ui.viewmodel.DashboardKpis
import com.sentinelledigital.autoflip.ui.viewmodel.LiveScanProgress

@Composable
fun TerminalDashboardScreen(
    kpis: DashboardKpis,
    notifications: List<NotificationItem>,
    liveListingsState: AiTaskState<LiveWebSearchResult>,
    scanProgress: LiveScanProgress? = null,
    isSaving: Boolean,
    onAutoAnalyzeAllSites: () -> Unit,
    onRefreshLiveListings: () -> Unit,
    onFollowLiveListing: (LiveWebListing) -> Unit,
    onGoToSearch: () -> Unit,
    onGoToAiAnalysis: () -> Unit,
    onGoToProfile: () -> Unit,
    isProfileConfigured: Boolean,
    onOpenVehicleInCrm: (String) -> Unit,
    onOpenVehicleInRadar: (String) -> Unit,
    onOpenVehicleInMarket: (String) -> Unit,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false,
    isLiveWatchEnabled: Boolean = false,
    lastLiveSyncLabel: String = "En attente",
    newDealsCount: Int = 0,
    onToggleLiveWatch: (Boolean) -> Unit = {},
    onGoToStock: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    fun LazyListScope.activitySummary() {
            // 4. Compact Activity & Profit Summary (masked in Discreet Client Mode)
            item {
                SectionHeader(
                    title = if (isDiscreetClientMode) "Catalogue Véhicules" else "Mon activité Achat-Revente",
                    subtitle = when {
                        isDiscreetClientMode -> "Vue client : tes marges et prix d'achat sont cachés"
                        kpis.analyzedCount == 0 -> "Appuie sur « Suivre » sur une annonce pour suivre ta marge"
                        else -> "Ton stock et tes bénéfices, en temps réel"
                    }
                )
            }

            item {
                TerminalCardContainer(borderColor = TerminalBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isDiscreetClientMode) "DOSSIERS EN COURS" else "BÉNÉFICE RÉALISÉ (VENTES TERMINÉES)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = if (isDiscreetClientMode) "•••• € (Vue Client)" else "${ProfitabilityEngine.formatEuroInt(kpis.cumulativeNetProfit)} €",
                                style = MaterialTheme.typography.headlineSmall.merge(TerminalMonoNumberStyle),
                                color = when {
                                    isDiscreetClientMode -> MarketCyan
                                    kpis.cumulativeNetProfit >= 0 -> BullishGreen
                                    else -> AlertRed
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            MiniStat("Suivis", kpis.analyzedCount.toString(), MarketCyan)
                            MiniStat("En négo", kpis.negotiatingCount.toString(), SignalOrange)
                            MiniStat("Vendus", kpis.soldCount.toString(), BullishGreen)
                        }
                    }
                    if (!isDiscreetClientMode && kpis.estimatedPipelinePotential != 0.0) {
                        Text(
                            text = "Si tout se vend : +${ProfitabilityEngine.formatEuroInt(kpis.estimatedPipelinePotential)} € — une estimation, pas un bénéfice garanti",
                            style = MaterialTheme.typography.labelSmall,
                            color = MarketCyan
                        )
                    }
                    if (!isDiscreetClientMode && kpis.analyzedCount > 0) {
                        Text(
                            text = "Visites prévues : ${kpis.visitsPlannedCount} • En préparation : ${kpis.inPreparationCount} • En vente : ${kpis.forSaleCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    if (kpis.analyzedCount > 0 && !isDiscreetClientMode) {
                        PipelinePerformanceBar(kpis = kpis)
                    }
                    if (kpis.analyzedCount > 0) {
                        TextButton(onClick = onGoToStock, modifier = Modifier.testTag("dashboard_open_stock")) {
                            Text("Ouvrir mon stock →", color = SignalOrange)
                        }
                    }
                }
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!isProfileConfigured) {
            item {
                TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Configure ton espace", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Ton nom, ton marché de revente et ta marge visée.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        OutlinedButton(onClick = onGoToProfile, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                            Text("Configurer", color = SignalOrange)
                        }
                    }
                }
            }
        }

        // Quick stats — 2x2 grid, always visible, masked in Discreet Client Mode.
        item {
            Column(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_quick_stats"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickStatTile("Suivis", kpis.analyzedCount.toString(), TextPrimary, Modifier.weight(1f))
                    QuickStatTile("En négociation", kpis.negotiatingCount.toString(), SignalOrange, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickStatTile("Vendus", kpis.soldCount.toString(), BullishGreen, Modifier.weight(1f))
                    QuickStatTile(
                        "Bénéfice réalisé",
                        if (isDiscreetClientMode) "•••• €" else "${ProfitabilityEngine.formatEuroInt(kpis.cumulativeNetProfit)} €",
                        if (kpis.cumulativeNetProfit >= 0) BullishGreen else AlertRed,
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // 1. Hero — flat premium card: one promise, one primary action.
        item {
            TerminalCardContainer {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = "6 PAYS", textColor = SignalOrange, containerColor = SignalOrangeContainer)
                    StatusPill(text = "23 SITES", textColor = MarketCyan, containerColor = MarketCyanContainer)
                }
                Text(
                    text = "Ta prochaine bonne affaire t'attend.",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "On fouille les annonces de 6 pays, on calcule tes frais et on te sort les meilleurs plans.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                AutoFlipPrimaryButton(
                    text = "Scanner tous les sites",
                    onClick = onAutoAnalyzeAllSites,
                    leadingIcon = Icons.Filled.AutoAwesome,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    testTag = "dashboard_auto_analyze_button"
                )
            }
        }

        // Shortcut to the AI analysis of one advert (hidden while the screen is shown to a client).
        if (!isDiscreetClientMode) {
            item {
                TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.45f)) {
                    Text(if (BuildConfig.AI_ENABLED) "Analyse IA d'une annonce" else "Analyser une annonce", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        text = if (BuildConfig.AI_ENABLED) {
                            "Colle le lien d'une annonce ou envoie une capture d'écran : l'IA lit le véhicule, le prix et les signes d'arnaque."
                        } else {
                            "Colle le lien ou le texte d'une annonce : Flipus remplit la fiche avec ce qu'il y trouve."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onGoToAiAnalysis,
                        border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("dashboard_ai_analysis_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (BuildConfig.AI_ENABLED) "Analyser avec l'IA" else "Coller une annonce", color = SignalOrange)
                    }
                }
            }
        }

        if (kpis.analyzedCount > 0) activitySummary()

        // 3. Minute-by-minute Live Watch & Pop-Up Alerts Card
        item {
            TerminalCardContainer(
                borderColor = if (isLiveWatchEnabled) BullishGreen.copy(alpha = 0.65f) else TerminalBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = if (isLiveWatchEnabled) BullishGreen else SignalOrange,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Alertes en direct",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                if (newDealsCount > 0) {
                                    StatusPill(
                                        text = "+$newDealsCount nouv.",
                                        textColor = BullishGreen,
                                        containerColor = BullishGreenContainer
                                    )
                                }
                            }
                            Text(
                                text = if (isLiveWatchEnabled) "Actif · $lastLiveSyncLabel" else "Je te préviens dès qu'une annonce sort · $lastLiveSyncLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Switch(
                        checked = isLiveWatchEnabled,
                        onCheckedChange = onToggleLiveWatch,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TerminalObsidian,
                            checkedTrackColor = SignalOrange,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = TerminalElevated,
                            uncheckedBorderColor = TerminalBorder
                        ),
                        modifier = Modifier.testTag("dashboard_live_watch_switch")
                    )
                }
            }
        }

        // 4. Live Internet Deals right on the first page
        item {
            val totalLiveCount = (liveListingsState as? AiTaskState.Success)?.data?.listings?.size ?: 0
            SectionHeader(
                title = if (totalLiveCount > 0) "Opportunités du jour ($totalLiveCount)" else "Opportunités du jour",
                subtitle = "Annonces en direct des sites partenaires",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AutoFlipIconButton(
                            icon = Icons.Filled.Refresh,
                            description = "Actualiser",
                            onClick = onRefreshLiveListings
                        )
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(
                            onClick = onGoToSearch,
                            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Tout voir", style = MaterialTheme.typography.labelMedium, color = SignalOrange)
                        }
                    }
                }
            )
        }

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
                                color = SignalOrange,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Analyse automatique des sites en cours…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        VehicleCardSkeleton()
                        VehicleCardSkeleton()
                    }
                }
            }
            is AiTaskState.Error -> {
                item {
                    EmptyTerminalState(
                        icon = Icons.Filled.Public,
                        title = "Le scan ne répond pas pour l'instant",
                        subtitle = liveListingsState.message,
                        actionLabel = "Réessayer",
                        onAction = onRefreshLiveListings
                    )
                }
            }
            is AiTaskState.Success -> {
                if (scanProgress != null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = SignalOrange,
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
                                color = SignalOrange
                            )
                        }
                    }
                }
                val allLive = liveListingsState.data.listings
                val realDeals = allLive.filter { RealDealEngine.isRealDeal(it) }.map { it.id }.toSet()
                // Real deals (checked against comparables, import and margin) come first.
                val bestLive = allLive.asSequence()
                    .filter { it.askingPrice > 0 && it.scamRiskLevel != "HIGH" && (it.id in realDeals || it.commercialScore >= 70) }
                    .sortedWith(
                        compareByDescending<LiveWebListing> { it.id in realDeals }
                            .thenByDescending { RealDealEngine.landedGapPercent(it) ?: -100.0 }
                            .thenByDescending { it.commercialScore }
                    )
                    .take(3).toList()
                val bestIds = bestLive.map { it.id }.toSet()
                val watchLive = allLive.asSequence()
                    .filter {
                        it.id !in bestIds && it.scamRiskLevel != "HIGH" &&
                            (it.isFreshDrop || it.commercialScore in 45..69 || ListingHistoryEngine.totalDrop(it) != null)
                    }
                    .sortedWith(
                        compareByDescending<LiveWebListing> { ListingHistoryEngine.totalDrop(it) ?: 0.0 }
                            .thenByDescending { it.isFreshDrop }
                            .thenByDescending { it.commercialScore }
                    )
                    .take(2).toList()
                if (bestLive.isEmpty() && watchLive.isEmpty()) {
                    item {
                        if (allLive.isEmpty()) {
                            EmptyTerminalState(
                                icon = Icons.Filled.Public,
                                title = "Rien trouvé pour l'instant",
                                subtitle = "Lance un scan pour dénicher des voitures.",
                                actionLabel = "Lancer un scan",
                                onAction = onAutoAnalyzeAllSites
                            )
                        } else {
                            EmptyTerminalState(
                                icon = Icons.Filled.Public,
                                title = "${allLive.size} annonce(s) trouvée(s), aucune affaire nette",
                                subtitle = "Rien d'exceptionnel pour l'instant. Jette un œil dans Sourcing.",
                                actionLabel = "Voir dans Sourcing",
                                onAction = onGoToSearch
                            )
                        }
                    }
                }
                if (bestLive.isNotEmpty()) {
                    item {
                        SectionHeader(
                            "Les meilleurs plans du jour",
                            if (realDeals.isNotEmpty()) "${realDeals.size} vraie(s) bonne(s) affaire(s) : 10 % sous le prix courant, import compris" else "Vraies annonces du dernier scan, triées pour toi"
                        )
                    }
                    items(bestLive, key = { "dash_best_${it.id}" }) { listing ->
                        LiveWebListingCard(
                            listing = listing,
                            isSaving = isSaving,
                            onFollow = onFollowLiveListing,
                            targetMarginPercent = targetMarginPercent,
                            isDiscreetClientMode = isDiscreetClientMode
                        )
                    }
                }
                if (watchLive.isNotEmpty()) {
                    item { SectionHeader("À garder à l'œil", "Prix en baisse, nouveautés ou bons plans à confirmer") }
                    items(watchLive, key = { "dash_watch_${it.id}" }) { listing ->
                        LiveWebListingCard(
                            listing = listing,
                            isSaving = isSaving,
                            onFollow = onFollowLiveListing,
                            targetMarginPercent = targetMarginPercent,
                            isDiscreetClientMode = isDiscreetClientMode
                        )
                    }
                }
            }
        }

        if (kpis.analyzedCount == 0) activitySummary()

        if (!isDiscreetClientMode) {
            item { ProfessionalValuePanel(kpis) }
        }

        if (kpis.bestOpportunities.isNotEmpty()) {
            item {
                SectionHeader(
                    title = if (isDiscreetClientMode) "Sélection disponible" else "Mes meilleures opportunités",
                    subtitle = if (isDiscreetClientMode) {
                        "Fiches véhicules prêtes à présenter"
                    } else {
                        "Dossiers suivis classés par marge nette estimée"
                    }
                )
            }
            items(kpis.bestOpportunities, key = { "opp_${it.first.id}" }) { (vehicle, report) ->
                TerminalCardContainer(
                    modifier = Modifier.clickable { onOpenVehicleInMarket(vehicle.id) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (vehicle.imageUrl.startsWith("http")) {
                            VehicleThumbnail(
                                imageUrl = vehicle.imageUrl,
                                contentDescription = vehicle.displayTitle,
                                size = 56.dp
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vehicle.displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${vehicle.year} • ${ProfitabilityEngine.formatEuroInt(vehicle.mileageKm.toDouble())} km • ${vehicle.originCountry}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (isDiscreetClientMode) {
                            StatusPill(
                                text = "${ProfitabilityEngine.formatEuroInt(report.realistic.resalePrice)} €",
                                textColor = MarketCyan,
                                containerColor = MarketCyanContainer
                            )
                        } else {
                            StatusPill(
                                text = "+${ProfitabilityEngine.formatEuroInt(report.realistic.netMargin)} €",
                                textColor = BullishGreen,
                                containerColor = BullishGreenContainer
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isDiscreetClientMode) {
                            Text(
                                text = "${vehicle.fuel} • ${vehicle.gearbox}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        } else {
                            Text(
                                text = "Achat ${ProfitabilityEngine.formatEuroInt(report.purchasePrice)} € • marge ${String.format("%.1f %%", report.realistic.roiPercent)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalOrange
                            )
                        }
                        RiskBadge(score = vehicle.riskScore, riskLevel = vehicle.riskLevelEnum)
                    }
                }
            }
        }

        if (kpis.recentVehicles.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Mes véhicules suivis (${kpis.recentVehicles.size})",
                    subtitle = "Voir le détail, vérifier l'annonce ou suivre la vente"
                )
            }
            items(kpis.recentVehicles, key = { "rec_${it.id}" }) { vehicle ->
                TerminalCardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (vehicle.imageUrl.startsWith("http")) {
                            VehicleThumbnail(
                                imageUrl = vehicle.imageUrl,
                                contentDescription = vehicle.displayTitle,
                                size = 52.dp
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = vehicle.displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ProfitabilityEngine.formatEuroInt(vehicle.askingPrice)} € • ${vehicle.fuel} • ${vehicle.sourcePlatform}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        CrmStatusBadge(status = vehicle.statusEnum)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RiskBadge(score = vehicle.riskScore, riskLevel = vehicle.riskLevelEnum)
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { onOpenVehicleInRadar(vehicle.id) },
                            border = BorderStroke(1.dp, TerminalBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Vérifier", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { onOpenVehicleInCrm(vehicle.id) },
                            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Stock", style = MaterialTheme.typography.labelMedium, color = SignalOrange)
                        }
                    }
                }
            }
        }

        val unreadNotifs = notifications.filter { !it.readFlag }.take(3)
        if (unreadNotifs.isNotEmpty()) {
            item {
                SectionHeader(title = "Alertes récentes")
            }
            items(unreadNotifs, key = { "notif_${it.id}" }) { notif ->
                TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.35f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = SignalOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(notif.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(notif.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStatTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = TerminalCard,
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.testTag("dashboard_stat_${label.lowercase().replace(' ', '_')}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.merge(TerminalMonoNumberStyle),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProfessionalValuePanel(kpis: DashboardKpis) {
    var subscription by remember { mutableStateOf("") }
    var deals by remember { mutableStateOf("") }
    var hoursSaved by remember { mutableStateOf("") }
    var hourlyCost by remember { mutableStateOf("") }
    val estimate = ProfessionalValueEngine.estimate(
        monthlySubscriptionFee = subscription.replace(',', '.').toDoubleOrNull() ?: -1.0,
        dealsPerMonth = deals.toIntOrNull() ?: 0,
        hoursSavedPerDeal = hoursSaved.replace(',', '.').toDoubleOrNull() ?: 0.0,
        loadedHourlyCost = hourlyCost.replace(',', '.').toDoubleOrNull() ?: 0.0
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Est-ce que ça vaut le coup ?",
            subtitle = "Calcule le temps que l'app te fait gagner"
        )
        TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.42f)) {
            Text("Ce que l'app t'apporte", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
            Text("Repérer les bonnes annonces dans plusieurs pays • comparer les prix • voir ton prix max d'achat • préparer ta négociation • suivre ton dossier dans ton stock.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text("Ton activité : ${kpis.analyzedCount} voitures suivies · ${kpis.soldCount} vendues · ${kpis.negotiatingCount} en négo", style = MaterialTheme.typography.labelSmall, color = MarketCyan)
            Text("Ces chiffres viennent de tes vrais dossiers. Les estimations dépendent des annonces trouvées : ce n'est ni une marge ni une vente garantie.", style = MaterialTheme.typography.labelSmall, color = CautionAmber)
            Text("Calcule ton seuil de rentabilité", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text("Mets tes propres chiffres. Le temps gagné, c'est toi qui l'estimes, l'app ne le mesure pas.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(subscription, { subscription = it }, label = { Text("Tarif €/mois") }, modifier = Modifier.weight(1f).testTag("pro_value_fee"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(deals, { deals = it }, label = { Text("Dossiers/mois") }, modifier = Modifier.weight(1f).testTag("pro_value_deals"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(hoursSaved, { hoursSaved = it }, label = { Text("Heures/dossier") }, modifier = Modifier.weight(1f).testTag("pro_value_hours"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(hourlyCost, { hourlyCost = it }, label = { Text("Coût €/h") }, modifier = Modifier.weight(1f).testTag("pro_value_hourly_cost"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            if (estimate != null) {
                Text("Temps gagné estimé : ${ProfitabilityEngine.formatEuroInt(estimate.monthlyTimeValue)} €/mois • rentable dès ${estimate.dealsToBreakEven} dossiers/mois • reste indicatif après abonnement : ${ProfitabilityEngine.formatEuroInt(estimate.estimatedNetValue)} €", style = MaterialTheme.typography.labelMedium, color = if (estimate.estimatedNetValue >= 0) BullishGreen else CautionAmber, modifier = Modifier.testTag("pro_value_result"))
            } else {
                Text("Remplis les quatre champs pour voir ton seuil. On n'invente aucun prix d'abonnement.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun PipelinePerformanceBar(kpis: DashboardKpis) {
    val total = kpis.analyzedCount.coerceAtLeast(1).toFloat()
    val oppRatio = (kpis.opportunitiesCount / total).coerceIn(0f, 1f)
    val negoRatio = (kpis.negotiatingCount / total).coerceIn(0f, 1f)
    val soldRatio = (kpis.soldCount / total).coerceIn(0f, 1f)
    val riskRatio = (kpis.riskyCount / total).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            drawRoundRect(
                color = TerminalElevated,
                cornerRadius = CornerRadius(8f, 8f),
                size = size
            )
            var currentX = 0f
            val segments = listOf(
                soldRatio to BullishGreen,
                oppRatio to MarketCyan,
                negoRatio to SignalOrange,
                riskRatio to AlertRed
            )
            segments.forEach { (ratio, color) ->
                val segWidth = (size.width * ratio).coerceAtMost(size.width - currentX)
                if (segWidth > 2f) {
                    drawRect(
                        color = color,
                        topLeft = Offset(currentX, 0f),
                        size = Size(segWidth, size.height)
                    )
                    currentX += segWidth
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("● Vendus ${kpis.soldCount}", style = MaterialTheme.typography.labelSmall, color = BullishGreen)
            Text("● Bons plans ${kpis.opportunitiesCount}", style = MaterialTheme.typography.labelSmall, color = MarketCyan)
            Text("● En négo ${kpis.negotiatingCount}", style = MaterialTheme.typography.labelSmall, color = SignalOrange)
            Text("● À vérifier ${kpis.riskyCount}", style = MaterialTheme.typography.labelSmall, color = AlertRed)
        }
    }
}
