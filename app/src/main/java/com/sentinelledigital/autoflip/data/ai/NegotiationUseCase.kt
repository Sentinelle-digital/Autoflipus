package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONObject

/**
 * Cas d'usage IA « négociation » : véhicule + offre cible → messages FR/NL et stratégie
 * ([BilingualNegotiationDraft]), avec modèle principal, repli et télémétrie.
 */
internal class NegotiationUseCase {

    private val negotiationSchema = Schema.obj(
        properties = mapOf(
            "frenchMessage" to Schema.string(description = "Message professionnel de négociation et demande de vérifications en français"),
            "dutchMessage" to Schema.string(description = "Message professionnel équivalent en néerlandais (Flandre/Belgique)"),
            "negotiationStrategy" to Schema.string(description = "Conseil tactique concis en français basé sur l'écart prix/km/documents")
        )
    )

    private fun negotiationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = negotiationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryNegotiationModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = negotiationConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "Tu rédiges des messages de négociation automobile réalistes, courtois, directs et opérationnels en français et en néerlandais (pour la Belgique), adaptés à un acheteur-revendeur professionnel."
                )
            }
        )
    }

    private val fallbackNegotiationModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = negotiationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "Tu rédiges des messages de négociation automobile professionnels et courtois en français et en néerlandais."
                )
            }
        )
    }

    suspend fun generate(
        vehicle: Vehicle,
        targetOfferPrice: Double,
        notesContext: String
    ): Result<BilingualNegotiationDraft> {
        val startedAt = System.currentTimeMillis()
        var usedFallback = false
        return try {
            val jsonString = AiCallRunner.runWithFallback(
                primaryNegotiationModel,
                fallbackNegotiationModel,
                onFallback = { usedFallback = true }
            ) { model ->
                val buffer = StringBuilder()
                val prompt = buildString {
                    appendLine("Véhicule : ${vehicle.displayTitle} (${vehicle.year}, ${vehicle.mileageKm} km, ${vehicle.fuel}, ${vehicle.gearbox})")
                    appendLine("Pays / localisation : ${vehicle.originCountry} ${vehicle.location}")
                    appendLine("Prix demandé : ${vehicle.askingPrice.toInt()} €")
                    appendLine("Offre cible acheteur : ${targetOfferPrice.toInt()} €")
                    if (vehicle.missingFields.isNotEmpty()) {
                        appendLine("Points à clarifier : ${vehicle.missingFields.joinToString(", ")}")
                    }
                    if (notesContext.isNotBlank()) {
                        appendLine("Contexte / réparations estimées : $notesContext")
                    }
                    appendLine("Rédige un message poli mais ferme pour obtenir un rendez-vous, demander VIN/Car-Pass/factures, et proposer l'offre cible sans agressivité.")
                }
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                AiTelemetry.record(
                    AiCallMetric(OP_NEGOTIATION, false, AiCallRunner.elapsedSince(startedAt), usedFallback, "empty_response")
                )
                return Result.failure(IllegalStateException("Réponse vide lors de la génération des messages."))
            }

            val obj = JSONObject(jsonString)
            AiTelemetry.record(AiCallMetric(OP_NEGOTIATION, true, AiCallRunner.elapsedSince(startedAt), usedFallback))
            Result.success(
                BilingualNegotiationDraft(
                    frenchMessage = obj.optString("frenchMessage", ""),
                    dutchMessage = obj.optString("dutchMessage", ""),
                    negotiationStrategy = obj.optString("negotiationStrategy", "")
                )
            )
        } catch (e: TimeoutCancellationException) {
            AiTelemetry.record(AiCallMetric(OP_NEGOTIATION, false, AiCallRunner.elapsedSince(startedAt), usedFallback, "timeout"))
            Log.e(AI_TAG, "Negotiation message generation timed out", e)
            Result.failure(IllegalStateException("Délai dépassé pour la génération IA. Réessayez."))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AiTelemetry.record(
                AiCallMetric(OP_NEGOTIATION, false, AiCallRunner.elapsedSince(startedAt), usedFallback, AiTelemetry.errorKind(t))
            )
            Log.e(AI_TAG, "Negotiation message generation failed", t)
            Result.failure(if (t is Exception) t else IllegalStateException(t.localizedMessage ?: "Erreur génération IA."))
        }
    }
}
