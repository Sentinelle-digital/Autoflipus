package com.sentinelledigital.autoflip.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceImageEnricher
import com.sentinelledigital.autoflip.domain.engine.ListingFreshness
import com.sentinelledigital.autoflip.domain.engine.ListingScamGuard
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossier
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossierEngine
import com.sentinelledigital.autoflip.domain.engine.OpportunityGrade
import com.sentinelledigital.autoflip.domain.engine.OpportunityRadarEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.AlertRedContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.CautionAmberContainer
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.MojitoGreen
import com.sentinelledigital.autoflip.ui.theme.MojitoLime
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalElevated
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TerminalSurface
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlin.math.roundToInt

private fun euro(value: Double) = "${ProfitabilityEngine.formatEuroInt(value)} €"

/**
 * Listing as a two-sided card. Front: photo, price, key specs, verdict and quick actions.
 * Back: description, provenance, scam signals, margin scenarios and seller contact.
 * Tapping the card flips it in 3D on a spring; the content swaps at the half-turn.
 */
@Composable
fun LiveWebListingCard(
    listing: LiveWebListing,
    isSaving: Boolean,
    onFollow: (LiveWebListing) -> Unit,
    modifier: Modifier = Modifier,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false
) {
    var flipped by rememberSaveable(listing.id) { mutableStateOf(false) }
    var showOpportunityDossier by remember(listing.id) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "cardFlip"
    )
    val dossier = remember(listing, targetMarginPercent) { OpportunityDossierEngine.build(listing, targetMarginPercent) }
    val showBack = rotation > 90f
    // A subtle lift at mid-turn sells the depth, like a physical card.
    val lift = 1f - 0.05f * kotlin.math.sin(Math.toRadians(rotation.toDouble())).toFloat()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressTilt by animateFloatAsState(
        targetValue = if (pressed) 4.5f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "cardPressTilt"
    )
    val drift = rememberInfiniteTransition(label = "cardDrift")
    val floatPhase by drift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cardFloat"
    )
    val sheenPhase by drift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing), RepeatMode.Restart),
        label = "cardSheen"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .revealOnAppear()
            .graphicsLayer {
                rotationY = rotation
                rotationX = pressTilt + (floatPhase - 0.5f) * 1.8f
                cameraDistance = 11f * density
                translationY = (floatPhase - 0.5f) * 4.dp.toPx() - if (pressed) 2.dp.toPx() else 0f
                val pressScale = if (pressed) 0.985f else 1f
                scaleX = lift * pressScale
                scaleY = lift * pressScale
            }
    ) {
        TerminalCardContainer(
            modifier = Modifier
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null
                ) { flipped = !flipped }
                .testTag("listing_card_${listing.id}"),
            borderColor = when {
                listing.scamRiskLevel == "HIGH" -> AlertRed.copy(alpha = 0.55f)
                listing.commercialScore >= 70 -> MojitoGreen.copy(alpha = 0.45f)
                else -> TerminalBorder
            },
            sheenPhase = sheenPhase
        ) {
            if (!showBack) {
                ListingFront(listing, dossier, isSaving, onFollow, isDiscreetClientMode, targetMarginPercent, drift = floatPhase) { flipped = true }
            } else {
                // Counter-rotate so the back reads the right way round.
                Column(
                    modifier = Modifier.graphicsLayer { rotationY = 180f },
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ListingBack(listing, dossier, isDiscreetClientMode, targetMarginPercent, onOpenDossier = { showOpportunityDossier = true }) { flipped = false }
                }
            }
        }
    }

    if (showOpportunityDossier) {
        OpportunityDossierDialog(
            dossier = dossier,
            onDismiss = { showOpportunityDossier = false },
            onAddToCrm = { onFollow(listing); showOpportunityDossier = false }
        )
    }
}

@Composable
private fun ColumnScope.ListingFront(
    listing: LiveWebListing,
    dossier: OpportunityDossier,
    isSaving: Boolean,
    onFollow: (LiveWebListing) -> Unit,
    isDiscreetClientMode: Boolean,
    targetMarginPercent: Double,
    drift: Float = 0.5f,
    onFlip: () -> Unit
) {
    val context = LocalContext.current
    val opportunity = remember(listing, targetMarginPercent) {
        if (listing.askingPrice > 0.0) OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent) else null
    }
    val euroEstimate = remember(listing) { EuroNormEngine.infer(listing) }
    val category = remember(listing) {
        VehicleCategory.detectFromText("${listing.title} ${listing.model} ${listing.summary}")
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(TerminalElevated)
    ) {
        ListingPhoto(listing, Modifier.fillMaxSize(), drift = drift)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to TerminalObsidian.copy(alpha = 0.58f),
                    0.42f to Color.Transparent,
                    0.7f to TerminalObsidian.copy(alpha = 0.72f),
                    1f to TerminalObsidian.copy(alpha = 0.97f)
                )
            )
        )
        // Glass edge around the photo for more depth.
        Box(
            Modifier.matchParentSize().border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.32f), Color.Transparent, Color.Black.copy(alpha = 0.24f))),
                RoundedCornerShape(18.dp)
            )
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp).horizontalScroll(rememberScrollState())
        ) {
            if (category != VehicleCategory.TOUTES) GlassPill(category.label, MojitoLime)
            GlassPill(listing.sourcePlatform.ifBlank { "Web" }, TextPrimary)
            GlassPill(SourcingMarkets.labelFor(listing.originCountry), MarketCyan)
            networkLabel(listing)?.let { GlassPill(it, MarketCyan) }
            if (listing.isFreshDrop) GlassPill("Nouveau", MojitoGreen)
            if (ListingScamGuard.isUnder1000Gem(listing)) GlassPill("Pépite < 1 000 €", MojitoLime)
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = if (listing.askingPrice > 0.0) euro(listing.askingPrice) else "Prix sur l'annonce",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = if (listing.askingPrice > 0.0) MojitoGreen else CautionAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listing.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    val specs = buildList {
        if (listing.year > 1990) add(listing.year.toString())
        if (listing.mileageKm > 0) add("${ProfitabilityEngine.formatEuroInt(listing.mileageKm.toDouble())} km")
        if (listing.fuel.isNotBlank() && listing.fuel != "À vérifier") add(listing.fuel)
        if (listing.gearbox.isNotBlank() && listing.gearbox != "À vérifier") add(listing.gearbox)
        if (euroEstimate.norm != EuroNorm.INCONNUE) add(EuroNormEngine.label(euroEstimate))
    }
    if (specs.isNotEmpty()) {
        Text(specs.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val missingCore = listOf(listing.year <= 1990, listing.mileageKm <= 0, listing.fuel.isBlank() || listing.fuel == "À vérifier").count { it }
    if (missingCore >= 2) {
        Text("Données partielles — vérifie sur l'annonce", style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }

    if (!isDiscreetClientMode) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            opportunity?.let {
                val (color, container) = gradeColors(it.grade)
                AccentPill(friendlyGrade(it.grade), color, container, Modifier.testTag("opportunity_grade_${listing.id}"))
            }
            if (listing.scamRiskLevel == "HIGH" || listing.scamRiskLevel == "MODERATE") {
                AccentPill(
                    if (listing.scamRiskLevel == "HIGH") "Risque élevé" else "Vigilance",
                    if (listing.scamRiskLevel == "HIGH") AlertRed else CautionAmber,
                    if (listing.scamRiskLevel == "HIGH") AlertRedContainer else CautionAmberContainer,
                    Modifier.testTag("scam_badge_${listing.id}")
                )
            }
            if (listing.commercialScore > 0) {
                AccentPill("Score ${listing.commercialScore}", MarketCyan, MarketCyanContainer, Modifier.testTag("commercial_score_${listing.id}"))
            }
        }
        if (listing.askingPrice > 0) {
            PriceEstimatePanel(
                target = dossier.negotiationTarget ?: opportunity?.targetBuyPrice?.takeIf { it > 0.0 },
                maxBuy = dossier.maximumBuyPrice ?: opportunity?.maxRecommendedBuyPrice?.takeIf { it > 0.0 },
                resale = dossier.profitability?.realistic?.resalePrice ?: opportunity?.estimatedMarketPrice?.takeIf { it > 0.0 },
                isHeuristic = dossier.profitability == null,
                modifier = Modifier.testTag("buying_power_${listing.id}")
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = { onFollow(listing) },
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(containerColor = MojitoGreen, contentColor = TerminalObsidian),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("follow_live_${listing.id}")
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (isDiscreetClientMode) "Garder" else "Suivre", fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        if (listing.sellerPhone.isNotBlank()) {
            GlassIconButton(Icons.AutoMirrored.Filled.Chat, "Écrire sur WhatsApp", MojitoGreen, Modifier.testTag("wa_live_${listing.id}")) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, buildWhatsAppUri(listing.sellerPhone, listing.originCountry))) }
            }
        }
        if (listing.listingUrl.startsWith("http")) {
            GlassIconButton(Icons.AutoMirrored.Filled.OpenInNew, "Ouvrir l'annonce", MarketCyan, Modifier.testTag("open_live_${listing.id}")) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(listing.listingUrl))) }
            }
        }
        GlassIconButton(Icons.Filled.Autorenew, "Retourner la carte", TextPrimary, Modifier.testTag("flip_listing_${listing.id}"), onFlip)
    }
}

@Composable
private fun ColumnScope.ListingBack(
    listing: LiveWebListing,
    dossier: OpportunityDossier,
    isDiscreetClientMode: Boolean,
    targetMarginPercent: Double,
    onOpenDossier: () -> Unit,
    onFlip: () -> Unit
) {
    val context = LocalContext.current
    val opportunity = remember(listing, targetMarginPercent) {
        if (listing.askingPrice > 0.0) OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent) else null
    }
    // Same photo as the front, in high definition, right above the description.
    Box(
        modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)).background(TerminalElevated)
    ) {
        ListingPhoto(listing, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to TerminalObsidian.copy(alpha = 0.25f),
                    0.5f to Color.Transparent,
                    1f to TerminalObsidian.copy(alpha = 0.96f)
                )
            )
        )
        GlassIconButton(
            Icons.Filled.Autorenew,
            "Revenir au recto",
            TextPrimary,
            Modifier.align(Alignment.TopEnd).padding(8.dp).testTag("flip_listing_${listing.id}"),
            onFlip
        )
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                listing.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (listing.askingPrice > 0.0) euro(listing.askingPrice) else "Prix sur l'annonce",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = MojitoGreen
            )
        }
    }

    BackSection("Description") {
        Text(
            text = cleanDescription(listing.summary).ifBlank { "Aucune description récupérée. Ouvre l'annonce pour la lire en entier." },
            style = MaterialTheme.typography.bodyMedium,
            color = if (listing.summary.isBlank()) TextMuted else TextPrimary,
            maxLines = 10,
            overflow = TextOverflow.Ellipsis
        )
        val details = buildList {
            if (listing.powerHp > 0) add("${listing.powerHp} ch")
            if (listing.location.isNotBlank()) add(listing.location)
        }
        if (details.isNotEmpty()) Text(details.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
    }

    BackSection("D'où ça vient") {
        Text(
            text = buildString {
                append(listing.sourcePlatform.ifBlank { "Source inconnue" })
                val group = listing.groupName.ifBlank { SourceKind.groupNameFromUrl(listing.listingUrl) }
                if (group.isNotBlank()) append(" · ").append(group)
                append(" · ").append(ListingFreshness.freshnessLabel(listing))
                append(" · fiabilité ").append(listing.confidenceScore).append("/100")
                if (listing.sourceCount > 1) append(" · vue sur ${listing.sourceCount} sites")
            },
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            modifier = Modifier.testTag("provenance_${listing.id}")
        )
        if (listing.isPossiblyExpired) {
            Text("Plus vue au dernier scan : vérifie qu'elle est encore en ligne.", style = MaterialTheme.typography.labelMedium, color = CautionAmber)
        }
    }

    if (listing.scamRiskLevel == "HIGH" || listing.scamRiskLevel == "MODERATE" || listing.scamFlags.isNotEmpty()) {
        BackSection(if (listing.scamRiskLevel == "HIGH") "⚠ Attention, ça sent l'arnaque" else "Points à vérifier") {
            listing.scamFlags.take(4).forEach {
                Text("• $it", style = MaterialTheme.typography.labelMedium, color = if (listing.scamRiskLevel == "HIGH") AlertRed else CautionAmber)
            }
            if (listing.scamFlags.isEmpty()) Text("Demande le VIN et vois le véhicule avant tout paiement.", style = MaterialTheme.typography.labelMedium, color = CautionAmber)
        }
    }

    if (!isDiscreetClientMode) {
        BackSection("Ton calcul") {
            if (listing.askingPrice > 0) {
                PriceEstimatePanel(
                    target = dossier.negotiationTarget ?: opportunity?.targetBuyPrice?.takeIf { it > 0.0 },
                    maxBuy = dossier.maximumBuyPrice ?: opportunity?.maxRecommendedBuyPrice?.takeIf { it > 0.0 },
                    resale = dossier.profitability?.realistic?.resalePrice ?: opportunity?.estimatedMarketPrice?.takeIf { it > 0.0 },
                    isHeuristic = dossier.profitability == null
                )
            }
            if (listing.belowMarketPercent != null && listing.comparableCount >= 3) {
                Text(
                    "${listing.belowMarketPercent.toInt()} % sous le marché (${listing.comparableCount} annonces comparées, médiane ${euro(listing.marketMedianPrice ?: 0.0)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MojitoGreen,
                    modifier = Modifier.testTag("below_market_${listing.id}")
                )
            }
            val report = dossier.profitability
            if (report != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("strategy_strip_${listing.id}")) {
                    MarginTile("Prudent", report.pessimistic.netMargin, Modifier.weight(1f))
                    MarginTile("Réaliste", report.realistic.netMargin, Modifier.weight(1f))
                    MarginTile("Au top", report.optimistic.netMargin, Modifier.weight(1f))
                }
                if (report.unknownCategories.isNotEmpty()) {
                    Text("Pas encore compté : ${report.unknownCategories.take(2).joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = CautionAmber)
                }
                Text("Estimations sur les prix affichés, pas un bénéfice garanti.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            } else if (opportunity != null && opportunity.estimatedMarketPrice != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("strategy_strip_${listing.id}")) {
                    MarginTile("Marge estimée", opportunity.potentialNetMargin, Modifier.weight(1f))
                    MarginTile("ROI estimé", opportunity.potentialRoiPercent, Modifier.weight(1f), percent = true)
                    MarginTile("Prix max", opportunity.maxRecommendedBuyPrice, Modifier.weight(1f))
                }
                Text("Estimation par formule (peu de comparables) : à confirmer avant toute offre. Pas un bénéfice garanti.", style = MaterialTheme.typography.labelSmall, color = CautionAmber)
            } else {
                Text("Marge non calculée (données insuffisantes)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            listing.commercialReasons.take(2).forEach {
                Text("• $it", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
        }
    }

    if (listing.sellerPhone.isNotBlank() || listing.sellerName.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Call, contentDescription = null, tint = MojitoGreen, modifier = Modifier.size(16.dp))
            Text(
                listOfNotNull(listing.sellerName.takeIf { it.isNotBlank() }, listing.sellerPhone.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (listing.sellerPhone.isNotBlank()) {
                GlassIconButton(Icons.Filled.Call, "Appeler le vendeur", MojitoGreen, Modifier.testTag("call_live_${listing.id}")) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${listing.sellerPhone}"))) }
                }
            }
        }
    }

    TextButton(
        onClick = onOpenDossier,
        modifier = Modifier.fillMaxWidth().testTag("opportunity_dossier_${listing.id}")
    ) { Text("Ouvrir la fiche complète · comparables & message au vendeur", color = MojitoGreen) }
}

@Composable
private fun ListingPhoto(listing: LiveWebListing, modifier: Modifier = Modifier, drift: Float = 0.5f) {
    val context = LocalContext.current
    val photoUrl = remember(listing.imageUrl) { LiveMarketplaceImageEnricher.upgradeImageUrl(listing.imageUrl) }
    Box(modifier = modifier.background(TerminalElevated)) {
        if (photoUrl.startsWith("http")) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(photoUrl)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .crossfade(true)
                    .build(),
                contentDescription = listing.title,
                contentScale = ContentScale.Crop,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MojitoGreen, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                },
                error = { NoPhoto(listing) },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val zoom = 1.04f + (drift - 0.5f) * 0.04f
                    scaleX = zoom
                    scaleY = zoom
                    translationX = (drift - 0.5f) * 6.dp.toPx()
                }
            )
        } else {
            NoPhoto(listing)
        }
    }
}

@Composable
private fun PriceEstimatePanel(
    target: Double?,
    maxBuy: Double?,
    resale: Double?,
    isHeuristic: Boolean,
    modifier: Modifier = Modifier
) {
    if (target == null && maxBuy == null && resale == null) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .border(1.dp, TerminalBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PriceCell("Prix négociant", target, MojitoGreen, "offre cible", Modifier.weight(1f))
            PriceCell("Prix de rachat", maxBuy, MarketCyan, "plafond max", Modifier.weight(1f))
            PriceCell("Revente", resale, TextPrimary, "estimée", Modifier.weight(1f))
        }
        Text(
            text = if (isHeuristic) "Estimations indicatives : peu de comparables, à confirmer sur l'annonce." else "Calculé sur les prix affichés des comparables : pas un bénéfice garanti.",
            style = MaterialTheme.typography.labelSmall,
            color = if (isHeuristic) CautionAmber else TextMuted
        )
    }
}

@Composable
private fun PriceCell(label: String, value: Double?, color: Color, caption: String, modifier: Modifier = Modifier) {
    val available = value != null && value > 0.0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = if (available) euro(value!!) else "—",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = if (available) color else TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(caption, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BackSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .border(1.dp, TerminalBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun MarginTile(label: String, value: Double, modifier: Modifier = Modifier, percent: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TerminalElevated)
            .border(1.dp, TerminalBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (percent) "${value.roundToInt()} %" else euro(value),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = if (value >= 0) MojitoGreen else AlertRed,
            maxLines = 1
        )
    }
}

@Composable
private fun NoPhoto(listing: LiveWebListing) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = TextMuted, modifier = Modifier.size(36.dp))
            Text("Photos sur ${listing.sourcePlatform.ifBlank { "l'annonce" }}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

@Composable
private fun GlassPill(text: String, color: Color) {
    Surface(color = TerminalObsidian.copy(alpha = 0.55f), shape = RoundedCornerShape(50)) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AccentPill(text: String, color: Color, container: Color, modifier: Modifier = Modifier) {
    Surface(color = container, shape = RoundedCornerShape(50), modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun GlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.White.copy(alpha = 0.08f), contentColor = tint),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(19.dp))
    }
}

fun cleanDescription(raw: String): String = com.sentinelledigital.autoflip.domain.engine.ListingTextCleaner.clean(raw, maxChars = 500)

private fun networkLabel(listing: LiveWebListing): String? = when (SourceKind.fromListing(listing)) {
    SourceKind.FACEBOOK_GROUPE -> "Groupe FB"
    SourceKind.FACEBOOK_MARKETPLACE -> "FB Marketplace"
    SourceKind.WHATSAPP -> "WhatsApp"
    SourceKind.TELEGRAM -> "Telegram"
    else -> null
}

private fun friendlyGrade(grade: OpportunityGrade): String = when (grade) {
    OpportunityGrade.EXCELLENTE_OPPORTUNITE -> "Grosse affaire"
    OpportunityGrade.OPPORTUNITE_INTERESSANTE -> "Bon plan"
    OpportunityGrade.A_NEGOCIER -> "À négocier"
    OpportunityGrade.RISQUE_ELEVE -> "Risqué"
    OpportunityGrade.NON_RENTABLE -> "Pas rentable"
}

private fun gradeColors(grade: OpportunityGrade): Pair<Color, Color> = when (grade) {
    OpportunityGrade.EXCELLENTE_OPPORTUNITE -> MojitoGreen to BullishGreenContainer
    OpportunityGrade.OPPORTUNITE_INTERESSANTE -> MarketCyan to MarketCyanContainer
    OpportunityGrade.A_NEGOCIER -> MojitoLime to SignalOrangeContainer
    OpportunityGrade.RISQUE_ELEVE -> AlertRed to AlertRedContainer
    OpportunityGrade.NON_RENTABLE -> TextSecondary to TerminalElevated
}
