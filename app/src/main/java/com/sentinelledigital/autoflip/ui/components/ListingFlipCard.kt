package com.sentinelledigital.autoflip.ui.components

import com.sentinelledigital.autoflip.ui.theme.AutoFlipSize
import com.sentinelledigital.autoflip.data.location.NearMeStore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.filled.Place
import com.sentinelledigital.autoflip.data.security.SafeLinks

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Text as AdvertText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceImageEnricher
import com.sentinelledigital.autoflip.domain.engine.BelgianRegion
import com.sentinelledigital.autoflip.domain.engine.ImportCostEstimator
import com.sentinelledigital.autoflip.domain.engine.ListingFreshness
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import com.sentinelledigital.autoflip.domain.engine.ListingSpecHighlighter
import com.sentinelledigital.autoflip.domain.engine.SpecTone
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import com.sentinelledigital.autoflip.domain.engine.VinDecoder
import com.sentinelledigital.autoflip.domain.engine.ListingScamGuard
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossier
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossierEngine
import com.sentinelledigital.autoflip.domain.engine.OpportunityGrade
import com.sentinelledigital.autoflip.domain.engine.OpportunityRadarEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AutoFlipRadius
import com.sentinelledigital.autoflip.ui.theme.BadgeTextStyle
import com.sentinelledigital.autoflip.ui.theme.Border
import com.sentinelledigital.autoflip.ui.theme.Danger
import com.sentinelledigital.autoflip.ui.theme.DangerMuted
import com.sentinelledigital.autoflip.ui.theme.MetaTextStyle
import com.sentinelledigital.autoflip.ui.theme.PriceTextStyle
import com.sentinelledigital.autoflip.domain.engine.DescriptionHighlights
import com.sentinelledigital.autoflip.domain.engine.SellerEmailExtractor
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.PrimaryMuted
import com.sentinelledigital.autoflip.ui.theme.Success
import com.sentinelledigital.autoflip.ui.theme.Surface
import com.sentinelledigital.autoflip.ui.theme.SurfaceElevated
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.TextTertiary
import com.sentinelledigital.autoflip.ui.theme.VehicleTitleTextStyle
import com.sentinelledigital.autoflip.ui.theme.Warning
import com.sentinelledigital.autoflip.ui.theme.WarningMuted
import kotlin.math.roundToInt

private fun euro(value: Double) = "${ProfitabilityEngine.formatEuroInt(value)} €"

/**
 * VehicleCard — listing as a two-sided card.
 * Front: photo (210dp), source badge + category tag, price, title, meta, simple verdict pill and actions.
 * Back: HD photo, description, provenance, risk signals, margin scenarios and seller contact.
 * Tapping the card flips it; content swaps at the half-turn.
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
    val haptic = LocalHapticFeedback.current
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "cardFlip"
    )
    val dossier = remember(listing, targetMarginPercent) { OpportunityDossierEngine.build(listing, targetMarginPercent) }
    val showBack = rotation > 90f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "cardPressScale"
    )
    val shape = RoundedCornerShape(AutoFlipRadius.card)
    val borderColor = when {
        listing.scamRiskLevel == "HIGH" -> Danger.copy(alpha = 0.38f)
        listing.commercialScore >= 70 -> Primary.copy(alpha = 0.32f)
        else -> Border
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .revealOnAppear()
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 11f * density
                scaleX = pressScale
                scaleY = pressScale
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(CardBrush)
                .border(1.dp, borderColor, shape)
                .clickable(interactionSource = interactionSource, indication = null) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    flipped = !flipped
                }
                .testTag("listing_card_${listing.id}")
        ) {
            if (!showBack) {
                ListingFront(
                    listing = listing,
                    dossier = dossier,
                    isSaving = isSaving,
                    onFollow = onFollow,
                    isDiscreetClientMode = isDiscreetClientMode,
                    targetMarginPercent = targetMarginPercent
                ) { flipped = true }
            } else {
                // Counter-rotate so the back reads the right way round.
                Column(modifier = Modifier.graphicsLayer { rotationY = 180f }) {
                    ListingBack(
                        listing = listing,
                        dossier = dossier,
                        isDiscreetClientMode = isDiscreetClientMode,
                        targetMarginPercent = targetMarginPercent,
                        onOpenDossier = { showOpportunityDossier = true }
                    ) { flipped = false }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListingFront(
    listing: LiveWebListing,
    dossier: OpportunityDossier,
    isSaving: Boolean,
    onFollow: (LiveWebListing) -> Unit,
    isDiscreetClientMode: Boolean,
    targetMarginPercent: Double,
    onFlip: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val opportunity = remember(listing, targetMarginPercent) {
        if (listing.askingPrice > 0.0) OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent) else null
    }
    val euroEstimate = remember(listing) { EuroNormEngine.infer(listing) }
    val category = remember(listing) {
        VehicleCategory.detectFromText("${listing.title} ${listing.model} ${listing.summary}")
    }

    // Photo — always the first thing the eye hits.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(AutoFlipSize.vehicleImageHeight)
            .background(SurfaceElevated)
    ) {
        ListingPhoto(listing, Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0x590A0C10),
                        0.35f to Color.Transparent,
                        0.65f to Color.Transparent,
                        1f to Color(0xB30A0C10)
                    )
                )
        )
        PlacePill(listing, Modifier.align(Alignment.BottomStart).padding(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Surface(
                color = Color(0xCC0A0C10),
                shape = RoundedCornerShape(AutoFlipRadius.pill),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .widthIn(max = 180.dp)
            ) {
                Text(
                    text = "${countryFlag(listing.originCountry)} ${listing.sourcePlatform.ifBlank { "Web" }}",
                    style = BadgeTextStyle,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            if (category != VehicleCategory.TOUTES) {
                Surface(
                    color = Color(0xCC0A0C10),
                    shape = RoundedCornerShape(AutoFlipRadius.pill),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .widthIn(max = 150.dp)
                ) {
                    Text(
                        text = category.label,
                        style = BadgeTextStyle,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    // Content — padding 16, price first, then title, meta and analysis.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (listing.askingPrice > 0.0) {
            Text(
                text = euro(listing.askingPrice),
                style = PriceTextStyle,
                color = if (!isDiscreetClientMode && RealDealEngine.isRealDeal(listing)) Success else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = "Prix sur l'annonce",
                style = VehicleTitleTextStyle,
                color = TextSecondary,
                maxLines = 1
            )
        }

        Text(
            text = listing.title,
            style = VehicleTitleTextStyle,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val specs = remember(listing, euroEstimate) { ListingSpecHighlighter.chips(listing, euroEstimate) }
        if (specs.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("spec_chips_${listing.id}")
            ) {
                specs.forEach { chip ->
                    val color = specToneColor(chip.tone)
                    SubtlePill(chip.text, color, if (color == TextPrimary) SurfaceElevated else color.copy(alpha = 0.14f))
                }
            }
        }

        val missingCore = listOf(
            listing.year <= 1990,
            ListingSpecHighlighter.mileageOf(listing) <= 0,
            listing.fuel.isBlank() || listing.fuel == "À vérifier"
        ).count { it }
        if (missingCore >= 2) {
            Text(
                text = "Données partielles — vérifie sur l'annonce",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
            )
        }

        if (!isDiscreetClientMode) {
            val nowMs = remember(listing.id) { System.currentTimeMillis() }
            val timePills = remember(listing, nowMs) { historyPills(listing, nowMs) }
            val realDeal = remember(listing) { RealDealEngine.isRealDeal(listing) }
            val hasBadges = opportunity != null || timePills.isNotEmpty() || realDeal ||
                listing.isFreshDrop || ListingScamGuard.isUnder1000Gem(listing) || networkLabel(listing) != null
            if (hasBadges) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .horizontalScroll(rememberScrollState())
                ) {
                    opportunity?.let {
                        val (color, container) = gradeColors(it.grade)
                        SubtlePill(
                            text = friendlyGrade(it.grade),
                            color = color,
                            container = container,
                            modifier = Modifier.testTag("opportunity_grade_${listing.id}")
                        )
                    }
                    if (listing.isFreshDrop) SubtlePill("Nouveau", Primary, PrimaryMuted)
                    if (realDeal) SubtlePill("Vraie bonne affaire", Success, Success.copy(alpha = 0.14f), Modifier.testTag("real_deal_${listing.id}"))
                    timePills.forEach { (text, isDrop) ->
                        if (isDrop) SubtlePill(text, Success, Success.copy(alpha = 0.14f), Modifier.testTag("price_drop_${listing.id}"))
                        else SubtlePill(text, TextSecondary, SurfaceElevated, Modifier.testTag("days_online_${listing.id}"))
                    }
                    if (ListingScamGuard.isUnder1000Gem(listing)) SubtlePill("Pépite < 1 000 €", Primary, PrimaryMuted)
                    networkLabel(listing)?.let { SubtlePill(it, TextSecondary, SurfaceElevated) }
                }
            }
            if (listing.askingPrice > 0) {
                PriceEstimatePanel(
                    // Never suggest to offer more than the seller asks.
                    target = (dossier.negotiationTarget ?: opportunity?.targetBuyPrice?.takeIf { it > 0.0 })
                        ?.coerceAtMost(listing.askingPrice),
                    maxBuy = dossier.maximumBuyPrice ?: opportunity?.maxRecommendedBuyPrice?.takeIf { it > 0.0 },
                    resale = dossier.profitability?.realistic?.resalePrice ?: opportunity?.estimatedMarketPrice?.takeIf { it > 0.0 },
                    comparableCount = listing.comparableCount,
                    isHeuristic = dossier.profitability == null,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("buying_power_${listing.id}")
                )
            }
        }

        SellerContactBar(
            listing = listing,
            message = dossier.editableMessage,
            modifier = Modifier.padding(top = 6.dp)
        )

        // Footer — discreet score pill + actions. Never louder than the vehicle itself.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onFollow(listing)
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(AutoFlipRadius.button),
                    color = Primary,
                    contentColor = com.sentinelledigital.autoflip.ui.theme.Background,
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("follow_live_${listing.id}")
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isDiscreetClientMode) "+ Garder" else "+ Suivre",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
                if (listing.listingUrl.startsWith("http")) {
                    AutoFlipIconButton(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        description = "Ouvrir l'annonce",
                        modifier = Modifier.testTag("open_live_${listing.id}"),
                        onClick = {
                            runCatching { SafeLinks.open(context, listing.listingUrl) }
                        }
                    )
                    AutoFlipIconButton(
                        icon = Icons.Filled.Share,
                        description = "Partager l'annonce",
                        modifier = Modifier.testTag("share_live_${listing.id}"),
                        onClick = {
                            val shareText = buildString {
                                append(listing.title)
                                if (listing.askingPrice > 0) append(" — ").append(euro(listing.askingPrice))
                                append("\n").append(listing.listingUrl)
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, tr("Partager l'annonce"))) }
                        }
                    )
                }
                AutoFlipIconButton(
                    icon = Icons.Filled.Autorenew,
                    description = "Voir la fiche complète",
                    modifier = Modifier.testTag("flip_listing_${listing.id}"),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFlip()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val haptic = LocalHapticFeedback.current
    val opportunity = remember(listing, targetMarginPercent) {
        if (listing.askingPrice > 0.0) OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent) else null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Same photo as the front, in high definition, right above the description.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(AutoFlipRadius.image))
                .background(SurfaceElevated)
        ) {
            ListingPhoto(listing, Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x400A0C10),
                            0.5f to Color.Transparent,
                            1f to Color(0xF20A0C10)
                        )
                    )
            )
            AutoFlipIconButton(
                icon = Icons.Filled.Autorenew,
                description = "Revenir au recto",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .testTag("flip_listing_${listing.id}"),
                tint = TextPrimary,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFlip()
                }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    listing.title,
                    style = VehicleTitleTextStyle,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (listing.askingPrice > 0.0) euro(listing.askingPrice) else "Prix sur l'annonce",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = Primary
                )
            }
        }

        BackSection("En bref") {
            val facts = buildList {
                if (listing.year in 1950..2035) add(listing.year.toString())
                ListingSpecHighlighter.mileageOf(listing).takeIf { it > 0 }?.let { add("${ProfitabilityEngine.formatEuroInt(it.toDouble())} km") }
                if (listing.fuel.isNotBlank() && listing.fuel != "À vérifier") add(listing.fuel)
                if (listing.gearbox.isNotBlank() && listing.gearbox != "À vérifier") add(listing.gearbox)
                if (listing.powerHp > 0) add("${listing.powerHp} ch")
                if (listing.location.isNotBlank()) add(listing.location)
            }
            val highlights = remember(listing.summary) { DescriptionHighlights.extract(listing.summary) }
            if (facts.isNotEmpty() || highlights.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    facts.forEach { SubtlePill(it, TextPrimary, Surface) }
                    highlights.forEach { h ->
                        SubtlePill(
                            text = if (h.positive) "✓ ${h.label}" else "⚠ ${h.label}",
                            color = if (h.positive) Success else Warning,
                            container = if (h.positive) Success.copy(alpha = 0.14f) else Warning.copy(alpha = 0.14f)
                        )
                    }
                }
            }
            val description = cleanDescription(listing.summary)
            var expanded by remember(listing.id) { mutableStateOf(false) }
            if (description.isBlank()) {
                Text(
                    "Pas de description ici. Ouvre l'annonce pour la lire en entier.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary
                )
            } else {
                AdvertText(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis
                )
                if (description.length > 160) {
                    Text(
                        if (expanded) "Réduire" else "Lire la suite",
                        style = MaterialTheme.typography.labelLarge,
                        color = Primary,
                        modifier = Modifier
                            .clickable { expanded = !expanded }
                            .padding(vertical = 4.dp)
                            .testTag("description_toggle_${listing.id}")
                    )
                }
            }
        }

        BackSection("D'où ça vient") {
            Text(
                text = buildString {
                    append(listing.sourcePlatform.ifBlank { "Source inconnue" })
                    val group = listing.groupName.ifBlank { SourceKind.groupNameFromUrl(listing.listingUrl) }
                    if (group.isNotBlank()) append(" • ").append(group)
                    append(" • ").append(ListingFreshness.freshnessLabel(listing))
                    if (listing.sourceCount > 1) append(" • vue sur ${listing.sourceCount} sites")
                },
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.testTag("provenance_${listing.id}")
            )
            if (listing.isPossiblyExpired) {
                Text("Plus vue au dernier scan : vérifie qu'elle est encore en ligne.", style = MaterialTheme.typography.labelMedium, color = Warning)
            }
        }

        HistorySection(listing)

        if (listing.scamRiskLevel == "HIGH" || listing.scamRiskLevel == "MODERATE" || listing.scamFlags.isNotEmpty()) {
            BackSection(if (listing.scamRiskLevel == "HIGH") "Attention, ça sent l'arnaque" else "Points à vérifier") {
                listing.scamFlags.take(4).forEach {
                    Text("• $it", style = MaterialTheme.typography.labelMedium, color = if (listing.scamRiskLevel == "HIGH") Danger else Warning)
                }
                if (listing.scamFlags.isEmpty()) {
                    Text("Demande le VIN et vois le véhicule avant tout paiement.", style = MaterialTheme.typography.labelMedium, color = Warning)
                }
            }
        }

        if (!isDiscreetClientMode) {
            BackSection("Bénéfice estimé") {
                if (listing.askingPrice > 0) {
                    PriceEstimatePanel(
                        // Never suggest to offer more than the seller asks.
                        target = (dossier.negotiationTarget ?: opportunity?.targetBuyPrice?.takeIf { it > 0.0 })
                            ?.coerceAtMost(listing.askingPrice),
                        maxBuy = dossier.maximumBuyPrice ?: opportunity?.maxRecommendedBuyPrice?.takeIf { it > 0.0 },
                        resale = dossier.profitability?.realistic?.resalePrice ?: opportunity?.estimatedMarketPrice?.takeIf { it > 0.0 },
                    comparableCount = listing.comparableCount,
                        isHeuristic = dossier.profitability == null
                    )
                }
                if (listing.belowMarketPercent != null && listing.comparableCount >= 3) {
                    Text(
                        "${listing.belowMarketPercent.toInt()} % sous le marché (sur ${listing.comparableCount} annonces similaires, prix courant ${euro(listing.marketMedianPrice ?: 0.0)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = Primary,
                        modifier = Modifier.testTag("below_market_${listing.id}")
                    )
                }
                val report = dossier.profitability
                if (report != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("strategy_strip_${listing.id}")
                    ) {
                        MarginTile("Prudent", report.pessimistic.netMargin, Modifier.weight(1f))
                        MarginTile("Réaliste", report.realistic.netMargin, Modifier.weight(1f))
                        MarginTile("Optimiste", report.optimistic.netMargin, Modifier.weight(1f))
                    }
                    if (report.unknownCategories.isNotEmpty()) {
                        Text("Pas encore compté : ${report.unknownCategories.take(2).joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = Warning)
                    }
                } else if (opportunity != null && opportunity.estimatedMarketPrice != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("strategy_strip_${listing.id}")
                    ) {
                        MarginTile("Bénéfice", opportunity.potentialNetMargin, Modifier.weight(1f))
                        MarginTile("Rentabilité", opportunity.potentialRoiPercent, Modifier.weight(1f), percent = true)
                        MarginTile("Prix max", opportunity.maxRecommendedBuyPrice, Modifier.weight(1f))
                    }
                } else {
                    Text(
                        "Bénéfice non calculé : il faut au moins 3 annonces similaires en ${listing.marketTargetCountry} pour estimer la revente. Lance une recherche plus large sur ce modèle.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                }
                ImportCostBlock(listing)
            }
        }

        VinSection(listing)

        BackSection("Contacter le vendeur") {
            if (listing.sellerName.isNotBlank() || listing.sellerPhone.isNotBlank()) {
                Text(
                    listOfNotNull(
                        listing.sellerName.takeIf { it.isNotBlank() },
                        listing.sellerPhone.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SellerContactBar(listing = listing, message = dossier.editableMessage)
        }

        TextButton(
            onClick = onOpenDossier,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("opportunity_dossier_${listing.id}")
        ) { Text("Voir la fiche complète • prix du marché & message au vendeur", color = Primary) }
    }
}

@Composable
private fun ListingPhoto(listing: LiveWebListing, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val photoUrl = remember(listing.imageUrl) { LiveMarketplaceImageEnricher.upgradeImageUrl(listing.imageUrl) }
    Box(modifier = modifier.background(SurfaceElevated)) {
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
                        CircularProgressIndicator(color = Primary.copy(alpha = 0.7f), modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                },
                error = { NoPhoto(listing) },
                modifier = Modifier.fillMaxSize()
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
    comparableCount: Int = 0,
    modifier: Modifier = Modifier
) {
    if (target == null && maxBuy == null && resale == null) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AutoFlipRadius.panel))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (resale == null) {
            // No similar adverts: only an opening offer, never an invented resale price.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PriceCell("Offre de départ", target, Primary, "pour négocier", Modifier.weight(1f))
                Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Revente", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(
                        "Pas assez d'annonces similaires pour l'estimer",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextTertiary
                    )
                }
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PriceCell("À proposer", target, Primary, "ton offre", Modifier.weight(1f))
            PriceCell("Prix max", maxBuy, TextPrimary, "conseillé", Modifier.weight(1f))
            PriceCell("Revente", resale, TextPrimary, "estimée", Modifier.weight(1f))
        }
        Text(
            text = if (comparableCount >= 3) {
                "D'après $comparableCount annonces similaires (prix affichés, pas des ventes). Pas un bénéfice garanti."
            } else if (isHeuristic) {
                "Prix indicatifs : à confirmer sur l'annonce."
            } else {
                "Estimations indicatives, pas un bénéfice garanti."
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
        )
    }
}

@Composable
private fun PriceCell(label: String, value: Double?, color: Color, caption: String, modifier: Modifier = Modifier) {
    val available = value != null && value > 0.0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.sp),
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (available) euro(value!!) else "—",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = if (available) color else TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(caption, style = MaterialTheme.typography.labelSmall, color = TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Call, SMS, WhatsApp and e-mail shortcuts, prefilled with a polite message in the seller's
 * language. Only the channels the advert really exposes are shown; otherwise the advert
 * itself is the way to reach the seller.
 */
@Composable
private fun SellerContactBar(listing: LiveWebListing, message: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val phone = listing.sellerPhone.trim()
    val email = remember(listing.sellerEmail, listing.summary) {
        listing.sellerEmail.ifBlank { SellerEmailExtractor.extract(listing.summary, listing.sourceDomain) }
    }
    val body = remember(listing.id, message) {
        buildString {
            append(message)
            if (listing.listingUrl.startsWith("http")) append("\n").append(listing.listingUrl)
        }
    }
    fun launch(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure {
            android.widget.Toast.makeText(context, tr("Aucune application pour ce contact."), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val actions = buildList {
        if (phone.isNotBlank()) {
            add(Triple("Appeler", Icons.Filled.Call) { launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}"))) })
            add(Triple("SMS", Icons.Filled.Sms) {
                launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone)}")).putExtra("sms_body", body))
            })
            add(Triple("WhatsApp", Icons.AutoMirrored.Filled.Chat) {
                val wa = buildWhatsAppUri(phone, listing.originCountry).buildUpon().appendQueryParameter("text", body).build()
                launch(Intent(Intent.ACTION_VIEW, wa))
            })
        }
        if (email.isNotBlank()) {
            add(Triple("E-mail", Icons.Filled.Email) {
                launch(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                        putExtra(Intent.EXTRA_SUBJECT, listing.title)
                        putExtra(Intent.EXTRA_TEXT, body)
                    }
                )
            })
        }
    }
    if (actions.isEmpty()) {
        if (!listing.listingUrl.startsWith("http")) return
        Surface(
            onClick = { SafeLinks.webUri(listing.listingUrl)?.let { launch(Intent(Intent.ACTION_VIEW, it)) } },
            color = SurfaceElevated,
            shape = RoundedCornerShape(AutoFlipRadius.button),
            modifier = modifier.fillMaxWidth().height(40.dp).testTag("contact_via_ad_${listing.id}")
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pas de numéro affiché : contacter via l'annonce", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
        }
        return
    }
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        actions.forEach { (label, icon, onClick) ->
            Surface(
                onClick = onClick,
                color = PrimaryMuted,
                shape = RoundedCornerShape(AutoFlipRadius.button),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("contact_${label.lowercase()}_${listing.id}")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(icon, contentDescription = tr(label), tint = Primary, modifier = Modifier.size(18.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Primary, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BackSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AutoFlipRadius.panel))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        content()
    }
}

@Composable
private fun MarginTile(label: String, value: Double, modifier: Modifier = Modifier, percent: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Surface)
            .border(1.dp, Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.sp),
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            if (percent) "${value.roundToInt()} %" else euro(value),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = if (value >= 0) Primary else Danger,
            maxLines = 1
        )
    }
}

@Composable
private fun NoPhoto(listing: LiveWebListing) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(36.dp))
            Text("Photos sur ${listing.sourcePlatform.ifBlank { "l'annonce" }}", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        }
    }
}

/** One colour per meaning: green good, amber check, red brake; fuel and gearbox get their own. */
internal fun specToneColor(tone: SpecTone): Color = when (tone) {
    SpecTone.GOOD -> Success
    SpecTone.CAUTION -> Warning
    SpecTone.BAD -> Danger
    // Plain facts (fuel, gearbox, power) stay neutral: only what helps to decide is coloured.
    else -> TextPrimary
}

/** Town of the advert, with the distance once "Près de moi" is set. */
@Composable
private fun PlacePill(listing: LiveWebListing, modifier: Modifier = Modifier) {
    if (listing.location.isBlank()) return
    val context = LocalContext.current
    val nearMe by remember { NearMeStore.observe(context) }.collectAsState()
    val distance by produceState<Int?>(null, listing.id, listing.location, nearMe) {
        value = nearMe?.let { withContext(Dispatchers.Default) { it.distanceKm(listing.location, listing.originCountry) } }
    }
    Surface(
        color = Color(0xCC0A0C10),
        shape = RoundedCornerShape(AutoFlipRadius.pill),
        modifier = modifier.widthIn(max = 260.dp).testTag("place_${listing.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = Primary, modifier = Modifier.size(13.dp))
            AdvertText(
                text = listing.location + distance?.let { " · ${it.coerceAtLeast(1)} km" }.orEmpty(),
                style = BadgeTextStyle,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SubtlePill(text: String, color: Color, container: Color, modifier: Modifier = Modifier) {
    Surface(color = container, shape = RoundedCornerShape(AutoFlipRadius.pill), modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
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
    OpportunityGrade.EXCELLENTE_OPPORTUNITE -> "Très bon plan"
    OpportunityGrade.OPPORTUNITE_INTERESSANTE -> "Bon plan"
    OpportunityGrade.A_NEGOCIER -> "À négocier"
    OpportunityGrade.RISQUE_ELEVE -> "À vérifier"
    OpportunityGrade.NON_RENTABLE -> "Pas rentable"
}

private fun gradeColors(grade: OpportunityGrade): Pair<Color, Color> = when (grade) {
    OpportunityGrade.EXCELLENTE_OPPORTUNITE -> Primary to PrimaryMuted
    OpportunityGrade.OPPORTUNITE_INTERESSANTE -> Primary to PrimaryMuted
    OpportunityGrade.A_NEGOCIER -> TextSecondary to SurfaceElevated
    OpportunityGrade.RISQUE_ELEVE -> Warning to WarningMuted
    OpportunityGrade.NON_RENTABLE -> TextSecondary to SurfaceElevated
}

/** Front pills: time online and price drop. Second value = true for a price drop. */
private fun historyPills(listing: LiveWebListing, nowMs: Long): List<Pair<String, Boolean>> = buildList {
    ListingHistoryEngine.daysOnline(listing, nowMs)?.let { days ->
        val known = ListingHistoryEngine.isPublishedDateKnown(listing, nowMs)
        val text = when {
            days <= 0 -> if (known) "En ligne aujourd'hui" else null
            known -> "En ligne depuis $days j"
            else -> "Vue depuis $days j"
        }
        text?.let { add(it to false) }
    }
    ListingHistoryEngine.totalDrop(listing)?.let { drop ->
        val since = listing.firstSeenAtMs.takeIf { it > 0 }?.let {
            java.text.SimpleDateFormat("dd/MM", java.util.Locale.FRANCE).format(java.util.Date(it))
        }
        add("↓ ${euro(drop)}${since?.let { " depuis le $it" }.orEmpty()}" to true)
    }
}

@Composable
private fun HistorySection(listing: LiveWebListing) {
    val nowMs = remember(listing.id) { System.currentTimeMillis() }
    val days = ListingHistoryEngine.daysOnline(listing, nowMs)
    val drop = ListingHistoryEngine.totalDrop(listing)
    val hint = ListingHistoryEngine.negotiationHint(listing, nowMs)
    val speed = ListingHistoryEngine.marketSpeedText(listing)
    if (days == null && drop == null && speed == null) return
    BackSection("Depuis quand et à quel prix") {
        if (days != null) {
            val known = ListingHistoryEngine.isPublishedDateKnown(listing, nowMs)
            Text(
                when {
                    known && days <= 0 -> "Publiée aujourd'hui."
                    known -> "En ligne depuis $days jour(s) d'après le site."
                    days <= 0 -> "Repérée aujourd'hui par l'app (date de publication inconnue)."
                    else -> "Repérée par l'app il y a $days jour(s) (date de publication inconnue, elle peut être plus ancienne)."
                },
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
        }
        if (drop != null) {
            val pct = drop / listing.initialAskingPrice * 100
            Text(
                "Prix baissé de ${euro(drop)} (${pct.roundToInt()} %) : ${euro(listing.initialAskingPrice)} → ${euro(listing.askingPrice)}",
                style = MaterialTheme.typography.labelLarge,
                color = Success,
                modifier = Modifier.testTag("price_history_${listing.id}")
            )
        } else if (listing.previousAskingPrice > 0 && listing.previousAskingPrice < listing.askingPrice) {
            Text("Prix remonté (avant : ${euro(listing.previousAskingPrice)}).", style = MaterialTheme.typography.labelMedium, color = Warning)
        }
        hint?.let {
            Text("💡 $it", style = MaterialTheme.typography.labelMedium, color = Primary, modifier = Modifier.testTag("negotiation_hint_${listing.id}"))
        }
        speed?.let {
            Text("⏱ $it", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.testTag("market_speed_${listing.id}"))
        }
    }
}

@Composable
private fun ImportCostBlock(listing: LiveWebListing) {
    val context = LocalContext.current
    val target = listing.marketTargetCountry.ifBlank { "BE" }
    if (listing.originCountry.equals(target, ignoreCase = true) || listing.askingPrice <= 0) return
    val estimate = remember(listing) {
        ImportCostEstimator.estimate(
            originCountry = listing.originCountry, targetCountry = target, askingPrice = listing.askingPrice,
            year = listing.year, mileageKm = listing.mileageKm,
            region = BelgianRegion.fromName(listing.marketTargetRegion)
        )
    }
    var expanded by remember(listing.id) { mutableStateOf(false) }
    Text(
        "Frais d'import estimés ${estimate.originCountry} → ${estimate.targetCountry} : ~${euro(estimate.total)}" +
            (if (estimate.unknowns.isNotEmpty()) " + ${estimate.unknowns.joinToString(", ")} à chiffrer" else "") +
            (if (expanded) "  ▲" else "  ▼"),
        style = MaterialTheme.typography.labelLarge,
        color = Warning,
        modifier = Modifier
            .clickable { expanded = !expanded }
            .padding(vertical = 2.dp)
            .testTag("import_cost_${listing.id}")
    )
    if (!expanded) return
    estimate.items.filter { it.counted }.forEach { item ->
        Text(
            "• ${item.label} : ${item.amount?.let(::euro) ?: "à chiffrer"}" + if (item.note.isNotBlank()) " (${item.note})" else "",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
    Text(estimate.vatNote, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    Text("Ces frais sont déjà déduits du bénéfice. Ce sont des ordres de grandeur : demande un devis transport.", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
    if (estimate.informational.isNotEmpty()) {
        Text("Pas compté dans ton bénéfice :", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        estimate.informational.forEach { item ->
            Text(
                "• ${item.label}${item.amount?.let { " ~${euro(it)}" }.orEmpty()} : ${item.note}",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
    val co2 = remember(listing.title, listing.summary) { ImportCostEstimator.extractCo2("${listing.title} ${listing.summary}") }
    if (estimate.items.any { it.officialUrl.isNotBlank() && it.officialUrl != ImportCostEstimator.BRUSSELS_TMC_URL }) {
        Text(
            if (co2 != null) "CO₂ indiqué dans l'annonce : $co2 g/km (à saisir dans le calculateur officiel)."
            else "CO₂ non indiqué dans l'annonce : demande-le au vendeur (certificat de conformité) avant de calculer la taxe.",
            style = MaterialTheme.typography.labelSmall,
            color = if (co2 != null) TextPrimary else TextTertiary,
            modifier = Modifier.testTag("co2_${listing.id}")
        )
    }
    estimate.items.filter { it.officialUrl.isNotBlank() }.distinctBy { it.officialUrl }.forEach { item ->
        Text(
            "Calculer « ${item.label} » sur le site officiel ↗",
            style = MaterialTheme.typography.labelLarge,
            color = Primary,
            modifier = Modifier
                .clickable { runCatching { SafeLinks.open(context, item.officialUrl) } }
                .padding(vertical = 4.dp)
                .testTag("official_calc_${listing.id}")
        )
    }
}

private const val CARVERTICAL_URL = "https://www.carvertical.com/fr"
private const val AUTODNA_URL = "https://www.autodna.com/"

@Composable
private fun VinSection(listing: LiveWebListing) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val found = remember(listing.summary, listing.title) { VinDecoder.extract("${listing.title} ${listing.summary}") }
    var typed by rememberSaveable(listing.id) { mutableStateOf("") }
    val vin = found ?: VinDecoder.normalize(typed).takeIf { it.length == 17 }
    val report = remember(vin, listing.brand, listing.year) { vin?.let { VinDecoder.check(it, listing.brand, listing.year) } }
    fun open(url: String) {
        vin?.let { clipboard.setText(AnnotatedString(it)) }
        android.widget.Toast.makeText(context, tr("VIN copié : colle-le sur le site"), android.widget.Toast.LENGTH_SHORT).show()
        runCatching { SafeLinks.open(context, url) }
    }
    BackSection("Vérifier le VIN") {
        if (found != null) {
            Text("VIN trouvé dans l'annonce : $found", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        } else {
            Text("Pas de VIN dans l'annonce : demande-le au vendeur (17 caractères, sur la carte grise).", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(17) },
                label = { Text("VIN du vendeur") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vin_input_${listing.id}")
            )
        }
        report?.let { r ->
            if (r.isValidFormat) {
                val facts = listOfNotNull(r.manufacturer, r.modelYear?.let { "année $it" })
                if (facts.isNotEmpty()) Text("Lu dans le VIN : ${facts.joinToString(", ")}", style = MaterialTheme.typography.labelMedium, color = Success)
            }
            r.warnings.forEach { Text("⚠ $it", style = MaterialTheme.typography.labelMedium, color = Danger) }
            r.notes.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = TextSecondary) }
        }
        if (vin != null && report?.isValidFormat == true) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    onClick = { open(CARVERTICAL_URL) },
                    color = PrimaryMuted,
                    shape = RoundedCornerShape(AutoFlipRadius.button),
                    modifier = Modifier.weight(1f).height(40.dp).testTag("vin_carvertical_${listing.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("carVertical", style = MaterialTheme.typography.labelLarge, color = Primary) }
                }
                Surface(
                    onClick = { open(AUTODNA_URL) },
                    color = PrimaryMuted,
                    shape = RoundedCornerShape(AutoFlipRadius.button),
                    modifier = Modifier.weight(1f).height(40.dp).testTag("vin_autodna_${listing.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("autoDNA", style = MaterialTheme.typography.labelLarge, color = Primary) }
                }
            }
            Text(
                "Chaque bouton copie le VIN : colle-le sur le site (rapport payant : km, accidents, vol). Belgique : exige le Car-Pass. France : rapport HistoVec gratuit à demander au vendeur.",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}
