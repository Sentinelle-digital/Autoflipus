package com.sentinelledigital.autoflip.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sentinelledigital.autoflip.data.location.NearMeStore
import com.sentinelledigital.autoflip.data.security.AndroidSettings
import com.sentinelledigital.autoflip.data.security.AppLock
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import com.sentinelledigital.autoflip.ui.components.TerminalCardContainer
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.Warning

/** Account tab: lock of the app, and what Flipus may use on the phone, in plain words. */
@Composable
fun PrivacyCard() {
    val context = LocalContext.current
    var lockOn by remember { mutableStateOf(AppLock.isEnabled(context)) }
    var lockAvailable by remember { mutableStateOf(AppLock.isAvailable(context)) }
    var notifications by remember { mutableStateOf(OfferNotificationManager.hasNotificationPermission(context)) }
    var position by remember { mutableStateOf(NearMeStore.hasLocationPermission(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        lockAvailable = AppLock.isAvailable(context)
        notifications = OfferNotificationManager.hasNotificationPermission(context)
        position = NearMeStore.hasLocationPermission(context)
    }

    TerminalCardContainer {
        Text("Sécurité et autorisations", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Verrouiller Flipus", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    text = if (lockAvailable) {
                        "Demande ton empreinte ou ton code à l'ouverture."
                    } else {
                        "Mets d'abord un code ou une empreinte sur ton téléphone."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Switch(
                checked = lockOn && lockAvailable,
                enabled = lockAvailable,
                onCheckedChange = {
                    AppLock.setEnabled(context, it)
                    lockOn = it
                },
                modifier = Modifier.testTag("settings_app_lock_switch")
            )
        }
        PermissionRow(
            title = "Notifications",
            state = if (notifications) "Autorisées" else "Bloquées",
            isGood = notifications,
            why = "Pour te prévenir d'une nouvelle annonce ou d'une baisse de prix.",
            onOpen = { AndroidSettings.openNotifications(context) }
        )
        PermissionRow(
            title = "Position approximative",
            state = if (position) "Autorisée" else "Non utilisée",
            isGood = true,
            why = "Seulement pour « Près de moi ». Elle reste sur ton téléphone.",
            onOpen = { AndroidSettings.openApp(context) }
        )
        Text(
            "Flipus ne demande ni tes contacts, ni tes photos, ni ton micro.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun PermissionRow(title: String, state: String, isGood: Boolean, why: String, onOpen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(state, style = MaterialTheme.typography.labelMedium, color = if (isGood) TextSecondary else Warning)
            }
            Text(why, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        TextButton(onClick = onOpen) { Text("Régler", color = Primary) }
    }
}
