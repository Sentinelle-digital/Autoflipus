package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

internal const val AI_TAG = "AutoFlipAiService"
internal const val PRIMARY_TIMEOUT_MS = 25_000L
internal const val FALLBACK_TIMEOUT_MS = 35_000L
internal const val OP_EXTRACTION = "listing_extraction"
internal const val OP_NEGOTIATION = "negotiation"
internal const val OP_LIVE_SEARCH = "live_search"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Helpers partagés par les cas d'usage IA : configuration Firebase absente, erreurs transitoires,
 * exécution avec timeout + repli, mesure de durée et résumé d'erreur lisible sans secret.
 */
internal object AiCallRunner {

    /** True when the optional Firebase AI search cannot run on this build (not a listing source failure). */
    fun isConfigurationError(t: Throwable): Boolean {
        val raw = (t.localizedMessage.orEmpty() + " " + t.cause?.localizedMessage.orEmpty()).lowercase()
        return listOf(
            "not initialized", "firebaseapp", "firebase", "app check",
            "api key", "permission_denied", "permission denied",
            "unauthenticated", "credentials", "no default"
        ).any { it in raw }
    }

    fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        fallbackOnAnyError: Boolean = false,
        onFallback: () -> Unit = {},
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            onFallback()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!fallbackOnAnyError && !isTransientAiFailure(e)) {
                throw e
            }
            onFallback()
            Log.w(AI_TAG, "Primary model failed; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun elapsedSince(startedAt: Long): Long =
        (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)

    fun formatErrorSummary(t: Throwable): String {
        if (isConfigurationError(t)) return "Recherche IA facultative indisponible sur ce build"
        val raw = t.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            "app check" in lower -> "Validation App Check IA non active sur ce build"
            "quota" in lower || "429" in lower -> "Quota IA Google Search atteint"
            "timeout" in lower || "délai" in lower -> "Service IA lent"
            else -> raw.take(90).ifBlank { "Service IA indisponible" }
        }
    }
}

internal fun isAiConfigurationError(t: Throwable): Boolean = AiCallRunner.isConfigurationError(t)
