package com.sentinelledigital.autoflip.data.marketplace

import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Bounded detail-page enrichment for listing photos and publicly visible seller details. */
internal object LiveMarketplaceImageEnricher {
    suspend fun enrich(listings: List<LiveWebListing>, maxLookups: Int): List<LiveWebListing> = withContext(Dispatchers.IO) {
        val candidates = listings.filter { (it.imageUrl.isBlank() || it.sellerPhone.isBlank()) && it.listingUrl.startsWith("http") }.take(maxLookups)
        if (candidates.isEmpty()) return@withContext listings
        data class DetailMeta(val imageUrl: String, val phone: String, val sellerName: String)
        val fetchedById = kotlinx.coroutines.withTimeoutOrNull(5_500L) {
            coroutineScope {
                candidates.map { item -> async {
                    val meta = runCatching {
                        val html = LiveMarketplaceFetcher.executeHeadSnippetGet(item.listingUrl)
                            ?: return@runCatching DetailMeta("", "", "")
                        val photo = if (item.imageUrl.isBlank()) extractOpenGraphImage(html, item.listingUrl) else ""
                        val phone = if (item.sellerPhone.isBlank()) LiveMarketplaceFetcher.extractSellerPhone(html) else ""
                        val seller = if (item.sellerName.isBlank()) LiveMarketplaceFetcher.extractSellerName(html) else ""
                        DetailMeta(photo, phone, seller)
                    }.getOrDefault(DetailMeta("", "", ""))
                    item.id to meta
                } }.awaitAll().toMap()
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

    fun extractOpenGraphImage(html: String, baseUrl: String): String {
        val metaRegex = Regex("""<meta\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val contentRegex = Regex("""content=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
        val priorityKeys = listOf("og:image:secure_url", "og:image", "twitter:image:src", "twitter:image")
        val metaTags = metaRegex.findAll(html).map { it.groupValues[1] }.toList()
        for (key in priorityKeys) {
            val attrs = metaTags.firstOrNull { a ->
                val lower = a.lowercase()
                "property=\"$key\"" in lower || "property='$key'" in lower || "name=\"$key\"" in lower || "name='$key'" in lower
            } ?: continue
            val raw = LiveMarketplaceFetcher.decodeHtml(contentRegex.find(attrs)?.groupValues?.get(1).orEmpty())
            val resolved = normalizePhotoUrl(LiveMarketplaceFetcher.resolveUrl(baseUrl, raw))
            if (isLikelyListingPhotoUrl(resolved)) return resolved
        }
        val jsonLdRegex = Regex("""<script[^>]*type=['"]application/ld\+json['"][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        jsonLdRegex.findAll(html).forEach { match ->
            val found = LiveMarketplaceFetcher.extractListingsFromJsonLd(match.groupValues[1], baseUrl, "", "", "")
                .firstOrNull { it.imageUrl.isNotBlank() }?.imageUrl.orEmpty()
            if (isLikelyListingPhotoUrl(found)) return found
        }
        return ""
    }

    fun extractImgFromHtmlFragment(html: String, baseUrl: String): String {
        val imgRegex = Regex("""<img\b([^>]*)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val attrPatterns = listOf(
            Regex("""data-src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""data-lazy-src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE),
            Regex("""srcset=['"]([^'",\s]+)""", RegexOption.IGNORE_CASE)
        )
        imgRegex.findAll(html).forEach { match ->
            attrPatterns.forEach { regex ->
                val raw = LiveMarketplaceFetcher.decodeHtml(regex.find(match.groupValues[1])?.groupValues?.get(1).orEmpty())
                val url = normalizePhotoUrl(LiveMarketplaceFetcher.resolveUrl(baseUrl, raw))
                if (isLikelyListingPhotoUrl(url)) return url
            }
        }
        return ""
    }

    fun extractJsonImageField(element: kotlinx.serialization.json.JsonElement?, baseUrl: String): String = when (element) {
        null -> ""
        is kotlinx.serialization.json.JsonPrimitive -> {
            val url = normalizePhotoUrl(LiveMarketplaceFetcher.resolveUrl(baseUrl, element.contentOrNull.orEmpty()))
            if (isLikelyListingPhotoUrl(url)) url else ""
        }
        is kotlinx.serialization.json.JsonArray -> element.firstNotNullOfOrNull { extractJsonImageField(it, baseUrl).takeIf(String::isNotBlank) }.orEmpty()
        is kotlinx.serialization.json.JsonObject -> {
            val urlsObj = element["urls"] as? kotlinx.serialization.json.JsonObject ?: element["url"] as? kotlinx.serialization.json.JsonObject
            val candidate = listOf("url", "contentUrl", "thumbnailUrl", "src", "large", "medium", "uri")
                .firstNotNullOfOrNull { key ->
                    element[key]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
                        ?: urlsObj?.get(key)?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
                }.orEmpty()
            val url = normalizePhotoUrl(LiveMarketplaceFetcher.resolveUrl(baseUrl, candidate))
            if (isLikelyListingPhotoUrl(url)) url else ""
        }
        else -> ""
    }

    fun normalizePhotoUrl(url: String): String = url.trim().let {
        if (it.startsWith("http://")) "https://${it.removePrefix("http://")}" else it
    }

    /**
     * Upgrades known portal thumbnail URLs to their high-resolution version.
     * AutoScout24: /250x188.webp -> /1280x960.jpg
     * Kleinanzeigen: rule=$_59.AUTO -> rule=$_57.AUTO (original photo)
     * Marktplaats / 2ememain / 2dehands: rule=ecg_mp_eps$_83[.jpg] -> rule=ecg_mp_eps$_#.jpg
     * Any unrecognised URL is returned unchanged.
     */
    fun upgradeImageUrl(url: String): String {
        if (!url.startsWith("http")) return url
        var out = url
        if ("autoscout24" in out.lowercase()) {
            out = Regex("""/(\d{2,4})x(\d{2,4})\.(?:webp|jpe?g|png)(\?.*)?$""", RegexOption.IGNORE_CASE).replace(out) { match ->
                val width = match.groupValues[1].toIntOrNull() ?: 0
                val suffix = match.groupValues[3]
                if (width < 1280) "/1280x960.jpg$suffix" else match.value
            }
        }
        val lower = out.lowercase()
        if ("kleinanzeigen.de" in lower) {
            out = Regex("""rule=\${'$'}_(?:\d+)\.AUTO""", RegexOption.IGNORE_CASE).replace(out) { "rule=${'$'}_57.AUTO" }
        }
        if ("marktplaats" in lower || "2ememain" in lower || "2dehands" in lower || "mp-cdn" in lower) {
            out = Regex("""rule=(ecg_[a-z_]+)\${'$'}_\d+(?:\.(?:jpe?g|webp|png))?""", RegexOption.IGNORE_CASE).replace(out) { match ->
                "rule=${match.groupValues[1]}${'$'}_#.jpg"
            }
        }
        return out
    }

    fun isLikelyListingPhotoUrl(url: String): Boolean {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        val lower = url.lowercase()
        return listOf("favicon", "sprite", "placeholder", "default-og", "no-image", "noimage", "blank.gif", "pixel", "1x1", ".svg", "data:image", "/logo", "logo.", "brand-logo", "avatar").none { it in lower }
    }
}
