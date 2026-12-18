package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.groups.CommunityGroup
import com.example.data.groups.CommunityGroupStore
import com.example.data.groups.CommunityNetwork
import com.example.domain.marketplace.SourcingMarkets
import com.example.domain.marketplace.VehicleCategory
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCardContainer
import com.example.ui.theme.MarketCyan
import com.example.ui.theme.MarketCyanContainer
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CommunityGroupsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf(CommunityGroupStore.loadGroups(context)) }
    var showForm by remember { mutableStateOf(false) }
    var formName by remember { mutableStateOf("") }
    var formUrl by remember { mutableStateOf("") }
    var formNetwork by remember { mutableStateOf(CommunityNetwork.FACEBOOK_GROUP) }
    var formCountry by remember { mutableStateOf("BE") }
    var formCategory by remember { mutableStateOf(VehicleCategory.TOUTES.label) }
    var error by remember { mutableStateOf<String?>(null) }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    fun save() {
        val name = formName.trim()
        val url = formUrl.trim()
        if (name.isBlank()) {
            error = "Donnez un nom au groupe."
            return
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            error = "Le lien doit commencer par https://"
            return
        }
        val group = CommunityGroup(
            id = CommunityGroupStore.newId(),
            name = name,
            network = formNetwork,
            url = url,
            country = formCountry,
            category = formCategory,
            createdAtMs = System.currentTimeMillis()
        )
        groups = CommunityGroupStore.upsert(context, group)
        formName = ""
        formUrl = ""
        error = null
        showForm = false
    }

    TerminalCardContainer(modifier = modifier, borderColor = MarketCyan.copy(alpha = 0.35f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Groupes Facebook & WhatsApp (${groups.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Répertoire local par réseau, pays et catégorie. Les groupes publics remontent aussi dans la recherche avec leur provenance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Afficher les groupes",
                    tint = MarketCyan
                )
            }
        }

        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            openUrl("https://www.facebook.com/search/groups/?q=voiture%20occasion%20auto")
                        },
                        label = { Text("Chercher groupes FB publics") },
                        leadingIcon = { Icon(Icons.Filled.OpenInNew, null, modifier = Modifier.size(14.dp)) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = TerminalCard, labelColor = TextPrimary),
                        border = BorderStroke(1.dp, TerminalBorder)
                    )
                    AssistChip(
                        onClick = {
                            openUrl("https://www.google.com/search?q=site%3Awhatsapp.com%2Fchannel+voiture+occasion")
                        },
                        label = { Text("Canaux WhatsApp publics") },
                        leadingIcon = { Icon(Icons.Filled.OpenInNew, null, modifier = Modifier.size(14.dp)) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = TerminalCard, labelColor = TextPrimary),
                        border = BorderStroke(1.dp, TerminalBorder)
                    )
                }

                OutlinedButton(
                    onClick = { showForm = !showForm },
                    border = BorderStroke(1.dp, TerminalBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = MarketCyan)
                    Spacer(Modifier.width(6.dp))
                    Text(if (showForm) "Fermer le formulaire" else "Ajouter un groupe / une page", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                }

                if (showForm) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CommunityNetwork.entries.forEach { network ->
                                FilterChip(
                                    selected = formNetwork == network,
                                    onClick = { formNetwork = network },
                                    label = { Text(network.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MarketCyanContainer,
                                        selectedLabelColor = MarketCyan
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = formName,
                            onValueChange = { formName = it },
                            label = { Text("Nom du groupe") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = formUrl,
                            onValueChange = { formUrl = it },
                            label = { Text("Lien https:// (groupe Facebook, WhatsApp ou page)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Pays d'origine des annonces", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourcingMarkets.options.filter { it.code != "Tous" && it.code != "BENELUX" }.forEach { market ->
                                FilterChip(
                                    selected = formCountry == market.code,
                                    onClick = { formCountry = market.code },
                                    label = { Text(market.shortLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SignalOrangeContainer,
                                        selectedLabelColor = SignalOrange
                                    )
                                )
                            }
                        }
                        Text("Catégorie dominante", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VehicleCategory.entries.forEach { category ->
                                FilterChip(
                                    selected = formCategory == category.label,
                                    onClick = { formCategory = category.label },
                                    label = { Text(category.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MarketCyanContainer,
                                        selectedLabelColor = MarketCyan
                                    )
                                )
                            }
                        }
                        error?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = com.example.ui.theme.AlertRed) }
                        Button(
                            onClick = { save() },
                            colors = ButtonDefaults.buttonColors(containerColor = MarketCyan, contentColor = TerminalObsidian),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("community_group_save")
                        ) {
                            Text("Enregistrer le groupe")
                        }
                    }
                }

                if (groups.isEmpty()) {
                    Text(
                        text = "Aucun groupe enregistré. Ajoutez vos groupes Facebook/WhatsApp avec leur pays pour retrouver et ouvrir leurs annonces.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    groups.forEach { group ->
                        TerminalCardContainer(borderColor = TerminalBorder) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(group.network.label, MarketCyan, MarketCyanContainer)
                                        StatusPill(SourcingMarkets.labelFor(group.country), SignalOrange, SignalOrangeContainer)
                                    }
                                    Text(group.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(group.category, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(group.url, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { openUrl(group.url) }) {
                                    Icon(Icons.Filled.OpenInNew, contentDescription = "Ouvrir le groupe", tint = MarketCyan)
                                }
                                IconButton(onClick = { groups = CommunityGroupStore.delete(context, group.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Supprimer le groupe", tint = com.example.ui.theme.AlertRed)
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "Important : l'app ne lit jamais les messages privés WhatsApp. Pour un groupe privé, copiez l'annonce dans l'écran Analyse. Pour Facebook, seules les annonces publiques indexées sur le web sont récupérées.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}
