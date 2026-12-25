package com.sentinelledigital.autoflip.ui.auth

import android.app.Activity
import android.content.Context
import com.sentinelledigital.autoflip.data.security.UserDataWiper
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.sentinelledigital.autoflip.ui.components.autoFlipFieldColors
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.BullishGreenContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.sentinelledigital.autoflip.R
import com.sentinelledigital.autoflip.data.account.AccountApi
import com.sentinelledigital.autoflip.data.account.AccountDeletion
import com.sentinelledigital.autoflip.data.alerts.FollowedAdvertSync
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.data.security.SafeLinks
import com.sentinelledigital.autoflip.ui.theme.AlertRed
import com.sentinelledigital.autoflip.ui.theme.AlertRedContainer
import com.sentinelledigital.autoflip.ui.theme.BullishGreen
import com.sentinelledigital.autoflip.ui.theme.SignalOrange
import com.sentinelledigital.autoflip.ui.theme.SignalOrangeContainer
import com.sentinelledigital.autoflip.ui.theme.TerminalBorder
import com.sentinelledigital.autoflip.ui.theme.TerminalCard
import com.sentinelledigital.autoflip.ui.theme.TerminalObsidian
import com.sentinelledigital.autoflip.ui.theme.TerminalSurface
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Reads the Google web client ID generated by google-services at runtime.
 * Allows the app to compile and run in open-access mode when no google-services.json is present,
 * instead of failing compilation on a generated R.string field.
 */
private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Connexion Google impossible pour le moment. Réessaie dans un instant.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Connexion Google non disponible sur cette version de l'app. Tu peux continuer sans compte.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Connexion Google impossible pour le moment. Réessaie dans un instant.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Échec de la connexion Google.")
        }
    }
}

fun signOutUser(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    val appContext = context.applicationContext
    scope.launch {
        withContext(NonCancellable) {
            // Block any concurrent or queued sync until FirebaseAuth.signOut() has finished, then
            // delete the device's remote rules while the session is still valid.
            ServerAlertSync.beginSignOut()
            try {
                runCatching { ServerAlertSync.deleteAllRemote(appContext) }.onFailure {
                    Log.w("Auth", "Remote alert cleanup failed: ${it.javaClass.simpleName}")
                }
                runCatching { FollowedAdvertSync.stop(appContext) }
                leaveAccount(appContext, credentialManager)
                onSignOutComplete()
            } finally {
                ServerAlertSync.endSignOut()
            }
        }
    }
}

private suspend fun leaveAccount(appContext: Context, credentialManager: CredentialManager) {
    // Local account data must not survive for the next person signing in on this phone.
    runCatching { UserDataWiper.wipe(appContext) }
    try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
    } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
    } finally {
        Firebase.auth.signOut()
    }
}

/**
 * Erases the account on the server, then signs out. Nothing changes on the phone when the server
 * refuses: the person stays signed in and can try again.
 */
fun deleteAccount(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onDeleted: () -> Unit,
    onFailed: (String) -> Unit
) {
    val appContext = context.applicationContext
    scope.launch {
        withContext(NonCancellable) {
            // No alert sync may recreate a rule while the server erases them.
            ServerAlertSync.beginSignOut()
            try {
                when (val result = AccountApi().deleteAccount()) {
                    is AccountDeletion.Failed -> onFailed(result.message)
                    AccountDeletion.Done -> {
                        // Before signing out: the sign-in screen must not open and offer a new account.
                        onDeleted()
                        leaveAccount(appContext, credentialManager)
                    }
                }
            } finally {
                ServerAlertSync.endSignOut()
            }
        }
    }
}

/** Maps Firebase Auth failures to short French messages. */
private fun authErrorMessage(t: Throwable): String = when (t) {
    is FirebaseAuthWeakPasswordException -> "Mot de passe trop court : 6 caractères minimum."
    is FirebaseAuthUserCollisionException -> "Un compte existe déjà avec cet e-mail. Connecte-toi."
    is FirebaseAuthInvalidUserException -> "Aucun compte avec cet e-mail."
    is FirebaseAuthInvalidCredentialsException -> "E-mail ou mot de passe incorrect."
    is FirebaseNetworkException -> "Pas de connexion internet. Réessaie."
    else -> "Connexion impossible pour le moment. Réessaie."
}

/**
 * Mandatory sign-in gate: e-mail/password (sign in, sign up, reset) and Google.
 * [onContinueWithoutAccount] is only offered when this build has no Firebase configuration,
 * because nobody could sign in at all otherwise.
 */
@Composable
fun AuthScreen(
    isFirebaseReady: Boolean,
    onAuthSuccess: () -> Unit,
    onContinueWithoutAccount: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val googleAvailable = remember(context) { isFirebaseReady && resolveDefaultWebClientId(context) != null }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingAutoSignIn by remember { mutableStateOf(googleAvailable) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (!googleAvailable) return@LaunchedEffect
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            },
            scope = scope
        )
    }

    fun submitEmail() {
        val cleanEmail = email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            errorMessage = "Entre une adresse e-mail valide."
            return
        }
        if (password.length < 6) {
            errorMessage = "Mot de passe : 6 caractères minimum."
            return
        }
        errorMessage = null
        infoMessage = null
        isLoading = true
        scope.launch {
            try {
                if (isSignUp) {
                    Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                    // The free Pro days need a confirmed address. A failure must not block the sign-up.
                    runCatching { Firebase.auth.currentUser?.sendEmailVerification()?.await() }
                } else {
                    Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
                }
                isLoading = false
                onAuthSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Auth", "E-mail auth failed: ${e.javaClass.simpleName}")
                isLoading = false
                errorMessage = authErrorMessage(e)
            }
        }
    }

    fun sendReset() {
        val cleanEmail = email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            errorMessage = "Entre ton e-mail ci-dessus, puis appuie à nouveau sur « Mot de passe oublié »."
            return
        }
        errorMessage = null
        scope.launch {
            try {
                Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
                infoMessage = "E-mail envoyé à $cleanEmail pour choisir un nouveau mot de passe."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = authErrorMessage(e)
            }
        }
    }

    val busy = isLoading || isCheckingAutoSignIn
    val fieldsEnabled = isFirebaseReady && !busy

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TerminalObsidian, TerminalSurface, TerminalObsidian)
                )
            )
            .systemBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                com.sentinelledigital.autoflip.ui.components.FlipusAnimatedLogo(height = 100.dp, shineEveryMs = 6000L)
                Text(
                    text = "Trouve les bonnes affaires auto en Europe",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = TerminalCard),
                border = BorderStroke(1.dp, TerminalBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FeatureRow(Icons.Filled.Search, "Cherche partout d'un coup", "Des centaines de milliers d'annonces, 9 pays, une recherche")
                    FeatureRow(Icons.Filled.Shield, "Évite les arnaques", "On te signale les annonces douteuses")
                    FeatureRow(Icons.Filled.DirectionsCar, "Suis ton stock", "Achats, frais et marges au même endroit")
                }
            }

            if (!isFirebaseReady) {
                AuthNotice(
                    "La connexion n'est pas encore activée sur cette version. Tu peux utiliser l'app sans compte en attendant : tout reste sur ton téléphone.",
                    SignalOrange,
                    SignalOrangeContainer
                )
                Button(
                    onClick = onContinueWithoutAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalOrange,
                        contentColor = TerminalObsidian
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("auth_continue_offline")
                ) {
                    Text("Continuer sans compte", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = TerminalCard),
                border = BorderStroke(1.dp, TerminalBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        AuthModeTab("Connexion", selected = !isSignUp, modifier = Modifier.weight(1f)) {
                            isSignUp = false
                            errorMessage = null
                        }
                        AuthModeTab("Créer un compte", selected = isSignUp, modifier = Modifier.weight(1f)) {
                            isSignUp = true
                            errorMessage = null
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("E-mail") },
                        singleLine = true,
                        enabled = fieldsEnabled,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        shape = RoundedCornerShape(12.dp),
                        colors = autoFlipFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("auth_email")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mot de passe") },
                        singleLine = true,
                        enabled = fieldsEnabled,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitEmail() }),
                        shape = RoundedCornerShape(12.dp),
                        colors = autoFlipFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("auth_password")
                    )

                    errorMessage?.let { AuthNotice(it, AlertRed, AlertRedContainer) }
                    infoMessage?.let { AuthNotice(it, BullishGreen, BullishGreenContainer) }

                    Button(
                        onClick = ::submitEmail,
                        enabled = fieldsEnabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalOrange,
                            contentColor = TerminalObsidian
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("auth_submit")
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = TerminalObsidian,
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Text(
                                text = if (isSignUp) "Créer mon compte" else "Me connecter",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    if (!isSignUp) {
                        TextButton(
                            onClick = ::sendReset,
                            enabled = fieldsEnabled,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) { Text("Mot de passe oublié ?", color = TextSecondary) }
                    }

                    if (googleAvailable) {
                        OutlinedButton(
                            onClick = {
                                errorMessage = null
                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isLoading = false
                                    }
                                )
                            },
                            enabled = !busy,
                            border = BorderStroke(1.dp, TerminalBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_sign_in_button")
                        ) {
                            Text("Continuer avec Google", color = TextPrimary)
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = BullishGreen,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Tes données sont privées : toi seul y as accès",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            TextButton(
                onClick = { SafeLinks.open(context, AccountApi.PRIVACY_URL) },
                modifier = Modifier.testTag("auth_privacy_link")
            ) { Text("Politique de confidentialité", color = TextSecondary) }
        }
    }
}

@Composable
private fun AuthModeTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) SignalOrangeContainer else TerminalSurface,
        border = BorderStroke(1.dp, if (selected) SignalOrange else TerminalBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.height(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) SignalOrange else TextSecondary
            )
        }
    }
}

@Composable
private fun AuthNotice(text: String, textColor: androidx.compose.ui.graphics.Color, container: androidx.compose.ui.graphics.Color) {
    Surface(
        color = container,
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = SignalOrangeContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SignalOrange,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
