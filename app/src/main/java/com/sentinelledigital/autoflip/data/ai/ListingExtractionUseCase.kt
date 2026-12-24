package com.sentinelledigital.autoflip.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONObject

/**
 * Cas d'usage IA « extraction d'annonce » : texte brut → [ParsedListingDraft] (véhicule,
 * signaux de vigilance, champs manquants), avec modèle principal, repli et télémétrie.
 */
internal class ListingExtractionUseCase {

    private val listingExtractionSchema = Schema.obj(
        properties = mapOf(
            "brand" to Schema.string(description = "Marque du véhicule (ex: Volkswagen, BMW)"),
            "model" to Schema.string(description = "Modèle (ex: Golf, 320d)"),
            "version" to Schema.string(description = "Finition / version exacte"),
            "year" to Schema.integer(description = "Année de première immatriculation (ex: 2021)"),
            "mileageKm" to Schema.integer(description = "Kilométrage en km (entier)"),
            "engine" to Schema.string(description = "Cylindrée / motorisation (ex: 2.0 TDI)"),
            "fuel" to Schema.string(description = "Essence, Diesel, Hybride, Électrique, ou À vérifier"),
            "powerHp" to Schema.integer(description = "Puissance en chevaux DIN (ch/cv)"),
            "gearbox" to Schema.string(description = "Manuelle, Automatique, ou À vérifier"),
            "euroStandard" to Schema.string(description = "Norme Euro (ex: Euro 6d) ou Inconnue"),
            "askingPrice" to Schema.double(description = "Prix demandé en EUR"),
            "originCountry" to Schema.enumeration(listOf("BE", "FR", "DE", "OTHER"), description = "Pays probable de l'annonce"),
            "location" to Schema.string(description = "Ville ou région indiquée"),
            "sellerType" to Schema.enumeration(listOf("PRIVATE", "DEALER", "UNKNOWN"), description = "Type de vendeur"),
            "vin" to Schema.string(description = "Numéro VIN 17 caractères si présent, sinon vide"),
            "equipment" to Schema.array(items = Schema.string(), description = "Liste des équipements principaux détectés"),
            "missingFields" to Schema.array(items = Schema.string(), description = "Données importantes absentes ou incertaines dans l'annonce"),
            "scamHints" to Schema.array(items = Schema.string(), description = "Signaux factuels de vigilance détectés dans le texte (acompte, livraison, urgence, prix suspect)")
        ),
        optionalProperties = listOf("version", "engine", "vin", "location")
    )

    private fun listingConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = listingExtractionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryListingModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = listingConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "Tu es un assistant expert en négoce automobile BE/FR/DE. " +
                        "Extrais uniquement les informations factuelles présentes dans l'annonce fournie. " +
                        "Ne devine jamais un VIN ou un prix absent : place les données manquantes ou incertaines dans missingFields. " +
                        "Pour scamHints, ne signale que des indices vérifiables dans le texte (ex: demande d'acompte, paiement hors circuit, urgence, livraison douteuse) et jamais l'origine ou la nationalité d'une personne."
                )
            }
        )
    }

    private val fallbackListingModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = listingConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "Tu es un assistant expert en négoce automobile BE/FR/DE. " +
                        "Extrais uniquement les informations factuelles présentes dans l'annonce fournie et liste les données absentes dans missingFields."
                )
            }
        )
    }

    suspend fun extract(rawText: String, sourcePlatform: String): Result<ParsedListingDraft> =
        run(
            prompt = content { text("Plateforme source : $sourcePlatform\n\nTexte de l'annonce :\n$rawText") },
            rawText = rawText,
            sourcePlatform = sourcePlatform
        )

    suspend fun extractFromScreenshot(screenshot: Bitmap): Result<ParsedListingDraft> =
        run(
            prompt = content {
                image(screenshot)
                text("Cette capture d'écran montre une annonce de véhicule. Lis l'annonce affichée et ignore les menus et les autres annonces.")
            },
            rawText = "",
            sourcePlatform = "Capture d'écran"
        )

    private suspend fun run(prompt: Content, rawText: String, sourcePlatform: String): Result<ParsedListingDraft> {
        val startedAt = System.currentTimeMillis()
        var usedFallback = false
        return try {
            val jsonString = AiCallRunner.runWithFallback(
                primaryListingModel,
                fallbackListingModel,
                onFallback = { usedFallback = true }
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                AiTelemetry.record(
                    AiCallMetric(OP_EXTRACTION, false, AiCallRunner.elapsedSince(startedAt), usedFallback, "empty_response")
                )
                return Result.failure(IllegalStateException("Réponse vide du modèle d'analyse."))
            }

            val obj = JSONObject(jsonString)
            val equipmentArr = obj.optJSONArray("equipment")
            val equipment = buildList {
                if (equipmentArr != null) {
                    for (i in 0 until equipmentArr.length()) {
                        equipmentArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            val missingArr = obj.optJSONArray("missingFields")
            val missingFields = buildList {
                if (missingArr != null) {
                    for (i in 0 until missingArr.length()) {
                        missingArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            val scamArr = obj.optJSONArray("scamHints")
            val scamHints = buildList {
                if (scamArr != null) {
                    for (i in 0 until scamArr.length()) {
                        scamArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }

            val askingPrice = obj.optDouble("askingPrice", 0.0).let { if (it.isNaN()) 0.0 else it }
            val vehicle = Vehicle(
                brand = obj.optString("brand", "À préciser").ifBlank { "À préciser" },
                model = obj.optString("model", "À préciser").ifBlank { "À préciser" },
                version = obj.optString("version", ""),
                year = obj.optInt("year", 2020).coerceIn(1950, 2035),
                mileageKm = obj.optInt("mileageKm", 0).coerceAtLeast(0),
                engine = obj.optString("engine", ""),
                fuel = obj.optString("fuel", "À vérifier").ifBlank { "À vérifier" },
                powerHp = obj.optInt("powerHp", 0).coerceAtLeast(0),
                gearbox = obj.optString("gearbox", "À vérifier").ifBlank { "À vérifier" },
                euroStandard = obj.optString("euroStandard", "Inconnue").ifBlank { "Inconnue" },
                originCountry = obj.optString("originCountry", "BE").ifBlank { "BE" },
                location = obj.optString("location", ""),
                sellerType = obj.optString("sellerType", "UNKNOWN").ifBlank { "UNKNOWN" },
                askingPrice = askingPrice,
                negotiatedPrice = (askingPrice * 0.94).toInt().toDouble(),
                vin = obj.optString("vin", ""),
                sourcePlatform = sourcePlatform,
                sellerPhone = LiveMarketplaceFetcher.extractSellerPhone(rawText),
                equipment = equipment,
                missingFields = missingFields
            )

            AiTelemetry.record(AiCallMetric(OP_EXTRACTION, true, AiCallRunner.elapsedSince(startedAt), usedFallback))
            Result.success(
                ParsedListingDraft(
                    vehicle = vehicle,
                    detectedScamHints = scamHints,
                    extractionSource = "Analyse IA Gemini (Firebase AI Logic)",
                    hasYear = obj.optInt("year", 0) > 0,
                    hasMileage = vehicle.mileageKm > 0,
                    hasPrice = askingPrice > 0,
                    hasPower = vehicle.powerHp > 0,
                    hasFuel = vehicle.fuel != "À vérifier",
                    hasGearbox = vehicle.gearbox != "À vérifier"
                )
            )
        } catch (e: TimeoutCancellationException) {
            AiTelemetry.record(AiCallMetric(OP_EXTRACTION, false, AiCallRunner.elapsedSince(startedAt), usedFallback, "timeout"))
            Log.e(AI_TAG, "Listing extraction timed out after fallback", e)
            Result.failure(IllegalStateException("L'analyse IA a expiré. Réessayez ou utilisez l'analyse locale."))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AiTelemetry.record(
                AiCallMetric(OP_EXTRACTION, false, AiCallRunner.elapsedSince(startedAt), usedFallback, AiTelemetry.errorKind(t))
            )
            Log.e(AI_TAG, "Listing extraction failed", t)
            Result.failure(if (t is Exception) t else IllegalStateException(t.localizedMessage ?: "Erreur d'analyse IA."))
        }
    }
}
