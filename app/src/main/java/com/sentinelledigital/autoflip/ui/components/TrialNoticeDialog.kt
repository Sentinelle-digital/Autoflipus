package com.sentinelledigital.autoflip.ui.components

import android.content.Context
import android.util.Log
import androidx.compose.material3.AlertDialog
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.sentinelledigital.autoflip.domain.monetization.TrialNotice
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val PREFS = "autoflip_trial_notices"

/** Messages de l'essai Pro : bienvenue, fin proche, fin. Chacun une seule fois par compte. */
@Composable
fun TrialNoticeDialog(entitlement: UserEntitlement, userId: String) {
    val prefs = LocalContext.current.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var seen by remember(userId) { mutableStateOf(prefs.getStringSet(userId, null).orEmpty().toSet()) }
    val notice = TrialNotice.next(entitlement, System.currentTimeMillis(), seen) ?: return
    val scope = rememberCoroutineScope()
    var emailMessage by remember { mutableStateOf<String?>(null) }

    fun close() {
        seen = seen + notice.key
        // The address still has to be confirmed: ask again at the next start.
        if (!notice.asksEmailCheck) prefs.edit().putStringSet(userId, seen).apply()
    }

    AlertDialog(
        onDismissRequest = ::close,
        modifier = Modifier.testTag("trial_notice"),
        title = { Text(notice.title, color = TextPrimary) },
        text = { Text(emailMessage ?: notice.message, color = TextSecondary) },
        confirmButton = { TextButton(onClick = ::close) { Text("OK", color = SignalOrange) } },
        dismissButton = {
            if (notice.asksEmailCheck && emailMessage == null) {
                TextButton(
                    onClick = {
                        scope.launch {
                            emailMessage = try {
                                checkNotNull(Firebase.auth.currentUser).sendEmailVerification().await()
                                "E-mail envoyé. Touche le lien qu'il contient, puis reviens dans l'appli."
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (e: Exception) {
                                Log.w("Trial", "Verification e-mail failed: ${e.javaClass.simpleName}")
                                "L'e-mail n'est pas parti. Attends quelques minutes et réessaie."
                            }
                        }
                    }
                ) { Text("Renvoyer l'e-mail", color = TextSecondary) }
            }
        },
        containerColor = TerminalCard
    )
}
