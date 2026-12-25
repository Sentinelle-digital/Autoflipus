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
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

internal object LiveMarketplaceEmbeddedAdParsers {
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.intVal(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
    internal fun extractListingsFromDetailAnchors(
        html: String,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val anchorRegex = Regex("""<a\b[^>]*href=['"]([^'"]+)['"][^>]*>""", RegexOption.IGNORE_CASE)
        val detailPattern = Regex("""/(?:voiture|fiche|fiche-mixte|annonce|annonces|ad|offre|offres|detail|vehicle|vehicules?|fahrzeug)/""", RegexOption.IGNORE_CASE)
        val matches = anchorRegex.findAll(html).toList()
        val out = mutableListOf<LiveWebListing>()
        val seenHrefs = mutableSetOf<String>()
        for ((index, match) in matches.withIndex()) {
            val href = match.groupValues[1]
            if (!LiveMarketplaceFetcher.isListingHref(href) || !detailPattern.containsMatchIn(href)) continue
            val fullUrl = LiveMarketplaceFetcher.resolveUrl(baseUrl, href)
            val cleanUrl = fullUrl.substringBefore("?")
            if (fullUrl.isBlank() || !seenHrefs.add(cleanUrl)) continue
            val nextStart = matches.drop(index + 1).firstOrNull { other ->
                val otherHref = other.groupValues[1]
                otherHref != href && LiveMarketplaceFetcher.isListingHref(otherHref) && detailPattern.containsMatchIn(otherHref)
            }?.range?.first ?: minOf(html.length, match.range.first + 6000)
            val windowEnd = minOf(html.length, maxOf(nextStart, match.range.first + 400))
            val windowHtml = html.substring(match.range.first, windowEnd)
            val text = LiveMarketplaceFetcher.stripTags(windowHtml)
            if (text.length < 20 || '€' !in text) continue
            val price = LiveMarketplaceFetcher.extractCardPrice(text) ?: continue
            val title = LiveMarketplaceFetcher.extractCardTitle(windowHtml, "", text)
            if (title.length < 6) continue
            val heuristic = ListingParserEngine.parseFromTextHeuristic(text, sourceName)
            val v = heuristic.vehicle
            out += LiveMarketplaceFetcher.stampListing(LiveWebListing(
                id = "card_${domain.hashCode()}_d${index}_${fullUrl.hashCode()}",
                title = title.take(100),
                brand = v.brand.takeIf { it != "À préciser" } ?: title.split(" ").firstOrNull().orEmpty(),
                model = v.model.takeIf { it != "À préciser" } ?: "",
                version = "",
                year = if (heuristic.hasYear) v.year else LiveMarketplaceFetcher.extractYearFromText(text) ?: 0,
                mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
                fuel = if (heuristic.hasFuel) v.fuel else "À vérifier",
                gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
                powerHp = if (heuristic.hasPower) v.powerHp else 0,
                askingPrice = price,
                originCountry = country,
                location = v.location,
                sellerType = v.sellerType,
                sourcePlatform = sourceName,
                sourceDomain = domain,
                listingUrl = fullUrl,
                imageUrl = LiveMarketplaceFetcher.extractImgFromHtmlFragment(windowHtml, fullUrl),
                sellerPhone = LiveMarketplaceFetcher.extractSellerPhone(windowHtml),
                summary = "Annonce trouvée sur $sourceName, sans description récupérée : ouvre-la pour tout lire.",
                isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText("$text $sourceName")
            ), method = "PORTAL_HTML")
            if (out.size >= 25) break
        }
        return out
    }

    internal fun jsonStringOf(element: JsonElement?): String = when (element) {
        null -> ""
        is kotlinx.serialization.json.JsonPrimitive -> element.contentOrNull.orEmpty()
        is JsonObject -> jsonStringOf(element["name"])
            .ifBlank { jsonStringOf(element["title"]) }
            .ifBlank { jsonStringOf(element["value"]) }
        else -> ""
    }

    internal fun intFromText(raw: String): Int? =
        raw.replace(Regex("[^\\d]"), "").toIntOrNull()

    internal fun parsePriceElement(element: JsonElement?): Double? {
        if (element == null) return null
        return when (element) {
            is JsonArray -> element.firstNotNullOfOrNull { parsePriceElement(it) }
            is JsonObject -> {
                val direct = listOf("amount", "value", "price", "priceAmount", "priceFormatted", "price_formatted")
                    .firstNotNullOfOrNull { key -> parsePriceElement(element[key]) }
                if (direct != null) return direct
                listOf("priceCents", "price_in_cents", "price_cents")
                    .firstNotNullOfOrNull { key ->
                        element.intVal(key)?.let { if (it in 1..1_000_000_000) it / 100.0 else null }
                    }
            }
            is kotlinx.serialization.json.JsonPrimitive -> {
                val raw = element.contentOrNull?.trim().orEmpty()
                if (raw.isBlank()) null
                else {
                    val numeric = raw.toDoubleOrNull()
                    if (numeric != null) numeric.takeIf { it in 100.0..10_000_000.0 }
                    else raw.replace(Regex("[^\\d]"), "").toDoubleOrNull()?.takeIf { it in 100.0..10_000_000.0 }
                }
            }
            else -> null
        }
    }

    internal fun extractAdPrice(obj: JsonObject): Double? {
        val keys = listOf("price", "priceInfo", "pricing", "priceAmount", "priceFormatted", "price_formatted", "prix")
        for (key in keys) {
            parsePriceElement(obj[key])?.takeIf { it in 300.0..5_000_000.0 }?.let { return it }
        }
        obj.intVal("price_in_cents")?.let { if (it in 30_000..500_000_000) return it / 100.0 }
        obj.intVal("priceCents")?.let { if (it in 30_000..500_000_000) return it / 100.0 }
        return null
    }

    internal fun extractAdTitle(obj: JsonObject): String {
        val direct = listOf("title", "subject", "headline", "label", "name")
            .firstNotNullOfOrNull { key -> jsonStringOf(obj[key]).takeIf { it.trim().length >= 4 } }
        if (direct != null) return LiveMarketplaceFetcher.decodeHtml(direct.trim())
        val make = jsonStringOf(obj["make"]).ifBlank { jsonStringOf(obj["brand"]) }
        val model = jsonStringOf(obj["model"])
        val version = jsonStringOf(obj["version"])
        return listOf(make, model, version).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    internal fun extractAdYear(obj: JsonObject): Int {
        val directKeys = listOf(
            "year", "modelYear", "constructionYear", "firstRegistration",
            "firstRegistrationDate", "registrationDate", "vehicleModelDate"
        )
        for (key in directKeys) {
            LiveMarketplaceFetcher.parseYearValue(jsonStringOf(obj[key]))?.let { return it }
        }
        // Marktplaats / 2dehands: "attributes": [{"key": "constructionYear", "value": "2025"}]
        attributeValue(obj, "constructionYear", "year", "bouwjaar")?.let { raw ->
            LiveMarketplaceFetcher.parseYearValue(raw)?.let { return it }
        }
        obj.obj("registration")?.let { reg -> LiveMarketplaceFetcher.parseYearValue(reg.str("year"))?.let { return it } }
        obj.obj("vehicle")?.let { veh -> LiveMarketplaceFetcher.parseYearValue(veh.str("year"))?.let { return it } }
        return 0
    }

    internal fun extractAdMileage(obj: JsonObject): Int {
        val keys = listOf("mileage", "mileageInKm", "kilometrage", "km", "mileageKm")
        for (key in keys) {
            val el = obj[key] ?: continue
            val value = when (el) {
                is JsonObject -> el.intVal("amount") ?: el.intVal("value") ?: intFromText(el.str("name"))
                is kotlinx.serialization.json.JsonPrimitive -> el.intOrNull ?: intFromText(el.contentOrNull.orEmpty())
                else -> null
            }
            if (value != null && value in 1..2_000_000) return value
        }
        // Marktplaats / 2dehands: "attributes": [{"key": "mileage", "value": "801", "unit": "km"}]
        attributeValue(obj, "mileage", "kilometerstand", "km")?.let { raw ->
            intFromText(raw)?.takeIf { it in 1..2_000_000 }?.let { return it }
        }
        return 0
    }

    /** Value of a {"key": …, "value": …} entry in "attributes" / "extendedAttributes". */
    internal fun attributeValue(obj: JsonObject, vararg keys: String): String? {
        for (listKey in listOf("attributes", "extendedAttributes")) {
            val list = obj[listKey] as? kotlinx.serialization.json.JsonArray ?: continue
            for (entry in list) {
                val item = entry as? JsonObject ?: continue
                val key = jsonStringOf(item["key"])
                if (keys.any { it.equals(key, ignoreCase = true) }) {
                    jsonStringOf(item["value"]).takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return null
    }

    internal fun detailUrlMap(html: String, baseUrl: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        Regex("""href=['"]([^'"]*[?&]id=([A-Za-z0-9_-]{4,})[^'"]*)['"]""", RegexOption.IGNORE_CASE)
            .findAll(html).forEach { m ->
                val url = LiveMarketplaceFetcher.resolveUrl(baseUrl, LiveMarketplaceFetcher.decodeHtml(m.groupValues[1]))
                val id = m.groupValues[2]
                if (url.startsWith("http") && id !in map) map[id] = url
            }
        return map
    }

    internal fun extractAdUrl(obj: JsonObject, baseUrl: String, country: String, visibleIdMap: Map<String, String>): String {
        val visibleId = jsonStringOf(obj["visibleId"])
        if (visibleId.isNotBlank() && visibleIdMap[visibleId] != null) return visibleIdMap[visibleId].orEmpty()
        val raw = listOf("url", "link", "permalink", "detailUrl", "href", "webUrl")
            .firstNotNullOfOrNull { key -> jsonStringOf(obj[key]).takeIf { it.isNotBlank() } }.orEmpty()
        if (raw.startsWith("http")) return raw
        if (raw.startsWith("/")) return LiveMarketplaceFetcher.resolveUrl(baseUrl, raw)
        val slug = jsonStringOf(obj["web_slug"]).ifBlank { jsonStringOf(obj["webSlug"]) }
        if (slug.isNotBlank()) return "https://es.wallapop.com/item/$slug"
        return baseUrl
    }

    internal fun looksLikeVehicleAd(obj: JsonObject): Boolean {
        val price = extractAdPrice(obj) ?: return false
        if (price < 300.0 || price > 5_000_000.0) return false
        val title = extractAdTitle(obj)
        if (title.length < 4) return false
        val hasIdentity = listOf("id", "list_id", "listId", "adId", "url", "link", "web_slug", "webSlug", "visibleId", "subject")
            .any { obj.containsKey(it) }
        if (!hasIdentity) return false
        val hasVehicleShape = listOf(
            "make", "brand", "model", "vehicle", "registration", "mileage", "mileageInKm",
            "fuel", "transmission", "gearbox", "version", "visibleId", "attributes", "category_id", "categoryId"
        ).any { obj.containsKey(it) }
        if (hasVehicleShape) return true
        val text = "$title ${jsonStringOf(obj["description"]).ifBlank { jsonStringOf(obj["body"]) }}".lowercase(Locale.ROOT)
        val carWords = listOf(
            "volkswagen", "bmw", "audi", "mercedes", "peugeot", "renault", "citroen", "citroën",
            "dacia", "opel", "ford", "toyota", "seat", "cupra", "skoda", "hyundai", "kia", "nissan",
            "fiat", "tesla", "volvo", "coche", "voiture", "auto", "fahrzeug", "wagen", "km"
        )
        return carWords.any { it in text }
    }

    internal fun collectAdObjects(element: JsonElement, out: MutableList<JsonObject>, depth: Int) {
        if (depth > 12 || out.size >= 80) return
        when (element) {
            is JsonObject -> {
                if (looksLikeVehicleAd(element)) {
                    out += element
                    return
                }
                element.values.forEach { child -> collectAdObjects(child, out, depth + 1) }
            }
            is JsonArray -> element.forEach { child -> collectAdObjects(child, out, depth + 1) }
            else -> Unit
        }
    }

    internal fun buildListingFromAdObject(
        obj: JsonObject,
        idx: Int,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String,
        visibleIdMap: Map<String, String>,
        method: String
    ): LiveWebListing? {
        val price = extractAdPrice(obj) ?: return null
        val title = extractAdTitle(obj)
        if (title.length < 4) return null
        val description = listOf("description", "body", "summary", "snippet", "categorySpecificDescription")
            .firstNotNullOfOrNull { key -> jsonStringOf(obj[key]).takeIf { it.isNotBlank() } }.orEmpty()
        val heuristic = ListingParserEngine.parseFromTextHeuristic("$title $description", sourceName)
        val v = heuristic.vehicle
        val year = extractAdYear(obj).takeIf { it in 1950..2035 } ?: if (heuristic.hasYear) v.year else 0
        val mileage = extractAdMileage(obj).takeIf { it > 0 } ?: if (heuristic.hasMileage) v.mileageKm else 0
        val fuelRaw = jsonStringOf(obj["fuel"]).ifBlank { jsonStringOf(obj["fuelType"]) }
        val fuel = LiveMarketplaceFetcher.normalizeNextDataFuel(fuelRaw).ifBlank { if (heuristic.hasFuel) v.fuel else "À vérifier" }
        val gearboxRaw = jsonStringOf(obj["transmission"]).ifBlank { jsonStringOf(obj["gearbox"]) }
        val gearbox = LiveMarketplaceFetcher.normalizeNextDataGearbox(gearboxRaw).ifBlank { if (heuristic.hasGearbox) v.gearbox else "À vérifier" }
        val make = jsonStringOf(obj["make"]).ifBlank { jsonStringOf(obj["brand"]) }
        val model = jsonStringOf(obj["model"])
        val version = jsonStringOf(obj["version"])
        val powerHp = obj.obj("engine")?.intVal("powerCv") ?: if (heuristic.hasPower) v.powerHp else 0
        val url = extractAdUrl(obj, baseUrl, country, visibleIdMap)
        val image = listOfNotNull(obj["image"], obj["images"], obj["imageUrl"], obj["thumbnail"], obj["picture"])
            .firstNotNullOfOrNull { el -> LiveMarketplaceFetcher.extractJsonImageField(el, url.ifBlank { baseUrl }).takeIf(String::isNotBlank) }.orEmpty()
        val locationObj = obj.obj("location")
        val location = locationObj?.str("city").orEmpty()
            .ifBlank { locationObj?.str("cityName").orEmpty() } // 2ememain, 2dehands, Marktplaats
            .ifBlank { locationObj?.str("name").orEmpty() }
            .ifBlank { locationObj?.str("town").orEmpty() }
            .ifBlank { jsonStringOf(obj["city"]) }
            .ifBlank { jsonStringOf(obj.obj("currentProvince")?.get("name")) }
            .ifBlank { jsonStringOf(obj["province"]) }
            .ifBlank { v.location }
        val sellerObj = obj.obj("seller") ?: obj.obj("dealer") ?: obj.obj("owner") ?: obj.obj("contact")
        val phone = LiveMarketplaceFetcher.normalizeSellerPhone(
            jsonStringOf(obj["phone"])
                .ifBlank { jsonStringOf(sellerObj?.get("phone")) }
                .ifBlank { jsonStringOf(obj["telephone"]) }
                .ifBlank { LiveMarketplaceFetcher.extractSellerPhone(description) }
                .orEmpty()
        )
        val sellerName = jsonStringOf(sellerObj?.get("name")).ifBlank { jsonStringOf(obj["sellerName"]) }.take(80)
        val sellerTypeRaw = jsonStringOf(obj["sellerType"]).ifBlank { jsonStringOf(obj["seller_type"]) }.lowercase(Locale.ROOT)
        val sellerType = when {
            "dealer" in sellerTypeRaw || "pro" in sellerTypeRaw || "company" in sellerTypeRaw -> "DEALER"
            "private" in sellerTypeRaw || "particulier" in sellerTypeRaw -> "PRIVATE"
            sellerObj != null && jsonStringOf(sellerObj["name"]).isNotBlank() -> "DEALER"
            else -> v.sellerType
        }
        val rawId = jsonStringOf(obj["list_id"]).ifBlank { jsonStringOf(obj["listId"]) }
            .ifBlank { jsonStringOf(obj["id"]) }.ifBlank { jsonStringOf(obj["adId"]) }
            .ifBlank { jsonStringOf(obj["visibleId"]) }.ifBlank { url.hashCode().toString() }
        return LiveMarketplaceFetcher.stampListing(LiveWebListing(
            id = "emb_${domain.hashCode()}_${rawId.hashCode()}",
            title = LiveMarketplaceFetcher.decodeHtml(title).take(120),
            brand = make.ifBlank { v.brand.takeIf { it != "À préciser" } ?: title.split(" ").firstOrNull().orEmpty() },
            model = model.ifBlank { v.model.takeIf { it != "À préciser" } ?: "" },
            version = version,
            year = year,
            mileageKm = mileage,
            fuel = fuel,
            gearbox = gearbox,
            powerHp = powerHp,
            askingPrice = price,
            originCountry = country,
            location = location,
            sellerType = sellerType,
            sourcePlatform = sourceName,
            sourceDomain = domain,
            listingUrl = url,
            imageUrl = image,
            sellerPhone = phone,
            sellerName = sellerName,
            summary = com.sentinelledigital.autoflip.domain.engine.ListingTextCleaner.clean(description, maxChars = 300).take(220)
                .ifBlank { "Annonce trouvée sur $sourceName, sans description récupérée : ouvre-la pour tout lire." },
            isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText("$title $description $sourceName")
        ), method = method)
    }

    internal fun extractListingsFromEmbeddedJson(
        html: String,
        baseUrl: String,
        sourceName: String,
        domain: String,
        country: String
    ): List<LiveWebListing> {
        val scripts = mutableListOf<String>()
        Regex("""<script[^>]*id=['"]__NEXT_DATA__['"][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).forEach { scripts += it.groupValues[1] }
        Regex("""<script[^>]*type=['"]application/json['"][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).take(8).forEach { scripts += it.groupValues[1] }
        Regex("""window\.(?:__PRELOADED_STATE__|__INITIAL_STATE__|__DATA__)\s*=\s*(\{.*?\})\s*;?\s*</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).take(4).forEach { scripts += it.groupValues[1] }

        val candidates = mutableListOf<JsonObject>()
        scripts.forEach { raw ->
            runCatching {
                collectAdObjects(jsonParser.parseToJsonElement(raw.trim()), candidates, 0)
            }
        }
        if (candidates.isEmpty()) return emptyList()

        val visibleIdMap = detailUrlMap(html, baseUrl)
        val seenIds = mutableSetOf<String>()
        val out = mutableListOf<LiveWebListing>()
        for (i in 0 until minOf(candidates.size, 25)) {
            val listing = buildListingFromAdObject(candidates[i], i, baseUrl, sourceName, domain, country, visibleIdMap, "NEXT_DATA") ?: continue
            if (seenIds.add(listing.id + "|" + listing.listingUrl)) out += listing
        }
        return out
    }
}
