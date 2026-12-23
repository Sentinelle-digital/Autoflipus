package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.sentinelledigital.autoflip.domain.engine.QualityRemoval
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Quality agent, AI part: after each search, a small sample of listings (every doubtful one
 * plus a random pick) is read by a light Gemini model, which flags what is not a coherent
 * vehicle sale ad. Only the listing data is sent, never the user's account or stock.
 */
internal class ListingAuditUseCase {

    private val auditSchema = Schema.obj(
        properties = mapOf(
            "verdicts" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Identifiant de l'annonce, recopié tel quel"),
                        "keep" to Schema.boolean(description = "true si c'est une vraie annonce de vente d'un véhicule entier, cohérente"),
                        "reason" to Schema.string(description = "Si keep=false : raison courte en français (ex. « Avis de décès, pas un véhicule »)")
                    )
                )
            )
        )
    )

    private val model: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = auditSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text(
                    "Tu es l'agent qualité de Flipus, une app d'achat-revente de véhicules d'occasion (voitures, motos, " +
                        "scooters, utilitaires, camions, camping-cars, quads) en Belgique et en Europe. Pour chaque annonce, " +
                        "décide si c'est une vraie offre de VENTE d'un véhicule entier. Mets keep=false pour : messages sans " +
                        "rapport (décès, funérailles, fêtes, religion, politique, emploi, logement, animaux, objets divers), " +
                        "demandes d'achat (« je cherche »), rachat de tous véhicules, pièces ou accessoires seuls, locations, " +
                        "mensualités de leasing, arnaques évidentes (prêt d'argent, crypto), et données absurdes (prix ou " +
                        "kilométrage impossibles pour le modèle). En cas de doute raisonnable sur une vraie voiture, garde-la."
                )
            }
        )
    }

    suspend fun audit(listings: List<LiveWebListing>): Result<List<QualityRemoval>> {
        if (listings.isEmpty()) return Result.success(emptyList())
        // No Firebase on this build (or in JVM tests): the rule part of the agent is enough.
        if (runCatching { com.google.firebase.FirebaseApp.getInstance() }.isFailure) return Result.success(emptyList())
        return try {
            val byId = listings.associateBy { it.id }
            val prompt = buildString {
                appendLine("Annonces à contrôler :")
                listings.forEach { l ->
                    appendLine(
                        "- id=${l.id} | titre=${l.title.take(120)} | prix=${l.askingPrice.toInt()} € | année=${l.year} | " +
                            "km=${l.mileageKm} | source=${l.sourcePlatform.ifBlank { l.sourceDomain }} | texte=${l.summary.take(220).replace('\n', ' ')}"
                    )
                }
            }
            val raw = withTimeout(25_000) { model.generateContent(prompt).text.orEmpty() }
            val verdicts = JSONObject(raw).optJSONArray("verdicts")
            val removals = mutableListOf<QualityRemoval>()
            if (verdicts != null) {
                for (i in 0 until verdicts.length()) {
                    val v = verdicts.optJSONObject(i) ?: continue
                    if (v.optBoolean("keep", true)) continue
                    val listing = byId[v.optString("id")] ?: continue
                    removals += QualityRemoval(
                        title = listing.title,
                        source = listing.sourcePlatform.ifBlank { listing.sourceDomain },
                        url = listing.listingUrl,
                        reason = v.optString("reason").ifBlank { "Jugée hors sujet par l'agent IA" },
                        by = "AI"
                    )
                }
            }
            Result.success(removals)
        } catch (e: TimeoutCancellationException) {
            runCatching { Log.w(AI_TAG, "Listing audit timed out") }
            Result.success(emptyList())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // Never block a search because of the audit: the rule part already ran.
            runCatching { Log.w(AI_TAG, "Listing audit skipped: ${t.javaClass.simpleName}") }
            Result.success(emptyList())
        }
    }
}
