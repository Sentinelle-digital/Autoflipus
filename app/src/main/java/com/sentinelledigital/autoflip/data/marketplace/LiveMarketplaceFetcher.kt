package com.sentinelledigital.autoflip.data.marketplace

import android.util.Log
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ListingScamGuard
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.VehicleTaxonomy
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.SourceFetchReport
import com.sentinelledigital.autoflip.domain.model.SourceStatus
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
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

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

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun JsonObject.str(key: String): String = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.doubleVal(key: String): Double? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull() }
    private fun JsonObject.intVal(key: String): Int? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.replace(Regex("[^0-9]"), "")?.toIntOrNull() }

    internal data class HttpFetchResult(val code: Int?, val body: String?, val error: String?)

    internal class SourceFetchException(
        val status: SourceStatus,
        val httpCode: Int? = null,
        override val message: String
    ) : Exception(message)

    internal data class SourceTask(
        val id: String,
        val label: String,
        val country: String,
        val block: suspend () -> List<LiveWebListing>
    )

    internal data class TelegramPublicChannel(val handle: String, val label: String, val country: String)

    /**
     * Public Telegram channels with a readable web preview (https://t.me/s/<handle>), each one
     * checked on 2026-12-23 (vehicle ads with prices, post in the last months). Private groups
     * are read through the in-app group reader (Telegram Web, user's own account).
     */
    internal val telegramPublicChannels = listOf(
        TelegramPublicChannel("carsbelgium", "Cars Belgium", "BE"),
        TelegramPublicChannel("autobazar_nl", "AutoBazar Pays-Bas", "NL"),
        TelegramPublicChannel("automarkt_de", "AutoMarkt DE", "DE"),
        TelegramPublicChannel("rnautomobile", "R.N. Automobile", "DE"),
        TelegramPublicChannel("autobazargermany", "AutoBazar Allemagne", "DE"),
        TelegramPublicChannel("autobazar_de", "AutoBazar Allemagne (UA)", "DE"),
        TelegramPublicChannel("frankfurtauto", "Frankfurt Auto (export)", "DE"),
        TelegramPublicChannel("DiMelAuctions", "DiMel enchères (VU, autos)", "DE"),
        TelegramPublicChannel("autoseredingermany", "Auto Seredin (export luxe)", "DE"),
        TelegramPublicChannel("auto_ueropua", "Europe Auto", "DE"),
        TelegramPublicChannel("motoocasion", "Moto-Ocasión", "ES"),
        TelegramPublicChannel("chorizaelcoche", "Choriza el Coche", "ES"),
        TelegramPublicChannel("autoinspain", "Auto in Spain", "ES")
    )

    internal data class SourceOutcome(
        val listings: List<LiveWebListing>,
        val report: SourceFetchReport
    )

    internal fun nowMs(): Long = System.currentTimeMillis()

    internal fun stampListing(
        listing: LiveWebListing,
        method: String,
        retrievedAtMs: Long = nowMs(),
        publishedAtMs: Long = listing.publishedAtMs
    ): LiveWebListing {
        val withMeta = listing.copy(
            imageUrl = LiveMarketplaceImageEnricher.upgradeImageUrl(listing.imageUrl),
            extractionMethod = method,
            retrievedAtMs = retrievedAtMs,
            publishedAtMs = publishedAtMs
        )
        return ListingDataQuality.refreshConfidence(withMeta)
    }

    internal fun isGenericBrowseQuery(query: String): Boolean {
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

    internal fun logWarn(msg: String, t: Throwable? = null) {
        runCatching {
            if (t != null) Log.w(TAG, msg, t) else Log.w(TAG, msg)
        }
    }

    internal fun logDebug(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    suspend fun fetchMultiSiteListings(
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory = com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory.TOUTES,
        onPartial: (suspend (LiveWebSearchResult) -> Unit)? = null
    ): Result<LiveWebSearchResult> = LiveMarketplaceSourcePlanner.fetchMultiSiteListings(
        query, countryFilter, maxBudget, includeCommercial, category, onPartial
    )

        internal fun executeGetDetailed(url: String): HttpFetchResult {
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

    internal fun executeGet(url: String): String? = executeGetDetailed(url).body

    internal fun requireBody(url: String, label: String): String {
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

    internal fun fetchBingRssOrThrow(
        searchQuery: String,
        defaultCountry: String,
        budgetInt: Int?
    ): List<LiveWebListing> {
        val encoded = URLEncoder.encode(searchQuery, "UTF-8")
        val xml = requireBody("https://www.bing.com/search?format=rss&count=25&q=$encoded", "Bing RSS")
        return parseBingRssXml(xml, defaultCountry, budgetInt)
    }

    internal fun parseBingRssXml(xml: String, defaultCountry: String, budgetInt: Int? = null): List<LiveWebListing> =
        LiveMarketplaceFeedParsers.parseBingRssXml(xml, defaultCountry, budgetInt)



    internal fun fetchDuckDuckGoLiteOrThrow(query: String, budgetInt: Int?): List<LiveWebListing> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = requireBody("https://lite.duckduckgo.com/lite/?q=$encoded", "DuckDuckGo")
        return parseDuckDuckGoLiteHtml(html, budgetInt)
    }

    internal fun parseRssDate(raw: String): Long = LiveMarketplaceFeedParsers.parseRssDate(raw)



    internal fun parseDuckDuckGoLiteHtml(html: String, budgetInt: Int? = null): List<LiveWebListing> =
        LiveMarketplaceFeedParsers.parseDuckDuckGoLiteHtml(html, budgetInt)



    internal fun fetchTelegramChannelOrThrow(
        channel: TelegramPublicChannel,
        budgetInt: Int?
    ): List<LiveWebListing> {
        val html = requireBody("https://t.me/s/${channel.handle}", "Telegram @${channel.handle}")
        return parseTelegramChannelHtml(html, channel, budgetInt)
    }

    internal fun parseTelegramChannelHtml(
        html: String,
        channel: TelegramPublicChannel,
        budgetInt: Int? = null
    ): List<LiveWebListing> = LiveMarketplaceFeedParsers.parseTelegramChannelHtml(html, channel, budgetInt)



    internal fun fetchPortalHtmlOrThrow(
        url: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val html = requireBody(url, sourceName)
        return parsePortalHtml(html, url, sourceName, domain, country)
    }

    internal fun parsePortalHtml(html: String, baseUrl: String, sourceName: String, domain: String, country: String): List<LiveWebListing> = LiveMarketplaceJsonLdParsers.parsePortalHtml(html, baseUrl, sourceName, domain, country)
    internal fun extractListingsFromJsonLd(rawJson: String, baseUrl: String, sourceName: String, domain: String, country: String): List<LiveWebListing> = LiveMarketplaceJsonLdParsers.extractListingsFromJsonLd(rawJson, baseUrl, sourceName, domain, country)
    internal fun parseJsonLdObject(obj: JsonObject, baseUrl: String, sourceName: String, domain: String, country: String): List<LiveWebListing> = LiveMarketplaceJsonLdParsers.parseJsonLdObject(obj, baseUrl, sourceName, domain, country)
    internal fun listingFromJsonLdItem(obj: JsonObject, idx: Int, baseUrl: String, sourceName: String, domain: String, country: String): LiveWebListing? = LiveMarketplaceJsonLdParsers.listingFromJsonLdItem(obj, idx, baseUrl, sourceName, domain, country)


    internal fun extractListingsFromNextData(
        rawJson: String, baseUrl: String, sourceName: String, domain: String, country: String
    ): List<LiveWebListing> = LiveMarketplacePortalParsers.extractListingsFromNextData(rawJson, baseUrl, sourceName, domain, country)



    internal fun extractListingsFromHtmlCards(
        html: String, baseUrl: String, sourceName: String, domain: String, country: String
    ): List<LiveWebListing> = LiveMarketplacePortalParsers.extractListingsFromHtmlCards(html, baseUrl, sourceName, domain, country)



    internal fun isListingHref(rawHref: String): Boolean {
        val href = rawHref.trim().lowercase(Locale.ROOT)
        if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:") ||
            href.startsWith("mailto:") || href.startsWith("tel:")) return false
        if (".svg" in href || "/_assets/" in href || "/_next/" in href || "/static/" in href) return false
        if (href.endsWith(".css") || href.endsWith(".js") || href.endsWith(".png") || href.endsWith(".ico")) return false
        return true
    }

    internal fun extractCardTitle(blockHtml: String, anchorInnerHtml: String, text: String): String {
        val headingRegex = Regex("""<h[1-6][^>]*>(.*?)</h[1-6]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val heading = headingRegex.find(blockHtml)?.let { stripTags(it.groupValues[1]) }.orEmpty()
        if (heading.length >= 4) return heading.take(100)
        val anchorText = stripTags(anchorInnerHtml)
        if (anchorText.length >= 6) return anchorText.take(100)
        val imgAlt = Regex("""<img\b[^>]*alt=['"]([^'"]{6,140})['"]""", RegexOption.IGNORE_CASE)
            .find(blockHtml)?.groupValues?.get(1)
            ?.let { decodeHtml(it) }
            ?.replace(Regex("""\s*[-–]\s*Photo\s*\d+.*$""", RegexOption.IGNORE_CASE), "")
            ?.replace(Regex("""\s*\(\d{4}\)\s*$"""), "")
            ?.trim()
            .orEmpty()
        if (imgAlt.length >= 6) return imgAlt.take(100)
        return text.lineSequence().firstOrNull { it.trim().length > 8 }?.trim().orEmpty().take(100)
    }

    internal fun extractCardPrice(text: String): Double? {
        val priceNumber = """(\d{1,3}(?:[\s.,'\u00A0\u202F]\d{3})+|\d{3,7})"""
        val regex = Regex("""$priceNumber[\s\u00A0\u202F]*(?:€|EUR\b|eur\b|euros?\b)(?!\d)""", RegexOption.IGNORE_CASE)
        regex.findAll(text).forEach { match ->
            val after = text.substring(match.range.last + 1).take(16).lowercase(Locale.ROOT)
            val before = text.substring(maxOf(0, match.range.first - 18), match.range.first).lowercase(Locale.ROOT)
            val rental = "/mois" in after || "mois" in after || "monat" in after || "maand" in after ||
                "à partir de" in before || "a partir de" in before || "vanaf" in before || "ab " in before
            if (!rental) {
                val amount = match.groupValues[1].replace(Regex("[^\\d]"), "").toDoubleOrNull()
                if (amount != null && amount in 400.0..5_000_000.0) return amount
            }
        }
        // Prefix currency attached to the amount, as used by some moto portals: "€4,500" or "€4.500".
        val prefixRegex = Regex("""(?:€|EUR\b|eur\b)(\d{1,3}(?:[\s.,'\u00A0\u202F]\d{3})+|\d{3,7})(?!\d)""", RegexOption.IGNORE_CASE)
        prefixRegex.findAll(text).forEach { match ->
            val after = text.substring(match.range.last + 1).take(16).lowercase(Locale.ROOT)
            val rental = "/mois" in after || "mois" in after || "monat" in after || "maand" in after
            if (!rental) {
                val amount = match.groupValues[1].replace(Regex("[^\\d]"), "").toDoubleOrNull()
                if (amount != null && amount in 400.0..5_000_000.0) return amount
            }
        }
        return null
    }

    internal fun extractYearFromText(text: String): Int? =
        Regex("""\b(19[5-9]\d|20[0-3]\d)\b""").find(text)?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it in 1950..2035 }

    internal fun extractListingsFromDetailAnchors(html: String, baseUrl: String, sourceName: String, domain: String, country: String): List<LiveWebListing> = LiveMarketplaceEmbeddedAdParsers.extractListingsFromDetailAnchors(html, baseUrl, sourceName, domain, country)
    internal fun jsonStringOf(element: JsonElement?): String = LiveMarketplaceEmbeddedAdParsers.jsonStringOf(element)
    internal fun intFromText(raw: String): Int? = LiveMarketplaceEmbeddedAdParsers.intFromText(raw)
    internal fun parsePriceElement(element: JsonElement?): Double? = LiveMarketplaceEmbeddedAdParsers.parsePriceElement(element)
    internal fun extractAdPrice(obj: JsonObject): Double? = LiveMarketplaceEmbeddedAdParsers.extractAdPrice(obj)
    internal fun extractAdTitle(obj: JsonObject): String = LiveMarketplaceEmbeddedAdParsers.extractAdTitle(obj)
    internal fun extractAdYear(obj: JsonObject): Int = LiveMarketplaceEmbeddedAdParsers.extractAdYear(obj)
    internal fun extractAdMileage(obj: JsonObject): Int = LiveMarketplaceEmbeddedAdParsers.extractAdMileage(obj)
    internal fun detailUrlMap(html: String, baseUrl: String): Map<String, String> = LiveMarketplaceEmbeddedAdParsers.detailUrlMap(html, baseUrl)
    internal fun extractAdUrl(obj: JsonObject, baseUrl: String, country: String, visibleIdMap: Map<String, String>): String = LiveMarketplaceEmbeddedAdParsers.extractAdUrl(obj, baseUrl, country, visibleIdMap)
    internal fun looksLikeVehicleAd(obj: JsonObject): Boolean = LiveMarketplaceEmbeddedAdParsers.looksLikeVehicleAd(obj)
    internal fun collectAdObjects(element: JsonElement, out: MutableList<JsonObject>, depth: Int) = LiveMarketplaceEmbeddedAdParsers.collectAdObjects(element, out, depth)
    internal fun buildListingFromAdObject(obj: JsonObject, idx: Int, baseUrl: String, sourceName: String, domain: String, country: String, visibleIdMap: Map<String, String>, method: String): LiveWebListing? = LiveMarketplaceEmbeddedAdParsers.buildListingFromAdObject(obj, idx, baseUrl, sourceName, domain, country, visibleIdMap, method)
    internal fun extractListingsFromEmbeddedJson(html: String, baseUrl: String, sourceName: String, domain: String, country: String): List<LiveWebListing> = LiveMarketplaceEmbeddedAdParsers.extractListingsFromEmbeddedJson(html, baseUrl, sourceName, domain, country)


    internal fun parseWallapopApiJson(raw: String, budgetInt: Int? = null): List<LiveWebListing> {
        val candidates = mutableListOf<JsonObject>()
        runCatching {
            collectAdObjects(jsonParser.parseToJsonElement(raw.trim()), candidates, 0)
        }
        if (candidates.isEmpty()) return emptyList()
        val seen = mutableSetOf<String>()
        val out = mutableListOf<LiveWebListing>()
        candidates.take(25).forEachIndexed { idx, obj ->
            val listing = buildListingFromAdObject(
                obj, idx, "https://es.wallapop.com/item/", "Wallapop", "wallapop.com", "ES", emptyMap(), "STRUCTURED_API"
            ) ?: return@forEachIndexed
            if (budgetInt == null || listing.askingPrice <= 0.0 || listing.askingPrice <= budgetInt) {
                if (seen.add(listing.id)) out += listing
            }
        }
        return out
    }

    internal fun fetchJsonWithHeaders(label: String, url: String, headers: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "application/json,text/plain,*/*")
            .header("Accept-Language", "es-ES,es;q=0.9,fr;q=0.8,en;q=0.7")
        headers.forEach { (name, value) -> builder.header(name, value) }
        val result: Triple<Int?, String?, String?> = try {
            client.newCall(builder.build()).execute().use { response ->
                Triple(response.code, response.body?.string(), null)
            }
        } catch (e: java.io.IOException) {
            Triple(null, null, e.localizedMessage ?: e.javaClass.simpleName)
        }
        val body = result.second
        if (body == null) {
            val status = if (result.first != null) SourceStatus.HTTP_ERROR else SourceStatus.NETWORK_ERROR
            throw SourceFetchException(status, result.first, "$label : ${result.third ?: "réponse vide"}")
        }
        val code = result.first
        if (code == null || code !in 200..299) {
            throw SourceFetchException(SourceStatus.HTTP_ERROR, code, "$label : HTTP ${code ?: "?"}")
        }
        if (body.isBlank()) throw SourceFetchException(SourceStatus.PARSE_ERROR, code, "$label : réponse vide")
        return body
    }

    internal fun fetchWallapopOrThrow(keywords: String, budgetInt: Int?): List<LiveWebListing> {
        val kw = URLEncoder.encode(keywords.ifBlank { "coches de segunda mano" }, "UTF-8")
        val apiUrl = "https://api.wallapop.com/api/v3/general/search?keywords=$kw&latitude=40.4167&longitude=-3.7037&max_distance=200000&items_per_page=25&source=search_box"
        val apiBody = runCatching {
            fetchJsonWithHeaders("Wallapop", apiUrl, mapOf("X-DeviceOS" to "0"))
        }.getOrNull()
        if (!apiBody.isNullOrBlank()) {
            val apiListings = parseWallapopApiJson(apiBody, budgetInt)
            if (apiListings.isNotEmpty()) return apiListings
        }
        val htmlUrl = "https://es.wallapop.com/search?keywords=$kw"
        val html = requireBody(htmlUrl, "Wallapop")
        return parsePortalHtml(html, htmlUrl, "Wallapop", "wallapop.com", "ES")
    }

    internal fun buildListingFromSearchResult(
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

    suspend fun enrichListingsMetadata(listings: List<LiveWebListing>, maxLookups: Int = 24): List<LiveWebListing> =
        LiveMarketplaceImageEnricher.enrich(listings, maxLookups)



    internal fun executeHeadSnippetGet(url: String, maxChars: Int = 120_000): String? {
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

    /**
     * Downloads one advert page for the followed-listing check. Returns the HTTP code
     * (0 on network error) and the first [maxChars] of the page when the request succeeded.
     */
    internal fun fetchPageForCheck(url: String, maxChars: Int = 400_000): Pair<Int, String?> = runCatching {
        val checkClient = client.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "fr-BE,fr;q=0.9,nl;q=0.8,de;q=0.7,en;q=0.6")
            .build()
        checkClient.newCall(request).execute().use { response ->
            val code = response.code
            if (!response.isSuccessful) return@use code to null
            val reader = response.body?.charStream() ?: return@use code to null
            val buffer = CharArray(8192)
            val sb = StringBuilder()
            while (sb.length < maxChars) {
                val read = reader.read(buffer)
                if (read <= 0) break
                sb.append(buffer, 0, read)
            }
            code to sb.toString()
        }
    }.getOrElse { 0 to null }

    internal fun extractOpenGraphImage(html: String, baseUrl: String): String =
        LiveMarketplaceImageEnricher.extractOpenGraphImage(html, baseUrl)



    internal fun extractImgFromHtmlFragment(html: String, baseUrl: String): String =
        LiveMarketplaceImageEnricher.extractImgFromHtmlFragment(html, baseUrl)



    internal fun extractJsonImageField(element: JsonElement?, baseUrl: String): String =
        LiveMarketplaceImageEnricher.extractJsonImageField(element, baseUrl)



    internal fun normalizePhotoUrl(url: String): String = LiveMarketplaceImageEnricher.normalizePhotoUrl(url)



    internal fun isLikelyListingPhotoUrl(url: String): Boolean = LiveMarketplaceImageEnricher.isLikelyListingPhotoUrl(url)



    internal fun extractTargetUrl(url: String): String {
        val uddgIndex = url.indexOf("uddg=")
        if (uddgIndex >= 0) {
            val rawParam = url.substring(uddgIndex + 5).substringBefore("&")
            return runCatching { java.net.URLDecoder.decode(rawParam, "UTF-8") }.getOrDefault(url)
        }
        return if (url.startsWith("//")) "https:$url" else url
    }

    internal fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val clean = relativeOrAbsolute.trim()
        if (clean.isBlank()) return ""
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        if (clean.startsWith("//")) return "https:$clean"
        val origin = Regex("""^(https?://[^/]+)""").find(baseUrl)?.groupValues?.get(1).orEmpty()
        return if (origin.isNotBlank()) {
            if (clean.startsWith("/")) "$origin$clean" else "$origin/$clean"
        } else clean
    }

    internal fun extractDomain(url: String): String {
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
        "leboncoin.fr", "lacentrale.fr", "autosphere.fr", "paruvendu.fr", "aramisauto.com",
        "mobile.de", "kleinanzeigen.de", "truckscout24.de",
        "marktplaats.nl", "luxauto.lu", "beautos.be", "dex.be", "viabovag.nl", "autotrack.nl", "autohero.com",
        "spoticar.be", "spoticar.fr", "spoticar.lu", "capcar.fr", "clicars.com", "flexicar.es", "ocasionplus.com",
        "wallapop.com", "milanuncios.com", "coches.net", "coches.com",
        "facebook.com", "whatsapp.com", "wa.me", "t.me", "telegram.me"
    )

    internal fun isAllowedSearchResultDomain(domain: String): Boolean {
        val normalized = domain.lowercase(Locale.ROOT).removePrefix("www.")
        if (normalized.isBlank()) return false
        return allowedSearchResultDomains.any { allowed ->
            normalized == allowed || normalized.endsWith(".$allowed")
        }
    }

    internal fun extractNextDataYear(item: JsonObject, vehicleObj: JsonObject?): Int {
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

    internal fun parseYearValue(raw: String): Int? {
        if (raw.isBlank()) return null
        val year = Regex("""\b(19[5-9]\d|20[0-3]\d)\b""")
            .find(raw)?.groupValues?.get(1)?.toIntOrNull()
        return year?.takeIf { it in 1950..2035 }
    }

    internal fun normalizeNextDataFuel(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.isBlank() -> ""
            "elektro" in lower || "electric" in lower || "élect" in lower || "elect" in lower -> "Électrique"
            "hybrid" in lower || "hybr" in lower || "híbrid" in lower || "hibrid" in lower || "phev" in lower -> "Hybride"
            "diesel" in lower -> "Diesel"
            "benzin" in lower || "petrol" in lower || "essence" in lower || "gasoline" in lower || "gasolina" in lower -> "Essence"
            else -> ""
        }
    }

    internal fun normalizeNextDataGearbox(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.isBlank() -> ""
            "automat" in lower || "automát" in lower || "automaat" in lower || "dsg" in lower || "s-tronic" in lower || "tiptronic" in lower -> "Automatique"
            "schalt" in lower || "manual" in lower || "manuell" in lower || "manueel" in lower -> "Manuelle"
            else -> ""
        }
    }

    internal fun inferCountryFromDomain(domain: String, fallback: String): String = when {
        domain.endsWith(".be") || "2ememain" in domain || "gocar" in domain || "vroom" in domain || "autovlan" in domain -> "BE"
        domain.endsWith(".fr") || "leboncoin" in domain || "lacentrale" in domain || "autosphere" in domain || "paruvendu" in domain || "aramisauto" in domain -> "FR"
        domain.endsWith(".de") || "mobile.de" in domain || "kleinanzeigen" in domain || "truckscout" in domain -> "DE"
        domain.endsWith(".nl") || "marktplaats" in domain || "autotrack" in domain -> "NL"
        domain.endsWith(".lu") || "luxauto" in domain -> "LU"
        domain.endsWith(".es") || "wallapop" in domain || "milanuncios" in domain || "coches.net" in domain || "coches.com" in domain -> "ES"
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

    internal fun extractSellerName(html: String): String {
        val m = Regex("""["']seller["']\s*:\s*\{[^}]{0,300}["']name["']\s*:\s*["']([^"']{2,60})["']""", RegexOption.IGNORE_CASE)
            .find(html)
        return decodeHtml(m?.groupValues?.get(1).orEmpty()).take(60)
    }

    internal fun normalizeSellerPhone(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val hasPlus = trimmed.startsWith("+")
        var digits = trimmed.filter(Char::isDigit)
        // Reject obvious non-phone numbers like repeated identical digits
        if (digits.toSet().size <= 2) return ""
        val international = hasPlus || digits.startsWith("00")
        if (international) {
            if (!hasPlus) digits = digits.removePrefix("00")
            if (digits.length !in 9..14) return ""
            // Drop the national trunk zero kept after the country code: +49 (0)151... -> +49151...
            val countryCode = listOf("352", "32", "33", "49", "31", "34").firstOrNull { digits.startsWith(it) }
            if (countryCode != null && digits.length > countryCode.length + 7 && digits[countryCode.length] == '0') {
                digits = countryCode + digits.substring(countryCode.length + 1)
            }
            if (digits.length !in 9..14) return ""
            return "+$digits"
        }
        if (digits.length !in 9..14) return ""
        return digits
    }

    internal fun prettyPlatformName(domain: String, url: String = ""): String = when {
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
        "aramisauto" in domain -> "Aramisauto"
        "coches.com" in domain -> "Coches.com"
        "mobile.de" in domain -> "mobile.de"
        "kleinanzeigen" in domain -> "Kleinanzeigen"
        "marktplaats" in domain -> "Marktplaats.nl"
        "truckscout" in domain -> "TruckScout24"
        "facebook" in domain && "/groups" in url.lowercase() -> "Groupe Facebook Auto"
        "facebook" in domain -> "Facebook Marketplace"
        "t.me" in domain || "telegram" in domain -> "Telegram"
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
        if (ListingScamGuard.isUnder1000Gem(item)) score += 15
        score += (item.scamScore - 100) / 2
        if (item.scamRiskLevel == "HIGH") score -= 40
        return score
    }

    internal fun isCommercialText(text: String): Boolean = VehicleTaxonomy.isCommercialOrUtility(text)

    internal fun stripTags(raw: String): String =
        decodeHtml(
            raw.replace(Regex("<[^>]+>"), " ")
                .replace('\u00A0', ' ')
                .replace('\u202F', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
        )

    internal fun decodeHtml(input: String): String = input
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
