package com.sentinelledigital.autoflip.data.monetization

import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

sealed interface BillingPage {
    /** Page Stripe à ouvrir dans le navigateur. En mode test, aucun argent n'est débité. */
    data class Ready(val url: String, val testMode: Boolean) : BillingPage
    data class Unavailable(val message: String) : BillingPage
}

/**
 * Paiements Stripe, toujours créés par le serveur Flipus : l'application ouvre seulement la page
 * reçue et relit ensuite son plan dans Firestore. Aucune clé Stripe ni aucun prix ne part d'ici.
 */
class BillingApi(
    private val config: ServerAlertConfig = ServerAlertSync.config(),
    private val client: OkHttpClient = ServerAlertSync.defaultClient(),
    private val idTokenProvider: suspend () -> String = ServerAlertSync::resolveIdToken
) {
    /** [productId] : voir `OfferCatalog`. */
    suspend fun checkout(productId: String): BillingPage =
        openPage("/v1/billing/checkout", buildJsonObject { put("product", productId) })

    /** Page où le client résilie, change de carte ou télécharge ses factures. */
    suspend fun manageSubscription(): BillingPage = openPage("/v1/billing/portal", buildJsonObject {})

    /** Retire un crédit IA et renvoie le solde ; null si le serveur n'a pas répondu ou refuse. */
    suspend fun consumeCredit(): Int? {
        val response = post("/v1/billing/credits/consume", buildJsonObject {}) ?: return null
        if (response.code == 409) return 0
        return response.body?.get("remaining")?.jsonPrimitive?.intOrNull
    }

    private suspend fun openPage(path: String, body: JsonObject): BillingPage {
        if (!config.isConfigured) return BillingPage.Unavailable(NOT_OPEN)
        val response = post(path, body)
            ?: return BillingPage.Unavailable("Pas de réponse du serveur. Vérifie ta connexion et réessaie.")
        val url = response.body?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        return when {
            response.code in 200..299 && url.startsWith("https://") -> BillingPage.Ready(
                url = url,
                testMode = response.body?.get("test_mode")?.jsonPrimitive?.booleanOrNull == true
            )
            response.code == 401 -> BillingPage.Unavailable("Connecte-toi avec ton compte Google pour continuer.")
            response.code == 404 -> BillingPage.Unavailable("Aucun abonnement trouvé pour ce compte.")
            response.code == 409 -> BillingPage.Unavailable("Tu as déjà un forfait payant actif : rien à acheter.")
            response.code == 503 -> BillingPage.Unavailable(NOT_OPEN)
            else -> BillingPage.Unavailable("Le paiement est indisponible pour le moment. Rien ne t'a été facturé.")
        }
    }

    private class Reply(val code: Int, val body: JsonObject?)

    private suspend fun post(path: String, body: JsonObject): Reply? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(config.baseUrl.trim().trimEnd('/') + path)
                .header("X-API-Key", config.apiKey)
                .header("Authorization", "Bearer ${idTokenProvider()}")
                .post(body.toString().toRequestBody(JSON_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                Reply(response.code, runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull())
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val NOT_OPEN = "Le paiement en ligne n'est pas encore ouvert. Rien ne t'a été facturé."
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Faux dans la version Play Store : Google y interdit d'envoyer vers un autre paiement. */
        val webPaymentsAllowed: Boolean get() = BuildConfig.WEB_PAYMENTS_ALLOWED
    }
}
