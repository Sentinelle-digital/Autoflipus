package com.sentinelledigital.autoflip.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.domain.monetization.OfferCatalog
import com.sentinelledigital.autoflip.domain.monetization.PaywallPrompt
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

/** Invitation à changer de forfait : fonction réservée ou limite du plan Gratuit atteinte. */
@Composable
fun PaywallDialog(prompt: PaywallPrompt, onSeeOffers: () -> Unit, onDismiss: () -> Unit) {
    val offer = OfferCatalog.plans.firstOrNull { it.tier == prompt.requiredTier }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("paywall_dialog"),
        title = { Text("🔒 ${prompt.title}", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(prompt.message, color = TextPrimary)
                if (offer != null) {
                    Text(
                        "Forfait ${offer.tier.label} — ${offer.priceLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        color = SignalOrange
                    )
                    offer.perks.forEach { perk ->
                        Text("• $perk", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSeeOffers, modifier = Modifier.testTag("paywall_see_offers")) {
                Text("Voir les offres", color = SignalOrange)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Plus tard", color = TextSecondary) }
        },
        containerColor = TerminalCard
    )
}
