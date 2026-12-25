package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.domain.engine.BelgianRegion
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.rememberCoroutineScope
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.data.account.AccountApi
import com.sentinelledigital.autoflip.data.security.SafeLinks
import com.sentinelledigital.autoflip.data.update.AppUpdate
import com.sentinelledigital.autoflip.domain.model.NotificationItem
import com.sentinelledigital.autoflip.domain.model.UserProfile
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.components.AutoFlipFilterChip
import com.sentinelledigital.autoflip.ui.components.AutoFlipPrimaryButton
import com.sentinelledigital.autoflip.ui.components.SectionHeader
import com.sentinelledigital.autoflip.ui.components.StatusPill
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.components.autoFlipFieldColors
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.AlertRedContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import com.sentinelledigital.autoflip.ui.theme.MarketCyan
import com.sentinelledigital.autoflip.ui.theme.MarketCyanContainer
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextMuted
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    userEmail: String?,
    isCloudSynced: Boolean,
    isConnectingGoogle: Boolean,
    googleConnectError: String?,
    notifications: List<NotificationItem>,
    onSaveSettings: (String, String, Double) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onBuildBackupJson: () -> String,
    onImportBackupJson: (String) -> Unit = {},
    /** Renvoie faux (et montre les offres) si l'export n'est pas inclus dans le plan. */
    canExportBackup: () -> Boolean = { true },
    onConnectGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    availableUpdate: AppUpdate? = null,
    isLiveWatchEnabled: Boolean = false,
    lastLiveSyncLabel: String = "En attente",
    onToggleLiveWatch: (Boolean) -> Unit = {},
    onTestPopupNotification: () -> Unit = {},
    entitlement: UserEntitlement = UserEntitlement(),
    usageToday: UsageCounters = UsageCounters(),
    savedSearchCount: Int = 0,
    liveSearchesToday: Int = 0,
    stockCount: Int = 0,
    onRefreshPlan: suspend () -> Unit = {},
    onOpenSources: () -> Unit = {},
    belgianRegion: BelgianRegion = BelgianRegion.WALLONIE_BRUXELLES,
    onBelgianRegionChange: (BelgianRegion) -> Unit = {},
    isFollowedTrackingEnabled: Boolean = true,
    isCheckingFollowed: Boolean = false,
    followedCount: Int = 0,
    onToggleFollowedTracking: (Boolean) -> Unit = {},
    onCheckFollowedNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showWatchHelp by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf(userProfile?.displayName?.takeUnless { it.contains("Accès Ouvert", ignoreCase = true) } ?: "") }
    var defaultMarket by remember { mutableStateOf(userProfile?.defaultMarket ?: "BE") }
    var targetMarginStr by remember { mutableStateOf((userProfile?.targetMarginPercent ?: 15.0).toInt().toString()) }

    LaunchedEffect(userProfile) {
        if (userProfile != null) {
            displayName = userProfile.displayName.takeUnless { it.contains("Accès Ouvert", ignoreCase = true) } ?: ""
            defaultMarket = userProfile.defaultMarket
            targetMarginStr = userProfile.targetMarginPercent.toInt().toString()
        }
    }

    val fileScope = rememberCoroutineScope()
    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            // Building and writing a full backup can take a while on a big stock or a cloud provider: keep it off the UI thread.
            fileScope.launch {
                val written = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = onBuildBackupJson()
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                            ?: error("Fichier inaccessible")
                    }
                }
                Toast.makeText(
                    context,
                    tr(if (written.isSuccess) "Sauvegarde exportée." else "Export impossible : ${written.exceptionOrNull()?.localizedMessage}"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            fileScope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            // Read one byte past the cap to detect oversized files without loading them whole.
                            val bytes = input.readNBytesCompat(MAX_BACKUP_BYTES + 1)
                            if (bytes.size > MAX_BACKUP_BYTES) null else bytes.toString(Charsets.UTF_8)
                        }
                    }.getOrNull()
                }
                if (text.isNullOrBlank()) {
                    Toast.makeText(context, tr("Fichier vide, illisible ou trop volumineux (max 10 Mo)."), Toast.LENGTH_LONG).show()
                } else {
                    pendingImportJson = text
                }
            }
        }
    }
    pendingImportJson?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            title = { Text("Importer cette sauvegarde ?") },
            text = {
                Text(
                    "Les véhicules et tout leur suivi (dépenses, notes, ventes) seront ajoutés " +
                        (if (isCloudSynced) "à ton compte cloud." else "à cet appareil.") +
                        " Les véhicules déjà présents sont ignorés. Les dates d'ajout repartent du jour de l'import."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportJson = null
                        onImportBackupJson(json)
                    },
                    modifier = Modifier.testTag("confirm_import_backup")
                ) { Text("Importer", color = BullishGreen) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportJson = null }) { Text("Annuler", color = TextSecondary) }
            },
            containerColor = TerminalCard
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Mon espace",
                subtitle = if (BuildConfig.AI_ENABLED) "Ton forfait, tes crédits et ton compte" else "Ton forfait et ton compte"
            )
        }

        item {
            AccountDashboard(
                entitlement = entitlement,
                usageToday = usageToday,
                savedSearchCount = savedSearchCount,
                liveSearchesToday = liveSearchesToday,
                stockCount = stockCount,
                isSignedIn = isCloudSynced,
                onRefreshPlan = onRefreshPlan
            )
        }

        // Account & Preferences
        item {
            TerminalCardContainer {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (isCloudSynced) Icons.Filled.CloudDone else Icons.Filled.Person,
                            contentDescription = null,
                            tint = if (isCloudSynced) BullishGreen else SignalOrange
                        )
                        Column {
                            Text(
                                text = userProfile?.displayName
                                    ?.takeUnless { it.isBlank() || it.contains("Accès Ouvert", ignoreCase = true) }
                                    ?: if (isCloudSynced) "Compte Google" else "Sans compte",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (isCloudSynced) {
                                    userEmail ?: "Synchronisation cloud active"
                                } else {
                                    "Sans compte · tout reste sur ton téléphone"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    StatusPill(
                        text = if (isCloudSynced) "Synchro cloud" else "Sans compte",
                        textColor = if (isCloudSynced) BullishGreen else MarketCyan,
                        containerColor = if (isCloudSynced) BullishGreenContainer else MarketCyanContainer
                    )
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Ton nom ou ta société") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = autoFlipFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Où tu revends", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Text("Ça guide tes prix de revente.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("BE" to "Belgique", "DE" to "Allemagne", "FR" to "France", "NL" to "Pays-Bas", "LU" to "Luxembourg", "ES" to "Espagne").forEach { (code, label) ->
                        AutoFlipFilterChip(
                            text = label,
                            selected = defaultMarket == code,
                            onClick = { defaultMarket = code },
                            testTag = "profile_market_$code"
                        )
                    }
                }

                if (defaultMarket == "BE") {
                    Text("Ta région en Belgique", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Text(
                        "Pour la taxe d'immatriculation affichée sur les cartes (info, payée par celui qui immatricule).",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(BelgianRegion.BRUXELLES, BelgianRegion.WALLONIE, BelgianRegion.FLANDRE).forEach { region ->
                            AutoFlipFilterChip(
                                text = region.label,
                                selected = belgianRegion == region,
                                onClick = { onBelgianRegionChange(region) },
                                testTag = "profile_region_${region.name}"
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = targetMarginStr,
                    onValueChange = { targetMarginStr = it.filter(Char::isDigit) },
                    label = { Text("Marge visée (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = autoFlipFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                AutoFlipPrimaryButton(
                    text = "Enregistrer",
                    onClick = {
                        onSaveSettings(
                            displayName,
                            defaultMarket,
                            targetMarginStr.toDoubleOrNull() ?: 15.0
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isCloudSynced) {
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, TerminalBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                    ) {
                        Text("Déconnecter ce compte", color = TextSecondary)
                    }
                    TextButton(
                        onClick = onDeleteAccount,
                        modifier = Modifier.fillMaxWidth().testTag("delete_account_button")
                    ) {
                        Text("Supprimer mon compte", color = AlertRed)
                    }
                } else {
                    OutlinedButton(
                        onClick = onConnectGoogle,
                        enabled = !isConnectingGoogle,
                        border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalOrange),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("optional_google_sign_in_button")
                    ) {
                        if (isConnectingGoogle) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SignalOrange, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Connexion...", color = SignalOrange)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp), tint = SignalOrange)
                            Spacer(Modifier.width(8.dp))
                            Text("Se connecter", color = SignalOrange)
                        }
                    }
                    Text(
                        "Connecte-toi pour garder ton stock et ton forfait sur tous tes appareils.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Linked sources: overview of the sourcing catalog managed from Sourcing.
        item {
            TerminalCardContainer {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = SignalOrange)
                    Text("Sites de recherche", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Text(
                    "On cherche les annonces sur 23 sites dans 6 pays : AutoScout24, 2ememain, Autohero, Kleinanzeigen, Marktplaats, ParuVendu…",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedButton(
                    onClick = onOpenSources,
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth().testTag("profile_sources_button")
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choisir mes sites dans Sourcing", color = SignalOrange)
                }
            }
        }

        // Live Watch, Pop-ups & Usage Limits
        item {
            TerminalCardContainer(borderColor = SignalOrange.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = SignalOrange)
                        Column {
                            Text("Alertes en direct", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = if (isLiveWatchEnabled) "Alertes actives • $lastLiveSyncLabel" else "Alertes en pause • $lastLiveSyncLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isLiveWatchEnabled) BullishGreen else TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = isLiveWatchEnabled,
                        onCheckedChange = onToggleLiveWatch,
                        modifier = Modifier.testTag("settings_live_watch_switch")
                    )
                }

                Text("Nouvelles annonces · $lastLiveSyncLabel", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                TextButton(onClick = { showWatchHelp = !showWatchHelp }) {
                    Text(if (showWatchHelp) "Masquer" else "Comment marchent les alertes", color = MarketCyan)
                }
                AnimatedVisibility(showWatchHelp) {
                    Text(
                        "Quand l'app est ouverte, elle vérifie environ toutes les minutes. Quand elle est fermée, Android vérifie moins souvent (souvent toutes les 15 minutes). Les groupes privés ne sont pas lus automatiquement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                OutlinedButton(
                    onClick = onTestPopupNotification,
                    border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_test_popup_button")
                ) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = SignalOrange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tester une alerte", color = SignalOrange)
                }
            }
        }

        // Followed stock adverts (price drop / removed)
        item {
            TerminalCardContainer(borderColor = MarketCyan.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Suivi des annonces de ton stock", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = when {
                                !isFollowedTrackingEnabled -> "Désactivé"
                                followedCount == 0 -> "Aucune annonce à suivre pour l'instant"
                                else -> "$followedCount annonce(s) suivie(s) • vérif. chaque jour"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isFollowedTrackingEnabled && followedCount > 0) BullishGreen else TextSecondary
                        )
                    }
                    Switch(
                        checked = isFollowedTrackingEnabled,
                        onCheckedChange = onToggleFollowedTracking,
                        modifier = Modifier.testTag("settings_followed_switch")
                    )
                }
                Text(
                    "L'app rouvre les annonces des voitures de ton stock pas encore achetées (à contacter, visite, négo) et te prévient si le prix baisse ou si l'annonce disparaît. Certains sites bloquent cette vérification : dans ce cas rien ne change.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedButton(
                    onClick = onCheckFollowedNow,
                    enabled = !isCheckingFollowed,
                    border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_followed_check_button")
                ) {
                    Text(if (isCheckingFollowed) "Vérification en cours…" else "Vérifier maintenant", color = MarketCyan)
                }
            }
        }

        item { PrivacyCard() }

        // Backup, Optional Cloud Sync & Security Architecture Info
        item {
            TerminalCardContainer {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = BullishGreen)
                    Text("Compte & sauvegarde", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Text(
                    text = if (isCloudSynced) {
                        "Tes données sont synchronisées sur ton compte. Tu peux te déconnecter depuis ton profil."
                    } else {
                        "Tes données restent sur ce téléphone tant que tu n'actives pas la synchro Google."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                if (!googleConnectError.isNullOrBlank()) {
                    Surface(
                        color = AlertRedContainer,
                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = googleConnectError,
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { if (canExportBackup()) backupLauncher.launch("flipus_backup.json") },
                    border = BorderStroke(1.dp, MarketCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = MarketCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Exporter ma sauvegarde", color = MarketCyan)
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    border = BorderStroke(1.dp, BullishGreen.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("import_backup_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, tint = BullishGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Importer une sauvegarde", color = BullishGreen)
                }
                Text(
                    "Astuce : exporte en local, connecte-toi avec Google, puis importe pour passer ton stock sur ton compte.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

            }
        }

        item {
            TerminalCardContainer {
                Text("Flipus ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                if (availableUpdate != null) {
                    AutoFlipPrimaryButton(
                        text = "Installer la version ${availableUpdate.versionName}",
                        onClick = { SafeLinks.open(context, availableUpdate.url) },
                        modifier = Modifier.fillMaxWidth().testTag("settings_update_button")
                    )
                }
                TextButton(
                    onClick = { SafeLinks.open(context, AccountApi.PRIVACY_URL) },
                    modifier = Modifier.testTag("settings_privacy_link")
                ) { Text("Politique de confidentialité", color = MarketCyan) }
            }
        }

        // Notifications are secondary to the professional setup.
        item {
            OutlinedButton(
                onClick = { showNotifications = !showNotifications },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, TerminalBorder)
            ) {
                Text(
                    if (showNotifications) "Masquer les alertes" else "Alertes et historique (${notifications.size})",
                    color = TextSecondary
                )
            }
        }

        if (showNotifications && notifications.isEmpty()) {
            item {
                TerminalCardContainer {
                    Text("Aucune notification enregistrée.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        } else if (showNotifications) {
            items(notifications, key = { it.id }) { notif ->
                TerminalCardContainer(
                    borderColor = if (!notif.readFlag) SignalOrange.copy(alpha = 0.5f) else TerminalBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = if (!notif.readFlag) SignalOrange else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(notif.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        }
                        if (!notif.readFlag) {
                            TextButton(onClick = { onMarkNotificationRead(notif.id) }) {
                                Text("Lu", color = SignalOrange)
                            }
                        }
                    }
                    Text(notif.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
    }
}

private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

/** InputStream.readNBytes needs API 33; this reads at most [limit] bytes on every supported version. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
