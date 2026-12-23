package com.sentinelledigital.autoflip.data.marketplace

import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

/** Parsers for public search feeds and Telegram previews, kept separate from HTTP orchestration. */
internal object LiveMarketplaceFeedParsers {
    fun parseBingRssXml(xml: String, defaultCountry: String, budgetInt: Int?): List<LiveWebListing> {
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
                val title = LiveMarketplaceFetcher.decodeHtml(node.getElementsByTagName("title").item(0)?.textContent.orEmpty())
                val link = node.getElementsByTagName("link").item(0)?.textContent.orEmpty().trim()
                val rawDesc = node.getElementsByTagName("description").item(0)?.textContent.orEmpty()
                val description = LiveMarketplaceFetcher.decodeHtml(rawDesc)
                val mediaThumb = (node.getElementsByTagName("media:thumbnail").item(0) as? org.w3c.dom.Element)?.getAttribute("url").orEmpty()
                val mediaContent = (node.getElementsByTagName("media:content").item(0) as? org.w3c.dom.Element)?.getAttribute("url").orEmpty()
                val enclosureUrl = (node.getElementsByTagName("enclosure").item(0) as? org.w3c.dom.Element)
                    ?.takeIf { it.getAttribute("type").startsWith("image") || it.getAttribute("url").contains(Regex("\\.(jpe?g|png|webp)", RegexOption.IGNORE_CASE)) }
                    ?.getAttribute("url").orEmpty()
                val imgInDesc = LiveMarketplaceFetcher.extractImgFromHtmlFragment(rawDesc, link)
                val rssImage = listOf(mediaThumb, mediaContent, enclosureUrl, imgInDesc)
                    .map { LiveMarketplaceFetcher.resolveUrl(link, it) }
                    .firstOrNull { LiveMarketplaceFetcher.isLikelyListingPhotoUrl(it) }
                    .orEmpty()
                val pubDateRaw = node.getElementsByTagName("pubDate").item(0)?.textContent.orEmpty()
                if (link.startsWith("http") && title.isNotBlank()) {
                    val listing = LiveMarketplaceFetcher.buildListingFromSearchResult(
                        idPrefix = "rss_$idx", title = title, url = link, snippet = description,
                        fallbackCountry = defaultCountry, imageUrl = rssImage, method = "SEARCH_RSS",
                        publishedAtMs = parseRssDate(pubDateRaw)
                    )
                    if (listing != null && (budgetInt == null || listing.askingPrice <= 0.0 || listing.askingPrice <= budgetInt)) items.add(listing)
                }
            }
        }.onFailure { LiveMarketplaceFetcher.logWarn("Failed parsing Bing RSS XML", it) }
        return items
    }

    fun parseRssDate(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return 0L
        val patterns = listOf("EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd")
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

    fun parseDuckDuckGoLiteHtml(html: String, budgetInt: Int?): List<LiveWebListing> {
        val anchorRegex = Regex("""<a\b([^>]*)>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val hrefRegex = Regex("""href=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
        val snippetRegex = Regex("""<td[^>]+class=['"][^'"]*result-snippet[^'"]*['"][^>]*>(.*?)</td>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val links = anchorRegex.findAll(html).filter { "result-link" in it.groupValues[1].lowercase() }.toList()
        val snippets = snippetRegex.findAll(html).map { LiveMarketplaceFetcher.stripTags(it.groupValues[1]) }.toList()
        return links.take(25).mapIndexedNotNull { idx, match ->
            val attrs = match.groupValues[1]
            val rawUrl = LiveMarketplaceFetcher.decodeHtml(hrefRegex.find(attrs)?.groupValues?.get(1).orEmpty()).trim()
            if (rawUrl.isBlank()) return@mapIndexedNotNull null
            val listing = LiveMarketplaceFetcher.buildListingFromSearchResult(
                idPrefix = "ddg_$idx", title = LiveMarketplaceFetcher.stripTags(match.groupValues[2]),
                url = LiveMarketplaceFetcher.extractTargetUrl(rawUrl), snippet = snippets.getOrNull(idx).orEmpty(),
                fallbackCountry = "BE", method = "DUCKDUCKGO"
            )
            listing?.takeIf { budgetInt == null || it.askingPrice <= 0.0 || it.askingPrice <= budgetInt }
        }
    }

    fun parseTelegramChannelHtml(
        html: String,
        channel: LiveMarketplaceFetcher.TelegramPublicChannel,
        budgetInt: Int?
    ): List<LiveWebListing> {
        val out = mutableListOf<LiveWebListing>()
        val textRegex = Regex("""class=['"]tgme_widget_message_text[^'"]*['"][^>]*>(.*?)</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val postRegex = Regex("""data-post=['"]([^'"]+)['"]""")
        val dateRegex = Regex("""<time[^>]*datetime=['"]([^'"]+)['"]""")
        val bgRegex = Regex("""background-image:url\(['"]([^'"]+)['"]\)""")
        html.split("tgme_widget_message_wrap").drop(1).forEach { block ->
            val postRef = postRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val rawTextHtml = textRegex.find(block)?.groupValues?.get(1).orEmpty()
            if (postRef.isBlank() || rawTextHtml.isBlank()) return@forEach
            val text = decodeTelegramText(rawTextHtml)
            if (text.isBlank()) return@forEach
            val draft = ListingParserEngine.parseFromTextHeuristic(text, "Telegram @${channel.handle}")
            if (!draft.hasPrice) return@forEach
            val v = draft.vehicle
            val brand = v.brand.takeIf { it != "À préciser" } ?: ""
            val model = v.model.takeIf { it != "À préciser" } ?: ""
            if (brand.isBlank() && !draft.hasYear && !draft.hasMileage) return@forEach
            val price = v.askingPrice
            if (budgetInt != null && price > 0.0 && price > budgetInt) return@forEach
            val postNum = postRef.substringAfter("/", "").ifBlank { postRef }
            val image = bgRegex.findAll(block).map { LiveMarketplaceFetcher.decodeHtml(it.groupValues[1]) }.firstOrNull { it.startsWith("http") }.orEmpty()
            val publishedAt = parseRssDate(dateRegex.find(block)?.groupValues?.get(1).orEmpty())
            val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
            val brandModel = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")
            // Label posts ("Марка: Audi Модель: A6") read better as "Audi A6".
            val title = (if (brandModel.isNotBlank() && (firstLine.contains(':') || Regex("\\p{IsCyrillic}").containsMatchIn(firstLine))) brandModel else firstLine)
                .ifBlank { brandModel }.take(90)
            val listing = LiveWebListing(
                id = "tg_${channel.handle}_$postNum", title = title, brand = brand, model = model, version = v.version,
                year = if (draft.hasYear) v.year else 0, mileageKm = if (draft.hasMileage) v.mileageKm else 0,
                fuel = if (draft.hasFuel) v.fuel else "À vérifier", gearbox = if (draft.hasGearbox) v.gearbox else "À vérifier",
                powerHp = if (draft.hasPower) v.powerHp else 0, askingPrice = price, originCountry = channel.country,
                location = v.location, sellerType = v.sellerType, sourcePlatform = "Telegram @${channel.handle}",
                sourceDomain = "t.me", listingUrl = "https://t.me/$postRef", imageUrl = image,
                sellerPhone = LiveMarketplaceFetcher.extractSellerPhone(text), summary = text.take(600),
                isCommercialOrUtility = LiveMarketplaceFetcher.isCommercialText(text), publishedAtMs = publishedAt,
                sourceKind = SourceKind.TELEGRAM.name, groupName = channel.label.ifBlank { channel.handle }
            )
            out += LiveMarketplaceFetcher.stampListing(listing, "TELEGRAM_PUBLIC", publishedAtMs = publishedAt)
        }
        return out.take(25)
    }

    private fun decodeTelegramText(rawHtml: String): String {
        val withBreaks = rawHtml.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p\s*>""", RegexOption.IGNORE_CASE), "\n")
        val stripped = withBreaks.replace(Regex("""<[^>]+>"""), "")
        val decoded = LiveMarketplaceFetcher.decodeHtml(stripped).replace(Regex("""&#(?:x([0-9a-fA-F]+)|(\d+));""")) { m ->
            val code = m.groupValues[1].takeIf { it.isNotBlank() }?.toIntOrNull(16) ?: m.groupValues[2].toIntOrNull()
            code?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: m.value
        }
        return decoded.replace('\u00A0', ' ').replace('\u202F', ' ').lines().joinToString("\n") { it.trim() }.trim()
    }
}
