package com.sentinelledigital.autoflip.data.monetization

import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

sealed interface TrialAnswer {
    /** [openEnded] : Pro n'est pas encore en vente, l'essai continue après [endsAtMs]. */
    data class Given(val endsAtMs: Long, val openEnded: Boolean) : TrialAnswer
    data object EmailNotVerified : TrialAnswer

    /** Forfait payant, ou essai fermé. */
    data object None : TrialAnswer
    data object NoAnswer : TrialAnswer
}

/** Essai Pro offert : c'est le serveur qui le donne, une fois par adresse e-mail, jamais le téléphone. */
class TrialApi(
    private val config: ServerAlertConfig = ServerAlertSync.config(),
    client: OkHttpClient = ServerAlertSync.defaultClient(),
    private val idTokenProvider: suspend () -> String = ServerAlertSync::resolveIdToken
) {
    // Asked while the app starts: a slow server must not hold the plan for long.
    private val client = client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()

    /** Démarre l'essai, ou relit celui que ce compte a déjà. */
    suspend fun startOrRead(): TrialAnswer {
        if (!config.isConfigured) return TrialAnswer.NoAnswer
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(config.baseUrl.trim().trimEnd('/') + "/v1/account/trial")
                    .header("X-API-Key", config.apiKey)
                    .header("Authorization", "Bearer ${idTokenProvider()}")
                    .post(ByteArray(0).toRequestBody())
                    .build()
                client.newCall(request).execute().use { parse(it.code, it.body?.string().orEmpty()) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                TrialAnswer.NoAnswer
            }
        }
    }

    private fun parse(code: Int, text: String): TrialAnswer {
        val body = Json.parseToJsonElement(text).jsonObject
        if (code == 403) {
            return when (body["detail"]?.jsonPrimitive?.contentOrNull) {
                "email_not_verified" -> TrialAnswer.EmailNotVerified
                "trial_closed" -> TrialAnswer.None
                else -> TrialAnswer.NoAnswer
            }
        }
        if (code != 200) return TrialAnswer.NoAnswer
        val endsAtMs = body["trial_ends_at_ms"]?.jsonPrimitive?.longOrNull ?: return TrialAnswer.None
        return TrialAnswer.Given(endsAtMs, body["open_ended"]?.jsonPrimitive?.booleanOrNull == true)
    }
}

/**
 * Ajoute au plan lu dans Firestore ce que le serveur dit de l'essai. Sans réponse, on garde la
 * dernière connue ([cached]) : une panne du serveur ne doit pas couper un essai prolongé.
 */
internal fun UserEntitlement.withTrial(answer: TrialAnswer, cached: UserEntitlement?): UserEntitlement = when (answer) {
    is TrialAnswer.Given -> copy(trialEndsAtMs = answer.endsAtMs, trialOpenEnded = answer.openEnded)
    TrialAnswer.EmailNotVerified -> copy(trialNeedsEmail = true)
    TrialAnswer.None -> this
    TrialAnswer.NoAnswer ->
        if (trialEndsAtMs > 0L && cached != null && cached.trialEndsAtMs >= trialEndsAtMs) {
            copy(trialEndsAtMs = cached.trialEndsAtMs, trialOpenEnded = cached.trialOpenEnded)
        } else {
            this
        }
}
