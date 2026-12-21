package com.sentinelledigital.autoflip.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.Text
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
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossier
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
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
                Text("Opportunité ${listing.commercialScore}/100 • ${listing.commercialLabel}", color = MarketCyan, fontWeight = FontWeight.Bold)
                if (listing.commercialBreakdown.isNotEmpty()) Text("Détail du calcul : ${listing.commercialBreakdown.joinToString(" • ")}", color = TextSecondary)
                val scamLabel = when (listing.scamRiskLevel) {
                    "LOW" -> "faible"
                    "MODERATE" -> "à vérifier"
                    "HIGH" -> "élevée"
                    else -> "à évaluer"
                }
                Text("Infos de l'annonce : ${listing.confidenceScore}/100 • Alerte arnaque : $scamLabel", color = TextSecondary)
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
                if (dossier.negotiationTarget != null && listing.askingPrice > 0.0) {
                    val difference = listing.askingPrice - dossier.negotiationTarget
                    Text(
                        text = if (difference > 0) {
                            "Pour atteindre la cible : négocier environ ${ProfitabilityEngine.formatEuroInt(difference)} € (${(difference / listing.askingPrice.coerceAtLeast(1.0) * 100).toInt()} %) sous le prix affiché. Objectif ROI/marge : ${dossier.targetMarginPercent.toInt()} %."
                        } else {
                            "Le prix affiché est déjà au niveau ou sous la cible d'achat calculée. Objectif ROI/marge : ${dossier.targetMarginPercent.toInt()} %."
                        },
                        color = SignalOrange
                    )
                    Text("Le plafond est un garde-fou calculé selon les frais estimés et les seuils du moteur; confirmez TVA, transport, réparations et formalités avant toute offre.", color = TextSecondary)
                }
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
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Message de négociation", draftMessage))
                    },
                    enabled = draftMessage.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("copy_negotiation_${listing.id}")
                ) { Text("Copier le message • aucun envoi automatique") }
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

