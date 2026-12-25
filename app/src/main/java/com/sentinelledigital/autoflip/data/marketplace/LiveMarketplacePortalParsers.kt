package com.sentinelledigital.autoflip.data.marketplace

import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Parsers for structured portal responses, separate from network and source orchestration. */
internal object LiveMarketplacePortalParsers {
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    fun extractListingsFromNextData(
        rawJson: String, baseUrl: String, sourceName: String, domain: String, country: String
    ): List<LiveWebListing> {
        val out = mutableListOf<LiveWebListing>()
        runCatching {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val pageProps = root.obj("props")?.obj("pageProps") ?: return emptyList()
            val arrays = listOfNotNull(pageProps.arr("listings"), pageProps.arr("ads"), pageProps.obj("searchRequestAndResponse")?.arr("listings"))
            arrays.forEach { arr ->
                for (i in 0 until minOf(arr.size, 25)) {
                    val item = arr[i] as? JsonObject ?: continue
                    val vehicleObj = item.obj("vehicle")
                    val make = vehicleObj?.str("make").orEmpty()
                    val model = vehicleObj?.str("model").orEmpty()
                    val version = vehicleObj?.str("modelVersionInput").orEmpty()
                    val title = item.str("title").ifBlank { "$make $model $version".trim() }
                    if (title.length < 4) continue
                    val rawUrl = item.str("url").ifBlank { item.str("vipUrl") }
                    val priceInfoObj = item.obj("priceInfo")
                    val priceRaw = item.obj("price")?.str("priceFormatted")
                        ?: priceInfoObj?.intVal("priceCents")?.let { (it / 100).toString() }
                        ?: item.str("price")
                    val combinedText = "$title $priceRaw ${vehicleObj?.toString().orEmpty()} " +
                        item.str("categorySpecificDescription").ifBlank { item.str("description") }
                    val heuristic = ListingParserEngine.parseFromTextHeuristic(combinedText, sourceName)
                    val v = heuristic.vehicle
                    val parsedPrice = priceRaw.replace(Regex("[^0-9]"), "").toDoubleOrNull() ?: v.askingPrice
                    // Marktplaats / 2dehands put year and km in "attributes": [{"key": "mileage", "value": "801"}].
                    val attrYear = LiveMarketplaceEmbeddedAdParsers.attributeValue(item, "constructionYear", "year", "bouwjaar")
                        ?.let(LiveMarketplaceFetcher::parseYearValue) ?: 0
                    val attrMileage = LiveMarketplaceEmbeddedAdParsers.attributeValue(item, "mileage", "kilometerstand")
                        ?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.takeIf { it in 1..2_000_000 } ?: 0
                    val structuredYear = LiveMarketplaceFetcher.extractNextDataYear(item, vehicleObj).takeIf { it > 0 } ?: attrYear
                    val structuredMileage = vehicleObj?.str("mileageInKm")?.replace(Regex("[^0-9]"), "")?.toIntOrNull()
                        ?.takeIf { it > 0 } ?: attrMileage
                    val itemDescription = item.str("categorySpecificDescription").ifBlank { item.str("description") }
                    val structuredFuel = LiveMarketplaceFetcher.normalizeNextDataFuel(vehicleObj?.str("fuel").orEmpty())
                    val structuredGearbox = LiveMarketplaceFetcher.normalizeNextDataGearbox(vehicleObj?.str("transmission").orEmpty())
                    val locCity = item.obj("location")?.let { it.str("city").ifBlank { it.str("cityName") } }.orEmpty()
                    val fullListingUrl = LiveMarketplaceFetcher.resolveUrl(baseUrl, rawUrl).ifBlank { baseUrl }
                    val nextImage = listOfNotNull(item["images"], item["imageUrls"], item["pictures"], item["thumbnail"], item["image"], vehicleObj?.get("images"))
                        .firstNotNullOfOrNull { LiveMarketplaceFetcher.extractJsonImageField(it, fullListingUrl).takeIf(String::isNotBlank) }.orEmpty()
                    val sellerObj = item.obj("seller") ?: item.obj("sellerInfo") ?: item.obj("contact")
                    val nextPhone = LiveMarketplaceFetcher.normalizeSellerPhone(
                        sellerObj?.str("phone")?.ifBlank { sellerObj.str("phoneNumber") }?.ifBlank { sellerObj.str("telephone") }
                            ?.ifBlank { item.str("phone") }?.ifBlank { LiveMarketplaceFetcher.extractSellerPhone(item.str("description")) }.orEmpty()
                    )
                    val nextSellerName = sellerObj?.str("companyName")?.ifBlank { sellerObj.str("name") }
                        ?.ifBlank { item.str("sellerName") }.orEmpty().take(80)
                    out.add(LiveMarketplaceFetcher.stampListing(LiveWebListing(
                        id = "nxt_${domain.hashCode()}_${i}_${title.hashCode()}", title = LiveMarketplaceFetcher.decodeHtml(title),
                        brand = make.ifBlank { v.brand }, model = model.ifBlank { v.model }, version = version,
                        year = structuredYear.takeIf { it > 0 } ?: if (heuristic.hasYear) v.year else 0,
                        mileageKm = structuredMileage.takeIf { it > 0 } ?: if (heuristic.hasMileage) v.mileageKm else 0,
                        fuel = structuredFuel.ifBlank { if (heuristic.hasFuel) v.fuel else "À vérifier" },
                        gearbox = structuredGearbox.ifBlank { if (heuristic.hasGearbox) v.gearbox else "À vérifier" },
                        powerHp = if (heuristic.hasPower) v.powerHp else 0, askingPrice = parsedPrice, originCountry = country,
                        location = locCity, sellerType = v.sellerType, sourcePlatform = sourceName, sourceDomain = domain,
                        listingUrl = fullListingUrl, imageUrl = nextImage, sellerPhone = nextPhone, sellerName = nextSellerName,
                        summary = com.sentinelledigital.autoflip.domain.engine.ListingTextCleaner.clean(itemDescription, maxChars = 300).take(220)
                            .ifBlank { "Annonce trouvée sur $sourceName, sans description récupérée : ouvre-la pour tout lire." },
                        isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText(title)
                    ), method = "NEXT_DATA"))
                }
            }
        }
        return out
    }

    fun extractListingsFromHtmlCards(
        html: String, baseUrl: String, sourceName: String, domain: String, country: String
    ): List<LiveWebListing> {
        val articleRegex = Regex("""<article\b[^>]*>(.*?)</article>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val listItemRegex = Regex("""<li\b[^>]*>(.*?)</li>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val anchorRegex = Regex("""<a[^>]+href=['"]([^'"]+)['"][^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val out = mutableListOf<LiveWebListing>()
        val articleBlocks = articleRegex.findAll(html).map { it.groupValues[1] }.toList()
        val blocks = if (articleBlocks.isNotEmpty()) articleBlocks else listItemRegex.findAll(html).map { it.groupValues[1] }.toList()
        blocks.take(60).forEachIndexed { idx, blockHtml ->
            val text = LiveMarketplaceFetcher.stripTags(blockHtml)
            if (text.length < 20 || !text.contains("€")) return@forEachIndexed
            val anchor = anchorRegex.findAll(blockHtml).firstOrNull { LiveMarketplaceFetcher.isListingHref(it.groupValues[1]) } ?: return@forEachIndexed
            val href = anchor.groupValues[1]
            val title = LiveMarketplaceFetcher.extractCardTitle(blockHtml, anchor.groupValues[2], text)
            if (title.length < 6) return@forEachIndexed
            val heuristic = ListingParserEngine.parseFromTextHeuristic(text, sourceName)
            val v = heuristic.vehicle
            val cardPrice = LiveMarketplaceFetcher.extractCardPrice(text) ?: return@forEachIndexed
            val fullUrl = LiveMarketplaceFetcher.resolveUrl(baseUrl, href).ifBlank { baseUrl }
            val cardImg = LiveMarketplaceFetcher.extractImgFromHtmlFragment(blockHtml, fullUrl)
            val cardPhone = LiveMarketplaceFetcher.extractSellerPhone(blockHtml)
            out.add(LiveMarketplaceFetcher.stampListing(LiveWebListing(
                id = "card_${domain.hashCode()}_${idx}_${title.hashCode()}", title = title.take(100),
                brand = v.brand.takeIf { it != "À préciser" } ?: title.split(" ").firstOrNull().orEmpty(),
                model = v.model.takeIf { it != "À préciser" } ?: "", version = "",
                year = if (heuristic.hasYear) v.year else 0, mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
                fuel = if (heuristic.hasFuel) v.fuel else "À vérifier", gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
                powerHp = if (heuristic.hasPower) v.powerHp else 0, askingPrice = cardPrice, originCountry = country,
                location = v.location, sellerType = v.sellerType, sourcePlatform = sourceName, sourceDomain = domain,
                listingUrl = fullUrl, imageUrl = cardImg, sellerPhone = cardPhone, summary = text.take(130),
                isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText(text)
            ), method = "PORTAL_HTML"))
        }
        return out
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.intVal(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
}
