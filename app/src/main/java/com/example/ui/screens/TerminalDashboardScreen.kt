package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.ProfitabilityEngine
import com.example.domain.engine.ProfessionalValueEngine
import com.example.domain.model.LiveWebListing
import com.example.domain.model.LiveWebSearchResult
import com.example.domain.model.NotificationItem
import com.example.domain.model.Vehicle
import com.example.ui.components.CrmStatusBadge
import com.example.ui.components.EmptyTerminalState
import com.example.ui.components.LiveWebListingCard
import com.example.ui.components.RiskBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCardContainer
import com.example.ui.components.VehicleThumbnail
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BullishGreen
import com.example.ui.theme.BullishGreenContainer
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.MarketCyan
import com.example.ui.theme.MarketCyanContainer
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalElevated
import com.example.ui.theme.TerminalMonoNumberStyle
import com.example.ui.theme.TerminalObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AiTaskState
import com.example.ui.viewmodel.DashboardKpis

@Composable
fun TerminalDashboardScreen(
    kpis: DashboardKpis,
    notifications: List<NotificationItem>,
    liveListingsState: AiTaskState<LiveWebSearchResult>,
    isSaving: Boolean,
    onAutoAnalyzeAllSites: () -> Unit,
    onRefreshLiveListings: () -> Unit,
    onFollowLiveListing: (LiveWebListing) -> Unit,
    onGoToAnalyzer: () -> Unit,
    onGoToSearch: () -> Unit,
    onGoToMarket: () -> Unit,
    onGoToCrm: () -> Unit,
    onOpenVehicleInCrm: (String) -> Unit,
    onOpenVehicleInRadar: (String) -> Unit,
    onOpenVehicleInMarket: (String) -> Unit,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false,
    isLiveWatchEnabled: Boolean = false,
    lastLiveSyncLabel: String = "En attente",
    newDealsCount: Int = 0,
    onToggleLiveWatch: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Visual Hero Banner — Explains immediately what AutoFlip Pro does + 1-Tap CTA
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.52f)),
                colors = CardDefaults.cardColors(containerColor = TerminalCard),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_autoflip_hero_1797219624197),
                        contentDescription = "AutoFlip Pro achat-revente automobile BE FR DE",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        TerminalObsidian.copy(alpha = 0.94f),
                                        TerminalObsidian.copy(alpha = 0.84f),
                                        TerminalObsidian.copy(alpha = 0.58f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                            text = "BE  /  DE  /  FR  /  NL  /  LU  /  ES",
                                textColor = SignalOrange,
                                containerColor = SignalOrangeContainer
                            )
                            StatusPill(
                            text = "MARCHÉS EUROPÉENS",
                                textColor = MarketCyan,
                                containerColor = MarketCyanContainer
                            )
                        }

                        Text(
                            text = "Votre prochain achat commence ici.",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Comparez les annonces, estimez les coûts et priorisez les opportunités selon les données disponibles.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary.copy(alpha = 0.86f)
                        )

                        Spacer(Modifier.height(2.dp))

                        Button(
                            onClick = onAutoAnalyzeAllSites,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalOrange,
                                contentColor = TerminalObsidian
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("dashboard_auto_analyze_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Analyser tous les sites automatiquement",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 2. Simple "What we do" 3-Step Visual Guide (clickable shortcuts)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Ce que fait l'application pour vous",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HowItWorksTile(
                        icon = Icons.Filled.Search,
                        accent = SignalOrange,
                        title = "Scan multi-marché",
                        subtitle = "BE • FR • DE • NL • LU • ES",
                        onClick = onGoToAnalyzer,
                        modifier = Modifier.weight(1f)
                    )
                    HowItWorksTile(
                        icon = Icons.Filled.Calculate,
                        accent = MarketCyan,
                        title = "Marge & risque",
                        subtitle = "Coûts, marché, anti-arnaque",
                        onClick = onGoToMarket,
                        modifier = Modifier.weight(1f)
                    )
                    HowItWorksTile(
                        icon = Icons.Filled.BusinessCenter,
                        accent = BullishGreen,
                        title = "Suivi commercial",
                        subtitle = "Négociation, achats, stock",
                        onClick = onGoToCrm,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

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
                                    text = "Veille Live (1 min) + Pop-up",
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
                                text = if (isLiveWatchEnabled) {
                                    "Actif : scan auto toutes les 60 s • $lastLiveSyncLabel"
                                } else {
                                    "Activez pour recevoir une alerte pop-up dès qu'une offre sort • $lastLiveSyncLabel"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = isLiveWatchEnabled,
                        onCheckedChange = onToggleLiveWatch,
                        modifier = Modifier.testTag("dashboard_live_watch_switch")
                    )
                }
            }
        }

        // 4. Live Internet Deals right on the first page
        item {
            val totalLiveCount = (liveListingsState as? AiTaskState.Success)?.data?.listings?.size ?: 0
            SectionHeader(
                title = if (totalLiveCount > 0) "Offres en direct ($totalLiveCount)" else "Offres trouvées en direct",
                subtitle = "AutoScout24, 2ememain, Leboncoin, La Centrale, Gocar, mobile.de, FB...",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onRefreshLiveListings) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Actualiser", tint = SignalOrange)
                        }
                        OutlinedButton(
                            onClick = onGoToSearch,
                            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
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
                    TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.35f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = SignalOrange,
                                modifier = Modifier.size(26.dp),
                                strokeWidth = 2.5.dp
                            )
                            Column {
                                Text(
                                    text = "Analyse automatique des sites en cours...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Récupération des voitures et utilitaires en cours sur Internet.",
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
                        title = "Scan automatique temporairement indisponible",
                        subtitle = liveListingsState.message,
                        actionLabel = "Relancer le scan",
                        onAction = onRefreshLiveListings
                    )
                }
            }
            is AiTaskState.Success -> {
                val allLive = liveListingsState.data.listings
                val bestLive = allLive.asSequence()
                    .filter { it.askingPrice > 0 && it.commercialScore >= 70 && it.scamRiskLevel != "HIGH" }
                    .sortedWith(compareByDescending<LiveWebListing> { it.commercialScore }.thenByDescending { it.confidenceScore })
                    .take(2).toList()
                val bestIds = bestLive.map { it.id }.toSet()
                val watchLive = allLive.asSequence()
                    .filter { it.id !in bestIds && it.scamRiskLevel != "HIGH" && (it.isFreshDrop || it.commercialScore in 45..69) }
                    .sortedWith(compareByDescending<LiveWebListing> { it.isFreshDrop }.thenByDescending { it.commercialScore })
                    .take(2).toList()
                val surfacedIds = (bestLive + watchLive).map { it.id }.toSet()
                val topLive = allLive.filterNot { it.id in surfacedIds }.take(4)
                if (topLive.isEmpty()) {
                    item {
                        if (bestLive.isEmpty() && watchLive.isEmpty()) EmptyTerminalState(
                                icon = Icons.Filled.Public,
                                title = "Aucune offre détectée pour l'instant",
                                subtitle = "Touchez le bouton ci-dessous pour scanner tous les sites d'annonces.",
                                actionLabel = "Analyser tous les sites",
                                onAction = onAutoAnalyzeAllSites
                            )
                    }
                }
                if (bestLive.isNotEmpty()) {
                    item { SectionHeader("Meilleures affaires du moment", "Annonces réelles du dernier scan • score commercial ≥ 70 • hors risque élevé") }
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
                    item { SectionHeader("Opportunités à surveiller", "Nouvelles annonces ou potentiel à confirmer avec plus de données") }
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
                if (topLive.isNotEmpty()) {
                    item { SectionHeader("Autres annonces du scan", "Sélection issue des résultats réellement récupérés") }
                    items(topLive, key = { "dash_live_${it.id}" }) { listing ->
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

        // 4. Compact Activity & Profit Summary (masked in Discreet Client Mode)
        item {
            SectionHeader(
                title = if (isDiscreetClientMode) "Catalogue Véhicules" else "Mon activité Achat-Revente",
                subtitle = when {
                    isDiscreetClientMode -> "Vue Client active : vos marges et prix d'achat sont masqués"
                    kpis.analyzedCount == 0 -> "Touchez « Suivre & Calculer » sur une offre pour suivre votre marge"
                    else -> "Suivi en temps réel de votre stock et bénéfices nets"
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
                            text = if (isDiscreetClientMode) "DOSSIERS EN COURS" else "BÉNÉFICE RÉALISÉ (VENTES CLÔTURÉES)",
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
                        MiniStat("Négo", kpis.negotiatingCount.toString(), SignalOrange)
                        MiniStat("Vendus", kpis.soldCount.toString(), BullishGreen)
                    }
                }
                if (!isDiscreetClientMode && kpis.estimatedPipelinePotential != 0.0) {
                    Text(
                        text = "Potentiel pipeline estimé : +${ProfitabilityEngine.formatEuroInt(kpis.estimatedPipelinePotential)} € — estimation, pas un bénéfice garanti",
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
            }
        }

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
                                text = "Achat ${ProfitabilityEngine.formatEuroInt(report.purchasePrice)} € • ROI ${String.format("%.1f %%", report.realistic.roiPercent)}",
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
                    subtitle = "Accès rapide au Radar anti-arnaque et au CRM"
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
                            Text("Radar", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { onOpenVehicleInCrm(vehicle.id) },
                            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("CRM", style = MaterialTheme.typography.labelMedium, color = SignalOrange)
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
            title = "Valeur professionnelle",
            subtitle = "Du sourcing à une décision d'achat documentée"
        )
        TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.42f)) {
            Text("Pourquoi un marchand l'utilise", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
            Text("Repérer sur plusieurs marchés • comparer les prix collectés • voir une cible et un plafond d'achat • préparer les questions de négociation • suivre le dossier dans le CRM.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text("Votre activité réelle dans l'app : ${kpis.analyzedCount} dossiers suivis • ${kpis.soldCount} ventes clôturées • ${kpis.negotiatingCount} en négociation", style = MaterialTheme.typography.labelSmall, color = MarketCyan)
            Text("Le tableau de bord ci-dessus reflète vos dossiers réels. Les estimations dépendent des annonces récupérées et ne garantissent ni une marge ni une vente.", style = MaterialTheme.typography.labelSmall, color = CautionAmber)
            Text("Vérifiez votre seuil de rentabilité", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text("Saisissez vos propres hypothèses. Le temps économisé est votre estimation, pas une mesure de l'application.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(subscription, { subscription = it }, label = { Text("Tarif €/mois") }, modifier = Modifier.weight(1f).testTag("pro_value_fee"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(deals, { deals = it }, label = { Text("Dossiers/mois") }, modifier = Modifier.weight(1f).testTag("pro_value_deals"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(hoursSaved, { hoursSaved = it }, label = { Text("h/dossier") }, modifier = Modifier.weight(1f).testTag("pro_value_hours"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(hourlyCost, { hourlyCost = it }, label = { Text("Coût €/h") }, modifier = Modifier.weight(1f).testTag("pro_value_hourly_cost"), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            if (estimate != null) {
                Text("Valeur temps estimée : ${ProfitabilityEngine.formatEuroInt(estimate.monthlyTimeValue)} €/mois • seuil atteint à ${estimate.dealsToBreakEven} dossiers/mois • solde indicatif après abonnement : ${ProfitabilityEngine.formatEuroInt(estimate.estimatedNetValue)} €", style = MaterialTheme.typography.labelMedium, color = if (estimate.estimatedNetValue >= 0) BullishGreen else CautionAmber, modifier = Modifier.testTag("pro_value_result"))
            } else {
                Text("Renseignez les quatre champs pour calculer votre seuil. Aucun tarif AutoFlip n'est présumé.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun HowItWorksTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(148.dp),
        color = TerminalCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.26f))
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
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
            Text("● Opportunités ${kpis.opportunitiesCount}", style = MaterialTheme.typography.labelSmall, color = MarketCyan)
            Text("● Négo ${kpis.negotiatingCount}", style = MaterialTheme.typography.labelSmall, color = SignalOrange)
            Text("● Risque ${kpis.riskyCount}", style = MaterialTheme.typography.labelSmall, color = AlertRed)
        }
    }
}
