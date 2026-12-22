package com.sentinelledigital.autoflip.data.marketplace

import android.util.Log
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.SellerEmailExtractor
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap

/** Bounded detail-page enrichment for listing photos and publicly visible seller details. */
internal object LiveMarketplaceImageEnricher {
    internal data class DetailMeta(
        val imageUrl: String = "",
        val phone: String = "",
        val sellerName: String = "",
        val email: String = ""
    ) {
        fun hasData(): Boolean = imageUrl.isNotBlank() || phone.isNotBlank() || sellerName.isNotBlank() || email.isNotBlank()
    }

    const val DEFAULT_MAX_LOOKUPS = 24
    const val ENRICH_TIMEOUT_MS = 5_500L

    fun needsEnrichment(item: LiveWebListing): Boolean =
        (item.imageUrl.isBlank() || item.sellerPhone.isBlank()) && item.listingUrl.startsWith("http")

    fun cacheKey(item: LiveWebListing): String =
        ListingDedupEngine.canonicalUrl(item.listingUrl).ifBlank { item.listingUrl.trim() }

    suspend fun fetchDetailMeta(item: LiveWebListing): DetailMeta {
        val html = LiveMarketplaceFetcher.executeHeadSnippetGet(item.listingUrl) ?: return DetailMeta()
        val photo = if (item.imageUrl.isBlank()) extractOpenGraphImage(html, item.listingUrl) else ""
        val phone = if (item.sellerPhone.isBlank()) LiveMarketplaceFetcher.extractSellerPhone(html) else ""
        val seller = if (item.sellerName.isBlank()) LiveMarketplaceFetcher.extractSellerName(html) else ""
        val email = if (item.sellerEmail.isBlank()) SellerEmailExtractor.extract(html, item.sourceDomain) else ""
        return DetailMeta(photo, phone, seller, email)
    }

    fun applyDetailMeta(item: LiveWebListing, found: DetailMeta): LiveWebListing {
        val image = if (item.imageUrl.isBlank() && found.imageUrl.isNotBlank()) found.imageUrl else item.imageUrl
        val phone = if (item.sellerPhone.isBlank() && found.phone.isNotBlank()) found.phone else item.sellerPhone
        val seller = if (item.sellerName.isBlank() && found.sellerName.isNotBlank()) found.sellerName else item.sellerName
        val email = item.sellerEmail.ifBlank { found.email }
        if (image == item.imageUrl && phone == item.sellerPhone && seller == item.sellerName && email == item.sellerEmail) return item
        return ListingDataQuality.refreshConfidence(
            item.copy(imageUrl = image, sellerPhone = phone, sellerName = seller, sellerEmail = email)
        )
    }

    /** One-shot enrichment for callers that do not stream partial scan results. */
    suspend fun enrich(listings: List<LiveWebListing>, maxLookups: Int): List<LiveWebListing> =
        LiveMarketplaceProgressiveEnricher(maxLookups = maxLookups).enrichNow(listings)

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

/**
 * Enrichment state shared by one scan. Lookups start as soon as partial results expose
 * candidates, each listing is tried at most once, and the final result only fetches what
 * was not tried yet before applying every cached photo/phone.
 */
internal class LiveMarketplaceProgressiveEnricher(
    private val maxLookups: Int = LiveMarketplaceImageEnricher.DEFAULT_MAX_LOOKUPS,
    private val timeoutMs: Long = LiveMarketplaceImageEnricher.ENRICH_TIMEOUT_MS,
    private val fetchMeta: suspend (LiveWebListing) -> LiveMarketplaceImageEnricher.DetailMeta =
        { LiveMarketplaceImageEnricher.fetchDetailMeta(it) }
) {
    private val lock = Any()
    private val attempted = mutableSetOf<String>()
    private val inFlight = mutableSetOf<String>()
    private val metas = ConcurrentHashMap<String, LiveMarketplaceImageEnricher.DetailMeta>()
    private var launched = 0
    private var phoneOnlyLaunched = 0

    val launchedCount: Int get() = synchronized(lock) { launched }
    val filledCount: Int get() = metas.values.count { it.hasData() }

    /** Applies already fetched metadata without any network call. */
    fun applyCached(listings: List<LiveWebListing>): List<LiveWebListing> {
        if (metas.isEmpty()) return listings
        return listings.map { item ->
            val meta = metas[LiveMarketplaceImageEnricher.cacheKey(item)] ?: return@map item
            LiveMarketplaceImageEnricher.applyDetailMeta(item, meta)
        }
    }

    /**
     * Launches parallel lookups for the first candidates never tried in this scan.
     * Returns how many lookups started. [onUpdated] runs after each lookup completes.
     */
    fun startMissing(
        listings: List<LiveWebListing>,
        scope: CoroutineScope,
        onUpdated: () -> Unit
    ): Int {
        // Reserve part of the budget for listings without a photo that may show up later.
        val picked = takeCandidates(listings, phoneOnlyBudget = maxLookups / 3)
        picked.forEach { (key, item) ->
            scope.launch(Dispatchers.IO) {
                val meta = try {
                    fetchMeta(item)
                } catch (e: CancellationException) {
                    synchronized(lock) { inFlight -= key }
                    throw e
                } catch (t: Throwable) {
                    LiveMarketplaceImageEnricher.DetailMeta()
                }
                metas[key] = meta
                synchronized(lock) { inFlight -= key }
                if (meta.hasData()) {
                    runCatching {
                        Log.d(
                            "LivePlanner",
                            "enrich hit source=${item.sourcePlatform} photo=${meta.imageUrl.isNotBlank()} phone=${meta.phone.isNotBlank()}"
                        )
                    }
                }
                runCatching { onUpdated() }
            }
        }
        if (picked.isNotEmpty()) {
            runCatching {
                Log.d("LivePlanner", "enrich started=${picked.size} launched=$launchedCount filled=$filledCount")
            }
        }
        return picked.size
    }

    /** Fetches remaining candidates now (final result) with a bounded global timeout. */
    suspend fun enrichNow(
        listings: List<LiveWebListing>,
        timeout: Long = timeoutMs
    ): List<LiveWebListing> {
        val picked = takeCandidates(listings)
        if (picked.isNotEmpty()) {
            try {
                withTimeoutOrNull(timeout) {
                    coroutineScope {
                        picked.map { (key, item) ->
                            async {
                                try {
                                    metas[key] = try {
                                        fetchMeta(item)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (t: Throwable) {
                                        LiveMarketplaceImageEnricher.DetailMeta()
                                    }
                                } finally {
                                    synchronized(lock) { inFlight -= key }
                                }
                            }
                        }.awaitAll()
                    }
                }
            } finally {
                synchronized(lock) { picked.forEach { (key, _) -> inFlight -= key } }
            }
        }
        return applyCached(listings)
    }

    private fun takeCandidates(
        listings: List<LiveWebListing>,
        phoneOnlyBudget: Int = Int.MAX_VALUE
    ): List<Pair<String, LiveWebListing>> = synchronized(lock) {
        if (launched >= maxLookups) return@synchronized emptyList()
        val remainingPhoneOnly = (phoneOnlyBudget - phoneOnlyLaunched).coerceAtLeast(0)
        val picked = mutableListOf<Pair<String, LiveWebListing>>()
        val seen = mutableSetOf<String>()
        var phoneOnlyPicked = 0
        // Listings without a photo come first: their card changes visibly once enriched.
        val ordered = listings.filter { LiveMarketplaceImageEnricher.needsEnrichment(it) }
            .sortedByDescending { it.imageUrl.isBlank() }
        for (item in ordered) {
            if (launched + picked.size >= maxLookups) break
            val key = LiveMarketplaceImageEnricher.cacheKey(item)
            if (key in attempted || key in inFlight || metas.containsKey(key) || !seen.add(key)) continue
            val phoneOnly = item.imageUrl.isNotBlank()
            if (phoneOnly && phoneOnlyPicked >= remainingPhoneOnly) continue
            picked += key to item
            if (phoneOnly) phoneOnlyPicked += 1
        }
        picked.forEach { (key, _) ->
            attempted += key
            inFlight += key
        }
        launched += picked.size
        phoneOnlyLaunched += phoneOnlyPicked
        picked
    }
}
