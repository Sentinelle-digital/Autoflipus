package com.sentinelledigital.autoflip.ui.screens

import com.sentinelledigital.autoflip.ui.theme.PrimaryMuted
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.data.security.AndroidSettings
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.Alignment
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.BorderStroke
import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sentinelledigital.autoflip.data.alerts.SavedSearchStore
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.domain.engine.QuickAlert
import com.sentinelledigital.autoflip.domain.engine.QuickAlertOutcome
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchAlertEngine
import com.sentinelledigital.autoflip.domain.engine.VehicleFilters
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.worker.LiveOffersScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Kept by the screen, not by the list item, so scrolling away does not cancel the sending. */
class QuickAlertState internal constructor(
    private val context: Context,
    private val scope: CoroutineScope
) {
    var isSending by mutableStateOf(false)
        private set
    var savedSearchId by mutableStateOf<String?>(null)
        private set
    var outcome by mutableStateOf<QuickAlertOutcome?>(null)
        private set

    fun save(search: SavedSearch, userId: String, serverAlertsAllowed: Boolean) {
        SavedSearchStore.upsertSearch(context, search)
        LiveOffersScheduler.scheduleIfNeeded(context)
        savedSearchId = search.id
        outcome = null
        isSending = true
        scope.launch {
            try {
                val result = ServerAlertSync.sync(
                    context = context,
                    userId = userId,
                    serverAlertsAllowed = serverAlertsAllowed
                )
                outcome = QuickAlertOutcome.from(result.skipped, result.planBlocked, result.statusBySearch[search.id])
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                outcome = QuickAlertOutcome.PHONE_ONLY_UNREACHABLE
            } finally {
                isSending = false
            }
        }
    }
}

@Composable
fun rememberQuickAlertState(): QuickAlertState {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember { QuickAlertState(context, scope) }
}

/** "M'alerter" button under the search box: saves the current search in one tap. */
@Composable
fun QuickAlertCard(
    state: QuickAlertState,
    query: String,
    countryFilter: String,
    maxBudget: String,
    includeCommercial: Boolean,
    vehicleFilters: VehicleFilters,
    /** Seller, vehicle type, Euro norm, distance: saved searches do not store them, so the alert ignores them. */
    hasOtherFilters: Boolean,
    maxSavedSearches: Int,
    serverAlertUserId: String,
    serverAlertsAllowed: Boolean,
    alertsListOpen: Boolean,
    onToggleAlertsList: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hint by remember(query) { mutableStateOf<String?>(null) }
    var notificationsAllowed by remember {
        mutableStateOf(OfferNotificationManager.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notificationsAllowed = it }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = OfferNotificationManager.hasNotificationPermission(context)
    }

    val filters = SavedSearchAlertEngine.filtersForSave(null, query, countryFilter, maxBudget, includeCommercial, vehicleFilters)
    // Read again after a save, and each time the filters or the alerts list change.
    val existing = remember(filters, state.savedSearchId, state.isSending, alertsListOpen) {
        QuickAlert.findExisting(SavedSearchStore.loadSearches(context), filters)
    }
    val isActive = existing != null && QuickAlert.alertsOnNewAdverts(existing)

    fun activate() {
        if (filters.query.isBlank()) {
            hint = "Tape d'abord une marque ou un modèle, par exemple « volkswagen »."
            return
        }
        val searches = SavedSearchStore.loadSearches(context)
        val current = QuickAlert.findExisting(searches, filters)
        if (current == null && maxSavedSearches > 0 && searches.size >= maxSavedSearches) {
            hint = "Limite du forfait Gratuit atteinte : $maxSavedSearches recherches. Supprime une alerte ou passe à Pro."
            return
        }
        hint = null
        state.save(
            QuickAlert.build(current, filters, SavedSearchStore.newSearchId(), System.currentTimeMillis()),
            serverAlertUserId,
            serverAlertsAllowed
        )
        onSaved()
        notificationsAllowed = OfferNotificationManager.hasNotificationPermission(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = ::activate,
                enabled = !state.isSending,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Primary.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = PrimaryMuted, contentColor = Primary),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1f).height(44.dp).testTag("quick_alert_button")
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        state.isSending -> "Activation…"
                        isActive -> "Alerte active ✓"
                        else -> "M'alerter"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
            TextButton(onClick = onToggleAlertsList, modifier = Modifier.testTag("quick_alert_manage")) {
                Text(if (alertsListOpen) "Fermer" else "Mes alertes")
            }
        }
        val outcome = state.outcome.takeIf { existing != null && existing.id == state.savedSearchId }
        val message = hint ?: outcome?.message
            ?: if (isActive) {
                "Tu surveilles déjà cette recherche. Touche le bouton pour la renvoyer au serveur."
            } else {
                "Reçois une notification dès qu'une nouvelle annonce sort pour cette recherche."
            }
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = when {
                hint != null -> TextPrimary
                outcome?.isServerActive == true -> BullishGreen
                outcome != null -> TextPrimary
                else -> TextSecondary
            },
            modifier = Modifier.testTag("quick_alert_message")
        )
        if (isActive && hasOtherFilters) {
            Text(
                text = "L'alerte garde la recherche, le pays, le prix, l'année, les km, le carburant et la boîte. Le type de vendeur, le type de véhicule, la norme Euro et la distance ne comptent pas.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        if (isActive && !notificationsAllowed) {
            Text(
                text = "Les notifications sont bloquées : tu ne verras les nouvelles annonces que dans l'appli.",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
            TextButton(
                onClick = { AndroidSettings.openNotifications(context) },
                modifier = Modifier.testTag("quick_alert_open_settings")
            ) { Text("Autoriser les notifications") }
        }
    }
}
