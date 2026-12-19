package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.SourceFetchReport
import com.sentinelledigital.autoflip.domain.model.SourceStatus
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.GroundingMetadata
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AutoFlipAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

data class BilingualNegotiationDraft(
    val frenchMessage: String,
    val dutchMessage: String,
    val negotiationStrategy: String
)

open class AutoFlipAiService {

    companion object {
        /** True when the optional Firebase AI search cannot run on this build (not a listing source failure). */
        internal fun isAiConfigurationError(t: Throwable): Boolean {
            val raw = (t.localizedMessage.orEmpty() + " " + t.cause?.localizedMessage.orEmpty()).lowercase()
            return listOf(
                "not initialized", "firebaseapp", "firebase", "app check",
                "api key", "permission_denied", "permission denied",
                "unauthenticated", "credentials", "no default"
            ).any { it in raw }
        }
    }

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

    private val negotiationSchema = Schema.obj(
        properties = mapOf(
            "frenchMessage" to Schema.string(description = "Message professionnel de négociation et demande de vérifications en français"),
            "dutchMessage" to Schema.string(description = "Message professionnel équivalent en néerlandais (Flandre/Belgique)"),
            "negotiationStrategy" to Schema.string(description = "Conseil tactique concis en français basé sur l'écart prix/km/documents")
        )
    )

    private fun listingConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = listingExtractionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun negotiationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = negotiationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun liveWebSearchConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 8192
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

    private val liveSearchInstruction = content {
        text(
            "Tu es un moteur de veille de petites annonces automobiles et utilitaires/commerce à VENDRE en temps réel pour l'Europe (Belgique, France, Allemagne, Pays-Bas, Luxembourg). " +
                "Utilise obligatoirement Google Search pour trouver UNIQUEMENT de VRAIES annonces de véhicules actuellement à vendre (avec prix et kilométrage) sur les portails classés (autoscout24.be, 2ememain.be, gocar.be, vroom.be, autovlan.be, leboncoin.fr, lacentrale.fr, autoscout24.fr, autosphere.fr, paruvendu.fr, mobile.de, kleinanzeigen.de, autoscout24.de, marktplaats.nl, truckscout24.de). " +
                "INTERDICTION STRICTE d'inclure des articles de presse, actualités auto, essais, guides d'achat, comparatifs ou pages blog/actu. Uniquement des véhicules à vendre."
        )
    }

    private val primaryLiveSearchModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = liveWebSearchConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = liveSearchInstruction
        )
    }

    private val fallbackLiveSearchModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = liveWebSearchConfig(ThinkingLevel.MINIMAL),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = liveSearchInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        fallbackOnAnyError: Boolean = false,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!fallbackOnAnyError && !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model failed; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun extractListingDetails(rawText: String, sourcePlatform: String): Result<ParsedListingDraft> {
        return try {
            val jsonString = runWithFallback(primaryListingModel, fallbackListingModel) { model ->
                val buffer = StringBuilder()
                val prompt = "Plateforme source : $sourcePlatform\n\nTexte de l'annonce :\n$rawText"
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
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

            Result.success(
                ParsedListingDraft(
                    vehicle = vehicle,
                    detectedScamHints = scamHints,
                    extractionSource = "Analyse IA Gemini (Firebase AI Logic)"
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Listing extraction timed out after fallback", e)
            Result.failure(IllegalStateException("L'analyse IA a expiré. Réessayez ou utilisez l'analyse locale."))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Listing extraction failed", t)
            Result.failure(if (t is Exception) t else IllegalStateException(t.localizedMessage ?: "Erreur d'analyse IA."))
        }
    }

    suspend fun generateNegotiationMessages(
        vehicle: Vehicle,
        targetOfferPrice: Double,
        notesContext: String
    ): Result<BilingualNegotiationDraft> {
        return try {
            val jsonString = runWithFallback(primaryNegotiationModel, fallbackNegotiationModel) { model ->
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
                return Result.failure(IllegalStateException("Réponse vide lors de la génération des messages."))
            }

            val obj = JSONObject(jsonString)
            Result.success(
                BilingualNegotiationDraft(
                    frenchMessage = obj.optString("frenchMessage", ""),
                    dutchMessage = obj.optString("dutchMessage", ""),
                    negotiationStrategy = obj.optString("negotiationStrategy", "")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Negotiation message generation timed out", e)
            Result.failure(IllegalStateException("Délai dépassé pour la génération IA. Réessayez."))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Negotiation message generation failed", t)
            Result.failure(if (t is Exception) t else IllegalStateException(t.localizedMessage ?: "Erreur génération IA."))
        }
    }

    open suspend fun searchLiveWebListings(
        query: String,
        countryFilter: String = "Tous",
        maxBudget: String = "",
        includeCommercial: Boolean = true
    ): Result<LiveWebSearchResult> {
        return try {
            val cleanedQuery = query.trim().ifBlank {
                "voitures occasion et utilitaires bonnes affaires"
            }

            coroutineScope {
                val directDeferred = async {
                    LiveMarketplaceFetcher.fetchMultiSiteListings(
                        query = cleanedQuery,
                        countryFilter = countryFilter,
                        maxBudget = maxBudget,
                        includeCommercial = includeCommercial
                    )
                }
                val aiDeferred = async {
                    withTimeoutOrNull(18_000L) {
                        runCatching {
                            fetchViaGoogleSearchGrounding(
                                cleanedQuery = cleanedQuery,
                                countryFilter = countryFilter,
                                maxBudget = maxBudget,
                                includeCommercial = includeCommercial
                            )
                        }
                    } ?: Result.failure(IllegalStateException("Délai dépassé pour Google Search Grounding."))
                }

                val directResult = directDeferred.await()
                val aiResult = aiDeferred.await()

                val aiSearch = aiResult.getOrNull()
                val directSearch = directResult.getOrNull()

                val aiListings = aiSearch?.listings.orEmpty()
                val directListings = directSearch?.listings.orEmpty()

                val aiByUrl = aiListings.associateBy {
                    ListingDedupEngine.canonicalUrl(it.listingUrl)
                }

                val rawMerged = (directListings + aiListings)
                    .asSequence()
                    .filter { it.title.isNotBlank() && it.listingUrl.startsWith("http") }
                    .filterNot {
                        LiveMarketplaceFetcher.isEditorialOrNewsResult(
                            url = it.listingUrl,
                            title = it.title,
                            snippet = it.summary
                        )
                    }
                    .map { item ->
                        val aiMatch = aiByUrl[ListingDedupEngine.canonicalUrl(item.listingUrl)]
                        if (aiMatch != null) {
                            item.copy(
                                imageUrl = item.imageUrl.ifBlank { aiMatch.imageUrl },
                                sellerPhone = item.sellerPhone.ifBlank { aiMatch.sellerPhone },
                                sellerName = item.sellerName.ifBlank { aiMatch.sellerName }
                            )
                        } else {
                            item
                        }
                    }
                    .toList()

                val deduped = ListingDedupEngine.deduplicate(rawMerged)
                val pricedOrFb = deduped.listings.filter {
                    it.askingPrice >= 400.0 || "facebook" in it.sourceDomain.lowercase()
                }
                val mergedListings = (if (pricedOrFb.size >= 5) pricedOrFb else deduped.listings)
                    .sortedByDescending { LiveMarketplaceFetcher.listingRelevanceScore(it) }
                    .take(75)

                if (mergedListings.isNotEmpty()) {
                    val finalListings = LiveMarketplaceFetcher.enrichListingsMetadata(mergedListings)
                        .map { ListingDataQuality.refreshConfidence(it) }
                    val mergedSources = (
                        aiSearch?.verifiedWebSources.orEmpty() +
                            directSearch?.verifiedWebSources.orEmpty() +
                            finalListings.map { it.sourceDomain.ifBlank { it.sourcePlatform } }
                        ).filter(String::isNotBlank).distinct()

                    val mergedQueries = (
                        aiSearch?.searchQueriesExecuted.orEmpty() +
                            directSearch?.searchQueriesExecuted.orEmpty()
                        ).filter(String::isNotBlank).distinct()

                    val aiFailure = aiResult.exceptionOrNull()
                    val aiConfigUnavailable = aiSearch == null && aiFailure?.let { isAiConfigurationError(it) } == true
                    val aiReport = SourceFetchReport(
                        sourceId = "ai_google_search",
                        label = "Recherche IA Google Search",
                        country = countryFilter,
                        status = when {
                            aiSearch != null -> if (aiListings.isEmpty()) SourceStatus.EMPTY else SourceStatus.OK
                            aiConfigUnavailable -> SourceStatus.EMPTY
                            else -> SourceStatus.NETWORK_ERROR
                        },
                        resultCount = aiListings.size,
                        message = when {
                            aiResult.isSuccess -> ""
                            aiConfigUnavailable -> "Recherche IA facultative indisponible sur ce build (sources directes actives)."
                            else -> aiFailure?.let { formatAiErrorSummary(it) }.orEmpty()
                        }
                    )

                    Result.success(
                        LiveWebSearchResult(
                            queryUsed = cleanedQuery,
                            listings = finalListings,
                            verifiedWebSources = mergedSources,
                            searchQueriesExecuted = mergedQueries,
                            sourceReports = directSearch?.sourceReports.orEmpty() + aiReport,
                            duplicatesMerged = deduped.mergedCount
                        )
                    )
                } else {
                    val directErr = directResult.exceptionOrNull()?.localizedMessage
                    val aiFailure = aiResult.exceptionOrNull()
                    val aiConfigUnavailable = aiFailure?.let { isAiConfigurationError(it) } == true
                    val aiErr = aiFailure?.let { formatAiErrorSummary(it) }
                    Log.w(TAG, "Both direct & AI search failed/empty. direct=$directErr | ai=$aiErr")
                    val message = buildString {
                        append(directErr ?: "Aucune annonce trouvée sur les portails web.")
                        if (!aiErr.isNullOrBlank() && !aiConfigUnavailable) {
                            append(" ($aiErr)")
                        }
                    }
                    Result.failure(IllegalStateException(message))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "Live web listing search failed", t)
            Result.failure(if (t is Exception) t else IllegalStateException(t.localizedMessage ?: "Recherche web indisponible."))
        }
    }

    private suspend fun fetchViaGoogleSearchGrounding(
        cleanedQuery: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean
    ): LiveWebSearchResult {
        val marketClause = when (countryFilter.uppercase()) {
            "BE" -> "priorité Belgique (autoscout24.be, 2ememain.be, gocar.be, vroom.be, autovlan.be)"
            "FR" -> "priorité France (leboncoin.fr, lacentrale.fr, autoscout24.fr, autosphere.fr, paruvendu.fr)"
            "DE" -> "priorité Allemagne (autoscout24.de, kleinanzeigen.de, mobile.de, heycar.de)"
            "NL" -> "priorité Pays-Bas (marktplaats.nl, autotrack.nl, autoscout24.nl)"
            else -> "TOUS pays BE, FR, DE, NL, LU : autoscout24.be, 2ememain.be, gocar.be, vroom.be, autovlan.be, leboncoin.fr, lacentrale.fr, autoscout24.fr, autosphere.fr, paruvendu.fr, kleinanzeigen.de, mobile.de, autoscout24.de, marktplaats.nl, truckscout24.de"
        }
        val budgetClause = maxBudget.trim().toIntOrNull()?.let { "Budget max : $it EUR." } ?: ""
        val commercialClause = if (includeCommercial) {
            "Inclure aussi les véhicules utilitaires et de commerce pertinents (fourgons, camionnettes, pick-up, sociétés) si adaptés."
        } else {
            "Véhicules de tourisme uniquement."
        }

        val prompt = buildString {
            appendLine("Recherche sur le web en direct des annonces automobiles ACTUELLES et disponibles en ce moment pour : \"$cleanedQuery\".")
            appendLine("Couverture multi-sites obligatoire : $marketClause.")
            if (budgetClause.isNotBlank()) appendLine(budgetClause)
            appendLine(commercialClause)
            appendLine("Ne te limite surtout pas à mobile.de : mélange plusieurs plateformes (AutoScout24 BE/FR, 2ememain, Leboncoin, La Centrale, Gocar, Vroom, Kleinanzeigen, Marktplaats, mobile.de, etc.).")
            appendLine("Réponds uniquement avec un bloc JSON valide de la forme :")
            appendLine("""{"listings":[{"title":"...","brand":"...","model":"...","version":"...","year":2021,"mileageKm":85000,"fuel":"Diesel","gearbox":"Automatique","powerHp":150,"askingPrice":16900,"originCountry":"BE","location":"Bruxelles","sellerType":"DEALER","sourcePlatform":"AutoScout24.be","listingUrl":"https://...","summary":"Pourquoi l'annonce est pertinente pour l'achat-revente","isCommercialOrUtility":false}]}""")
            appendLine("Règles strictes : utilise uniquement les résultats réels de Google Search. Si une donnée (km ou prix) est absente de l'extrait trouvé, mets 0.")
        }

        data class RawSearchOutput(
            val text: String,
            val grounding: GroundingMetadata?
        )

        val output = runWithFallback(
            primary = primaryLiveSearchModel,
            fallback = fallbackLiveSearchModel,
            fallbackOnAnyError = true
        ) { model ->
            val response = model.generateContent(prompt)
            RawSearchOutput(
                text = response.text.orEmpty(),
                grounding = response.candidates.firstOrNull()?.groundingMetadata
            )
        }

        val webChunks = output.grounding?.groundingChunks?.mapNotNull { it.web }.orEmpty()
        val executedQueries = output.grounding?.webSearchQueries.orEmpty()
        val parsedFromJson = parseListingsJsonFromGroundedText(output.text, webChunks)

        val combinedRaw = buildList {
            addAll(parsedFromJson)
            val existingUrls = parsedFromJson.map { it.listingUrl }.toSet()
            webChunks.forEachIndexed { idx, chunk ->
                val uri = chunk.uri.orEmpty()
                val title = chunk.title.orEmpty()
                val domain = chunk.domain.orEmpty()
                if (uri.isNotBlank() && uri !in existingUrls && parsedFromJson.size + size < 18) {
                    val heuristic = ListingParserEngine.parseFromTextHeuristic(title, domain.ifBlank { "Web" })
                    val v = heuristic.vehicle
                    val detectedCountry = inferCountryFromDomain(domain)
                    add(
                        LiveWebListing(
                            id = "web_${idx}_${uri.hashCode()}",
                            title = title.ifBlank { v.displayTitle },
                            brand = v.brand.takeIf { it != "À préciser" } ?: domain.substringBefore("."),
                            model = v.model.takeIf { it != "À préciser" } ?: "",
                            version = "",
                            year = if (heuristic.hasYear) v.year else 0,
                            mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
                            fuel = if (heuristic.hasFuel) v.fuel else "À vérifier",
                            gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
                            powerHp = if (heuristic.hasPower) v.powerHp else 0,
                            askingPrice = v.askingPrice,
                            originCountry = detectedCountry,
                            location = "",
                            sellerType = v.sellerType,
                            sourcePlatform = prettyPlatformName(domain),
                            sourceDomain = domain,
                            listingUrl = uri,
                            summary = "Résultat de recherche web sur ${domain.ifBlank { "portail auto" }} — ouvrez l'annonce d'origine pour confirmer le prix et le kilométrage.",
                            isCommercialOrUtility = listOf("utilitaire", "fourgon", "camion", "transit", "sprinter", "crafter", "trafic", "berlingo", "partner", "truckscout").any { it in title.lowercase() || it in domain.lowercase() },
                            retrievedAtMs = System.currentTimeMillis(),
                            extractionMethod = "SEARCH_SNIPPET",
                            confidenceScore = 0
                        ).let { ListingDataQuality.refreshConfidence(it) }
                    )
                }
            }
        }

        val combined = (if (combinedRaw.isNotEmpty()) {
            combinedRaw
        } else {
            extractMarkdownLinksFallback(output.text)
        })
            .filterNot { LiveMarketplaceFetcher.isEditorialOrNewsResult(it.listingUrl, it.title, it.summary) }
            .distinctBy { "${it.title.lowercase()}_${it.sourcePlatform.lowercase()}" }

        val verifiedSources = webChunks
            .mapNotNull { it.domain?.takeIf(String::isNotBlank) ?: it.uri?.takeIf(String::isNotBlank) }
            .ifEmpty { combined.map { it.sourceDomain.ifBlank { it.sourcePlatform } } }
            .distinct()

        return LiveWebSearchResult(
            queryUsed = cleanedQuery,
            listings = combined,
            verifiedWebSources = verifiedSources,
            searchQueriesExecuted = executedQueries
        )
    }

    private fun formatAiErrorSummary(t: Throwable): String {
        if (isAiConfigurationError(t)) return "Recherche IA facultative indisponible sur ce build"
        val raw = t.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            "app check" in lower -> "Validation App Check IA non active sur ce build"
            "quota" in lower || "429" in lower -> "Quota IA Google Search atteint"
            "timeout" in lower || "délai" in lower -> "Service IA lent"
            else -> raw.take(90).ifBlank { "Service IA indisponible" }
        }
    }

    private fun parseListingsJsonFromGroundedText(
        rawText: String,
        webChunks: List<com.google.firebase.ai.type.WebGroundingChunk>
    ): List<LiveWebListing> {
        val jsonPayload = extractJsonBlock(rawText) ?: return emptyList()
        return runCatching {
            val arr: JSONArray = if (jsonPayload.startsWith("[")) {
                JSONArray(jsonPayload)
            } else {
                val obj = JSONObject(jsonPayload)
                obj.optJSONArray("listings") ?: obj.optJSONArray("items") ?: JSONArray()
            }

            (0 until arr.length()).mapNotNull { i ->
                val item = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = item.optString("title", "").trim()
                val brand = item.optString("brand", "").trim()
                val model = item.optString("model", "").trim()
                if (title.isBlank() && brand.isBlank()) return@mapNotNull null

                val sourcePlatform = item.optString("sourcePlatform", "").trim()
                val rawUrl = item.optString("listingUrl", "").trim()
                val matchedChunk = webChunks.firstOrNull { chunk ->
                    val dom = chunk.domain.orEmpty().lowercase()
                    val t = chunk.title.orEmpty().lowercase()
                    (sourcePlatform.isNotBlank() && dom.isNotBlank() && (dom in sourcePlatform.lowercase() || sourcePlatform.lowercase().substringBefore(".") in dom)) ||
                        (brand.isNotBlank() && brand.lowercase() in t && model.lowercase() in t)
                } ?: webChunks.getOrNull(i)

                val verifiedUrl = when {
                    rawUrl.startsWith("https://") || rawUrl.startsWith("http://") -> rawUrl
                    else -> matchedChunk?.uri.orEmpty()
                }
                val domain = matchedChunk?.domain.orEmpty().ifBlank { extractDomain(verifiedUrl) }
                val platformLabel = sourcePlatform.ifBlank { prettyPlatformName(domain) }
                val price = item.optDouble("askingPrice", 0.0).let { if (it.isNaN() || it < 0) 0.0 else it }
                val origin = item.optString("originCountry", inferCountryFromDomain(domain)).uppercase()

                LiveWebListing(
                    id = "live_${i}_${(title + platformLabel).hashCode()}",
                    title = title.ifBlank { "$brand $model".trim() },
                    brand = brand.ifBlank { title.split(" ").firstOrNull().orEmpty() },
                    model = model.ifBlank { title.split(" ").drop(1).take(2).joinToString(" ") },
                    version = item.optString("version", ""),
                    year = item.optInt("year", 0).let { if (it in 1950..2035) it else 0 },
                    mileageKm = item.optInt("mileageKm", 0).coerceAtLeast(0),
                    fuel = item.optString("fuel", "À vérifier").ifBlank { "À vérifier" },
                    gearbox = item.optString("gearbox", "À vérifier").ifBlank { "À vérifier" },
                    powerHp = item.optInt("powerHp", 0).coerceAtLeast(0),
                    askingPrice = price,
                    originCountry = origin,
                    location = item.optString("location", ""),
                    sellerType = item.optString("sellerType", "UNKNOWN"),
                    sourcePlatform = platformLabel.ifBlank { "Web Auto" },
                    sourceDomain = domain,
                    listingUrl = verifiedUrl,
                    imageUrl = item.optString("imageUrl", "").trim().takeIf {
                        it.startsWith("http://") || it.startsWith("https://")
                    }.orEmpty(),
                    summary = item.optString("summary", ""),
                    isCommercialOrUtility = item.optBoolean("isCommercialOrUtility", false),
                    retrievedAtMs = System.currentTimeMillis(),
                    extractionMethod = "AI_SEARCH",
                    confidenceScore = 0
                ).let { ListingDataQuality.refreshConfidence(it) }
            }
        }.getOrElse {
            Log.w(TAG, "Failed to parse grounded JSON listings, falling back to groundingChunks", it)
            emptyList()
        }
    }

    private fun extractJsonBlock(text: String): String? {
        val objStart = text.indexOf('{')
        val objEnd = text.lastIndexOf('}')
        if (objStart >= 0 && objEnd > objStart) {
            return text.substring(objStart, objEnd + 1)
        }
        val arrStart = text.indexOf('[')
        val arrEnd = text.lastIndexOf(']')
        if (arrStart >= 0 && arrEnd > arrStart) {
            return text.substring(arrStart, arrEnd + 1)
        }
        return null
    }

    private fun extractDomain(url: String): String {
        return url.removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")
    }

    private fun inferCountryFromDomain(domain: String): String {
        val lower = domain.lowercase()
        return when {
            lower.endsWith(".be") || "2ememain" in lower || "gocar" in lower || "autovlan" in lower -> "BE"
            lower.endsWith(".fr") || "leboncoin" in lower || "lacentrale" in lower || "autosphere" in lower -> "FR"
            lower.endsWith(".de") || "mobile.de" in lower || "kleinanzeigen" in lower -> "DE"
            lower.endsWith(".nl") || "marktplaats" in lower || "autotrack" in lower -> "NL"
            lower.endsWith(".lu") -> "LU"
            else -> "BE"
        }
    }

    private fun prettyPlatformName(domain: String): String {
        val lower = domain.lowercase()
        return when {
            "autoscout24.be" in lower -> "AutoScout24.be"
            "autoscout24.fr" in lower -> "AutoScout24.fr"
            "autoscout24.de" in lower -> "AutoScout24.de"
            "2ememain" in lower || "2dehands" in lower -> "2ememain.be"
            "gocar" in lower -> "Gocar.be"
            "vroom" in lower -> "Vroom.be"
            "autovlan" in lower -> "Autovlan.be"
            "leboncoin" in lower -> "Leboncoin"
            "lacentrale" in lower -> "La Centrale"
            "autosphere" in lower -> "Autosphere"
            "paruvendu" in lower -> "ParuVendu"
            "mobile.de" in lower -> "mobile.de"
            "kleinanzeigen" in lower -> "Kleinanzeigen"
            "marktplaats" in lower -> "Marktplaats.nl"
            "truckscout" in lower -> "TruckScout24"
            "facebook" in lower -> "Facebook Marketplace"
            domain.isNotBlank() -> domain.removePrefix("www.")
            else -> "Web Auto"
        }
    }

    private fun extractMarkdownLinksFallback(rawText: String): List<LiveWebListing> {
        val linkRegex = Regex("""\[([^\]]{3,140})]\((https?://[^)\s]+)\)""")
        return linkRegex.findAll(rawText).take(15).mapIndexed { idx, match ->
            val label = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            val domain = extractDomain(url)
            val heuristic = ListingParserEngine.parseFromTextHeuristic(label, domain.ifBlank { "Web" })
            val v = heuristic.vehicle
            LiveWebListing(
                id = "md_${idx}_${url.hashCode()}",
                title = label,
                brand = v.brand.takeIf { it != "À préciser" } ?: domain.substringBefore("."),
                model = v.model.takeIf { it != "À préciser" } ?: "",
                version = "",
                year = if (heuristic.hasYear) v.year else 0,
                mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
                fuel = if (heuristic.hasFuel) v.fuel else "À vérifier",
                gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
                powerHp = if (heuristic.hasPower) v.powerHp else 0,
                askingPrice = v.askingPrice,
                originCountry = inferCountryFromDomain(domain),
                location = "",
                sellerType = v.sellerType,
                sourcePlatform = prettyPlatformName(domain),
                sourceDomain = domain,
                listingUrl = url,
                summary = "Résultat web trouvé sur ${prettyPlatformName(domain)}.",
                isCommercialOrUtility = listOf("utilitaire", "fourgon", "camion", "transit", "sprinter", "crafter", "trafic", "truckscout").any {
                    it in label.lowercase() || it in domain.lowercase()
                },
                retrievedAtMs = System.currentTimeMillis(),
                extractionMethod = "SEARCH_SNIPPET",
                confidenceScore = 0
            ).let { ListingDataQuality.refreshConfidence(it) }
        }.toList()
    }
}
