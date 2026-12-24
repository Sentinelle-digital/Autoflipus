package com.sentinelledigital.autoflip.data.marketplace

import android.util.Log
import com.sentinelledigital.autoflip.data.groups.CommunityGroupStore
import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.ListingScamGuard
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteria
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.SourceFetchReport
import com.sentinelledigital.autoflip.domain.model.SourceStatus
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.sentinelledigital.autoflip.domain.engine.ListingQualityGuard
import com.sentinelledigital.autoflip.domain.engine.ListingSpecHighlighter
import com.sentinelledigital.autoflip.domain.marketplace.SearchSpelling
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale

/** Builds and executes the parallel marketplace source plan for a search. */
internal object LiveMarketplaceSourcePlanner {
    /** Upper bound of listings returned by one scan (all sources combined, after dedup). */
    private const val MAX_RESULTS = 300
    private const val MAX_PARALLEL_SOURCES = 14

    /** The open portals only sell cars and vans: no request for trucks, motorhomes or machinery. */
    private val OPEN_PORTAL_CATEGORIES = VehicleCategory.entries.toSet() - setOf(
        VehicleCategory.MOTO, VehicleCategory.CAMION, VehicleCategory.CAMPING_CAR,
        VehicleCategory.REMORQUE, VehicleCategory.BUS, VehicleCategory.ENGIN_CHANTIER
    )

    /** Pure helper: which vehicle family drives source planning for this request. */
    fun resolveQueryCategory(rawQuery: String, category: VehicleCategory): VehicleCategory =
        category.takeIf { it != VehicleCategory.TOUTES }
            ?: SourcingCatalogEngine.detectCategoryFromQuery(rawQuery.trim())

    /**
     * Fair cap: round-robin across sources so a portal with many pages cannot fill the whole
     * result set and hide listings found on smaller or newly added sources.
     */
    internal fun selectListingsFairly(
        guarded: List<LiveWebListing>,
        maxResults: Int = MAX_RESULTS
    ): List<LiveWebListing> {
        val sourceQueues = guarded
            .groupBy { it.sourceDomain.ifBlank { it.sourcePlatform } }
            .values
            .map { sourceList ->
                sourceList.sortedByDescending { LiveMarketplaceFetcher.listingRelevanceScore(it) }.toMutableList()
            }
            .sortedByDescending { queue ->
                queue.firstOrNull()?.let { LiveMarketplaceFetcher.listingRelevanceScore(it) } ?: 0
            }
        val selected = mutableListOf<LiveWebListing>()
        var cursor = 0
        while (sourceQueues.isNotEmpty() && selected.size < maxResults && sourceQueues.any { it.isNotEmpty() }) {
            val queue = sourceQueues[cursor % sourceQueues.size]
            if (queue.isNotEmpty()) selected += queue.removeAt(0)
            cursor++
        }
        return selected
    }

    suspend fun fetchMultiSiteListings(
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: VehicleCategory = VehicleCategory.TOUTES,
        onPartial: (suspend (LiveWebSearchResult) -> Unit)? = null
    ): Result<LiveWebSearchResult> = withContext(Dispatchers.IO) {
        val rawTrimmed = query.trim()
        val isGeneric = LiveMarketplaceFetcher.isGenericBrowseQuery(rawTrimmed)
        // Portals answer the glued spelling best: "T-MAX" is searched as "tmax".
        val searchKeyword = if (isGeneric) "" else SearchSpelling.portalQuery(rawTrimmed)
        val displayQuery = rawTrimmed.ifBlank { "Toutes opportunités auto & utilitaires" }
        val budgetInt = maxBudget.trim().toIntOrNull()
        val encodedQuery = if (searchKeyword.isNotBlank()) URLEncoder.encode(searchKeyword, "UTF-8") else ""
        val webSearchTerm = if (searchKeyword.isNotBlank()) searchKeyword else "Volkswagen OR BMW OR Audi OR Peugeot OR Renault"
        // Vehicle family: prefer the category explicitly passed in, then detect from query.
        val queryCategory = resolveQueryCategory(rawTrimmed, category)
        val isMoto = queryCategory == VehicleCategory.MOTO
        // Car-only portals are replaced by their motorcycle section when MOTO is selected.
        fun autoScoutPath(base: String, countryCode: String): String =
            if (isMoto) "$base/lst-moto?sort=age&desc=1&cy=$countryCode"
            else "$base/lst?sort=age&desc=1&cy=$countryCode&atype=C"

        // One portal page rarely lists more than ~25 ads, so fetch several pages when the site
        // supports pagination. Pages share the same source id and are merged into one report.
        fun addPortalPages(
            target: MutableList<LiveMarketplaceFetcher.SourceTask>,
            id: String,
            label: String,
            country: String,
            sourceName: String,
            domain: String,
            urls: List<String>
        ) {
            urls.forEach { pageUrl ->
                target.add(LiveMarketplaceFetcher.SourceTask(id, label, country) {
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = pageUrl,
                        sourceName = sourceName,
                        domain = domain,
                        country = country
                    )
                })
            }
        }

        val tasks = mutableListOf<LiveMarketplaceFetcher.SourceTask>().apply {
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
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("bing_be", "Recherche web BE (Bing RSS)", "BE") {
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:autoscout24.be/fr/offres OR site:2ememain.be/v/autos OR site:gocar.be/fr/voitures OR site:autovlan.be) -actu -essai -conseils",
                        defaultCountry = "BE",
                        budgetInt = budgetInt
                    )
                })
                val autoScoutBeBase = autoScoutPath("https://www.autoscout24.be/fr", "B") +
                    (if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else "") +
                    (budgetInt?.let { "&priceto=$it" }.orEmpty())
                addPortalPages(
                    this,
                    id = "autoscout_be",
                    label = "AutoScout24.be",
                    country = "BE",
                    sourceName = "AutoScout24.be",
                    domain = "autoscout24.be",
                    urls = listOf(autoScoutBeBase, "$autoScoutBeBase&page=2")
                )
                val twoMemeMainBase = when {
                    isMoto && encodedQuery.isNotBlank() -> "https://www.2ememain.be/l/motos/q/$encodedQuery/"
                    isMoto -> "https://www.2ememain.be/l/motos/"
                    encodedQuery.isNotBlank() -> "https://www.2ememain.be/l/autos/q/$encodedQuery/"
                    else -> "https://www.2ememain.be/l/autos/"
                }
                addPortalPages(
                    this,
                    id = "2ememain_be",
                    label = "2ememain.be",
                    country = "BE",
                    sourceName = "2ememain.be",
                    domain = "2ememain.be",
                    urls = listOf(twoMemeMainBase, "${twoMemeMainBase}p/2/", "${twoMemeMainBase}p/3/")
                )
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("gocar_be", "Gocar.be", "BE") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.gocar.be/fr/voitures-d-occasion?q=$encodedQuery"
                    } else {
                        "https://www.gocar.be/fr/voitures-d-occasion"
                    }
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Gocar.be",
                        domain = "gocar.be",
                        country = "BE"
                    )
                })
                if (isMoto) add(LiveMarketplaceFetcher.SourceTask("motooccasion_be", "Moto-Occasion.be", "BE") {
                    val priceParam = budgetInt?.let { "?car_price_max=$it" }.orEmpty()
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = "https://www.moto-occasion.be/annonces/$priceParam",
                        sourceName = "Moto-Occasion.be",
                        domain = "moto-occasion.be",
                        country = "BE"
                    )
                })
                if (isMoto) add(LiveMarketplaceFetcher.SourceTask("occasionsmotos_be", "Occasions Motos", "BE") {
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = "https://occasions-motos.be/achat-de-motos-doccasion/",
                        sourceName = "Occasions Motos",
                        domain = "occasions-motos.be",
                        country = "BE"
                    )
                })
            }

            // 2. France: web RSS + direct portals
            if (includeFr) {
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("bing_fr", "Recherche web FR (Bing RSS)", "FR") {
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:leboncoin.fr/ad/voitures OR site:lacentrale.fr/auto-occasion-annonce OR site:autoscout24.fr/offres OR site:paruvendu.fr/a/voiture-occasion) -actu -essai -guide",
                        defaultCountry = "FR",
                        budgetInt = budgetInt
                    )
                })
                val autoScoutFrBase = autoScoutPath("https://www.autoscout24.fr", "F") +
                    (if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else "") +
                    (budgetInt?.let { "&priceto=$it" }.orEmpty())
                addPortalPages(
                    this,
                    id = "autoscout_fr",
                    label = "AutoScout24.fr",
                    country = "FR",
                    sourceName = "AutoScout24.fr",
                    domain = "autoscout24.fr",
                    urls = listOf(autoScoutFrBase, "$autoScoutFrBase&page=2")
                )
                add(LiveMarketplaceFetcher.SourceTask("paruvendu_fr", "ParuVendu", "FR") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.paruvendu.fr/auto-moto/listefo/default/default?kw=$encodedQuery"
                    } else {
                        "https://www.paruvendu.fr/auto-moto/listefo/default/default"
                    }
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "ParuVendu",
                        domain = "paruvendu.fr",
                        country = "FR"
                    )
                })
                add(LiveMarketplaceFetcher.SourceTask("leboncoin_fr", "Leboncoin", "FR") {
                    val textParam = if (encodedQuery.isNotBlank()) "&text=$encodedQuery" else ""
                    val priceParam = budgetInt?.let { "&price=min-$it" }.orEmpty()
                    // category=2 is cars, category=3 is motos; commercial families keep a free text search.
                    val categoryParam = when {
                        isMoto -> "category=3&"
                        queryCategory.isCommercialCategory -> ""
                        else -> "category=2&"
                    }
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = "https://www.leboncoin.fr/recherche?${categoryParam}sort=time&order=desc$textParam$priceParam",
                        sourceName = "Leboncoin",
                        domain = "leboncoin.fr",
                        country = "FR"
                    )
                })
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("lacentrale_fr", "La Centrale", "FR") {
                    val q = if (encodedQuery.isNotBlank()) "makesModelsCommercialNames=$encodedQuery" else ""
                    val priceParams = buildList {
                        if (q.isNotBlank()) add(q)
                        budgetInt?.let { add("priceMax=$it") }
                    }.joinToString("&")
                    val url = if (priceParams.isNotBlank()) "https://www.lacentrale.fr/listing?$priceParams" else "https://www.lacentrale.fr/listing"
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "La Centrale",
                        domain = "lacentrale.fr",
                        country = "FR"
                    )
                })
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("autosphere_fr", "Autosphere", "FR") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.autosphere.fr/recherche?q=$encodedQuery"
                    } else {
                        "https://www.autosphere.fr/recherche"
                    }
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Autosphere",
                        domain = "autosphere.fr",
                        country = "FR"
                    )
                })
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("aramisauto_fr", "Aramisauto", "FR") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.aramisauto.com/achat/occasion?q=$encodedQuery"
                    } else {
                        "https://www.aramisauto.com/achat/occasion"
                    }
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Aramisauto",
                        domain = "aramisauto.com",
                        country = "FR"
                    )
                })
            }

            // 3. Germany: web RSS + direct portals
            if (includeDe) {
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("bing_de", "Recherche web DE (Bing RSS)", "DE") {
                    val proExtra = if (includeCommercial) " OR site:truckscout24.de" else ""
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:mobile.de/fahrzeuge OR site:kleinanzeigen.de/s-anzeige OR site:autoscout24.de/angebote$proExtra) -news -ratgeber -test",
                        defaultCountry = "DE",
                        budgetInt = budgetInt
                    )
                })
                // Keyword searches on Kleinanzeigen use another URL shape, so page 2 is only fetched for browse listings.
                val kleinanzeigenUrls = when {
                    isMoto && encodedQuery.isNotBlank() -> listOf("https://www.kleinanzeigen.de/s-motorraeder-roller/$encodedQuery/k0c305")
                    isMoto -> listOf(
                        "https://www.kleinanzeigen.de/s-motorraeder-roller/c305",
                        "https://www.kleinanzeigen.de/s-motorraeder-roller/seite:2/c305"
                    )
                    encodedQuery.isNotBlank() -> listOf("https://www.kleinanzeigen.de/s-autos/$encodedQuery/k0c216")
                    else -> listOf(
                        "https://www.kleinanzeigen.de/s-autos/c216",
                        "https://www.kleinanzeigen.de/s-autos/seite:2/c216"
                    )
                }
                addPortalPages(
                    this,
                    id = "kleinanzeigen_de",
                    label = "Kleinanzeigen",
                    country = "DE",
                    sourceName = "Kleinanzeigen",
                    domain = "kleinanzeigen.de",
                    urls = kleinanzeigenUrls
                )
                val autoScoutDeBase = autoScoutPath("https://www.autoscout24.de", "D") +
                    (if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else "") +
                    (budgetInt?.let { "&priceto=$it" }.orEmpty())
                addPortalPages(
                    this,
                    id = "autoscout_de",
                    label = "AutoScout24.de",
                    country = "DE",
                    sourceName = "AutoScout24.de",
                    domain = "autoscout24.de",
                    urls = listOf(autoScoutDeBase, "$autoScoutDeBase&page=2")
                )
            }

            // 4. Netherlands: web RSS + Marktplaats + AutoScout24
            if (includeNl) {
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("bing_nl", "Recherche web NL (Bing RSS)", "NL") {
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:marktplaats.nl/v/auto-s OR site:autoscout24.nl OR site:gocar.be/nl OR site:2dehands.be/nl) -nieuws -test",
                        defaultCountry = "NL",
                        budgetInt = budgetInt
                    )
                })
                val marktplaatsBase = when {
                    isMoto && encodedQuery.isNotBlank() -> "https://www.marktplaats.nl/l/motoren/q/$encodedQuery/"
                    isMoto -> "https://www.marktplaats.nl/l/motoren/"
                    encodedQuery.isNotBlank() -> "https://www.marktplaats.nl/l/auto-s/q/$encodedQuery/"
                    else -> "https://www.marktplaats.nl/l/auto-s/"
                }
                addPortalPages(
                    this,
                    id = "marktplaats_nl",
                    label = "Marktplaats.nl",
                    country = "NL",
                    sourceName = "Marktplaats.nl",
                    domain = "marktplaats.nl",
                    urls = listOf(marktplaatsBase, "${marktplaatsBase}p/2/")
                )
                val autoScoutNlBase = autoScoutPath("https://www.autoscout24.nl", "NL") +
                    (if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else "") +
                    (budgetInt?.let { "&priceto=$it" }.orEmpty())
                addPortalPages(
                    this,
                    id = "autoscout_nl",
                    label = "AutoScout24.nl",
                    country = "NL",
                    sourceName = "AutoScout24.nl",
                    domain = "autoscout24.nl",
                    urls = listOf(autoScoutNlBase, "$autoScoutNlBase&page=2")
                )
            }

            // 5. Luxembourg: web RSS + AutoScout24 LU + Luxauto
            if (includeLu) {
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("bing_lu", "Recherche web LU (Bing RSS)", "LU") {
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:autoscout24.lu OR site:luxauto.lu OR site:2ememain.be) -actualité -guide",
                        defaultCountry = "LU",
                        budgetInt = budgetInt
                    )
                })
                val autoScoutLuBase = autoScoutPath("https://www.autoscout24.lu", "L") +
                    (if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else "") +
                    (budgetInt?.let { "&priceto=$it" }.orEmpty())
                addPortalPages(
                    this,
                    id = "autoscout_lu",
                    label = "AutoScout24.lu",
                    country = "LU",
                    sourceName = "AutoScout24.lu",
                    domain = "autoscout24.lu",
                    urls = listOf(autoScoutLuBase, "$autoScoutLuBase&page=2")
                )
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("luxauto_lu", "Luxauto.lu", "LU") {
                    val url = if (encodedQuery.isNotBlank()) {
                        "https://www.luxauto.lu/fr/recherche?q=$encodedQuery"
                    } else {
                        "https://www.luxauto.lu/fr/recherche"
                    }
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = url,
                        sourceName = "Luxauto.lu",
                        domain = "luxauto.lu",
                        country = "LU"
                    )
                })
            }

            // 6. Spain: web RSS + AutoScout24 ES
            if (includeEs) {
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("bing_es", "Recherche web ES (Bing RSS)", "ES") {
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($webSearchTerm) (site:wallapop.com OR site:milanuncios.com OR site:coches.net OR site:autoscout24.es/offers) -noticias -prueba -guia",
                        defaultCountry = "ES",
                        budgetInt = budgetInt
                    )
                })
                val autoScoutEsBase = autoScoutPath("https://www.autoscout24.es", "E") +
                    (if (encodedQuery.isNotBlank()) "&q=$encodedQuery" else "") +
                    (budgetInt?.let { "&priceto=$it" }.orEmpty())
                addPortalPages(
                    this,
                    id = "autoscout_es",
                    label = "AutoScout24.es",
                    country = "ES",
                    sourceName = "AutoScout24.es",
                    domain = "autoscout24.es",
                    urls = listOf(autoScoutEsBase, "$autoScoutEsBase&page=2")
                )
                add(LiveMarketplaceFetcher.SourceTask("wallapop_es", "Wallapop", "ES") {
                    val keyword = if (searchKeyword.isNotBlank()) searchKeyword else if (isMoto) "moto" else "coches de segunda mano"
                    LiveMarketplaceFetcher.fetchWallapopOrThrow(keyword, budgetInt)
                })
                add(LiveMarketplaceFetcher.SourceTask("milanuncios_es", "Milanuncios", "ES") {
                    val qParam = if (encodedQuery.isNotBlank()) "?s=$encodedQuery" else ""
                    val base = if (isMoto) "https://www.milanuncios.com/motos-de-segunda-mano/" else "https://www.milanuncios.com/coches-de-segunda-mano/"
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = base + qParam,
                        sourceName = "Milanuncios",
                        domain = "milanuncios.com",
                        country = "ES"
                    )
                })
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("cochesnet_es", "Coches.net", "ES") {
                    val qParam = if (encodedQuery.isNotBlank()) "?Text=$encodedQuery" else ""
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = "https://www.coches.net/segunda-mano/$qParam",
                        sourceName = "Coches.net",
                        domain = "coches.net",
                        country = "ES"
                    )
                })
                if (!isMoto) add(LiveMarketplaceFetcher.SourceTask("cochescom_es", "Coches.com", "ES") {
                    LiveMarketplaceFetcher.fetchPortalHtmlOrThrow(
                        url = "https://www.coches.com/coches-segunda-mano/",
                        sourceName = "Coches.com",
                        domain = "coches.com",
                        country = "ES"
                    )
                })
            }

            // 6b. Specialised vehicle families: motos, trucks, motorhomes, trailers, buses, machinery.
            // Each family gets its own multilingual web query across the specialist portals.
            if (queryCategory in setOf(
                    VehicleCategory.MOTO, VehicleCategory.CAMION, VehicleCategory.CAMPING_CAR,
                    VehicleCategory.REMORQUE, VehicleCategory.BUS, VehicleCategory.ENGIN_CHANTIER
                )
            ) {
                val familyCountry = when (upperCountry) {
                    "TOUS", "BENELUX" -> "BE"
                    else -> upperCountry
                }
                val familyLang = SourcingMarkets.defaultLanguage(familyCountry)
                val keyword = queryCategory.keyword(familyLang)
                val terms = when (queryCategory) {
                    VehicleCategory.MOTO -> "moto OR motard OR scooter OR motorrad OR motocicleta OR quad"
                    VehicleCategory.CAMION -> "camion OR \"poids lourd\" OR LKW OR vrachtwagen OR camión OR tractora"
                    VehicleCategory.CAMPING_CAR -> "\"camping-car\" OR mobilhome OR motorhome OR wohnmobil OR camper OR autocaravana"
                    VehicleCategory.REMORQUE -> "remorque OR \"porte-voiture\" OR aanhanger OR anhänger OR remolque"
                    VehicleCategory.BUS -> "bus OR minibus OR autocar OR reisebus OR autobús"
                    VehicleCategory.ENGIN_CHANTIER -> "\"engin de chantier\" OR tractopelle OR \"mini-pelle\" OR Bagger OR graafmachine OR excavadora"
                    else -> keyword
                }
                val sites = when (queryCategory) {
                    VehicleCategory.MOTO -> "site:leboncoin.fr/ad/motos OR site:2ememain.be/l/motos OR site:marktplaats.nl/l/motoren OR site:mobile.de/motorrad OR site:autoscout24.be/fr/motos OR site:kleinanzeigen.de/s-motorraeder-roller OR site:wallapop.com OR site:milanuncios.com/motos"
                    VehicleCategory.CAMION -> "site:leboncoin.fr OR site:truckscout24.de OR site:mobile.de OR site:autoscout24.be OR site:marktplaats.nl OR site:wallapop.com"
                    VehicleCategory.CAMPING_CAR -> "site:leboncoin.fr OR site:marktplaats.nl OR site:mobile.de OR site:autoscout24.be OR site:wallapop.com OR site:milanuncios.com"
                    VehicleCategory.REMORQUE -> "site:leboncoin.fr OR site:2ememain.be OR site:marktplaats.nl OR site:mobile.de OR site:wallapop.com OR site:milanuncios.com"
                    VehicleCategory.BUS -> "site:leboncoin.fr OR site:mobile.de OR site:autoscout24.be OR site:marktplaats.nl OR site:wallapop.com OR site:milanuncios.com"
                    VehicleCategory.ENGIN_CHANTIER -> "site:leboncoin.fr OR site:2ememain.be OR site:marktplaats.nl OR site:mobile.de OR site:wallapop.com OR site:milanuncios.com"
                    else -> "site:leboncoin.fr OR site:autoscout24.be OR site:mobile.de OR site:marktplaats.nl"
                }
                val familyKeyword = searchKeyword.ifBlank { keyword }
                add(LiveMarketplaceFetcher.SourceTask("bing_${queryCategory.name.lowercase()}", "Recherche ${queryCategory.label}", familyCountry) {
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
                        searchQuery = "($familyKeyword OR $terms) ($sites)",
                        defaultCountry = familyCountry,
                        budgetInt = budgetInt
                    )
                })
            }

            // 7. Commercial vehicles & utility portals (multilingual Benelux/FR/DE/ES)
            if ((includeCommercial || queryCategory.isCommercialCategory) && !isMoto) {
                val proCountry = when (upperCountry) {
                    "TOUS" -> "EU"
                    "BENELUX" -> "BE"
                    else -> upperCountry
                }
                add(LiveMarketplaceFetcher.SourceTask("bing_pro", "Recherche utilitaires (Bing RSS)", proCountry) {
                    val proQuery = if (searchKeyword.isNotBlank()) {
                        "($searchKeyword utilitaire OR fourgon OR bestelwagen OR Transporter OR furgoneta)"
                    } else {
                        "(utilitaire OR fourgon OR bestelwagen OR Sprinter OR Trafic OR Transit OR furgoneta)"
                    }
                    LiveMarketplaceFetcher.fetchBingRssOrThrow(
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
            add(LiveMarketplaceFetcher.SourceTask("bing_fb_public", "Facebook Marketplace public (Bing RSS)", fbCountry) {
                LiveMarketplaceFetcher.fetchBingRssOrThrow(
                    searchQuery = "($fbTerm) ($geoTerm) site:facebook.com/marketplace",
                    defaultCountry = fbCountry,
                    budgetInt = budgetInt
                )
            })
            add(LiveMarketplaceFetcher.SourceTask("bing_fb_groups", "Groupes Facebook publics (Bing RSS)", fbCountry) {
                LiveMarketplaceFetcher.fetchBingRssOrThrow(
                    searchQuery = "($fbTerm vente achat automobile) ($geoTerm) site:facebook.com/groups",
                    defaultCountry = fbCountry,
                    budgetInt = budgetInt
                )
            })
            add(LiveMarketplaceFetcher.SourceTask("bing_whatsapp_public", "Canaux WhatsApp publics (Bing RSS)", fbCountry) {
                LiveMarketplaceFetcher.fetchBingRssOrThrow(
                    searchQuery = "($fbTerm) ($geoTerm) (site:whatsapp.com/channel OR site:chat.whatsapp.com)",
                    defaultCountry = fbCountry,
                    budgetInt = budgetInt
                )
            })

            // 8a. Portals with open listing pages. The background watch (no partial callback) reads
            // a single page per portal to spare mobile data.
            val openCountries = buildSet {
                if (includeBe) add("BE")
                if (includeNl) add("NL")
                if (includeLu) add("LU")
                if (includeFr) add("FR")
                if (includeDe) add("DE")
                if (includeEs) add("ES")
            }
            if (isMoto || queryCategory in OPEN_PORTAL_CATEGORIES) {
                OpenPortalSources.plan(searchKeyword, openCountries, isMoto, thorough = onPartial != null).forEach { request ->
                    add(LiveMarketplaceFetcher.SourceTask(request.portal.id, request.portal.label, request.portal.country) {
                        OpenPortalSources.fetchOrThrow(request, budgetInt)
                    })
                }
            }

            // 8b. Public Telegram channels (web preview t.me/s/<handle>, no login needed):
            // the built-in list, then the channels the user added in "Groupes".
            (CommunityGroupStore.telegramSources + LiveMarketplaceFetcher.telegramPublicChannels)
                .distinctBy { it.handle.lowercase(Locale.ROOT) }.forEach { channel ->
                val included = when (channel.country) {
                    "FR" -> includeFr
                    "ES" -> includeEs
                    "DE" -> includeDe
                    "BE" -> includeBe
                    "NL" -> includeNl
                    "LU" -> includeLu
                    else -> false
                }
                if (included) {
                    add(LiveMarketplaceFetcher.SourceTask("telegram_${channel.handle}", "Telegram @${channel.handle}", channel.country) {
                        LiveMarketplaceFetcher.fetchTelegramChannelOrThrow(channel, budgetInt)
                    })
                }
            }

            // 9. DuckDuckGo Lite HTML backup across all selected markets
            add(LiveMarketplaceFetcher.SourceTask("ddg_all", "DuckDuckGo (recherche web)", "EU") {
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
                LiveMarketplaceFetcher.fetchDuckDuckGoLiteOrThrow("$ddgTerm ($siteClause)", budgetInt)
            })
        }

        val criteria = SourcingCriteriaParser.parse(rawTrimmed, maxBudget, includeCommercial || queryCategory.isCommercialCategory)
        val slots = arrayOfNulls<LiveMarketplaceFetcher.SourceOutcome>(tasks.size)
        val completedOutcomes = mutableListOf<LiveMarketplaceFetcher.SourceOutcome>()
        val outcomesLock = Any()
        // Photo/phone lookups start as soon as a partial result lists candidates, then the
        // final result reuses them instead of waiting for a fresh batch after the last source.
        val enrichment = LiveMarketplaceProgressiveEnricher()
        val outcomes = coroutineScope scanScope@{
            val signal = Channel<Unit>(Channel.CONFLATED)
            // Dozens of pages at once share the phone's bandwidth and processor until each of them
            // nears the 11 s call timeout. A few at a time answer sooner and fail less often.
            val slotsLeft = Semaphore(MAX_PARALLEL_SOURCES)
            val jobs = firstPagesFirst(tasks.map { it.id }).map { index ->
                val task = tasks[index]
                async {
                    val outcome = slotsLeft.withPermit { executeSourceTask(task) }
                    slots[index] = outcome
                    synchronized(outcomesLock) { completedOutcomes += outcome }
                    signal.trySend(Unit)
                    outcome
                }
            }
            // Partial updates run beside the source tasks: a slow scoring pass never delays
            // a site fetch, and conflated signals skip work when several sites answer at once.
            val partialJob = onPartial?.let { emitPartial ->
                launch {
                    var lastEmitAt = 0L
                    var lastPassMs = 0L
                    for (ignored in signal) {
                        val snapshot = synchronized(outcomesLock) { completedOutcomes.toList() }
                        // Keep the freshest update instead of dropping it: wait for the throttle
                        // window, then emit a snapshot that also includes any new enrichment.
                        // A slow pass also widens the window, to leave the processor to the sites.
                        val window = maxOf(500L, lastPassMs * 2)
                        val wait = window - (System.currentTimeMillis() - lastEmitAt)
                        if (snapshot.size < tasks.size && wait > 0) delay(wait)
                        lastEmitAt = System.currentTimeMillis()
                        val partial = assembleSearchResult(
                            outcomes = snapshot,
                            displayQuery = displayQuery,
                            criteria = criteria,
                            budgetInt = budgetInt,
                            enrichMetadata = false,
                            logStages = false,
                            enrichment = enrichment
                        )
                        lastPassMs = System.currentTimeMillis() - lastEmitAt
                        if (partial != null) {
                            enrichment.startMissing(partial.listings, this@scanScope) { signal.trySend(Unit) }
                            Log.d(
                                "LivePlanner",
                                "partial sources=${partial.verifiedWebSources.size} listings=${partial.listings.size} done=${snapshot.size}/${tasks.size} launched=${enrichment.launchedCount} filled=${enrichment.filledCount} photos=${partial.listings.count { it.imageUrl.isNotBlank() }} phones=${partial.listings.count { it.sellerPhone.isNotBlank() }}"
                            )
                            try {
                                emitPartial(partial)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Throwable) {
                                LiveMarketplaceFetcher.logWarn("Partial result callback failed: ${t.message}")
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
            signal.close()
            partialJob?.join()
            slots.filterNotNull()
        }
        val reports = mergeSourceReports(outcomes)
        val finalStartedAt = System.currentTimeMillis()
        val finalResult = assembleSearchResult(
            outcomes = outcomes,
            displayQuery = displayQuery,
            criteria = criteria,
            budgetInt = budgetInt,
            enrichMetadata = true,
            logStages = true,
            enrichment = enrichment
        )
        Log.d(
            "LivePlanner",
            "final assembled in ${System.currentTimeMillis() - finalStartedAt} ms launched=${enrichment.launchedCount} filled=${enrichment.filledCount}"
        )
        if (finalResult != null) {
            Result.success(finalResult)
        } else {
            val results = outcomes.flatMap { it.listings }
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
        }
    }

    /** Order of the tasks: the first page of every source, then the second pages, and so on. */
    internal fun firstPagesFirst(sourceIds: List<String>): List<Int> {
        val seen = HashMap<String, Int>()
        val pageOf = sourceIds.map { id -> seen.merge(id, 1, Int::plus)!! }
        return sourceIds.indices.sortedBy { pageOf[it] }
    }

    private suspend fun executeSourceTask(task: LiveMarketplaceFetcher.SourceTask): LiveMarketplaceFetcher.SourceOutcome {
        val started = System.currentTimeMillis()
        return try {
            val listings = task.block()
            LiveMarketplaceFetcher.SourceOutcome(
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
        } catch (e: LiveMarketplaceFetcher.SourceFetchException) {
            LiveMarketplaceFetcher.logWarn("Source ${task.id} failed: ${e.message}")
            LiveMarketplaceFetcher.SourceOutcome(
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
            LiveMarketplaceFetcher.logWarn("Source ${task.id} failed: ${t.message}")
            val status = if (t is UnknownHostException || t is java.io.IOException) {
                SourceStatus.NETWORK_ERROR
            } else {
                SourceStatus.PARSE_ERROR
            }
            LiveMarketplaceFetcher.SourceOutcome(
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

    // Paginated portals emit one outcome per page: merge them into one source report.
    private fun mergeSourceReports(outcomes: List<LiveMarketplaceFetcher.SourceOutcome>): List<SourceFetchReport> =
        outcomes.map { it.report }
            .groupBy { it.sourceId }
            .map { (_, group) ->
                if (group.size == 1) {
                    group.first()
                } else {
                    val total = group.sumOf { it.resultCount }
                    val failure = group.firstOrNull { it.status != SourceStatus.OK && it.status != SourceStatus.EMPTY }
                    group.first().copy(
                        status = when {
                            total > 0 -> SourceStatus.OK
                            failure != null -> failure.status
                            else -> SourceStatus.EMPTY
                        },
                        resultCount = total,
                        httpCode = if (total > 0) null else failure?.httpCode,
                        message = when {
                            total > 0 -> ""
                            failure != null -> failure.message
                            else -> group.first().message
                        },
                        durationMs = group.maxOf { it.durationMs }
                    )
                }
            }

    /**
     * Filters, scores and caps one set of source outcomes (partial during a scan, or final).
     * Returns null when no listing survives the filters. Metadata enrichment (HTTP lookups)
     * runs only for the final result so partial updates stay fast.
     */
    private suspend fun assembleSearchResult(
        outcomes: List<LiveMarketplaceFetcher.SourceOutcome>,
        displayQuery: String,
        criteria: SourcingCriteria,
        budgetInt: Int?,
        enrichMetadata: Boolean,
        logStages: Boolean,
        enrichment: LiveMarketplaceProgressiveEnricher? = null
    ): LiveWebSearchResult? {
        val reports = mergeSourceReports(outcomes)
        // Mileage written only in the title or description still feeds the km filter, sort and card.
        val rawResults = outcomes.flatMap { it.listings }.map(ListingSpecHighlighter::withTextMileage)
        // Quality agent (rules): off-topic posts, parts, rentals and impossible values never reach the user.
        val quality = ListingQualityGuard.screen(rawResults)
        val results = quality.kept
        val baseFiltered = results
            .asSequence()
            .filter { it.title.isNotBlank() && it.listingUrl.startsWith("http") }
            .filterNot { LiveMarketplaceFetcher.isEditorialOrNewsResult(it.listingUrl, it.title, it.summary) }
            .filter { item ->
                budgetInt == null || item.askingPrice <= 0.0 || item.askingPrice <= budgetInt
            }
            .filter { SourcingCriteriaParser.matches(it, criteria) }
            .toList()

        if (logStages) Log.d("LivePlanner", "outcomes=${results.size} baseFiltered=${baseFiltered.size}")
        val pricedOrFb = baseFiltered.filter {
            it.askingPrice >= 400.0 ||
                "facebook" in it.sourceDomain.lowercase() ||
                "whatsapp" in it.sourceDomain.lowercase() ||
                "t.me" in it.sourceDomain.lowercase() ||
                SourceKind.fromListing(it) in setOf(SourceKind.FACEBOOK_GROUPE, SourceKind.WHATSAPP, SourceKind.TELEGRAM)
        }
        val orderedPool = if (pricedOrFb.size >= 5) pricedOrFb else baseFiltered
        if (logStages) Log.d("LivePlanner", "pricedOrFb=${pricedOrFb.size} pool=${orderedPool.size}")
        val dedup = ListingDedupEngine.deduplicate(orderedPool)
        if (logStages) Log.d("LivePlanner", "dedup=${dedup.listings.size} merged=${dedup.mergedCount}")
        val guarded = CommercialOpportunityEngine.annotateAll(ListingScamGuard.annotateAll(dedup.listings))
        val filtered = selectListingsFairly(guarded)
        if (logStages) Log.d("LivePlanner", "selected=${filtered.size} queues=${guarded.map { it.sourceDomain.ifBlank { it.sourcePlatform } }.distinct().size}")

        if (filtered.isEmpty()) return null
        val cachedMeta = enrichment?.applyCached(filtered) ?: filtered
        val enriched = when {
            !enrichMetadata -> cachedMeta
            enrichment != null -> enrichment.enrichNow(cachedMeta)
            else -> LiveMarketplaceFetcher.enrichListingsMetadata(cachedMeta)
        }
        val refreshed = enriched.map { ListingDataQuality.refreshConfidence(it) }
        val sources = refreshed.map { it.sourceDomain.ifBlank { it.sourcePlatform } }.distinct()
        return LiveWebSearchResult(
            queryUsed = displayQuery,
            listings = refreshed,
            verifiedWebSources = sources,
            searchQueriesExecuted = listOf(displayQuery),
            sourceReports = reports,
            duplicatesMerged = dedup.mergedCount,
            qualityRemoved = quality.removed,
            qualitySuspectIds = quality.suspects.map { it.id }.filter { id -> refreshed.any { it.id == id } }
        )
    }
}
