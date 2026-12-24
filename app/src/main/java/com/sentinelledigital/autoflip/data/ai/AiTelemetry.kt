package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException

/** Un appel IA mesuré : opération, résultat, durée, repli éventuel et cause d'échec. */
data class AiCallMetric(
    val operation: String,
    val success: Boolean,
    val durationMs: Long,
    val usedFallback: Boolean,
    val errorKind: String = "",
    val resultCount: Int = 0
)

/** Vue agrégée des derniers appels IA, pour un diagnostic ou un futur envoi de métriques. */
data class AiMetricsSnapshot(
    val totalCalls: Int,
    val successCalls: Int,
    val fallbackCalls: Int,
    val failureCalls: Int,
    val failureRatePercent: Int,
    val averageDurationMs: Long,
    val failuresByKind: Map<String, Int>
)

/**
 * Journal structuré et métriques en mémoire des appels IA (extraction, négociation, recherche).
 * Aucun texte d'annonce, token ou secret n'est journalisé : seulement le type d'opération,
 * le résultat, la durée et la cause d'échec.
 *
 * TODO(metrics): envoyer périodiquement [snapshot] vers un backend d'observabilité si besoin.
 */
object AiTelemetry {
    private const val TAG = "AutoFlipAi"
    private const val MAX_EVENTS = 200

    private val events = ArrayDeque<AiCallMetric>()

    fun record(metric: AiCallMetric) {
        synchronized(events) {
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(metric)
        }
        Log.i(
            TAG,
            "ai_call operation=${metric.operation} success=${metric.success} durationMs=${metric.durationMs} " +
                "fallback=${metric.usedFallback} resultCount=${metric.resultCount} " +
                "errorKind=${metric.errorKind.ifBlank { "none" }}"
        )
    }

    fun snapshot(): AiMetricsSnapshot {
        val copy = synchronized(events) { events.toList() }
        val total = copy.size
        val failures = copy.filter { !it.success }
        return AiMetricsSnapshot(
            totalCalls = total,
            successCalls = copy.count { it.success },
            fallbackCalls = copy.count { it.usedFallback },
            failureCalls = failures.size,
            failureRatePercent = if (total == 0) 0 else (failures.size * 100) / total,
            averageDurationMs = if (total == 0) 0L else copy.sumOf { it.durationMs } / total,
            failuresByKind = failures.groupingBy { it.errorKind.ifBlank { "unknown" } }.eachCount()
        )
    }

    fun reset() {
        synchronized(events) { events.clear() }
    }

    /** Classe une erreur IA sans exposer le message brut (qui peut contenir des détails internes). */
    fun errorKind(t: Throwable?): String {
        if (t == null) return ""
        if (t is RequestTimeoutException) return "timeout"
        if (t is QuotaExceededException) return "quota"
        val lower = (t.localizedMessage.orEmpty() + " " + t.cause?.localizedMessage.orEmpty()).lowercase()
        return when {
            "app check" in lower || "permission" in lower || "unauthenticated" in lower ||
                "api key" in lower || "credential" in lower -> "auth"
            "timeout" in lower || "timed out" in lower || "expiré" in lower ||
                "expirée" in lower || "délai" in lower -> "timeout"
            "quota" in lower || "429" in lower || "resource exhausted" in lower -> "quota"
            t is org.json.JSONException || "json" in lower || "parse" in lower -> "invalid_response"
            else -> "other"
        }
    }

    /** Raison courte et lisible d'un échec IA, affichée quand l'analyse locale prend le relais. */
    fun userReason(t: Throwable?): String = when (errorKind(t)) {
        "auth" -> "Google a refusé l'accès (App Check)"
        "quota" -> "quota Google atteint, réessaie plus tard"
        "timeout" -> "réponse trop lente"
        "invalid_response" -> "réponse illisible"
        else -> "service injoignable"
    }
}
