package com.sentinelledigital.autoflip.ui.components

import com.sentinelledigital.autoflip.data.security.SafeLinks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.engine.ListingFreshness
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossier
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

@Composable
internal fun OpportunityDossierDialog(
    dossier: OpportunityDossier,
    onDismiss: () -> Unit,
    onAddToCrm: () -> Unit
) {
    var draftMessage by remember(dossier.listing.id) { mutableStateOf(dossier.editableMessage) }
    val listing = dossier.listing
    val context = LocalContext.current
    val nowMs = remember(listing.id) { System.currentTimeMillis() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fiche complète", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${listing.title} • ${SourcingMarkets.labelFor(listing.originCountry)}", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Prix demandé : ${ProfitabilityEngine.formatEuroInt(listing.askingPrice)} € • ${listing.year.takeIf { it > 0 } ?: "année inconnue"} • ${listing.mileageKm.takeIf { it > 0 }?.let { "${ProfitabilityEngine.formatEuroInt(it.toDouble())} km" } ?: "kilométrage inconnu"}", color = TextSecondary)
                Text("Opportunité ${listing.commercialScore}/100 • ${listing.commercialLabel}", color = MarketCyan, fontWeight = FontWeight.Bold)
                val scamLabel = when (listing.scamRiskLevel) {
                    "LOW" -> "faible"
                    "MODERATE" -> "à vérifier"
                    "HIGH" -> "élevée"
                    else -> "à évaluer"
                }
                Text("Alerte arnaque : $scamLabel", color = TextSecondary)
                if (listing.scamFlags.isNotEmpty()) Text("À vérifier : ${listing.scamFlags.joinToString(" • ")}", color = CautionAmber)
                if (listing.commercialReasons.isNotEmpty()) Text(listing.commercialReasons.joinToString("\n"), color = TextSecondary)

                Text(dossier.marketReliabilityLabel, color = if (dossier.profitability == null) CautionAmber else MarketCyan, fontWeight = FontWeight.SemiBold)
                if (listing.marketComparables.isNotEmpty()) {
                    Text("Annonces similaires trouvées (prix affichés)", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    listing.marketComparables.forEachIndexed { index, comparable ->
                        val canOpen = comparable.url.startsWith("http")
                        Text(
                            "${index + 1}. ${comparable.title} — ${ProfitabilityEngine.formatEuroInt(comparable.price)} € • ${comparable.year.takeIf { it > 0 } ?: "année ?"} • ${comparable.mileageKm.takeIf { it > 0 }?.let { "${ProfitabilityEngine.formatEuroInt(it.toDouble())} km" } ?: "km ?"} • ${comparable.source}" + if (canOpen) " ↗" else "",
                            color = if (canOpen) MarketCyan else TextSecondary,
                            modifier = Modifier
                                .clickable(enabled = canOpen) {
                                    runCatching { SafeLinks.open(context, comparable.url) }
                                }
                                .testTag("dossier_comparable_$index")
                        )
                    }
                    if (listing.marketComparables.any { it.url.startsWith("http") }) {
                        Text("Touche une annonce pour vérifier qu'elle est vraiment comparable (état, options, finition).", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                val days = ListingHistoryEngine.daysOnline(listing, nowMs)
                val drop = ListingHistoryEngine.totalDrop(listing)
                if ((days != null && days > 0) || drop != null) {
                    Text("Historique de l'annonce", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    if (days != null && days > 0) {
                        Text(
                            if (ListingHistoryEngine.isPublishedDateKnown(listing, nowMs)) "En ligne depuis $days jour(s)" else "Repérée par l'app il y a $days jour(s)",
                            color = TextSecondary
                        )
                    }
                    if (drop != null) {
                        Text("Prix baissé de ${ProfitabilityEngine.formatEuroInt(drop)} € (${ProfitabilityEngine.formatEuroInt(listing.initialAskingPrice)} € → ${ProfitabilityEngine.formatEuroInt(listing.askingPrice)} €)", color = BullishGreen)
                    }
                    ListingHistoryEngine.negotiationHint(listing, nowMs)?.let { Text(it, color = MarketCyan) }
                }
                ListingHistoryEngine.marketSpeedText(listing)?.let {
                    Text("Vitesse du marché", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(it, color = TextSecondary)
                }
                if (listing.importCostEstimate > 0) {
                    Text(
                        "Frais d'import ${listing.originCountry} → ${listing.marketTargetCountry} estimés à ~${ProfitabilityEngine.formatEuroInt(listing.importCostEstimate)} €" +
                            if (dossier.profitability != null) ", déjà comptés dans les bénéfices ci-dessous (détail au dos de la carte)."
                            else ", ils seront déduits du bénéfice dès qu'il y aura assez d'annonces similaires (détail au dos de la carte).",
                        color = CautionAmber
                    )
                }
                dossier.profitability?.let { report ->
                    Text("Bénéfice estimé selon le prix de revente (pays ${listing.marketTargetCountry})", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    listOf(report.pessimistic, report.realistic, report.optimistic).forEach { scenario ->
                        Text("${scenario.name} : revente ${ProfitabilityEngine.formatEuroInt(scenario.resalePrice)} € • frais ${ProfitabilityEngine.formatEuroInt(scenario.otherCosts)} € • bénéfice estimé ${ProfitabilityEngine.formatEuroInt(scenario.netMargin)} € • rentabilité ${scenario.roiPercent.toInt()} %", color = TextSecondary)
                    }
                    Text("${report.vatNote} ${report.assumptionsNote}", color = CautionAmber)
                    if (report.unknownCategories.isNotEmpty()) Text("À prévoir : ${report.unknownCategories.joinToString(" • ")}", color = CautionAmber)
                }

                Text("Repère de négociation", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Prix cible indicatif : ${dossier.negotiationTarget?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" } ?: "non calculé"} • Maximum d'achat : ${dossier.maximumBuyPrice?.let { "${ProfitabilityEngine.formatEuroInt(it)} €" } ?: "indisponible"}", color = TextSecondary)
                if (dossier.negotiationTarget != null && listing.askingPrice > 0.0) {
                    val difference = listing.askingPrice - dossier.negotiationTarget
                    Text(
                        text = if (difference > 0) {
                            "Pour être au bon prix, négocie environ ${ProfitabilityEngine.formatEuroInt(difference)} € de moins (${(difference / listing.askingPrice.coerceAtLeast(1.0) * 100).toInt()} % du prix affiché). Ta marge visée : ${dossier.targetMarginPercent.toInt()} %."
                        } else {
                            "Le prix affiché est déjà au niveau ou sous ton prix cible. Ta marge visée : ${dossier.targetMarginPercent.toInt()} %."
                        },
                        color = SignalOrange
                    )
                    Text("Ne dépasse pas ce plafond : il tient compte des frais estimés. Vérifie TVA, transport, réparations et papiers avant ton offre.", color = TextSecondary)
                }
                Text(dossier.negotiationBasis, color = TextSecondary)
                Text("Arguments et questions", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                dossier.sellerQuestions.forEach { Text("• $it", color = TextSecondary) }
                Text("Avant achat", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                dossier.beforePurchaseChecks.forEach { Text("• $it", color = TextSecondary) }
                if (dossier.strengths.isNotEmpty()) Text("Points favorables : ${dossier.strengths.joinToString(" • ")}", color = BullishGreen)
                if (dossier.risks.isNotEmpty()) Text("Points de vigilance : ${dossier.risks.joinToString(" • ")}", color = CautionAmber)
                Text("Source : ${listing.sourcePlatform} • ${ListingFreshness.freshnessLabel(listing)}", color = TextSecondary)
                TextButton(onClick = {
                    runCatching { SafeLinks.open(context, listing.listingUrl) }
                }, enabled = listing.listingUrl.startsWith("http")) {
                    Text("Ouvrir l'annonce", color = MarketCyan)
                }
                OutlinedTextField(
                    value = draftMessage,
                    onValueChange = { draftMessage = it },
                    label = { Text("Message au vendeur (modifiable, non envoyé)") },
                    modifier = Modifier.fillMaxWidth().testTag("negotiation_draft_${listing.id}")
                )
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Message de négociation", draftMessage))
                    },
                    enabled = draftMessage.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("copy_negotiation_${listing.id}")
                ) { Text("Copier le message • tu l'envoies toi-même") }
            }
        },
        confirmButton = {
            TextButton(onClick = onAddToCrm, modifier = Modifier.testTag("dossier_add_crm_${listing.id}")) {
                Text("Ajouter à mon stock")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        containerColor = TerminalCard
    )
}

