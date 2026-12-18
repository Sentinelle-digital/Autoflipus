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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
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
            Spacer(Modifier.width(8.dp))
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
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
    val hasPhotoUrl = listing.imageUrl.startsWith("http")
    val strategy = if (!isDiscreetClientMode && listing.askingPrice > 0.0) {
        ProfitabilityEngine.suggestDealStrategy(
            askingPrice = listing.askingPrice,
            targetMarginPercent = targetMarginPercent,
            originCountry = listing.originCountry
        )
    } else {
        null
    }
    val opportunity = if (listing.askingPrice > 0.0) {
        OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent)
    } else {
        null
    }
    val euroEstimate = EuroNormEngine.infer(listing)
    val sourceKind = SourceKind.fromListing(listing)
    val networkBadge = when (sourceKind) {
        SourceKind.FACEBOOK_GROUPE -> "Groupe FB"
        SourceKind.FACEBOOK_MARKETPLACE -> "FB Marketplace"
        SourceKind.WHATSAPP -> "WhatsApp"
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

        if (!isDiscreetClientMode && opportunity != null) {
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

        if (strategy != null) {
            Surface(
                color = TerminalElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BullishGreen.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("strategy_strip_${listing.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Négo visée", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "${ProfitabilityEngine.formatEuroInt(strategy.recommendedNegotiatedBuy)} €",
                            style = MaterialTheme.typography.labelLarge.merge(TerminalMonoNumberStyle),
                            color = SignalOrange,
                            maxLines = 1
                        )
                        Text(
                            text = "-${strategy.sellerDiscountPercent}% • max ${ProfitabilityEngine.formatEuroInt(strategy.maxBuyCeiling)} €",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Revente client", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "${ProfitabilityEngine.formatEuroInt(strategy.targetResaleClient)} €",
                            style = MaterialTheme.typography.labelLarge.merge(TerminalMonoNumberStyle),
                            color = MarketCyan,
                            maxLines = 1
                        )
                        Text(
                            text = "Prix naturel • estimé",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("Marge nette", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = "+${ProfitabilityEngine.formatEuroInt(strategy.estimatedCommissionEur)} €",
                            style = MaterialTheme.typography.labelLarge.merge(TerminalMonoNumberStyle),
                            color = BullishGreen,
                            maxLines = 1
                        )
                        Text(
                            text = String.format("ROI %.0f %%", strategy.estimatedRoiPercent),
                            style = MaterialTheme.typography.labelSmall,
                            color = BullishGreen.copy(alpha = 0.85f),
                            maxLines = 1
                        )
                    }
                }
            }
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
    }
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

