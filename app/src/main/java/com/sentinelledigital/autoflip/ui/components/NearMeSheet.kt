package com.sentinelledigital.autoflip.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.data.location.NearMeStore
import com.sentinelledigital.autoflip.data.security.AndroidSettings
import com.sentinelledigital.autoflip.domain.engine.NearMe
import com.sentinelledigital.autoflip.domain.engine.Town
import com.sentinelledigital.autoflip.domain.engine.Towns
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.BorderStrong
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.Surface
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.TextTertiary
import com.sentinelledigital.autoflip.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "Près de moi": a town or the approximate position, and how far to look. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearMeSheet(current: NearMe?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(current) }
    var radius by remember { mutableIntStateOf(current?.radiusKm ?: NearMe.DEFAULT_RADIUS_KM) }
    var isLocating by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var isRefused by remember { mutableStateOf(false) }
    val towns by produceState(emptyList<Town>(), typed) {
        value = withContext(Dispatchers.Default) { Towns.suggest(typed) }
    }

    fun locate() {
        isLocating = true
        problem = null
        scope.launch {
            val found = NearMeStore.locateOnce(context)
            isLocating = false
            if (found == null) {
                problem = "Position introuvable. Active la localisation du téléphone ou tape ta ville."
            } else {
                typed = ""
                chosen = NearMe(NearMeStore.MY_POSITION, found.first, found.second, radius)
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        isRefused = !granted
        if (granted) locate() else problem = "Position refusée. Tape ta ville, ça marche aussi bien."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
        contentColor = TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = BorderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
                .testTag("near_me_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Près de moi", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
            Text(
                "Vois d'abord les voitures les plus proches, avec la distance sur chaque annonce.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it.take(40) },
                label = { Text("Ta ville") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = autoFlipFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("near_me_town")
            )
            towns.forEach { town ->
                Text(
                    text = "${countryFlag(town.country)}  ${town.name}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            chosen = NearMe(town.name, town.latitude, town.longitude, radius)
                            typed = ""
                            problem = null
                        }
                        .padding(vertical = 10.dp)
                )
            }
            AutoFlipFilterChip(
                text = if (isLocating) "Recherche de ta position…" else "Utiliser ma position",
                selected = false,
                enabled = !isLocating,
                leadingIcon = Icons.Filled.MyLocation,
                onClick = {
                    if (NearMeStore.hasLocationPermission(context)) locate()
                    else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },
                testTag = "near_me_locate"
            )
            Text(
                "Position approximative, lue une seule fois. Elle reste sur ton téléphone.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Warning) }
            if (isRefused) {
                TextButton(onClick = { AndroidSettings.openApp(context) }) {
                    Text("Ouvrir les réglages Android", color = Primary)
                }
            }
            chosen?.let {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Départ :", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                    Text(it.label, style = MaterialTheme.typography.titleSmall, color = Primary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NearMe.RADII_KM.forEach { km ->
                    AutoFlipFilterChip(text = "$km km", selected = radius == km, onClick = { radius = km })
                }
            }
            AutoFlipPrimaryButton(
                text = "Voir les annonces proches",
                onClick = {
                    NearMeStore.save(context, chosen?.copy(radiusKm = radius))
                    onDismiss()
                },
                enabled = chosen != null && !isLocating,
                modifier = Modifier.fillMaxWidth(),
                testTag = "near_me_apply"
            )
            if (current != null) {
                TextButton(
                    onClick = {
                        NearMeStore.save(context, null)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("near_me_clear")
                ) { Text("Ne plus filtrer par distance", color = TextSecondary) }
            }
            Text(
                "Liste des villes : GeoNames.org (CC BY 4.0)",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}
