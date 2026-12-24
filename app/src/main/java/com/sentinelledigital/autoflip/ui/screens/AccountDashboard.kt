package com.sentinelledigital.autoflip.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.monetization.EntitlementsEngine
import com.sentinelledigital.autoflip.domain.monetization.OfferCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanOffer
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

/**
 * User dashboard: current plan, today's usage, AI credits, then the plans and credit packs to
 * pick from. Payment is not wired yet, so a choice opens an honest "coming soon" dialog.
 */
@Composable
fun AccountDashboard(
    entitlement: UserEntitlement,
    usageToday: UsageCounters,
    savedSearchCount: Int,
    modifier: Modifier = Modifier,
    liveSearchesToday: Int = 0,
    stockCount: Int = 0
) {
    val nowMs = System.currentTimeMillis()
    val tier = entitlement.effectiveTier(nowMs)
    val limits = PlanCatalog.limitsFor(tier)
    val aiUsed = EntitlementsEngine.usageToday(usageToday, nowMs).aiAnalyses
    var pendingChoice by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Summary: plan, usage bars, credits.
        TerminalCardContainer(modifier = Modifier.testTag("account_summary_card")) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mon forfait", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                StatusPill(text = tier.label, textColor = SignalOrange, containerColor = SignalOrangeContainer)
            }
            if (entitlement.isTrialActive(nowMs)) {
                Text("Essai Pro gratuit en cours", style = MaterialTheme.typography.bodySmall, color = BullishGreen)
            }
            UsageLine("Analyses IA aujourd'hui", aiUsed, limits.maxAiAnalysesPerDay)
            UsageLine("Recherches aujourd'hui", liveSearchesToday, limits.maxLiveSearchesPerDay)
            UsageLine("Recherches sauvegardées", savedSearchCount, limits.maxSavedSearches)
            UsageLine("Véhicules en stock", stockCount, limits.maxStockVehicles)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(20.dp))
                Text(
                    "${entitlement.aiCredits} crédits IA",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    modifier = Modifier.testTag("account_credits")
                )
            }
            Text(
                "1 crédit = 1 analyse IA en plus quand ta limite du jour est atteinte.",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        Text("Changer de forfait", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        OfferCatalog.plans.forEach { offer ->
            PlanCard(
                offer = offer,
                isCurrent = offer.tier == tier,
                onChoose = { pendingChoice = "le forfait ${offer.tier.label} (${offer.price})" }
            )
        }

        Text("Acheter des crédits", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OfferCatalog.creditPacks.forEach { pack ->
                Surface(
                    color = TerminalCard,
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("${pack.credits} crédits", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(pack.price, style = MaterialTheme.typography.bodyMedium, color = SignalOrange)
                        OutlinedButton(
                            onClick = { pendingChoice = "${pack.credits} crédits IA (${pack.price})" },
                            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("credit_pack_${pack.credits}")
                        ) { Text("Acheter", color = SignalOrange) }
                    }
                }
            }
        }
    }

    pendingChoice?.let { choice ->
        AlertDialog(
            onDismissRequest = { pendingChoice = null },
            title = { Text("Paiement bientôt disponible") },
            text = {
                Text(
                    "Tu as choisi $choice. Le paiement en ligne n'est pas encore ouvert : " +
                        "il arrive dans une prochaine mise à jour. Rien ne t'a été facturé."
                )
            },
            confirmButton = {
                TextButton(onClick = { pendingChoice = null }) { Text("OK", color = SignalOrange) }
            },
            containerColor = TerminalCard
        )
    }
}

@Composable
private fun UsageLine(label: String, used: Int, max: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                if (max <= 0) "$used · illimité" else "$used / $max",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
        if (max > 0) {
            LinearProgressIndicator(
                progress = { (used.toFloat() / max).coerceIn(0f, 1f) },
                color = if (used >= max) SignalOrange else BullishGreen,
                trackColor = TerminalBorder,
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        }
    }
}

@Composable
private fun PlanCard(offer: PlanOffer, isCurrent: Boolean, onChoose: () -> Unit) {
    TerminalCardContainer(
        borderColor = if (isCurrent) SignalOrange else TerminalBorder,
        modifier = Modifier.testTag("plan_card_${offer.tier.name}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (offer.tier != PlanTier.FREE) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(18.dp))
                }
                Text(offer.tier.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Text(offer.priceLabel, style = MaterialTheme.typography.titleSmall, color = SignalOrange)
        }
        offer.perks.forEach { perk ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = BullishGreen, modifier = Modifier.size(16.dp))
                Text(perk, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        if (isCurrent) {
            Text("Ton forfait actuel", style = MaterialTheme.typography.labelMedium, color = TextMuted)
        } else if (offer.comingSoon) {
            Text("Pas encore disponible", style = MaterialTheme.typography.labelMedium, color = TextMuted)
        } else {
            OutlinedButton(
                onClick = onChoose,
                border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("choose_plan_${offer.tier.name}")
            ) { Text("Choisir ${offer.tier.label}", color = SignalOrange) }
        }
    }
}
