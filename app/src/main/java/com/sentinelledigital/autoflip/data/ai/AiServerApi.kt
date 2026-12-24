package com.sentinelledigital.autoflip.data.ai

import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

/** [kind]: see [AiTelemetry.errorKind]. The message can be shown to the person. */
class AiServerException(val kind: String, message: String) : IOException(message)

/**
 * AI analyses run on the Flipus server, which holds the prompts and counts every call on the
 * account's daily allowance or credits. The phone never talks to the AI provider itself.
 */
class AiServerApi(
    private val config: ServerAlertConfig = ServerAlertSync.config(),
    client: OkHttpClient = ServerAlertSync.defaultClient(),
    private val idTokenProvider: suspend () -> String = ServerAlertSync::resolveIdToken
) {
    // The server tries a second model when the first one is slow.
    private val client = client.newBuilder()
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    /** [kind]: listing, screenshot, negotiation or audit. Throws [AiServerException]. */
    suspend fun run(kind: String, payload: JSONObject): JSONObject {
        if (!config.isConfigured) throw AiServerException("other", UNAVAILABLE)
        val idToken = idTokenProvider()
        if (idToken.isBlank()) throw AiServerException("auth", SIGN_IN)
        val (code, body) = withContext(Dispatchers.IO) { post(kind, payload, idToken) }
        val answer = runCatching { JSONObject(body) }.getOrNull()
        if (code == 200) {
            return answer?.optJSONObject("result")
                ?: throw AiServerException("invalid_response", "Réponse illisible du serveur. Réessaie.")
        }
        throw refusal(code, answer?.optString("detail").orEmpty())
    }

    private fun post(kind: String, payload: JSONObject, idToken: String): Pair<Int, String> {
        val request = Request.Builder()
            .url(config.baseUrl.trim().trimEnd('/') + "/v1/ai/$kind")
            .header("X-API-Key", config.apiKey)
            .header("Authorization", "Bearer $idToken")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        return try {
            client.newCall(request).execute().use { it.code to it.body?.string().orEmpty() }
        } catch (_: InterruptedIOException) {
            throw AiServerException("timeout", "L'IA met trop de temps à répondre. Réessaie.")
        } catch (_: IOException) {
            throw AiServerException("other", "Pas de réponse du serveur. Vérifie ta connexion et réessaie.")
        }
    }

    private fun refusal(code: Int, detail: String): AiServerException = when {
        code == 401 -> AiServerException("auth", SIGN_IN)
        code == 403 -> AiServerException("quota", "Cette analyse est incluse dans le forfait Pro.")
        detail == "too_fast" -> AiServerException("quota", "Trop d'analyses d'un coup. Attends une minute.")
        code == 429 -> AiServerException("quota", "Tu as atteint la limite d'analyses IA du jour.")
        else -> AiServerException("other", UNAVAILABLE)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 60L
        const val UNAVAILABLE = "L'IA est indisponible pour le moment. Réessaie plus tard."
        const val SIGN_IN = "Reconnecte-toi à ton compte pour utiliser l'IA."
        val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
