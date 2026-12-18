package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.domain.engine.ListingFreshness
import com.example.domain.engine.OpportunityDossier
import com.example.domain.engine.OpportunityDossierEngine
import com.example.domain.engine.ListingScamGuard
import com.example.domain.engine.OpportunityGrade
import com.example.domain.engine.OpportunityRadarEngine
import com.example.domain.engine.ProfitabilityEngine
import com.example.domain.marketplace.EuroNorm
import com.example.domain.marketplace.EuroNormEngine
import com.example.domain.marketplace.SourceKind
import com.example.domain.marketplace.SourcingMarkets
import com.example.domain.model.CrmStatus
import com.example.domain.model.LiveWebListing
import com.example.domain.model.RiskLevel
import com.example.domain.model.Vehicle
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlertRedContainer
import com.example.ui.theme.BullishGreen
import com.example.ui.theme.BullishGreenContainer
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CautionAmberContainer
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

@Composable
fun TerminalCardContainer(
    modifier: Modifier = Modifier,
    borderColor: Color = TerminalBorder,
    containerColor: Color = TerminalCard,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = SignalOrange,
            shape = RoundedCornerShape(3.dp),
            modifier = Modifier.padding(top = 2.dp).width(3.dp).height(24.dp)
        ) {}
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    textColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.24f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun RiskBadge(score: Int, riskLevel: RiskLevel) {
    val (fg, bg) = when (riskLevel) {
        RiskLevel.LOW -> BullishGreen to BullishGreenContainer
        RiskLevel.MODERATE -> CautionAmber to CautionAmberContainer
        RiskLevel.HIGH -> AlertRed to AlertRedContainer
    }
    StatusPill(text = "$score/100 • ${riskLevel.label}", textColor = fg, containerColor = bg)
}

@Composable
fun CrmStatusBadge(status: CrmStatus) {
    val (fg, bg) = when (status) {
        CrmStatus.SOLD -> BullishGreen to BullishGreenContainer
        CrmStatus.NEGOTIATING, CrmStatus.FOR_SALE -> SignalOrange to SignalOrangeContainer
        CrmStatus.PURCHASED, CrmStatus.IN_PREP -> MarketCyan to MarketCyanContainer
        CrmStatus.ABANDONED -> AlertRed to AlertRedContainer
        CrmStatus.TO_CONTACT, CrmStatus.VISIT_PLANNED -> TextSecondary to TerminalElevated
    }
    StatusPill(text = status.label, textColor = fg, containerColor = bg)
}

@Composable
fun VehicleSelectorBar(
    vehicles: List<Vehicle>,
    selectedVehicleId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (vehicles.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        vehicles.forEach { vehicle ->
            val selected = vehicle.id == selectedVehicleId
            FilterChip(
                selected = selected,
                onClick = { onSelect(vehicle.id) },
                label = {
                    Text(
                        text = "${vehicle.brand} ${vehicle.model} • ${ProfitabilityEngine.formatEuroInt(vehicle.askingPrice)} €",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SignalOrange,
                    selectedLabelColor = TerminalObsidian,
                    selectedLeadingIconColor = TerminalObsidian,
                    containerColor = TerminalCard,
                    labelColor = TextPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = TerminalBorder,
                    selectedBorderColor = SignalOrange
                ),
                modifier = Modifier.testTag("vehicle_chip_${vehicle.id}")
            )
        }
    }
}

@Composable
fun EmptyTerminalState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    TerminalCardContainer(borderColor = TerminalBorder) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = SignalOrangeContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = SignalOrange,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            if (actionLabel != null && onAction != null) {
                androidx.compose.material3.Button(
                    onClick = onAction,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = SignalOrange,
                        contentColor = TerminalObsidian
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun MonoPriceText(
    amount: Double,
    suffix: String = " €",
    color: Color = TextPrimary,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium
) {
    Text(
        text = "${ProfitabilityEngine.formatEuroInt(amount)}$suffix",
        style = style.merge(TerminalMonoNumberStyle),
        color = color
    )
}

@Composable
fun VehicleThumbnail(
    imageUrl: String,
    contentDescription: String,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    if (!imageUrl.startsWith("http")) return
    val context = LocalContext.current
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(context)
            .data(imageUrl)
            .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .crossfade(true)
            .build(),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TerminalElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
            }
        },
        error = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TerminalElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
            }
        },
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
    )
}

@Composable
fun LiveWebListingCard(
    listing: LiveWebListing,
    isSaving: Boolean,
    onFollow: (LiveWebListing) -> Unit,
    modifier: Modifier = Modifier,
    targetMarginPercent: Double = 15.0,
    isDiscreetClientMode: Boolean = false
) {
    val context = LocalContext.current
    var showOpportunityDossier by remember(listing.id) { mutableStateOf(false) }
    val hasPhotoUrl = listing.imageUrl.startsWith("http")
    val opportunity = if (listing.askingPrice > 0.0) {
        OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent)
    } else {
        null
    }
    val dossier = remember(listing, targetMarginPercent) { OpportunityDossierEngine.build(listing, targetMarginPercent) }
    val euroEstimate = EuroNormEngine.infer(listing)
    val sourceKind = SourceKind.fromListing(listing)
    val networkBadge = when (sourceKind) {
        SourceKind.FACEBOOK_GROUPE -> "Groupe FB"
        SourceKind.FACEBOOK_MARKETPLACE -> "FB Marketplace"
        SourceKind.WHATSAPP -> "WhatsApp"
        SourceKind.TELEGRAM -> "Telegram"
        else -> null
    }
    TerminalCardContainer(
        modifier = modifier,
        borderColor = if (listing.isCommercialOrUtility) MarketCyan.copy(alpha = 0.45f) else TerminalBorder
    ) {
        if (hasPhotoUrl) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalElevated)
            ) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(listing.imageUrl)
                        .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        .crossfade(true)
                        .build(),
                    contentDescription = listing.title,
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(TerminalElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = SignalOrange,
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(TerminalElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DirectionsCar,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "Voir la galerie sur ${listing.sourcePlatform.ifBlank { "l'annonce" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Subtle bottom & top scrim so badges stay crisp over bright photos
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    TerminalObsidian.copy(alpha = 0.55f),
                                    Color.Transparent,
                                    TerminalObsidian.copy(alpha = 0.78f)
                                )
                            )
                        )
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    StatusPill(
                        text = listing.sourcePlatform.ifBlank { "Web Auto" },
                        textColor = SignalOrange,
                        containerColor = TerminalObsidian.copy(alpha = 0.88f)
                    )
                    StatusPill(
                        text = SourcingMarkets.labelFor(listing.originCountry),
                        textColor = MarketCyan,
                        containerColor = TerminalObsidian.copy(alpha = 0.88f)
                    )
                    networkBadge?.let { badge ->
                        StatusPill(
                            text = badge,
                            textColor = MarketCyan,
                            containerColor = TerminalObsidian.copy(alpha = 0.88f)
                        )
                    }
                    if (ListingScamGuard.isUnder1000Gem(listing)) {
                        StatusPill(
                            text = "Pépite < 1 000 €",
                            textColor = BullishGreen,
                            containerColor = TerminalObsidian.copy(alpha = 0.88f)
                        )
                    }
                    if (listing.isFreshDrop) {
                        StatusPill(
                            text = "NOUVEAU",
                            textColor = BullishGreen,
                            containerColor = TerminalObsidian.copy(alpha = 0.92f)
                        )
                    } else if (listing.isCommercialOrUtility) {
                        StatusPill(
                            text = "Utilitaire / Pro",
                            textColor = BullishGreen,
                            containerColor = TerminalObsidian.copy(alpha = 0.88f)
                        )
                    }
                }

                Surface(
                    color = TerminalObsidian.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (listing.askingPrice > 0.0) BullishGreen.copy(alpha = 0.6f) else CautionAmber.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (listing.askingPrice > 0.0) "${ProfitabilityEngine.formatEuroInt(listing.askingPrice)} €" else "Voir prix",
                        style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                        color = if (listing.askingPrice > 0.0) BullishGreen else CautionAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        } else {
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
                    StatusPill(
                        text = listing.sourcePlatform.ifBlank { "Web Auto" },
                        textColor = SignalOrange,
                        containerColor = SignalOrangeContainer
                    )
                    StatusPill(
                        text = SourcingMarkets.labelFor(listing.originCountry),
                        textColor = MarketCyan,
                        containerColor = MarketCyanContainer
                    )
                    networkBadge?.let { badge ->
                        StatusPill(
                            text = badge,
                            textColor = MarketCyan,
                            containerColor = MarketCyanContainer
                        )
                    }
                    if (ListingScamGuard.isUnder1000Gem(listing)) {
                        StatusPill(
                            text = "Pépite < 1 000 €",
                            textColor = BullishGreen,
                            containerColor = BullishGreenContainer
                        )
                    }
                    if (listing.isFreshDrop) {
                        StatusPill(
                            text = "NOUVEAU",
                            textColor = BullishGreen,
                            containerColor = BullishGreenContainer
                        )
                    } else if (listing.isCommercialOrUtility) {
                        StatusPill(
                            text = "Utilitaire / Pro",
                            textColor = BullishGreen,
                            containerColor = BullishGreenContainer
                        )
                    }
                }
                if (listing.askingPrice > 0.0) {
                    Text(
                        text = "${ProfitabilityEngine.formatEuroInt(listing.askingPrice)} €",
                        style = MaterialTheme.typography.titleMedium.merge(TerminalMonoNumberStyle),
                        color = BullishGreen
                    )
                } else {
                    Text(
                        text = "Voir prix",
                        style = MaterialTheme.typography.labelMedium,
                        color = CautionAmber
                    )
                }
            }
        }

        Text(
            text = listing.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val specsLine = buildList {
            if (listing.year > 1990) add(listing.year.toString())
            if (listing.mileageKm > 0) add("${ProfitabilityEngine.formatEuroInt(listing.mileageKm.toDouble())} km")
            if (listing.fuel.isNotBlank() && listing.fuel != "À vérifier") add(listing.fuel)
            if (listing.gearbox.isNotBlank() && listing.gearbox != "À vérifier") add(listing.gearbox)
            if (listing.powerHp > 0) add("${listing.powerHp} ch")
            if (euroEstimate.norm != EuroNorm.INCONNUE) add(EuroNormEngine.label(euroEstimate))
            if (listing.location.isNotBlank()) add(listing.location)
        }.joinToString(" • ")

        if (specsLine.isNotBlank()) {
            Text(
                text = specsLine,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (listing.summary.isNotBlank()) {
            Text(
                text = listing.summary,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary.copy(alpha = 0.85f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Provenance, freshness and data confidence (never claim "verified").
        Text(
            text = buildString {
                append(listing.sourcePlatform.ifBlank { "Source inconnue" })
                val groupLabel = listing.groupName.ifBlank { SourceKind.groupNameFromUrl(listing.listingUrl) }
                if (groupLabel.isNotBlank()) append(" • ").append(groupLabel)
                append(" • ").append(ListingFreshness.freshnessLabel(listing))
                append(" • Confiance ").append(listing.confidenceScore).append("/100 (")
                append(listing.confidenceEnum.label).append(")")
                if (listing.sourceCount > 1) append(" • +${listing.sourceCount - 1} autre(s) source(s)")
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("provenance_${listing.id}")
        )
        if (listing.isPossiblyExpired) {
            Text(
                text = "Absente du dernier scan : vérifier que l'annonce est toujours en ligne",
                style = MaterialTheme.typography.labelSmall,
                color = CautionAmber
            )
        }
        if (listing.scamRiskLevel == "HIGH" || listing.scamRiskLevel == "MODERATE") {
            StatusPill(
                text = if (listing.scamRiskLevel == "HIGH") "⚠ Risque d'arnaque élevé" else "⚠ Vigilance arnaque",
                textColor = if (listing.scamRiskLevel == "HIGH") AlertRed else CautionAmber,
                containerColor = if (listing.scamRiskLevel == "HIGH") AlertRedContainer else TerminalElevated,
                modifier = Modifier.testTag("scam_badge_${listing.id}")
            )
            if (listing.scamFlags.isNotEmpty()) {
                Text(
                    text = "${listing.scamFlags.size} signaux de vigilance détectés : ${listing.scamFlags.take(2).joinToString(" • ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CautionAmber,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("scam_signals_${listing.id}")
                )
            }
        }

        if (!isDiscreetClientMode && opportunity != null) {
            if (listing.commercialScore > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusPill(
                        text = "Radar ${listing.commercialScore}/100",
                        textColor = if (listing.scamRiskLevel == "HIGH") AlertRed else MarketCyan,
                        containerColor = if (listing.scamRiskLevel == "HIGH") AlertRedContainer else MarketCyanContainer,
                        modifier = Modifier.testTag("commercial_score_${listing.id}")
                    )
                    Text(
                        text = listing.commercialLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = listing.commercialReasons.take(2).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (listing.scamRiskLevel == "HIGH") CautionAmber else TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (listing.belowMarketPercent != null && listing.comparableCount >= 3) {
                    StatusPill(
                        text = "Prix sous le marché : ${ProfitabilityEngine.formatEuroInt(listing.askingPrice)} € vs ${ProfitabilityEngine.formatEuroInt(listing.marketMedianPrice ?: 0.0)} € (${listing.belowMarketPercent.toInt()} % sous • ${listing.comparableCount} annonces • confiance ${listing.confidenceScore}/100)",
                        textColor = BullishGreen,
                        containerColor = BullishGreenContainer,
                        modifier = Modifier.testTag("below_market_${listing.id}")
                    )
                }
            }
            val (gradeColor, gradeContainer) = when (opportunity.grade) {
                OpportunityGrade.EXCELLENTE_OPPORTUNITE -> BullishGreen to BullishGreenContainer
                OpportunityGrade.OPPORTUNITE_INTERESSANTE -> MarketCyan to MarketCyanContainer
                OpportunityGrade.A_NEGOCIER -> SignalOrange to SignalOrangeContainer
                OpportunityGrade.RISQUE_ELEVE -> AlertRed to AlertRedContainer
                OpportunityGrade.NON_RENTABLE -> TextSecondary to TerminalElevated
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusPill(
                    text = opportunity.grade.label,
                    textColor = gradeColor,
                    containerColor = gradeContainer,
                    modifier = Modifier.testTag("opportunity_grade_${listing.id}")
                )
                Text(
                    text = if (opportunity.marketEstimateBasis == "COMPARABLES") {
                        "Médiane ${opportunity.comparablesCount} comparables"
                    } else {
                        "Estimation indicative (formule, sans comparables)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (opportunity.risks.isNotEmpty()) {
                Text(
                    text = "Risques : ${opportunity.risks.take(2).joinToString(" ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CautionAmber,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!isDiscreetClientMode && dossier.profitability != null) {
            val report = dossier.profitability
            Surface(
                color = TerminalElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("strategy_strip_${listing.id}")
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Scénarios basés sur ${listing.comparableCount} prix affichés du marché ${listing.marketTargetCountry} • estimations, pas de bénéfice garanti", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("Prudent ${ProfitabilityEngine.formatEuroInt(report.pessimistic.netMargin)} € • Réaliste ${ProfitabilityEngine.formatEuroInt(report.realistic.netMargin)} € • Optimiste ${ProfitabilityEngine.formatEuroInt(report.optimistic.netMargin)} €", style = MaterialTheme.typography.labelMedium, color = MarketCyan)
                    if (report.unknownCategories.isNotEmpty()) {
                        Text("Frais non inclus, à chiffrer : ${report.unknownCategories.take(2).joinToString(" • ")}", style = MaterialTheme.typography.labelSmall, color = CautionAmber, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Prix cible ${dossier.negotiationTarget?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" } ?: "—"} • max achat ${dossier.maximumBuyPrice?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" } ?: "—"}", style = MaterialTheme.typography.labelSmall, color = SignalOrange)
                }
            }
        } else if (!isDiscreetClientMode && listing.askingPrice > 0) {
            Text(
                text = "Estimation peu fiable : pas assez de comparables pour chiffrer une revente ou une marge.",
                style = MaterialTheme.typography.labelSmall,
                color = CautionAmber,
                modifier = Modifier.testTag("profitability_unreliable_${listing.id}")
            )
        }

        if (listing.sellerPhone.isNotBlank() || listing.sellerName.isNotBlank()) {
            val contactLine = listOfNotNull(
                listing.sellerName.takeIf { it.isNotBlank() },
                listing.sellerPhone.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = null,
                    tint = BullishGreen,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = contactLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = BullishGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onFollow(listing) },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalOrange,
                    contentColor = TerminalObsidian
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("follow_live_${listing.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isDiscreetClientMode) "Enregistrer la fiche" else "Suivre & Calculer",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (listing.sellerPhone.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${listing.sellerPhone}")))
                        }
                    },
                    border = BorderStroke(1.dp, BullishGreen.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("call_live_${listing.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = "Appeler le vendeur",
                        modifier = Modifier.size(16.dp),
                        tint = BullishGreen
                    )
                }
                OutlinedButton(
                    onClick = {
                        val waUri = buildWhatsAppUri(listing.sellerPhone, listing.originCountry)
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
                        }
                    },
                    border = BorderStroke(1.dp, BullishGreen.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("wa_live_${listing.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Chat,
                        contentDescription = "Contacter sur WhatsApp",
                        modifier = Modifier.size(16.dp),
                        tint = BullishGreen
                    )
                }
            }
            if (listing.listingUrl.startsWith("http")) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(listing.listingUrl)))
                        }
                    },
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("open_live_${listing.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = "Ouvrir l'annonce",
                        modifier = Modifier.size(16.dp),
                        tint = MarketCyan
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Voir", color = TextPrimary, maxLines = 1)
                }
            }
        }

        TextButton(
            onClick = { showOpportunityDossier = true },
            modifier = Modifier.fillMaxWidth().testTag("opportunity_dossier_${listing.id}")
        ) { Text("Fiche opportunité • comparables • négociation", color = MarketCyan) }

        if (showOpportunityDossier) {
            OpportunityDossierDialog(
                dossier = dossier,
                onDismiss = { showOpportunityDossier = false },
                onAddToCrm = { onFollow(listing); showOpportunityDossier = false }
            )
        }
    }
}

@Composable
private fun OpportunityDossierDialog(
    dossier: OpportunityDossier,
    onDismiss: () -> Unit,
    onAddToCrm: () -> Unit
) {
    var draftMessage by remember(dossier.listing.id) { mutableStateOf(dossier.editableMessage) }
    val listing = dossier.listing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fiche opportunité", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${listing.title} • ${SourcingMarkets.labelFor(listing.originCountry)}", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Prix demandé : ${ProfitabilityEngine.formatEuroInt(listing.askingPrice)} € • ${listing.year.takeIf { it > 0 } ?: "année inconnue"} • ${listing.mileageKm.takeIf { it > 0 }?.let { "${ProfitabilityEngine.formatEuroInt(it.toDouble())} km" } ?: "kilométrage inconnu"}", color = TextSecondary)
                Text("Radar commercial ${listing.commercialScore}/100 • ${listing.commercialLabel}", color = MarketCyan, fontWeight = FontWeight.Bold)
                if (listing.commercialBreakdown.isNotEmpty()) Text("Décomposition : ${listing.commercialBreakdown.joinToString(" • ")}", color = TextSecondary)
                Text("Confiance extraction ${listing.confidenceScore}/100 • Risque anti-arnaque ${listing.scamScore}/100 (${listing.scamRiskLevel.ifBlank { "à évaluer" }})", color = TextSecondary)
                if (listing.scamFlags.isNotEmpty()) Text("Vigilance : ${listing.scamFlags.joinToString(" • ")}", color = CautionAmber)
                if (listing.commercialReasons.isNotEmpty()) Text(listing.commercialReasons.joinToString("\n"), color = TextSecondary)

                Text(dossier.marketReliabilityLabel, color = if (dossier.profitability == null) CautionAmber else MarketCyan, fontWeight = FontWeight.SemiBold)
                if (listing.marketComparables.isNotEmpty()) {
                    Text("Comparables observés (prix affichés, même scan)", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    listing.marketComparables.forEachIndexed { index, comparable ->
                        Text("${index + 1}. ${comparable.title} — ${ProfitabilityEngine.formatEuroInt(comparable.price)} € • ${comparable.year.takeIf { it > 0 } ?: "année ?"} • ${comparable.mileageKm.takeIf { it > 0 }?.let { "${ProfitabilityEngine.formatEuroInt(it.toDouble())} km" } ?: "km ?"} • ${comparable.source}", color = TextSecondary)
                    }
                }
                dossier.profitability?.let { report ->
                    Text("Scénarios indicatifs du marché ${listing.marketTargetCountry} (prix d'annonces comparables, pas prix de vente conclu)", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    listOf(report.pessimistic, report.realistic, report.optimistic).forEach { scenario ->
                        Text("${scenario.name} : revente ${ProfitabilityEngine.formatEuroInt(scenario.resalePrice)} € • frais ${ProfitabilityEngine.formatEuroInt(scenario.otherCosts)} € • marge nette estimée ${ProfitabilityEngine.formatEuroInt(scenario.netMargin)} € • ROI ${scenario.roiPercent.toInt()} %", color = TextSecondary)
                    }
                    Text("${report.vatNote} ${report.assumptionsNote}", color = CautionAmber)
                    if (report.unknownCategories.isNotEmpty()) Text("À chiffrer : ${report.unknownCategories.joinToString(" • ")}", color = CautionAmber)
                } ?: Text("Estimation peu fiable : prix de revente et scénarios non calculés sans au moins 3 comparables distincts.", color = CautionAmber)

                Text("Repère de négociation", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Prix cible indicatif : ${dossier.negotiationTarget?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" } ?: "non calculé"} • Maximum d'achat : ${dossier.maximumBuyPrice?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" } ?: "indisponible"}", color = TextSecondary)
                Text(dossier.negotiationBasis, color = TextSecondary)
                Text("Arguments et questions", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                dossier.sellerQuestions.forEach { Text("• $it", color = TextSecondary) }
                Text("Avant achat", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                dossier.beforePurchaseChecks.forEach { Text("• $it", color = TextSecondary) }
                if (dossier.strengths.isNotEmpty()) Text("Points favorables : ${dossier.strengths.joinToString(" • ")}", color = BullishGreen)
                if (dossier.risks.isNotEmpty()) Text("Points de vigilance : ${dossier.risks.joinToString(" • ")}", color = CautionAmber)
                Text("Source : ${listing.sourcePlatform} • ${ListingFreshness.freshnessLabel(listing)}", color = TextSecondary)
                val context = LocalContext.current
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(listing.listingUrl))) }
                }, enabled = listing.listingUrl.startsWith("http")) {
                    Text("Ouvrir la source d'origine", color = MarketCyan)
                }
                OutlinedTextField(
                    value = draftMessage,
                    onValueChange = { draftMessage = it },
                    label = { Text("Message de négociation modifiable (non envoyé)") },
                    modifier = Modifier.fillMaxWidth().testTag("negotiation_draft_${listing.id}")
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAddToCrm, modifier = Modifier.testTag("dossier_add_crm_${listing.id}")) {
                Text("Ajouter au CRM")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        containerColor = TerminalCard
    )
}

internal fun buildWhatsAppUri(phone: String, originCountry: String = "BE"): Uri {
    val cleanDigits = phone.filter(Char::isDigit)
    val intlDigits = when {
        phone.trim().startsWith("+") -> cleanDigits
        cleanDigits.startsWith("00") -> cleanDigits.removePrefix("00")
        cleanDigits.startsWith("0") -> {
            val prefix = when (originCountry.uppercase()) {
                "FR" -> "33"
                "DE" -> "49"
                "NL" -> "31"
                else -> "32"
            }
            prefix + cleanDigits.drop(1)
        }
        else -> cleanDigits
    }
    return Uri.parse("https://wa.me/$intlDigits")
}

