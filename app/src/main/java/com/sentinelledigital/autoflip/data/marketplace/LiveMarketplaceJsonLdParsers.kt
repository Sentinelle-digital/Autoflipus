package com.sentinelledigital.autoflip.data.marketplace

import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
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

internal object LiveMarketplaceJsonLdParsers {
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
            collected += LiveMarketplaceFetcher.extractListingsFromNextData(match.groupValues[1], baseUrl, sourceName, domain, country)
        }

        // 2b. Generic structured ads from embedded JSON (Coches.com, Leboncoin, Milanuncios, Coches.net...)
        if (collected.isEmpty()) {
            collected += LiveMarketplaceFetcher.extractListingsFromEmbeddedJson(html, baseUrl, sourceName, domain, country)
        }

        // 3. Fallback anchor + price extraction on SSR cards (Kleinanzeigen / Gocar / Autosphere / Luxauto)
        if (collected.isEmpty()) {
            collected += LiveMarketplaceFetcher.extractListingsFromHtmlCards(html, baseUrl, sourceName, domain, country)
        }
        // 3b. Card layouts without article/li tags (Luxauto: anchors + headings + price)
        if (collected.isEmpty()) {
            collected += LiveMarketplaceFetcher.extractListingsFromDetailAnchors(html, baseUrl, sourceName, domain, country)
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

    internal fun parseJsonLdObject(
        obj: JsonObject,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val out = mutableListOf<LiveWebListing>()
        val schemaType = obj.str("@type")
        if (schemaType in listOf("BreadcrumbList", "WebSite", "Organization", "FAQPage", "SearchAction")) {
            return emptyList()
        }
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

    internal fun listingFromJsonLdItem(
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
        val fullUrl = LiveMarketplaceFetcher.resolveUrl(baseUrl, rawUrl).ifBlank { baseUrl }
        val price = offersObj?.doubleVal("price")?.takeIf { !it.isNaN() && it > 0.0 }
            ?: obj.doubleVal("price")?.takeIf { !it.isNaN() && it > 0.0 }
            ?: 0.0
        val hasVehicleSignal = obj.containsKey("mileageFromOdometer") || obj.containsKey("vehicleModelDate") ||
            obj.containsKey("vehicleTransmission") || obj.containsKey("fuelType") || obj.containsKey("brand")
        if (price <= 0.0 && !hasVehicleSignal) return null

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

        val ldImage = LiveMarketplaceFetcher.extractJsonImageField(obj["image"], fullUrl)
            .ifBlank { LiveMarketplaceFetcher.extractJsonImageField(offersObj?.get("image"), fullUrl) }
        val sellerObj = obj.obj("seller") ?: offersObj?.obj("seller")
        val ldPhone = LiveMarketplaceFetcher.normalizeSellerPhone(
            sellerObj?.str("telephone")
                ?.ifBlank { obj.str("telephone") }
                ?.ifBlank { LiveMarketplaceFetcher.extractSellerPhone(description) }
                .orEmpty()
        )
        val ldSellerName = sellerObj?.str("name").orEmpty().take(80)

        return LiveMarketplaceFetcher.stampListing(LiveWebListing(
            id = "ld_${domain.hashCode()}_${idx}_${name.hashCode()}",
            title = LiveMarketplaceFetcher.decodeHtml(name),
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
            summary = com.sentinelledigital.autoflip.domain.engine.ListingTextCleaner.clean(LiveMarketplaceFetcher.decodeHtml(description), maxChars = 300).take(220)
                .ifBlank { "Annonce en direct sur $sourceName ($country)." },
            isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText("$name $sourceName")
        ), method = "JSON_LD")
    }
}
