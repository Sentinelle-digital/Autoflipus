package com.sentinelledigital.autoflip.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.data.plate.PlateAnswer
import com.sentinelledigital.autoflip.data.plate.RdwPlateApi
import com.sentinelledigital.autoflip.domain.engine.PlateFindingLevel
import com.sentinelledigital.autoflip.ui.components.AutoFlipPrimaryButton
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.components.autoFlipFieldColors
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.CautionAmber
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Kept by the screen, so scrolling the card away does not lose the result. */
class DutchPlateState internal constructor(
    private val api: RdwPlateApi,
    private val scope: CoroutineScope
) {
    var plate by mutableStateOf("")
        private set
    var isChecking by mutableStateOf(false)
        private set
    var answer by mutableStateOf<PlateAnswer?>(null)
        private set

    fun edit(value: String) {
        if (isChecking) return
        plate = value.take(12)
        answer = null
    }

    fun check() {
        if (isChecking) return
        isChecking = true
        answer = null
        scope.launch {
            try {
                answer = api.check(plate)
            } finally {
                isChecking = false
            }
        }
    }
}

@Composable
fun rememberDutchPlateState(api: RdwPlateApi = remember { RdwPlateApi() }): DutchPlateState {
    val scope = rememberCoroutineScope()
    return remember { DutchPlateState(api, scope) }
}

/** Free check of a Dutch plate against the official register. */
@Composable
fun DutchPlateCard(state: DutchPlateState, modifier: Modifier = Modifier) {
    TerminalCardContainer(modifier = modifier) {
        Text("Vérifier une plaque néerlandaise", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(
            text = "Kilométrage, contrôle technique et rappels, d'après le registre officiel (RDW). Gratuit. La plaque est envoyée au RDW, rien d'autre.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        OutlinedTextField(
            value = state.plate,
            onValueChange = state::edit,
            label = { Text("Plaque, par exemple AB-123-C") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(onSearch = { state.check() }),
            shape = RoundedCornerShape(12.dp),
            colors = autoFlipFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("dutch_plate_input")
        )
        AutoFlipPrimaryButton(
            text = if (state.isChecking) "Vérification…" else "Vérifier la plaque",
            onClick = state::check,
            enabled = !state.isChecking && state.plate.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            testTag = "dutch_plate_button"
        )
        when (val answer = state.answer) {
            null -> Unit
            is PlateAnswer.Found -> PlateReport(answer)
            PlateAnswer.NotADutchPlate -> PlateMessage("Ce n'est pas une plaque néerlandaise : il faut 6 lettres et chiffres.")
            PlateAnswer.Unknown -> PlateMessage("Plaque inconnue au registre néerlandais. Vérifie que tu l'as bien recopiée.")
            PlateAnswer.Unreachable -> PlateMessage("Le registre néerlandais ne répond pas. Vérifie ta connexion et réessaie.")
        }
    }
}

@Composable
private fun PlateMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = TextPrimary,
        modifier = Modifier.testTag("dutch_plate_message")
    )
}

@Composable
private fun PlateReport(answer: PlateAnswer.Found) {
    val report = answer.report
    Text(
        text = "${report.title} (${report.plate})",
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary,
        modifier = Modifier.testTag("dutch_plate_title")
    )
    if (report.details.isNotBlank()) {
        Text(report.details, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    report.findings.forEach { finding ->
        val (icon, tint) = when (finding.level) {
            PlateFindingLevel.GOOD -> Icons.Filled.CheckCircle to BullishGreen
            PlateFindingLevel.INFO -> Icons.Filled.Info to TextSecondary
            PlateFindingLevel.WARNING -> Icons.Filled.Warning to CautionAmber
            PlateFindingLevel.DANGER -> Icons.Filled.Warning to AlertRed
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(finding.text, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        }
    }
    Text(
        text = "Compare la marque, le modèle et l'année avec l'annonce : une plaque peut être recopiée d'une autre voiture.",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary
    )
}
