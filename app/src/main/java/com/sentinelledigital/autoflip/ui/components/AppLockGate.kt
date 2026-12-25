package com.sentinelledigital.autoflip.ui.components

import android.app.Activity
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sentinelledigital.autoflip.data.security.AppLock
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary

/** Shows [content] only once the phone's fingerprint or code was given, when the lock is on. */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val kept = rememberSaveableStateHolder()
    var locked by remember { mutableStateOf(AppLock.mustAsk(context)) }

    fun hideInRecentApps() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity?.setRecentsScreenshotEnabled(!AppLock.isEnabled(context))
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        AppLock.onReturned()
        locked = AppLock.mustAsk(context)
        hideInRecentApps()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { hideInRecentApps() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { AppLock.onLeft() }

    if (!locked) {
        // The open screen and what was typed come back after the lock.
        kept.SaveableStateProvider("app") { content() }
        return
    }

    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            AppLock.onUnlocked()
            locked = false
        }
    }
    fun ask() {
        val intent = AppLock.askIntent(context, "Flipus", tr("Déverrouille pour ouvrir ton stock et tes marges."))
        if (intent == null) {
            AppLock.onUnlocked()
            locked = false
        } else {
            confirm.launch(intent)
        }
    }
    LaunchedEffect(Unit) { ask() }
    AuroraBackground {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = Primary, modifier = Modifier.size(40.dp))
            Text("Flipus est verrouillé", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
            Text(
                "Utilise l'empreinte ou le code de ton téléphone.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            AutoFlipPrimaryButton(text = "Déverrouiller", onClick = ::ask, testTag = "app_lock_unlock")
        }
    }
}
