package com.sentinelledigital.autoflip.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.SharedListingAssessment
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalSurface
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

@Composable
internal fun SharedListingAlertDialog(
    assessment: SharedListingAssessment,
    onOpenAnalyzer: () -> Unit,
    onSaveToStock: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TerminalSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        modifier = Modifier.testTag("shared_listing_dialog"),
        title = {
            Text(
                text = assessment.alertTitle,
                style = MaterialTheme.typography.titleMedium,
                color = if (assessment.isSub1000Gem) BullishGreen else TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = assessment.listing.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (assessment.displayPrice > 0.0) {
                        "Prix détecté : ${ProfitabilityEngine.formatEuroInt(assessment.displayPrice)} €"
                    } else {
                        "Prix non détecté dans le texte partagé"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (assessment.displayPrice > 0.0) BullishGreen else CautionAmber,
                    modifier = Modifier.testTag("shared_listing_price")
                )
                if (assessment.isSub1000Gem) {
                    Text(
                        text = "Pépite à moins de 1 000 € ! Vérifie bien l'annonce et le vendeur avant de payer quoi que ce soit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BullishGreen,
                        modifier = Modifier.testTag("shared_listing_gem_alert")
                    )
                }
                Text(
                    text = "Anti-arnaque : ${assessment.scam.score}/100 — ${assessment.riskLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = when (assessment.scam.riskLevel.name) {
                        "LOW" -> BullishGreen
                        "MODERATE" -> CautionAmber
                        else -> AlertRed
                    },
                    modifier = Modifier.testTag("shared_listing_scam_score")
                )
                assessment.scam.flags.forEach { flag ->
                    Text(
                        text = "• $flag",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertRed
                    )
                }
            }
        },
        confirmButton = {
            Row {
                if (onSaveToStock != null) {
                    TextButton(
                        onClick = onSaveToStock,
                        modifier = Modifier.testTag("shared_listing_save_stock")
                    ) {
                        Text("Ajouter au stock", color = com.sentinelledigital.autoflip.ui.theme.BullishGreen)
                    }
                }
                TextButton(
                    onClick = onOpenAnalyzer,
                    modifier = Modifier.testTag("shared_listing_open_analyzer")
                ) {
                    Text(if (BuildConfig.AI_ENABLED) "Analyser avec l'IA" else "Analyser l'annonce", color = SignalOrange)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fermer", color = TextSecondary)
            }
        }
    )
}
