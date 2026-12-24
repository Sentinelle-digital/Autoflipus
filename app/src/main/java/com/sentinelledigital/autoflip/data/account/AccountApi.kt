package com.sentinelledigital.autoflip.data.account

import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface AccountDeletion {
    data object Done : AccountDeletion
    data class Failed(val message: String) : AccountDeletion
}

/**
 * Suppression du compte par le serveur Flipus : abonnement Stripe, alertes, données Firestore, puis
 * identifiants de connexion. L'application ne pourrait pas tout effacer elle-même : le plan, les
 * crédits et les compteurs du jour lui sont interdits en écriture par les règles Firestore.
 */
class AccountApi(
    private val config: ServerAlertConfig = ServerAlertSync.config(),
    client: OkHttpClient = ServerAlertSync.defaultClient(),
    private val idTokenProvider: suspend () -> String = ServerAlertSync::resolveIdToken
) {
    // The server erases a big stock page by page before it answers.
    private val client = client.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()

    suspend fun deleteAccount(): AccountDeletion {
        if (!config.isConfigured) return AccountDeletion.Failed(BY_MAIL)
        val code = withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(config.baseUrl.trim().trimEnd('/') + "/v1/account")
                    .header("X-API-Key", config.apiKey)
                    .header("Authorization", "Bearer ${idTokenProvider()}")
                    .delete()
                    .build()
                client.newCall(request).execute().use { it.code }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                NO_ANSWER
            }
        }
        return when (code) {
            in 200..299 -> AccountDeletion.Done
            NO_ANSWER -> AccountDeletion.Failed("Pas de réponse du serveur. Vérifie ta connexion et réessaie.")
            401 -> AccountDeletion.Failed("Ta connexion a expiré. Déconnecte-toi, reconnecte-toi, puis réessaie.")
            404, 405 -> AccountDeletion.Failed(BY_MAIL)
            else -> AccountDeletion.Failed(
                "La suppression n'a pas pu se terminer. Réessaie dans quelques minutes : elle reprendra où elle " +
                    "s'est arrêtée. Si ça continue, écris à $CONTACT_EMAIL."
            )
        }
    }

    companion object {
        const val CONTACT_EMAIL = "contact@flipus.be"
        const val PRIVACY_URL = "https://flipus.be/confidentialite"
        private const val NO_ANSWER = 0
        private const val BY_MAIL = "La suppression n'est pas disponible dans cette version. Écris à $CONTACT_EMAIL " +
            "depuis l'adresse de ton compte et on le supprime pour toi."
    }
}
