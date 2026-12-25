package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.data.security.SafeLinks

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
import androidx.compose.material.icons.filled.TravelExplore
import com.sentinelledigital.autoflip.data.groups.publicTelegramHandle
import com.sentinelledigital.autoflip.data.groups.readerUrl
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.components.GroupReaderDialog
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
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.sentinelledigital.autoflip.data.groups.CommunityGroup
import com.sentinelledigital.autoflip.data.groups.CommunityGroupStore
import com.sentinelledigital.autoflip.data.groups.CommunityNetwork
import com.sentinelledigital.autoflip.data.groups.SuggestedGroups
import com.sentinelledigital.autoflip.data.groups.GroupWatchStore
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.MojitoGreen
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun CommunityGroupsSection(
    modifier: Modifier = Modifier,
    onImportSharedAds: (ads: List<String>, onOneImported: () -> Unit) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf(CommunityGroupStore.loadGroups(context)) }
    var posts by remember { mutableStateOf(GroupWatchStore.loadPosts(context)) }
    var autoImport by remember { mutableStateOf(GroupWatchStore.isAutoImportEnabled(context)) }
    var pasteText by remember { mutableStateOf("") }
    var pasteFeedback by remember { mutableStateOf<String?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var formName by remember { mutableStateOf("") }
    var formUrl by remember { mutableStateOf("") }
    var formNetwork by remember { mutableStateOf(CommunityNetwork.FACEBOOK_GROUP) }
    var formCountry by remember { mutableStateOf("BE") }
    var formCategory by remember { mutableStateOf(VehicleCategory.TOUTES.label) }
    var error by remember { mutableStateOf<String?>(null) }
    var readingGroup by remember { mutableStateOf<CommunityGroup?>(null) }
    var readerFeedback by remember { mutableStateOf<String?>(null) }

    fun openUrl(url: String) {
        runCatching { SafeLinks.open(context, url) }
    }

    fun save() {
        val name = formName.trim()
        val telegramHandle = publicTelegramHandle(formUrl)
        val url = telegramHandle?.let { "https://t.me/$it" } ?: formUrl.trim()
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
            // A t.me link is a Telegram channel whatever chip is selected.
            network = if (telegramHandle != null) CommunityNetwork.TELEGRAM_GROUP else formNetwork,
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

    fun submitPastedAds(ads: List<String>, automatic: Boolean) {
        val newCaptures = ads.count { GroupWatchStore.record(context, it, "Collé dans l'app") != null }
        posts = GroupWatchStore.loadPosts(context)
        pasteText = ""
        pasteFeedback = when {
            newCaptures == 0 -> "Doublon ignoré : aucune nouvelle annonce à ajouter."
            automatic -> "Ajout auto : $newCaptures annonce(s) envoyée(s) dans ton stock."
            else -> "${ads.size} annonce(s) envoyée(s) dans ton stock."
        }
        onImportSharedAds(ads) {
            // Refresh the captured list so imported ads show "ajoutée au stock".
            posts = GroupWatchStore.loadPosts(context)
        }
    }

    // Mode automatique : un collage stable est importé sans appui sur le bouton.
    LaunchedEffect(autoImport, pasteText) {
        if (!autoImport || pasteText.isBlank()) return@LaunchedEffect
        delay(700)
        val ads = GroupWatchEngine.splitAds(pasteText)
        if (ads.isNotEmpty()) {
            submitPastedAds(ads, automatic = true)
        }
    }

    TerminalCardContainer(modifier = modifier, borderColor = MarketCyan.copy(alpha = 0.35f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Groupes Facebook, Telegram & WhatsApp (${groups.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Ajoute tes groupes (même privés) et capte leurs annonces dans Flipus avec 🔍.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = tr("Afficher les groupes"),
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

                val suggestions = SuggestedGroups.notYetIn(groups)
                if (suggestions.isNotEmpty()) {
                    TerminalCardContainer(borderColor = TerminalBorder) {
                        Text("Groupes Facebook conseillés", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = "De gros groupes publics, actifs tous les jours. Ajoute-les, puis lis leurs annonces dans Flipus avec 🔍.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            suggestions.forEach { group ->
                                AssistChip(
                                    onClick = {
                                        groups = CommunityGroupStore.upsert(context, group.copy(createdAtMs = System.currentTimeMillis()))
                                    },
                                    // Names of real groups: never translated.
                                    label = { androidx.compose.material3.Text(group.name) },
                                    leadingIcon = { Icon(Icons.Filled.Add, null, modifier = Modifier.size(14.dp)) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = TerminalCard, labelColor = TextPrimary),
                                    border = BorderStroke(1.dp, TerminalBorder)
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val now = System.currentTimeMillis()
                                suggestions.forEach { group -> groups = CommunityGroupStore.upsert(context, group.copy(createdAtMs = now)) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MarketCyan, contentColor = TerminalObsidian),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("community_groups_add_all")
                        ) {
                            Text("Tout ajouter")
                        }
                    }
                }

                // Agent de veille : capture les annonces partagées ou collées depuis les groupes.
                TerminalCardContainer(borderColor = MojitoGreen.copy(alpha = 0.35f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Agent de veille groupes",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${posts.size} annonce(s) capturée(s) • colle ou partage depuis WhatsApp / Facebook",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ajout auto au stock", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text(
                                text = if (autoImport) "Actif • une annonce partagée ou collée part directement dans ton stock" else "Off • chaque annonce reste dans la boîte de veille",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (autoImport) MojitoGreen else TextSecondary
                            )
                        }
                        Switch(
                            checked = autoImport,
                            onCheckedChange = { checked ->
                                autoImport = checked
                                GroupWatchStore.setAutoImportEnabled(context, checked)
                            },
                            modifier = Modifier.testTag("group_watch_auto_import_switch")
                        )
                    }
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        label = { Text("Colle une ou plusieurs annonces ici") },
                        placeholder = { Text("Sépare chaque annonce par une ligne vide") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("group_watch_paste_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val ads = GroupWatchEngine.splitAds(pasteText)
                                if (ads.isEmpty()) {
                                    pasteFeedback = "Aucune annonce reconnue. Vérifie le prix et sépare les annonces par une ligne vide."
                                } else {
                                    submitPastedAds(ads, automatic = false)
                                }
                            },
                            enabled = pasteText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = MojitoGreen, contentColor = TerminalObsidian),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("group_watch_import_button")
                        ) {
                            Text("Ajouter au stock", color = TerminalObsidian)
                        }
                        OutlinedButton(
                            onClick = {
                                pasteText = ""
                                pasteFeedback = null
                            },
                            border = BorderStroke(1.dp, TerminalBorder)
                        ) {
                            Text("Effacer", color = TextSecondary)
                        }
                    }
                    pasteFeedback?.let { message ->
                        Text(message, style = MaterialTheme.typography.labelSmall, color = MojitoGreen)
                    }
                    if (posts.isNotEmpty()) {
                        Text("Dernières annonces captées", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        posts.take(4).forEach { post ->
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = post.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (post.scamRiskLevel == "HIGH") append("⚠ ");
                                        append(if (post.price > 0.0) "${ProfitabilityEngine.formatEuroInt(post.price)} €" else "Prix à voir")
                                        append(" · anti-arnaque ").append(post.scamScore).append("/100")
                                        append(if (post.imported) " · ajoutée au stock" else " · en attente")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (post.scamRiskLevel) {
                                        "HIGH" -> com.sentinelledigital.autoflip.ui.theme.AlertRed
                                        "MODERATE" -> com.sentinelledigital.autoflip.ui.theme.CautionAmber
                                        else -> TextSecondary
                                    }
                                )
                            }
                        }
                        if (posts.size > 4) {
                            Text("+ ${posts.size - 4} autre(s) annonce(s) captée(s)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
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
                            label = { Text("Lien https:// (groupe Facebook, canal t.me, WhatsApp…)") },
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
                        error?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = com.sentinelledigital.autoflip.ui.theme.AlertRed) }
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
                        text = "Aucun groupe pour l'instant. Ajoute tes groupes Facebook/WhatsApp avec leur pays pour retrouver leurs annonces.",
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
                                    if (group.network == CommunityNetwork.TELEGRAM_GROUP) {
                                        val scanned = publicTelegramHandle(group.url) != null
                                        Text(
                                            text = if (scanned) "Lu à chaque recherche si le canal est public" else "Lien privé : utilise 🔍 pour capter ses annonces",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (scanned) MojitoGreen else TextSecondary
                                        )
                                    }
                                    Text(group.url, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (group.network.canBeRead) {
                                    IconButton(onClick = { readingGroup = group }, modifier = Modifier.testTag("group_read_${group.id}")) {
                                        Icon(Icons.Filled.TravelExplore, contentDescription = tr("Capter les annonces du groupe dans Flipus"), tint = com.sentinelledigital.autoflip.ui.theme.Primary)
                                    }
                                }
                                IconButton(onClick = { openUrl(group.url) }) {
                                    Icon(Icons.Filled.OpenInNew, contentDescription = tr("Ouvrir le groupe"), tint = MarketCyan)
                                }
                                IconButton(onClick = { groups = CommunityGroupStore.delete(context, group.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = tr("Supprimer le groupe"), tint = com.sentinelledigital.autoflip.ui.theme.AlertRed)
                                }
                            }
                        }
                    }
                }
                readerFeedback?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = com.sentinelledigital.autoflip.ui.theme.Primary)
                }
                Text(
                    text = "Capter un groupe Facebook ou Telegram (même privé) : ajoute-le puis appuie sur 🔍. Il s'ouvre dans Flipus : connecte-toi une fois avec ton compte, fais défiler, et chaque annonce affichée est captée. Flipus ne publie rien, ne like rien et ne fait pas défiler à ta place. WhatsApp : appuie sur l'annonce → Partager → Flipus, ou colle-la ci-dessus.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }

    readingGroup?.let { group ->
        var sessionCount by remember(group.id) { mutableStateOf(0) }
        GroupReaderDialog(
            title = group.name,
            url = group.readerUrl(),
            singlePost = false,
            onCapture = { ad ->
                val post = GroupWatchStore.record(context, ad, "${group.network.label} · ${group.name}")
                if (post != null) {
                    sessionCount++
                    if (autoImport) onImportSharedAds(listOf(ad)) { posts = GroupWatchStore.loadPosts(context) }
                }
                posts = GroupWatchStore.loadPosts(context)
            },
            onAnalyze = {},
            onDismiss = {
                readerFeedback = if (sessionCount > 0) {
                    "$sessionCount annonce(s) captée(s) dans « ${group.name} »" + if (autoImport) " et envoyée(s) dans ton stock." else " : retrouve-les ci-dessus."
                } else "Aucune nouvelle annonce captée dans « ${group.name} »."
                readingGroup = null
            }
        )
    }
}
