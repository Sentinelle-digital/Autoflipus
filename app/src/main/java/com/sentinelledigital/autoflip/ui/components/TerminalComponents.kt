package com.sentinelledigital.autoflip.ui.components

import androidx.compose.ui.graphics.SolidColor
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.sentinelledigital.autoflip.domain.engine.ListingFreshness
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossierEngine
import com.sentinelledigital.autoflip.domain.engine.ListingScamGuard
import com.sentinelledigital.autoflip.domain.engine.OpportunityGrade
import com.sentinelledigital.autoflip.domain.engine.OpportunityRadarEngine
import com.sentinelledigital.autoflip.domain.engine.PhoneNumberNormalizer
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.AlertRedContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.CautionAmberContainer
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

/** Cards are a touch lighter at the top, as if lit from above. */
internal val CardBrush = Brush.verticalGradient(listOf(Color(0xFF1A1E25), TerminalCard))

@Composable
fun TerminalCardContainer(
    modifier: Modifier = Modifier,
    borderColor: Color = TerminalBorder,
    containerColor: Color = TerminalCard,
    sheenPhase: Float? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    // Clean premium card: 18dp radius, surface lit from above, hairline border, no shadow.
    val shape = RoundedCornerShape(18.dp)
    val effectiveBorder = if (borderColor == TerminalBorder) TerminalBorder else borderColor.copy(alpha = minOf(borderColor.alpha, 0.4f))
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (containerColor == TerminalCard) CardBrush else SolidColor(containerColor))
            .border(1.dp, effectiveBorder, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
    StatusPill(text = riskLevel.label, textColor = fg, containerColor = bg)
}

@Composable
fun CrmStatusBadge(status: CrmStatus) {
    val (fg, bg) = when (status) {
        CrmStatus.SOLD -> BullishGreen to BullishGreenContainer
        CrmStatus.NEGOTIATING, CrmStatus.FOR_SALE -> SignalOrange to SignalOrangeContainer
        CrmStatus.ABANDONED -> AlertRed to AlertRedContainer
        else -> TextSecondary to TerminalElevated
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
                    selectedContainerColor = SignalOrangeContainer,
                    selectedLabelColor = SignalOrange,
                    selectedLeadingIconColor = SignalOrange,
                    containerColor = TerminalElevated,
                    labelColor = TextSecondary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = TerminalBorder,
                    selectedBorderColor = SignalOrange.copy(alpha = 0.45f)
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
                    shape = RoundedCornerShape(12.dp)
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
            .clip(RoundedCornerShape(12.dp))
    )
}

internal fun buildWhatsAppUri(phone: String, originCountry: String = "BE"): Uri {
    val intlDigits = PhoneNumberNormalizer.toInternationalDigits(phone, originCountry) ?: phone.filter(Char::isDigit)
    return Uri.parse("https://wa.me/$intlDigits")
}

