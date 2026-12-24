package com.sentinelledigital.autoflip.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.data.account.AccountApi
import com.sentinelledigital.autoflip.data.update.AppUpdate
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

/** Mot à taper pour confirmer : un appui par erreur ne peut pas effacer un compte. */
const val DELETE_ACCOUNT_WORD = "SUPPRIMER"

internal fun confirmsDeletion(typed: String): Boolean =
    listOf(DELETE_ACCOUNT_WORD, tr(DELETE_ACCOUNT_WORD)).any { typed.trim().equals(it, ignoreCase = true) }

/** Ce que la personne perd, selon son compte. */
internal fun deletionConsequences(entitlement: UserEntitlement): List<String> = buildList {
    add("Ton stock, tes notes, tes frais et tes recherches enregistrées sont effacés, sur le serveur et sur ce téléphone.")
    add("Tes alertes s'arrêtent.")
    if (entitlement.paidWithStripe && entitlement.tier != PlanTier.FREE) {
        add(
            "Ton abonnement ${entitlement.tier.label} est résilié tout de suite : plus aucun paiement. Les jours " +
                "restants ne sont pas remboursés automatiquement, écris à ${AccountApi.CONTACT_EMAIL} si besoin."
        )
    }
    if (entitlement.trialEndsAtMs > 0L) {
        add(
            "Ton essai Pro ne recommence pas avec un nouveau compte : on garde seulement une empreinte illisible de " +
                "ton adresse et la date de fin."
        )
    }
    if (entitlement.aiCredits > 0) add("Tes ${entitlement.aiCredits} crédits IA sont perdus.")
}

@Composable
fun DeleteAccountDialog(
    entitlement: UserEntitlement,
    isDeleting: Boolean,
    errorMessage: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var typed by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        title = { Text("Supprimer ton compte ?", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("C'est définitif, on ne peut pas revenir en arrière.", color = AlertRed)
                deletionConsequences(entitlement).forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text("Tape $DELETE_ACCOUNT_WORD pour confirmer") },
                    singleLine = true,
                    enabled = !isDeleting,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    colors = autoFlipFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("delete_account_word")
                )
                if (isDeleting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = AlertRed, strokeWidth = 2.dp)
                        Text("Suppression en cours, laisse l'appli ouverte…", color = TextSecondary)
                    }
                } else if (errorMessage != null) {
                    Text(errorMessage, color = AlertRed, modifier = Modifier.testTag("delete_account_error"))
                }
            }
        },
        confirmButton = {
            val ready = !isDeleting && confirmsDeletion(typed)
            TextButton(
                onClick = onConfirm,
                enabled = ready,
                modifier = Modifier.testTag("delete_account_confirm")
            ) { Text("Supprimer mon compte", color = if (ready) AlertRed else TextMuted) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDeleting) { Text("Annuler", color = TextSecondary) }
        },
        containerColor = TerminalCard
    )
}

/** Dernier écran après la suppression : l'appli vide sa mémoire puis se ferme. */
@Composable
fun AccountDeletedDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Compte supprimé", color = TextPrimary) },
        text = {
            Text(
                "Ton compte et tes données sont effacés. Flipus va se fermer. Merci de l'avoir essayé !",
                color = TextSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onClose, modifier = Modifier.testTag("account_deleted_close")) {
                Text("Fermer", color = SignalOrange)
            }
        },
        containerColor = TerminalCard
    )
}

@Composable
fun UpdateAvailableDialog(update: AppUpdate, onUpdate: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Nouvelle version de Flipus", color = TextPrimary) },
        text = {
            Text(
                "La version ${update.versionName} est prête. Télécharge-la et installe-la par-dessus celle-ci : " +
                    "ton compte et ton stock restent en place.",
                color = TextSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onUpdate, modifier = Modifier.testTag("update_now")) {
                Text("Mettre à jour", color = SignalOrange)
            }
        },
        dismissButton = {
            TextButton(onClick = onLater, modifier = Modifier.testTag("update_later")) {
                Text("Plus tard", color = TextSecondary)
            }
        },
        containerColor = TerminalCard
    )
}
