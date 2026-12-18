package com.example.data.marketplace

import android.util.Log
import com.example.domain.engine.ListingDataQuality
import com.example.domain.engine.ListingDedupEngine
import com.example.domain.engine.ListingParserEngine
import com.example.domain.engine.SourcingCriteriaParser
import com.example.domain.marketplace.SourceKind
import com.example.domain.model.LiveWebListing
import com.example.domain.model.LiveWebSearchResult
import com.example.domain.model.SourceFetchReport
import com.example.domain.model.SourceStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

private const val TAG = "LiveMarketplaceFetcher"

/**
 * Fetches real, current automotive & commercial listings over HTTPS from public
 * European portals (JSON-LD / Next.js SSR / HTML cards) and public web search RSS/HTML feeds.
 * Never fabricates or mocks listings.
 */
object LiveMarketplaceFetcher {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .callTimeout(11, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private data class HttpFetchResult(val code: Int?, val body: String?, val error: String?)

    private class SourceFetchException(
        val status: SourceStatus,
        val httpCode: Int? = null,
        override val message: String
    ) : Exception(message)

    private data class SourceTask(
        val id: String,
        val label: String,
        val country: String,
        val block: suspend () -> List<LiveWebListing>
    )

    private data class SourceOutcome(
        val listings: List<LiveWebListing>,
        val report: SourceFetchReport
    )

    private fun nowMs(): Long = System.currentTimeMillis()

    private fun stampListing(
        listing: LiveWebListing,
        method: String,
        retrievedAtMs: Long = nowMs(),
        publishedAtMs: Long = listing.publishedAtMs
    ): LiveWebListing {
        val withMeta = listing.copy(
            extractionMethod = method,
            retrievedAtMs = retrievedAtMs,
            publishedAtMs = publishedAtMs
        )
        return ListingDataQuality.refreshConfidence(withMeta)
    }

    private fun isGenericBrowseQuery(query: String): Boolean {
        val lower = query.trim().lowercase()
        return lower.isBlank() ||
            "bonnes affaires" in lower ||
            lower in setOf(
                "voiture occasion",
                "voitures occasion",
                "toutes les annonces",
                "tous",
                "auto occasion"
            )
    }

    private fun logWarn(msg: String, t: Throwable? = null) {
        runCatching {
            if (t != null) Log.w(TAG, msg, t) else Log.w(TAG, msg)
        }
    }

    private fun logDebug(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    suspend fun fetchMultiSiteListings(
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean
    ): Result<LiveWebSearchResult> = withContext(Dispatchers.IO) {
        val rawTrimmed = query.trim()
        val isGeneric = isGenericBrowseQuery(rawTrimmed)
        val searchKeyword = if (isGeneric) "" else rawTrimmed
        val displayQuery = rawTrimmed.ifBlank { "Toutes opportunités auto & utilitaires" }
        val budgetInt = maxBudget.trim().toIntOrNull()
        val encodedQuery = if (searchKeyword.isNotBlank()) URLEncoder.encode(searchKeyword, "UTF-8") else ""
        val webSearchTerm = if (searchKeyword.isNotBlank()) searchKeyword else "Volkswagen OR BMW OR Audi OR Peugeot OR Renault"

        val tasks = buildList<SourceTask> {
            val upperCountry = when {
                countryFilter.trim().uppercase().startsWith("TOUS") -> "TOUS"
                else -> countryFilter.trim().uppercase()
            }
            val includeBe = upperCountry == "TOUS" || upperCountry == "BE" || upperCountry == "BENELUX"
            val includeNl = upperCountry == "TOUS" || upperCountry == "NL" || upperCountry == "BENELUX"
            val includeLu = upperCountry == "TOUS" || upperCountry == "LU" || upperCountry == "BENELUX"
            val includeFr = upperCountry == "TOUS" || upperCountry == "FR"
            val includeDe = upperCountry == "TOUS" || upperCountry == "DE"
            val includeEs = upperCountry == "TOUS" || upperCountry == "ES"

            // 1. Belgium: web RSS + direct portals
            if (includeBe) {
                add(SourceTask("bing_be", "Recherche web BE (Bing RSS)", "BE") {
                    fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:autoscout24.be/fr/offres OR site:2ememain.be/v/autos OR site:gocar.be/fr/voitures OR site:autovlan.be) -actu -essai -conseils",
                        defaultCountry = "BE",
                        budgetInt = budgetInt
                    )
                })
                add(SourceTask("autoscout_be", "AutoScout24.be", "BE") {
                    val qParam = if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&priceto=$it" }.orEmpty()
                    fetchPortalHtmlOrThrow(
                        url = "https://www.autoscout24.be/fr/lst?sort=age&desc=1&cy=B&atype=C$qParam$priceParam",
                        sourceName = "AutoScout24.be",
                        domain = "autoscout24.be",
                        country = "BE"
                    )
                })
                add(SourceTask("2ememain_be", "2ememain.be", "BE") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.2ememain.be/l/autos/q/$encodedQuery/"
                    } else {
                        "https://www.2ememain.be/l/autos/"
                    }
                    fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "2ememain.be",
                        domain = "2ememain.be",
                        country = "BE"
                    )
                })
                add(SourceTask("gocar_be", "Gocar.be", "BE") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.gocar.be/fr/voitures-d-occasion?q=$encodedQuery"
                    } else {
                        "https://www.gocar.be/fr/voitures-d-occasion"
                    }
                    fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Gocar.be",
                        domain = "gocar.be",
                        country = "BE"
                    )
                })
            }

            // 2. France: web RSS + direct portals
            if (includeFr) {
                add(SourceTask("bing_fr", "Recherche web FR (Bing RSS)", "FR") {
                    fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:leboncoin.fr/ad/voitures OR site:lacentrale.fr/auto-occasion-annonce OR site:autoscout24.fr/offres OR site:paruvendu.fr/a/voiture-occasion) -actu -essai -guide",
                        defaultCountry = "FR",
                        budgetInt = budgetInt
                    )
                })
                add(SourceTask("autoscout_fr", "AutoScout24.fr", "FR") {
                    val qParam = if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&priceto=$it" }.orEmpty()
                    fetchPortalHtmlOrThrow(
                        url = "https://www.autoscout24.fr/fr/lst?sort=age&desc=1&cy=F&atype=C$qParam$priceParam",
                        sourceName = "AutoScout24.fr",
                        domain = "autoscout24.fr",
                        country = "FR"
                    )
                })
                add(SourceTask("paruvendu_fr", "ParuVendu", "FR") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.paruvendu.fr/auto-moto/listefo/default/default?kw=$encodedQuery"
                    } else {
                        "https://www.paruvendu.fr/auto-moto/listefo/default/default"
                    }
                    fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "ParuVendu",
                        domain = "paruvendu.fr",
                        country = "FR"
                    )
                })
            }

            // 3. Germany: web RSS + direct portals
            if (includeDe) {
                add(SourceTask("bing_de", "Recherche web DE (Bing RSS)", "DE") {
                    val proExtra = if (includeCommercial) " OR site:truckscout24.de" else ""
                    fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:mobile.de/fahrzeuge OR site:kleinanzeigen.de/s-anzeige OR site:autoscout24.de/angebote$proExtra) -news -ratgeber -test",
                        defaultCountry = "DE",
                        budgetInt = budgetInt
                    )
                })
                add(SourceTask("kleinanzeigen_de", "Kleinanzeigen", "DE") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.kleinanzeigen.de/s-autos/$encodedQuery/k0c216"
                    } else {
                        "https://www.kleinanzeigen.de/s-autos/c216"
                    }
                    fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Kleinanzeigen",
                        domain = "kleinanzeigen.de",
                        country = "DE"
                    )
                })
                add(SourceTask("autoscout_de", "AutoScout24.de", "DE") {
                    val qParam = if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&priceto=$it" }.orEmpty()
                    fetchPortalHtmlOrThrow(
                        url = "https://www.autoscout24.de/lst?sort=age&desc=1&cy=D&atype=C$qParam$priceParam",
                        sourceName = "AutoScout24.de",
                        domain = "autoscout24.de",
                        country = "DE"
                    )
                })
            }

            // 4. Netherlands: web RSS + Marktplaats + AutoScout24
            if (includeNl) {
                add(SourceTask("bing_nl", "Recherche web NL (Bing RSS)", "NL") {
                    fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:marktplaats.nl/v/auto-s OR site:autoscout24.nl OR site:gocar.be/nl OR site:2dehands.be/nl) -nieuws -test",
                        defaultCountry = "NL",
                        budgetInt = budgetInt
                    )
                })
                add(SourceTask("marktplaats_nl", "Marktplaats.nl", "NL") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.marktplaats.nl/l/auto-s/q/$encodedQuery/"
                    } else {
                        "https://www.marktplaats.nl/l/auto-s/"
                    }
                    fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Marktplaats.nl",
                        domain = "marktplaats.nl",
                        country = "NL"
                    )
                })
                add(SourceTask("autoscout_nl", "AutoScout24.nl", "NL") {
                    val qParam = if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&priceto=$it" }.orEmpty()
                    fetchPortalHtmlOrThrow(
                        url = "https://www.autoscout24.nl/lst?sort=age&desc=1&cy=NL&atype=C$qParam$priceParam",
                        sourceName = "AutoScout24.nl",
                        domain = "autoscout24.nl",
                        country = "NL"
                    )
                })
            }

            // 5. Luxembourg: web RSS + AutoScout24 LU + Luxauto
            if (includeLu) {
                add(SourceTask("bing_lu", "Recherche web LU (Bing RSS)", "LU") {
                    fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:autoscout24.lu OR site:luxauto.lu OR site:2ememain.be) -actualité -guide",
                        defaultCountry = "LU",
                        budgetInt = budgetInt
                    )
                })
                add(SourceTask("autoscout_lu", "AutoScout24.lu", "LU") {
                    val qParam = if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&priceto=$it" }.orEmpty()
                    fetchPortalHtmlOrThrow(
                        url = "https://www.autoscout24.lu/fr/lst?sort=age&desc=1&cy=L&atype=C$qParam$priceParam",
                        sourceName = "AutoScout24.lu",
                        domain = "autoscout24.lu",
                        country = "LU"
                    )
                })
            }

            // 6. Spain: web RSS + AutoScout24 ES
            if (includeEs) {
                add(SourceTask("bing_es", "Recherche web ES (Bing RSS)", "ES") {
                    fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:wallapop.com OR site:milanuncios.com OR site:coches.net OR site:autoscout24.es/offers) -noticias -prueba -guia",
                        defaultCountry = "ES",
                        budgetInt = budgetInt
                    )
                })
                add(SourceTask("autoscout_es", "AutoScout24.es", "ES") {
                    val qParam = if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&priceto=$it" }.orEmpty()
                    fetchPortalHtmlOrThrow(
                        url = "https://www.autoscout24.es/es/lst?sort=age&desc=1&cy=E&atype=C$qParam$priceParam",
                        sourceName = "AutoScout24.es",
                        domain = "autoscout24.es",
                        country = "ES"
                    )
                })
            }

            // 7. Commercial vehicles & utility portals (multilingual Benelux/FR/DE/ES)
            if (includeCommercial) {
                val proCountry = when (upperCountry) {
                    "TOUS" -> "EU"
                    "BENELUX" -> "BE"
                    else -> upperCountry
                }
                add(SourceTask("bing_pro", "Recherche utilitaires (Bing RSS)", proCountry) {
                    val proQuery = if (searchKeyword.isNotBlank()) {
                        "($searchKeyword utilitaire OR fourgon OR bestelwagen OR Transporter OR furgoneta)"
                    } else {
                        "(utilitaire OR fourgon OR bestelwagen OR Sprinter OR Trafic OR Transit OR furgoneta)"
                    }
                    fetchBingRssOrThrow(
                        searchQuery = "$proQuery (site:autoscout24.be OR site:2ememain.be OR site:leboncoin.fr OR site:truckscout24.de OR site:marktplaats.nl OR site:wallapop.com)",
                        defaultCountry = if (upperCountry == "TOUS" || upperCountry == "BENELUX") "BE" else upperCountry,
                        budgetInt = budgetInt
                    )
                })
            }

            // 8. Public Facebook Marketplace, public Facebook groups and public WhatsApp channels
            val geoTerm = when (upperCountry) {
                "BE" -> "Belgique OR België"
                "FR" -> "France"
                "DE" -> "Deutschland OR Allemagne"
                "NL" -> "Nederland"
                "LU" -> "Luxembourg OR Luxemburg"
                "ES" -> "España OR Spain"
                "BENELUX" -> "Belgique OR Nederland OR Luxemburg"
                else -> "Benelux OR France OR Deutschland OR España"
            }
            val fbCountry = when (upperCountry) {
                "ES" -> "ES"
                "LU" -> "LU"
                "NL" -> "NL"
                "DE" -> "DE"
                "FR" -> "FR"
                else -> "BE"
            }
            val fbTerm = if (searchKeyword.isNotBlank()) searchKeyword else "voiture occasion OR auto occasion OR Gebrauchtwagen OR coche segunda mano"
            add(SourceTask("bing_fb_public", "Facebook Marketplace public (Bing RSS)", fbCountry) {
                fetchBingRssOrThrow(
                    searchQuery = "($fbTerm) ($geoTerm) site:facebook.com/marketplace",
                    defaultCountry = fbCountry,
                    budgetInt = budgetInt
                )
            })
            add(SourceTask("bing_fb_groups", "Groupes Facebook publics (Bing RSS)", fbCountry) {
                fetchBingRssOrThrow(
                    searchQuery = "($fbTerm vente achat automobile) ($geoTerm) site:facebook.com/groups",
                    defaultCountry = fbCountry,
                    budgetInt = budgetInt
                )
            })
            add(SourceTask("bing_whatsapp_public", "Canaux WhatsApp publics (Bing RSS)", fbCountry) {
                fetchBingRssOrThrow(
                    searchQuery = "($fbTerm) ($geoTerm) (site:whatsapp.com/channel OR site:chat.whatsapp.com)",
                    defaultCountry = fbCountry,
                    budgetInt = budgetInt
                )
            })

            // 9. DuckDuckGo Lite HTML backup across all selected markets
            add(SourceTask("ddg_all", "DuckDuckGo (recherche web)", "EU") {
                val siteClause = when (upperCountry) {
                    "BE" -> "site:autoscout24.be OR site:2ememain.be OR site:gocar.be OR site:autovlan.be"
                    "BENELUX" -> "site:autoscout24.be OR site:autoscout24.nl OR site:autoscout24.lu OR site:marktplaats.nl OR site:2ememain.be OR site:luxauto.lu"
                    "FR" -> "site:leboncoin.fr OR site:lacentrale.fr OR site:autoscout24.fr OR site:paruvendu.fr"
                    "DE" -> "site:mobile.de OR site:kleinanzeigen.de OR site:autoscout24.de"
                    "NL" -> "site:marktplaats.nl OR site:autoscout24.nl"
                    "LU" -> "site:autoscout24.lu OR site:luxauto.lu"
                    "ES" -> "site:wallapop.com OR site:milanuncios.com OR site:coches.net OR site:autoscout24.es"
                    else -> "site:autoscout24.be OR site:2ememain.be OR site:autoscout24.nl OR site:marktplaats.nl OR site:autoscout24.lu OR site:leboncoin.fr OR site:lacentrale.fr OR site:mobile.de OR site:kleinanzeigen.de OR site:wallapop.com OR site:coches.net OR site:autoscout24.es"
                }
                val ddgTerm = if (searchKeyword.isNotBlank()) searchKeyword else "occasion Golf BMW Peugeot Renault"
                fetchDuckDuckGoLiteOrThrow("$ddgTerm ($siteClause)", budgetInt)
            })
        }

        val outcomes = coroutineScope {
            tasks.map { task ->
                async {
                    val started = System.currentTimeMillis()
                    try {
                        val listings = task.block()
                        SourceOutcome(
                            listings = listings,
                            report = SourceFetchReport(
                                sourceId = task.id,
                                label = task.label,
                                country = task.country,
                                status = if (listings.isEmpty()) SourceStatus.EMPTY else SourceStatus.OK,
                                resultCount = listings.size,
                                message = if (listings.isEmpty()) {
                                    "Aucune annonce extraite (page protégée, vide ou structure modifiée)."
                                } else "",
                                durationMs = System.currentTimeMillis() - started
                            )
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: SourceFetchException) {
                        logWarn("Source ${task.id} failed: ${e.message}")
                        SourceOutcome(
                            listings = emptyList(),
                            report = SourceFetchReport(
                                sourceId = task.id,
                                label = task.label,
                                country = task.country,
                                status = e.status,
                                httpCode = e.httpCode,
                                message = e.message,
                                durationMs = System.currentTimeMillis() - started
                            )
                        )
                    } catch (t: Throwable) {
                        logWarn("Source ${task.id} failed: ${t.message}")
                        val status = if (t is UnknownHostException || t is java.io.IOException) {
                            SourceStatus.NETWORK_ERROR
                        } else {
                            SourceStatus.PARSE_ERROR
                        }
                        SourceOutcome(
                            listings = emptyList(),
                            report = SourceFetchReport(
                                sourceId = task.id,
                                label = task.label,
                                country = task.country,
                                status = status,
                                message = t.localizedMessage ?: t.javaClass.simpleName,
                                durationMs = System.currentTimeMillis() - started
                            )
                        )
                    }
                }
            }.awaitAll()
        }

        val reports = outcomes.map { it.report }
        val results = outcomes.flatMap { it.listings }
        val criteria = SourcingCriteriaParser.parse(rawTrimmed, maxBudget, includeCommercial)

        val baseFiltered = results
            .asSequence()
            .filter { it.title.isNotBlank() && it.listingUrl.startsWith("http") }
            .filterNot { isEditorialOrNewsResult(it.listingUrl, it.title, it.summary) }
            .filter { item ->
                budgetInt == null || item.askingPrice <= 0.0 || item.askingPrice <= budgetInt
            }
            .filter { SourcingCriteriaParser.matches(it, criteria) }
            .toList()

        val pricedOrFb = baseFiltered.filter {
            it.askingPrice >= 400.0 ||
                "facebook" in it.sourceDomain.lowercase() ||
                "whatsapp" in it.sourceDomain.lowercase() ||
                SourceKind.fromListing(it) in setOf(SourceKind.FACEBOOK_GROUPE, SourceKind.WHATSAPP)
        }
        val orderedPool = if (pricedOrFb.size >= 5) pricedOrFb else baseFiltered
        val dedup = ListingDedupEngine.deduplicate(orderedPool)
        val filtered = dedup.listings
            .sortedByDescending { listingRelevanceScore(it) }
            .take(75)

        if (filtered.isEmpty()) {
            val failed = reports.filter { it.status != SourceStatus.OK && it.status != SourceStatus.EMPTY }
            val isOffline = failed.isNotEmpty() && failed.all { it.status == SourceStatus.NETWORK_ERROR }
            val failedSummary = failed.joinToString("; ") { report ->
                "${report.label}: ${report.status.label}${report.httpCode?.let { " ($it)" }.orEmpty()}"
            }
            val msg = when {
                isOffline -> "Connexion Internet indisponible sur l'appareil/émulateur. Activez le réseau et réessayez."
                results.isNotEmpty() -> "Aucune annonce ne correspond aux critères pour « $displayQuery »${if (criteria.hasStructuredFilters) " (filtres structurés actifs : marque, année, km, prix, carburant ou boîte)" else ""}."
                failed.isNotEmpty() -> "Aucune offre récupérée pour « $displayQuery ». Sources en échec : $failedSummary"
                else -> "Aucune offre récupérée sur les portails web pour « $displayQuery ». Essayez un mot-clé plus large (ex: Golf, BMW, Renault)."
            }
            Result.failure(IllegalStateException(msg))
        } else {
            val enriched = enrichListingsMetadata(filtered)
            val refreshed = enriched.map { ListingDataQuality.refreshConfidence(it) }
            val sources = refreshed.map { it.sourceDomain.ifBlank { it.sourcePlatform } }.distinct()
            Result.success(
                LiveWebSearchResult(
                    queryUsed = displayQuery,
                    listings = refreshed,
                    verifiedWebSources = sources,
                    searchQueriesExecuted = listOf(displayQuery),
                    sourceReports = reports,
                    duplicatesMerged = dedup.mergedCount
                )
            )
        }
    }

    private fun executeGetDetailed(url: String): HttpFetchResult {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "fr-BE,fr;q=0.9,nl;q=0.8,de;q=0.7,en;q=0.6")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (!response.isSuccessful) {
                    logDebug("HTTP ${response.code} for $url")
                    HttpFetchResult(response.code, null, "HTTP ${response.code}")
                } else {
                    HttpFetchResult(response.code, body, null)
                }
            }
        } catch (e: java.io.IOException) {
            HttpFetchResult(null, null, e.localizedMessage ?: e.javaClass.simpleName)
        }
    }

    private fun executeGet(url: String): String? = executeGetDetailed(url).body

    private fun requireBody(url: String, label: String): String {
        val result = executeGetDetailed(url)
        val body = result.body
        if (body == null) {
            val status = if (result.code != null) SourceStatus.HTTP_ERROR else SourceStatus.NETWORK_ERROR
            throw SourceFetchException(status, result.code, "$label : ${result.error ?: "réponse vide"}")
        }
        if (body.isBlank()) {
            throw SourceFetchException(SourceStatus.PARSE_ERROR, result.code, "$label : page vide")
        }
        return body
    }

    private fun fetchBingRssOrThrow(
        searchQuery: String,
        defaultCountry: String,
        budgetInt: Int?
    ): List<LiveWebListing> {
        val encoded = URLEncoder.encode(searchQuery, "UTF-8")
        val xml = requireBody("https://www.bing.com/search?format=rss&count=25&q=$encoded", "Bing RSS")
        return parseBingRssXml(xml, defaultCountry, budgetInt)
    }

    internal fun parseBingRssXml(
        xml: String,
        defaultCountry: String,
        budgetInt: Int? = null
    ): List<LiveWebListing> {
        val items = mutableListOf<LiveWebListing>()
        runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                isExpandEntityReferences = false
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val itemNodes = doc.getElementsByTagName("item")
            for (idx in 0 until itemNodes.length) {
                val node = itemNodes.item(idx) as? org.w3c.dom.Element ?: continue
                val title = decodeHtml(node.getElementsByTagName("title").item(0)?.textContent.orEmpty())
                val link = node.getElementsByTagName("link").item(0)?.textContent.orEmpty().trim()
                val rawDesc = node.getElementsByTagName("description").item(0)?.textContent.orEmpty()
                val description = decodeHtml(rawDesc)
                val mediaThumb = (node.getElementsByTagName("media:thumbnail").item(0) as? org.w3c.dom.Element)
                    ?.getAttribute("url").orEmpty()
                val mediaContent = (node.getElementsByTagName("media:content").item(0) as? org.w3c.dom.Element)
                    ?.getAttribute("url").orEmpty()
                val enclosureUrl = (node.getElementsByTagName("enclosure").item(0) as? org.w3c.dom.Element)
                    ?.takeIf { it.getAttribute("type").startsWith("image") || it.getAttribute("url").contains(Regex("\\.(jpe?g|png|webp)", RegexOption.IGNORE_CASE)) }
                    ?.getAttribute("url").orEmpty()
                val imgInDesc = extractImgFromHtmlFragment(rawDesc, link)
                val rssImage = listOf(mediaThumb, mediaContent, enclosureUrl, imgInDesc)
                    .map { resolveUrl(link, it) }
                    .firstOrNull { isLikelyListingPhotoUrl(it) }
                    .orEmpty()
                val pubDateRaw = node.getElementsByTagName("pubDate").item(0)?.textContent.orEmpty()

                if (link.startsWith("http") && title.isNotBlank()) {
                    val listing = buildListingFromSearchResult(
                        idPrefix = "rss_$idx",
                        title = title,
                        url = link,
                        snippet = description,
                        fallbackCountry = defaultCountry,
                        imageUrl = rssImage,
                        method = "SEARCH_RSS",
                        publishedAtMs = parseRssDate(pubDateRaw)
                    )
                    if (listing != null && (budgetInt == null || listing.askingPrice <= 0.0 || listing.askingPrice <= budgetInt)) {
                        items.add(listing)
                    }
                }
            }
        }.onFailure {
            logWarn("Failed parsing Bing RSS XML", it)
        }
        return items
    }

    private fun fetchDuckDuckGoLiteOrThrow(query: String, budgetInt: Int?): List<LiveWebListing> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = requireBody("https://lite.duckduckgo.com/lite/?q=$encoded", "DuckDuckGo")
        return parseDuckDuckGoLiteHtml(html, budgetInt)
    }

    internal fun parseRssDate(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return 0L
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                val format = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                format.isLenient = false
                format.parse(cleaned)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    internal fun parseDuckDuckGoLiteHtml(html: String, budgetInt: Int? = null): List<LiveWebListing> {
        val anchorRegex = Regex(
            """<a\b([^>]*)>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val hrefRegex = Regex(
            """href=['"]([^'"]+)['"]""",
            RegexOption.IGNORE_CASE
        )
        val snippetRegex = Regex(
            """<td[^>]+class=['"][^'"]*result-snippet[^'"]*['"][^>]*>(.*?)</td>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val links = anchorRegex.findAll(html)
            .filter { "result-link" in it.groupValues[1].lowercase() }
            .toList()
        val snippets = snippetRegex.findAll(html).map { stripTags(it.groupValues[1]) }.toList()

        return links.take(25).mapIndexedNotNull { idx, match ->
            val attrs = match.groupValues[1]
            val rawUrl = decodeHtml(hrefRegex.find(attrs)?.groupValues?.get(1).orEmpty()).trim()
            if (rawUrl.isBlank()) return@mapIndexedNotNull null
            val actualUrl = extractTargetUrl(rawUrl)
            val title = stripTags(match.groupValues[2])
            val snippet = snippets.getOrNull(idx).orEmpty()
            val listing = buildListingFromSearchResult(
                idPrefix = "ddg_$idx",
                title = title,
                url = actualUrl,
                snippet = snippet,
                fallbackCountry = "BE",
                method = "DUCKDUCKGO"
            )
            if (listing != null && (budgetInt == null || listing.askingPrice <= 0.0 || listing.askingPrice <= budgetInt)) {
                listing
            } else {
                null
            }
        }
    }

    private fun fetchPortalHtmlOrThrow(
        url: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val html = requireBody(url, sourceName)
        return parsePortalHtml(html, url, sourceName, domain, country)
    }

    internal fun parsePortalHtml(
        html: String,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val collected = mutableListOf<LiveWebListing>()

        // 1. Parse JSON-LD structured Vehicle/Car/Offer/ItemList blocks
        val jsonLdRegex = Regex(
            """<script[^>]*type=['"]application/ld\+json['"][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        jsonLdRegex.findAll(html).forEach { match ->
            val rawJson = match.groupValues[1].trim()
            collected += extractListingsFromJsonLd(rawJson, baseUrl, sourceName, domain, country)
        }

        // 2. Parse Next.js __NEXT_DATA__ if present (AutoScout24 / 2ememain / Marktplaats)
        val nextDataRegex = Regex(
            """<script[^>]*id=['"]__NEXT_DATA__['"][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        nextDataRegex.findAll(html).firstOrNull()?.let { match ->
            collected += extractListingsFromNextData(match.groupValues[1], baseUrl, sourceName, domain, country)
        }

        // 3. Fallback anchor + price extraction on SSR cards (Kleinanzeigen / Gocar / AutoScout / 2ememain)
        if (collected.isEmpty()) {
            collected += extractListingsFromHtmlCards(html, baseUrl, sourceName, domain, country)
        }

        return collected.take(25)
    }

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.str(key: String): String =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.doubleVal(key: String): Double? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.let { prim ->
            prim.doubleOrNull ?: prim.contentOrNull?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull()
        }

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.let { prim ->
            prim.intOrNull ?: prim.contentOrNull?.replace(Regex("[^0-9]"), "")?.toIntOrNull()
        }

    internal fun extractListingsFromJsonLd(
        rawJson: String,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val out = mutableListOf<LiveWebListing>()
        runCatching {
            val element: JsonElement = jsonParser.parseToJsonElement(rawJson.trim())
            when (element) {
                is JsonArray -> element.forEach { el ->
                    (el as? JsonObject)?.let {
                        out += parseJsonLdObject(it, baseUrl, sourceName, domain, country)
                    }
                }
                is JsonObject -> out += parseJsonLdObject(element, baseUrl, sourceName, domain, country)
                else -> Unit
            }
        }
        return out
    }

    private fun parseJsonLdObject(
        obj: JsonObject,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val out = mutableListOf<LiveWebListing>()
        val itemList = obj.arr("itemListElement")
        if (itemList != null) {
            itemList.forEachIndexed { i, el ->
                val elObj = el as? JsonObject ?: return@forEachIndexed
                val inner = elObj.obj("item") ?: elObj
                listingFromJsonLdItem(inner, i, baseUrl, sourceName, domain, country)?.let(out::add)
            }
            return out
        }
        val graph = obj.arr("@graph")
        if (graph != null) {
            graph.forEach { el ->
                (el as? JsonObject)?.let {
                    out += parseJsonLdObject(it, baseUrl, sourceName, domain, country)
                }
            }
            return out
        }
        listingFromJsonLdItem(obj, 0, baseUrl, sourceName, domain, country)?.let(out::add)
        return out
    }

    private fun listingFromJsonLdItem(
        obj: JsonObject,
        idx: Int,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): LiveWebListing? {
        val type = obj.str("@type")
        if (type !in listOf("Car", "Vehicle", "Product", "Offer", "ClassifiedAd", "")) {
            if (!obj.containsKey("offers") && !obj.containsKey("mileageFromOdometer")) return null
        }
        val name = obj.str("name").trim()
        if (name.length < 4) return null

        val offersObj = obj.obj("offers") ?: obj.arr("offers")?.firstOrNull() as? JsonObject
        val rawUrl = obj.str("url").ifBlank { offersObj?.str("url").orEmpty() }
        val fullUrl = resolveUrl(baseUrl, rawUrl).ifBlank { baseUrl }
        val price = offersObj?.doubleVal("price")?.takeIf { !it.isNaN() && it > 0.0 }
            ?: obj.doubleVal("price")?.takeIf { !it.isNaN() && it > 0.0 }
            ?: 0.0

        val mileage = obj.obj("mileageFromOdometer")?.intVal("value")
            ?: obj.intVal("mileageFromOdometer")
            ?: 0

        val description = obj.str("description")
        val heuristic = ListingParserEngine.parseFromTextHeuristic("$name $description", sourceName)
        val v = heuristic.vehicle
        val finalPrice = if (price > 0.0) price else if (heuristic.hasPrice) v.askingPrice else 0.0
        val finalKm = if (mileage > 0) mileage else if (heuristic.hasMileage) v.mileageKm else 0
        val year = obj.str("vehicleModelDate").toIntOrNull()
            ?: obj.intVal("productionDate")?.takeIf { it in 1990..2027 }
            ?: if (heuristic.hasYear) v.year else 0

        val ldImage = extractJsonImageField(obj["image"], fullUrl)
            .ifBlank { extractJsonImageField(offersObj?.get("image"), fullUrl) }
        val sellerObj = obj.obj("seller") ?: offersObj?.obj("seller")
        val ldPhone = normalizeSellerPhone(
            sellerObj?.str("telephone")
                ?.ifBlank { obj.str("telephone") }
                ?.ifBlank { extractSellerPhone(description) }
                .orEmpty()
        )
        val ldSellerName = sellerObj?.str("name").orEmpty().take(80)

        return stampListing(LiveWebListing(
            id = "ld_${domain.hashCode()}_${idx}_${name.hashCode()}",
            title = decodeHtml(name),
            brand = obj.obj("brand")?.str("name").orEmpty().ifBlank { obj.str("brand").ifBlank { v.brand } },
            model = obj.str("model").ifBlank { v.model },
            version = "",
            year = year,
            mileageKm = finalKm,
            fuel = obj.str("fuelType").ifBlank { if (heuristic.hasFuel) v.fuel else "À vérifier" },
            gearbox = obj.str("vehicleTransmission").ifBlank { if (heuristic.hasGearbox) v.gearbox else "À vérifier" },
            powerHp = if (heuristic.hasPower) v.powerHp else 0,
            askingPrice = finalPrice,
            originCountry = country,
            location = "",
            sellerType = v.sellerType,
            sourcePlatform = sourceName,
            sourceDomain = domain,
            listingUrl = fullUrl,
            imageUrl = ldImage,
            sellerPhone = ldPhone,
            sellerName = ldSellerName,
            summary = decodeHtml(description).take(140)
                .ifBlank { "Annonce en direct sur $sourceName ($country)." },
            isCommercialOrUtility = isCommercialText("$name $sourceName")
        ), method = "JSON_LD")
    }

    private fun extractListingsFromNextData(
        rawJson: String,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val out = mutableListOf<LiveWebListing>()
        runCatching {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val pageProps = root.obj("props")?.obj("pageProps") ?: return emptyList()
            val arrays = listOfNotNull(
                pageProps.arr("listings"),
                pageProps.arr("ads"),
                pageProps.obj("searchRequestAndResponse")?.arr("listings")
            )
            arrays.forEach { arr ->
                for (i in 0 until minOf(arr.size, 25)) {
                    val item = arr[i] as? JsonObject ?: continue
                    val vehicleObj = item.obj("vehicle")
                    val make = vehicleObj?.str("make").orEmpty()
                    val model = vehicleObj?.str("model").orEmpty()
                    val version = vehicleObj?.str("modelVersionInput").orEmpty()
                    val title = item.str("title").ifBlank {
                        "$make $model $version".trim()
                    }
                    if (title.length < 4) continue

                    val rawUrl = item.str("url").ifBlank { item.str("vipUrl") }
                    val priceInfoObj = item.obj("priceInfo")
                    val priceRaw = item.obj("price")?.str("priceFormatted")
                        ?: priceInfoObj?.intVal("priceCents")?.let { (it / 100).toString() }
                        ?: item.str("price")
                    val combinedText = "$title $priceRaw ${vehicleObj?.toString().orEmpty()}"
                    val heuristic = ListingParserEngine.parseFromTextHeuristic(combinedText, sourceName)
                    val v = heuristic.vehicle
                    val parsedPrice = priceRaw.replace(Regex("[^0-9]"), "").toDoubleOrNull() ?: v.askingPrice
                    val structuredYear = extractNextDataYear(item, vehicleObj)
                    val structuredMileage = vehicleObj?.str("mileageInKm")
                        ?.replace(Regex("[^0-9]"), "")
                        ?.toIntOrNull()
                        ?: 0
                    val structuredFuel = normalizeNextDataFuel(vehicleObj?.str("fuel").orEmpty())
                    val structuredGearbox = normalizeNextDataGearbox(vehicleObj?.str("transmission").orEmpty())

                    val locCity = item.obj("location")?.str("city").orEmpty()
                    val fullListingUrl = resolveUrl(baseUrl, rawUrl).ifBlank { baseUrl }
                    val nextImage = listOfNotNull(
                        item["images"],
                        item["imageUrls"],
                        item["pictures"],
                        item["thumbnail"],
                        item["image"],
                        vehicleObj?.get("images")
                    ).firstNotNullOfOrNull { el ->
                        extractJsonImageField(el, fullListingUrl).takeIf(String::isNotBlank)
                    }.orEmpty()

                    val sellerObj = item.obj("seller") ?: item.obj("sellerInfo") ?: item.obj("contact")
                    val nextPhone = normalizeSellerPhone(
                        sellerObj?.str("phone")
                            ?.ifBlank { sellerObj.str("phoneNumber") }
                            ?.ifBlank { sellerObj.str("telephone") }
                            ?.ifBlank { item.str("phone") }
                            ?.ifBlank { extractSellerPhone(item.str("description")) }
                            .orEmpty()
                    )
                    val nextSellerName = sellerObj?.str("companyName")
                        ?.ifBlank { sellerObj.str("name") }
                        ?.ifBlank { item.str("sellerName") }
                        .orEmpty()
                        .take(80)

                    out.add(
                        stampListing(LiveWebListing(
                            id = "nxt_${domain.hashCode()}_${i}_${title.hashCode()}",
                            title = decodeHtml(title),
                            brand = make.ifBlank { v.brand },
                            model = model.ifBlank { v.model },
                            version = version,
                            year = structuredYear.takeIf { it > 0 } ?: if (heuristic.hasYear) v.year else 0,
                            mileageKm = structuredMileage.takeIf { it > 0 } ?: if (heuristic.hasMileage) v.mileageKm else 0,
                            fuel = structuredFuel.ifBlank { if (heuristic.hasFuel) v.fuel else "À vérifier" },
                            gearbox = structuredGearbox.ifBlank { if (heuristic.hasGearbox) v.gearbox else "À vérifier" },
                            powerHp = if (heuristic.hasPower) v.powerHp else 0,
                            askingPrice = parsedPrice,
                            originCountry = country,
                            location = locCity,
                            sellerType = v.sellerType,
                            sourcePlatform = sourceName,
                            sourceDomain = domain,
                            listingUrl = fullListingUrl,
                            imageUrl = nextImage,
                            sellerPhone = nextPhone,
                            sellerName = nextSellerName,
                            summary = "Annonce directe $sourceName — touchez pour ouvrir ou calculer la marge.",
                            isCommercialOrUtility = isCommercialText(title)
                        ), method = "NEXT_DATA")
                    )
                }
            }
        }
        return out
    }

    private fun extractListingsFromHtmlCards(
        html: String,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val articleRegex = Regex(
            """<(?:article|li)[^>]*>(.*?)</(?:article|li)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val anchorRegex = Regex(
            """<a[^>]+href=['"]([^'"]+)['"][^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val out = mutableListOf<LiveWebListing>()
        articleRegex.findAll(html).take(60).forEachIndexed { idx, block ->
            val blockHtml = block.groupValues[1]
            val text = stripTags(blockHtml)
            if (text.length < 20 || !text.contains("€")) return@forEachIndexed
            val anchor = anchorRegex.find(blockHtml) ?: return@forEachIndexed
            val href = anchor.groupValues[1]
            val title = stripTags(anchor.groupValues[2]).ifBlank {
                text.lineSequence().firstOrNull { it.length > 6 }.orEmpty()
            }
            if (title.length < 6) return@forEachIndexed
            val heuristic = ListingParserEngine.parseFromTextHeuristic(text, sourceName)
            val v = heuristic.vehicle
            if (!heuristic.hasPrice || v.askingPrice <= 0.0) return@forEachIndexed
            val fullUrl = resolveUrl(baseUrl, href).ifBlank { baseUrl }
            val cardImg = extractImgFromHtmlFragment(blockHtml, fullUrl)
            val cardPhone = extractSellerPhone(blockHtml)
            out.add(
                stampListing(LiveWebListing(
                    id = "card_${domain.hashCode()}_${idx}_${title.hashCode()}",
                    title = title.take(100),
                    brand = v.brand.takeIf { it != "À préciser" } ?: title.split(" ").firstOrNull().orEmpty(),
                    model = v.model.takeIf { it != "À préciser" } ?: "",
                    version = "",
                    year = if (heuristic.hasYear) v.year else 0,
                    mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
                    fuel = if (heuristic.hasFuel) v.fuel else "À vérifier",
                    gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
                    powerHp = if (heuristic.hasPower) v.powerHp else 0,
                    askingPrice = v.askingPrice,
                    originCountry = country,
                    location = v.location,
                    sellerType = v.sellerType,
                    sourcePlatform = sourceName,
                    sourceDomain = domain,
                    listingUrl = fullUrl,
                    imageUrl = cardImg,
                    sellerPhone = cardPhone,
                    summary = text.take(130),
                    isCommercialOrUtility = isCommercialText(text)
                ), method = "PORTAL_HTML")
            )
        }
        return out
    }

        private fun buildListingFromSearchResult(
        idPrefix: String,
        title: String,
        url: String,
        snippet: String,
        fallbackCountry: String,
        imageUrl: String = "",
        method: String = "SEARCH_SNIPPET",
        publishedAtMs: Long = 0L
    ): LiveWebListing? {
        val domain = extractDomain(url)
        if (!isAllowedSearchResultDomain(domain)) return null
        if (isEditorialOrNewsResult(url, title, snippet)) return null

        val platform = prettyPlatformName(domain, url)
        val country = inferCountryFromDomain(domain, fallbackCountry)
        val combined = "$title. $snippet"
        val heuristic = ListingParserEngine.parseFromTextHeuristic(combined, platform)
        val v = heuristic.vehicle
        val extractedPhone = extractSellerPhone(combined)

        return stampListing(LiveWebListing(
            id = "${idPrefix}_${url.hashCode()}",
            title = title.take(120),
            brand = v.brand.takeIf { it != "À préciser" } ?: title.split(" ").firstOrNull().orEmpty(),
            model = v.model.takeIf { it != "À préciser" } ?: "",
            version = "",
            year = if (heuristic.hasYear) v.year else 0,
            mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
            fuel = if (heuristic.hasFuel) v.fuel else "À vérifier",
            gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
            powerHp = if (heuristic.hasPower) v.powerHp else 0,
            askingPrice = if (heuristic.hasPrice) v.askingPrice else 0.0,
            originCountry = country,
            location = v.location,
            sellerType = v.sellerType,
            sourcePlatform = platform,
            sourceDomain = domain,
            listingUrl = url,
            imageUrl = imageUrl,
            sellerPhone = extractedPhone,
            summary = snippet.take(150).ifBlank { "Annonce trouvée sur $platform ($country)." },
            isCommercialOrUtility = isCommercialText("$combined $domain"),
            publishedAtMs = publishedAtMs,
            sourceKind = SourceKind.fromUrl(url).name,
            groupName = SourceKind.groupNameFromUrl(url)
        ), method = method, publishedAtMs = publishedAtMs)
    }

    suspend fun enrichMissingImages(
        listings: List<LiveWebListing>,
        maxLookups: Int = 24
    ): List<LiveWebListing> = enrichListingsMetadata(listings, maxLookups)

    suspend fun enrichListingsMetadata(
        listings: List<LiveWebListing>,
        maxLookups: Int = 24
    ): List<LiveWebListing> = withContext(Dispatchers.IO) {
        val candidates = listings
            .filter { (it.imageUrl.isBlank() || it.sellerPhone.isBlank()) && it.listingUrl.startsWith("http") }
            .take(maxLookups)
        if (candidates.isEmpty()) return@withContext listings

        data class DetailMeta(val imageUrl: String, val phone: String, val sellerName: String)

        val fetchedById: Map<String, DetailMeta> = kotlinx.coroutines.withTimeoutOrNull(5_500L) {
            coroutineScope {
                candidates.map { item ->
                    async {
                        val meta = runCatching {
                            val headHtml = executeHeadSnippetGet(item.listingUrl) ?: return@runCatching DetailMeta("", "", "")
                            val photo = if (item.imageUrl.isBlank()) extractOpenGraphImage(headHtml, item.listingUrl) else ""
                            val phone = if (item.sellerPhone.isBlank()) extractSellerPhone(headHtml) else ""
                            val seller = if (item.sellerName.isBlank()) extractSellerName(headHtml) else ""
                            DetailMeta(photo, phone, seller)
                        }.getOrDefault(DetailMeta("", "", ""))
                        item.id to meta
                    }
                }.awaitAll().toMap()
            }
        }.orEmpty()

        listings.map { item ->
            val found = fetchedById[item.id] ?: return@map item
            ListingDataQuality.refreshConfidence(item.copy(
                imageUrl = if (item.imageUrl.isBlank() && found.imageUrl.isNotBlank()) found.imageUrl else item.imageUrl,
                sellerPhone = if (item.sellerPhone.isBlank() && found.phone.isNotBlank()) found.phone else item.sellerPhone,
                sellerName = if (item.sellerName.isBlank() && found.sellerName.isNotBlank()) found.sellerName else item.sellerName
            ))
        }
    }

    private fun executeHeadSnippetGet(url: String, maxChars: Int = 120_000): String? {
        val headClient = client.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "fr-BE,fr;q=0.9,nl;q=0.8,de;q=0.7,en;q=0.6")
            .build()
        headClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val reader = response.body?.charStream() ?: return null
            val buffer = CharArray(4096)
            val sb = StringBuilder()
            while (sb.length < maxChars) {
                val read = reader.read(buffer)
                if (read <= 0) break
                sb.append(buffer, 0, read)
            }
            return sb.toString()
        }
    }

    internal fun extractOpenGraphImage(html: String, baseUrl: String): String {
        val metaRegex = Regex("""<meta\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val contentRegex = Regex("""content=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
        val priorityKeys = listOf("og:image:secure_url", "og:image", "twitter:image:src", "twitter:image")

        val metaTags = metaRegex.findAll(html).map { it.groupValues[1] }.toList()
        for (key in priorityKeys) {
            val matchTag = metaTags.firstOrNull { attrs ->
                val lower = attrs.lowercase()
                ("property=\"$key\"" in lower || "property='$key'" in lower ||
                    "name=\"$key\"" in lower || "name='$key'" in lower)
            } ?: continue
            val rawContent = decodeHtml(contentRegex.find(matchTag)?.groupValues?.get(1).orEmpty())
            val resolved = normalizePhotoUrl(resolveUrl(baseUrl, rawContent))
            if (isLikelyListingPhotoUrl(resolved)) return resolved
        }

        val jsonLdRegex = Regex(
            """<script[^>]*type=['"]application/ld\+json['"][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        jsonLdRegex.findAll(html).forEach { match ->
            val found = extractListingsFromJsonLd(match.groupValues[1], baseUrl, "", "", "")
                .firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty()
            if (isLikelyListingPhotoUrl(found)) return found
        }

        return ""
    }

    private fun extractImgFromHtmlFragment(html: String, baseUrl: String): String {
        val imgRegex = Regex("""<img\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val attrPatterns = listOf(
            Regex("""data-src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""data-lazy-src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""srcset=['"]([^'",\s]+)""", RegexOption.IGNORE_CASE)
        )
        imgRegex.findAll(html).forEach { match ->
            val attrs = match.groupValues[1]
            attrPatterns.forEach { rx ->
                val raw = decodeHtml(rx.find(attrs)?.groupValues?.get(1).orEmpty())
                val resolved = normalizePhotoUrl(resolveUrl(baseUrl, raw))
                if (isLikelyListingPhotoUrl(resolved)) return resolved
            }
        }
        return ""
    }

    private fun extractJsonImageField(element: JsonElement?, baseUrl: String): String {
        if (element == null) return ""
        return when (element) {
            is kotlinx.serialization.json.JsonPrimitive -> {
                val url = normalizePhotoUrl(resolveUrl(baseUrl, element.contentOrNull.orEmpty()))
                if (isLikelyListingPhotoUrl(url)) url else ""
            }
            is JsonArray -> {
                element.firstNotNullOfOrNull { item ->
                    extractJsonImageField(item, baseUrl).takeIf(String::isNotBlank)
                }.orEmpty()
            }
            is JsonObject -> {
                val candidate = listOf("url", "contentUrl", "thumbnailUrl", "src", "large", "medium", "uri")
                    .firstNotNullOfOrNull { key -> element.str(key).takeIf(String::isNotBlank) }
                    .orEmpty()
                val url = normalizePhotoUrl(resolveUrl(baseUrl, candidate))
                if (isLikelyListingPhotoUrl(url)) url else ""
            }
            else -> ""
        }
    }

    private fun normalizePhotoUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("http://")) "https://${trimmed.removePrefix("http://")}" else trimmed
    }

    internal fun isLikelyListingPhotoUrl(url: String): Boolean {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        val lower = url.lowercase()
        val rejectedFragments = listOf(
            "favicon", "sprite", "placeholder", "default-og", "no-image",
            "noimage", "blank.gif", "pixel", "1x1", ".svg", "data:image",
            "/logo", "logo.", "brand-logo", "avatar"
        )
        return rejectedFragments.none { it in lower }
    }

    private fun extractTargetUrl(url: String): String {
        val uddgIndex = url.indexOf("uddg=")
        if (uddgIndex >= 0) {
            val rawParam = url.substring(uddgIndex + 5).substringBefore("&")
            return runCatching { java.net.URLDecoder.decode(rawParam, "UTF-8") }.getOrDefault(url)
        }
        return if (url.startsWith("//")) "https:$url" else url
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val clean = relativeOrAbsolute.trim()
        if (clean.isBlank()) return ""
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        if (clean.startsWith("//")) return "https:$clean"
        val origin = Regex("""^(https?://[^/]+)""").find(baseUrl)?.groupValues?.get(1).orEmpty()
        return if (origin.isNotBlank()) {
            if (clean.startsWith("/")) "$origin$clean" else "$origin/$clean"
        } else clean
    }

    private fun extractDomain(url: String): String {
        return url.removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .lowercase(Locale.ROOT)
    }

    private val allowedSearchResultDomains = listOf(
        "autoscout24.be", "autoscout24.fr", "autoscout24.de", "autoscout24.nl", "autoscout24.lu", "autoscout24.es",
        "2ememain.be", "2dehands.be", "gocar.be", "autovlan.be", "vroom.be",
        "leboncoin.fr", "lacentrale.fr", "autosphere.fr", "paruvendu.fr",
        "mobile.de", "kleinanzeigen.de", "truckscout24.de",
        "marktplaats.nl", "luxauto.lu",
        "wallapop.com", "milanuncios.com", "coches.net",
        "facebook.com", "whatsapp.com", "wa.me"
    )

    internal fun isAllowedSearchResultDomain(domain: String): Boolean {
        val normalized = domain.lowercase(Locale.ROOT).removePrefix("www.")
        if (normalized.isBlank()) return false
        return allowedSearchResultDomains.any { allowed ->
            normalized == allowed || normalized.endsWith(".$allowed")
        }
    }

    private fun extractNextDataYear(item: JsonObject, vehicleObj: JsonObject?): Int {
        val directKeys = listOf(
            "year", "modelYear", "constructionYear", "firstRegistration",
            "firstRegistrationDate", "registrationDate"
        )
        for (key in directKeys) {
            parseYearValue(vehicleObj?.str(key).orEmpty())?.let { return it }
            parseYearValue(item.str(key))?.let { return it }
        }
        val details = item.arr("vehicleDetails") ?: vehicleObj?.arr("vehicleDetails")
        if (details != null) {
            for (el in details) {
                val detail = el as? JsonObject ?: continue
                val label = detail.str("ariaLabel").lowercase(Locale.ROOT)
                val icon = detail.str("iconName").lowercase(Locale.ROOT)
                val isRegistration = icon == "calendar" ||
                    "erstzulassung" in label ||
                    "first registration" in label ||
                    "mise en circulation" in label ||
                    "matricul" in label ||
                    "immatricul" in label
                if (isRegistration) {
                    parseYearValue(detail.str("data"))?.let { return it }
                }
            }
        }
        return 0
    }

    private fun parseYearValue(raw: String): Int? {
        if (raw.isBlank()) return null
        val year = Regex("""\b(19[5-9]\d|20[0-3]\d)\b""")
            .find(raw)?.groupValues?.get(1)?.toIntOrNull()
        return year?.takeIf { it in 1950..2035 }
    }

    private fun normalizeNextDataFuel(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.isBlank() -> ""
            "elektro" in lower || "electric" in lower || "élect" in lower || "elect" in lower -> "Électrique"
            "hybrid" in lower || "hybr" in lower || "phev" in lower -> "Hybride"
            "diesel" in lower -> "Diesel"
            "benzin" in lower || "petrol" in lower || "essence" in lower || "gasoline" in lower -> "Essence"
            else -> ""
        }
    }

    private fun normalizeNextDataGearbox(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.isBlank() -> ""
            "automat" in lower || "dsg" in lower || "s-tronic" in lower || "tiptronic" in lower -> "Automatique"
            "schalt" in lower || "manual" in lower || "manuell" in lower -> "Manuelle"
            else -> ""
        }
    }

    private fun inferCountryFromDomain(domain: String, fallback: String): String = when {
        domain.endsWith(".be") || "2ememain" in domain || "gocar" in domain || "vroom" in domain || "autovlan" in domain -> "BE"
        domain.endsWith(".fr") || "leboncoin" in domain || "lacentrale" in domain || "autosphere" in domain || "paruvendu" in domain -> "FR"
        domain.endsWith(".de") || "mobile.de" in domain || "kleinanzeigen" in domain || "truckscout" in domain -> "DE"
        domain.endsWith(".nl") || "marktplaats" in domain || "autotrack" in domain -> "NL"
        domain.endsWith(".lu") || "luxauto" in domain -> "LU"
        domain.endsWith(".es") || "wallapop" in domain || "milanuncios" in domain || "coches.net" in domain -> "ES"
        else -> fallback
    }

    internal fun extractSellerPhone(raw: String): String {
        if (raw.isBlank()) return ""

        // 1. Explicit tel: URI or WhatsApp wa.me links
        val telUriMatch = Regex("""(?:tel:|whatsapp\.com/send\?phone=|wa\.me/)([+0-9][0-9\s.\-()]{6,20})""", RegexOption.IGNORE_CASE)
            .find(raw)
        if (telUriMatch != null) {
            val cleaned = normalizeSellerPhone(telUriMatch.groupValues[1])
            if (cleaned.isNotBlank()) return cleaned
        }

        // 2. Structured JSON telephone/phone properties
        val jsonPhoneMatch = Regex("""["'](?:telephone|phoneNumber|sellerPhone|contactPhone)["']\s*:\s*["']([+0-9][0-9\s.\-()/]{6,20})["']""", RegexOption.IGNORE_CASE)
            .find(raw)
        if (jsonPhoneMatch != null) {
            val cleaned = normalizeSellerPhone(jsonPhoneMatch.groupValues[1])
            if (cleaned.isNotBlank()) return cleaned
        }

        // 3. International BE/FR/DE/NL/LU format in text
        val text = if ('<' in raw && '>' in raw) stripTags(raw) else raw
        val intlMatch = Regex("""(?<!\d)(\+(?:32|33|49|31|352|34)[\s.\-/]?(?:\(0\)[\s.\-/]?)?[1-9](?:[\s.\-/]?\d){7,10})(?!\d)""")
            .find(text)
        if (intlMatch != null) {
            val cleaned = normalizeSellerPhone(intlMatch.groupValues[1])
            if (cleaned.isNotBlank()) return cleaned
        }

        // 4. National BE (04xx) / FR (06/07) / DE (015/016/017) mobile numbers
        val nationalMatch = Regex(
            """(?<!\d)(?:04\d{2}(?:[\s.\-/]?\d{2}){3}|0[67](?:[\s.\-/]?\d{2}){4}|01[567]\d[\s.\-/]?\d{7,9})(?!\s*(?:km|€|eur))""",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (nationalMatch != null) {
            val cleaned = normalizeSellerPhone(nationalMatch.value)
            if (cleaned.isNotBlank()) return cleaned
        }

        return ""
    }

    private fun extractSellerName(html: String): String {
        val m = Regex("""["']seller["']\s*:\s*\{[^}]{0,300}["']name["']\s*:\s*["']([^"']{2,60})["']""", RegexOption.IGNORE_CASE)
            .find(html)
        return decodeHtml(m?.groupValues?.get(1).orEmpty()).take(60)
    }

    internal fun normalizeSellerPhone(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter(Char::isDigit)
        if (digits.length !in 9..14) return ""
        // Reject obvious non-phone numbers like repeated identical digits
        if (digits.toSet().size <= 2) return ""
        return if (hasPlus) "+$digits" else digits
    }

    private fun prettyPlatformName(domain: String, url: String = ""): String = when {
        "autoscout24.be" in domain -> "AutoScout24.be"
        "autoscout24.fr" in domain -> "AutoScout24.fr"
        "autoscout24.de" in domain -> "AutoScout24.de"
        "autoscout24.nl" in domain -> "AutoScout24.nl"
        "autoscout24.lu" in domain -> "AutoScout24.lu"
        "autoscout24.es" in domain -> "AutoScout24.es"
        "luxauto" in domain -> "Luxauto.lu"
        "wallapop" in domain -> "Wallapop"
        "milanuncios" in domain -> "Milanuncios"
        "coches.net" in domain -> "Coches.net"
        "whatsapp" in domain -> "WhatsApp (canal public)"
        "2ememain" in domain || "2dehands" in domain -> "2ememain.be"
        "gocar" in domain -> "Gocar.be"
        "vroom" in domain -> "Vroom.be"
        "autovlan" in domain -> "Autovlan.be"
        "leboncoin" in domain -> "Leboncoin"
        "lacentrale" in domain -> "La Centrale"
        "autosphere" in domain -> "Autosphere"
        "paruvendu" in domain -> "ParuVendu"
        "mobile.de" in domain -> "mobile.de"
        "kleinanzeigen" in domain -> "Kleinanzeigen"
        "marktplaats" in domain -> "Marktplaats.nl"
        "truckscout" in domain -> "TruckScout24"
        "facebook" in domain && "/groups" in url.lowercase() -> "Groupe Facebook Auto"
        "facebook" in domain -> "Facebook Marketplace"
        domain.isNotBlank() -> domain.removePrefix("www.")
        else -> "Web Auto"
    }

    internal fun isEditorialOrNewsResult(
        url: String,
        title: String,
        snippet: String = ""
    ): Boolean {
        val lowerUrl = url.lowercase()
        val lowerTitle = title.lowercase()
        val lowerSnippet = snippet.lowercase()

        val newsDomains = listOf(
            "moniteurautomobile", "caradisiac", "largus.fr", "autoplus.fr", "turbo.fr",
            "automoto.fr", "autobild.de", "auto-motor-und-sport", "topgear",
            "rtl.be", "rtl.fr", "rtbf.be", "sudinfo.be", "dhnet.be", "lalibre.be",
            "lesoir.be", "lefigaro.fr", "lemonde.fr", "bfmtv.com", "20minutes.fr",
            "hln.be", "nieuwsblad.be", "standaard.be", "msn.com", "yahoo.",
            "wikipedia.org", "youtube.com", "youtu.be", "tiktok.com", "instagram.com"
        )
        if (newsDomains.any { it in lowerUrl }) return true

        val editorialUrlPaths = listOf(
            "/actu", "/actus", "/actualite", "/actualites", "/news", "/nieuws",
            "/essai", "/essais", "/test/", "/tests/", "/conseil", "/conseils",
            "/guide", "/informer", "/informieren", "/ratgeber", "/mag/", "/magazine",
            "/magazin", "/blog", "/video", "/dossier", "/comparatif", "/salon",
            "/fiches-techniques", "/fiche-technique", "/cote-auto", "/encyclopedie",
            "/themen", "/wissen", "/faq", "/wiki", "/avis/", "/reviews/"
        )
        if (editorialUrlPaths.any { it in lowerUrl }) return true

        val editorialTitlePhrases = listOf(
            "actualité", "actualités", "actu auto", "essai :", "notre essai",
            "prise en main", "comparatif", "top 10", "top 5", "les meilleures",
            "faut-il acheter", "rappel constructeur", "salon de l'auto", "nouveauté :",
            "ce qui change", "voici pourquoi", "comment choisir", "quelles voitures",
            "baromètre", "marché de l'occasion", "guide d'achat", "bilan fiabilité",
            "fiche technique", "news :", "breaking", "journal auto"
        )
        if (editorialTitlePhrases.any { it in lowerTitle || it in lowerSnippet }) return true

        return false
    }

    internal fun listingRelevanceScore(item: LiveWebListing): Int {
        var score = 0
        if (item.askingPrice >= 400.0) score += 100
        if (item.imageUrl.startsWith("http")) score += 40
        if (item.mileageKm > 0) score += 20
        if (item.sellerPhone.isNotBlank()) score += 15
        if (item.isFreshDrop) score += 10
        if ("facebook" in item.sourceDomain.lowercase() && item.askingPrice <= 0.0) score -= 5
        return score
    }

    private fun isCommercialText(text: String): Boolean {
        val lower = text.lowercase()
        return listOf(
            "utilitaire", "fourgon", "camion", "camionnette", "transit", "sprinter",
            "crafter", "trafic", "berlingo", "partner", "truckscout", "bedrijfswagen",
            "bestelwagen", "bestelbus", "kastenwagen", "lieferwagen", "nutzfahrzeug",
            "furgoneta", "furgón", "vehículo comercial", "vehiculo comercial", "ducato", "boxer",
            "jumpy", "expert", "vivaro", "master", "doblo", "caddy"
        ).any { it in lower }
    }

    private fun stripTags(raw: String): String =
        decodeHtml(raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim())

    private fun decodeHtml(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&euro;", "€")
        .replace("&nbsp;", " ")
        .trim()
}
