package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.SourceFetchReport
import com.sentinelledigital.autoflip.domain.model.SourceStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.GroundingMetadata
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cas d'usage IA « recherche live » : fusionne les sources directes ([LiveMarketplaceFetcher])
 * et Google Search Grounding (modèle principal + repli) pour produire des annonces dédupliquées.
 */
internal class LiveSearchUseCase {

    private companion object {
        /**
         * Google keeps "Grounding with Google Search" for the paid Gemini plan: on the free plan every call
         * is refused (HTTP 429) and uses up the quota of the advert analysis. Turn on with a paid plan only.
         */
        const val GOOGLE_SEARCH_ENABLED = false
    }

    private fun liveWebSearchConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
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

    suspend fun search(
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory = com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory.TOUTES,
        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)? = null
    ): Result<LiveWebSearchResult> {
        val startedAt = System.currentTimeMillis()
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
                        includeCommercial = includeCommercial,
                        category = category,
                        onPartial = onPartialResult
                    )
                }
                val aiDeferred = if (!GOOGLE_SEARCH_ENABLED) null else async {
                    // Direct portal results must not wait long for the optional AI pass.
                    withTimeoutOrNull(8_000L) {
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
                val aiResult = aiDeferred?.await()

                val aiSearch = aiResult?.getOrNull()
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
                // Keep the full scan (up to 300 after the source planner) instead of cutting at 75.
                val mergedListings = (if (pricedOrFb.size >= 5) pricedOrFb else deduped.listings)
                    .sortedByDescending { LiveMarketplaceFetcher.listingRelevanceScore(it) }
                    .take(300)
                Log.d(AI_TAG, "merge direct=${directListings.size} ai=${aiListings.size} deduped=${deduped.listings.size} priced=${pricedOrFb.size} kept=${mergedListings.size}")

                if (mergedListings.isNotEmpty()) {
                    // Direct listings already got image/phone enrichment in the source planner.
                    val toFinalize = if (directListings.isEmpty()) {
                        LiveMarketplaceFetcher.enrichListingsMetadata(mergedListings)
                    } else {
                        mergedListings
                    }
                    val finalListings = toFinalize.map { ListingDataQuality.refreshConfidence(it) }
                    val mergedSources = (
                        aiSearch?.verifiedWebSources.orEmpty() +
                            directSearch?.verifiedWebSources.orEmpty() +
                            finalListings.map { it.sourceDomain.ifBlank { it.sourcePlatform } }
                        ).filter(String::isNotBlank).distinct()

                    val mergedQueries = (
                        aiSearch?.searchQueriesExecuted.orEmpty() +
                            directSearch?.searchQueriesExecuted.orEmpty()
                        ).filter(String::isNotBlank).distinct()

                    val aiFailure = aiResult?.exceptionOrNull()
                    val aiConfigUnavailable = aiSearch == null && aiFailure?.let { isAiConfigurationError(it) } == true
                    val aiReport = if (aiResult == null) null else SourceFetchReport(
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
                            else -> aiFailure?.let { AiCallRunner.formatErrorSummary(it) }.orEmpty()
                        }
                    )

                    AiTelemetry.record(
                        AiCallMetric(OP_LIVE_SEARCH, true, AiCallRunner.elapsedSince(startedAt), false, resultCount = finalListings.size)
                    )
                    Result.success(
                        LiveWebSearchResult(
                            queryUsed = cleanedQuery,
                            listings = finalListings,
                            verifiedWebSources = mergedSources,
                            searchQueriesExecuted = mergedQueries,
                            sourceReports = directSearch?.sourceReports.orEmpty() + listOfNotNull(aiReport),
                            duplicatesMerged = deduped.mergedCount
                        )
                    )
                } else {
                    val directErr = directResult.exceptionOrNull()?.localizedMessage
                    val aiFailure = aiResult?.exceptionOrNull()
                    val aiConfigUnavailable = aiFailure?.let { isAiConfigurationError(it) } == true
                    val aiErr = aiFailure?.let { AiCallRunner.formatErrorSummary(it) }
                    AiTelemetry.record(
                        AiCallMetric(OP_LIVE_SEARCH, false, AiCallRunner.elapsedSince(startedAt), false, "empty_result")
                    )
                    Log.w(AI_TAG, "Both direct & AI search failed/empty. direct=$directErr | ai=$aiErr")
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
            AiTelemetry.record(
                AiCallMetric(OP_LIVE_SEARCH, false, AiCallRunner.elapsedSince(startedAt), false, AiTelemetry.errorKind(t))
            )
            Log.e(AI_TAG, "Live web listing search failed", t)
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

        val output = AiCallRunner.runWithFallback(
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
        val parsedFromJson = LiveSearchParser.parseListingsJsonFromGroundedText(output.text, webChunks)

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
                    val detectedCountry = LiveSearchParser.inferCountryFromDomain(domain)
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
                            sourcePlatform = LiveSearchParser.prettyPlatformName(domain),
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
            LiveSearchParser.extractMarkdownLinksFallback(output.text)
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
}
