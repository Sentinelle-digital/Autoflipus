package com.sentinelledigital.autoflip.data.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

sealed interface AdvertPage {
    data class Read(val text: String) : AdvertPage

    /** [reason] is shown to the user as is. */
    data class Unreadable(val reason: String) : AdvertPage
}

/** Opens one public advert page, once, and keeps the text that describes the vehicle. */
object AdvertPageReader {
    private const val MAX_PAGE_CHARS = 1_500_000
    private const val MAX_TEXT_CHARS = 12_000
    private const val MAX_STRUCTURED_CHARS = 4_000
    private const val MIN_USEFUL_CHARS = 120

    private val botCheck = Regex(
        "captcha|datadome|are you (?:a )?(?:human|robot)|access denied|just a moment|enable javascript",
        RegexOption.IGNORE_CASE
    )
    private val vehicleData = Regex("\"(?:Vehicle|Car|Motorcycle|Product|Offer)\"|mileage", RegexOption.IGNORE_CASE)

    suspend fun read(url: String): AdvertPage = withContext(Dispatchers.IO) {
        val (code, html) = LiveMarketplaceFetcher.fetchPageForCheck(url, MAX_PAGE_CHARS)
        toPage(code, html, url)
    }

    internal fun toPage(code: Int, html: String?, url: String): AdvertPage {
        if (html == null) {
            return AdvertPage.Unreadable(
                when (code) {
                    0 -> "Impossible d'ouvrir ce lien. Vérifie ta connexion et réessaie."
                    404, 410 -> "Cette annonce n'existe plus sur le site."
                    else -> "Ce site ne laisse pas Flipus lire l'annonce."
                }
            )
        }
        val text = extractText(html, url)
        val blocked = text.length < MIN_USEFUL_CHARS || (text.length < 1_500 && botCheck.containsMatchIn(text))
        return if (blocked) {
            AdvertPage.Unreadable("Ce site ne laisse pas Flipus lire l'annonce.")
        } else {
            AdvertPage.Read(text)
        }
    }

    internal fun extractText(html: String, url: String): String {
        val doc = Jsoup.parse(html, url)
        val structured = doc.select("script[type=application/ld+json]")
            .map { it.data().trim() }
            .filter { vehicleData.containsMatchIn(it) }
            .joinToString("\n")
            .take(MAX_STRUCTURED_CHARS)
        val description = doc.select("meta[property=og:title], meta[property=og:description], meta[name=description]")
            .map { it.attr("content").trim() }
        doc.select("script, style, noscript, svg, nav, header, footer, aside, iframe").remove()
        return (listOf(doc.title().trim()) + description + structured + doc.body().text().trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
            .take(MAX_TEXT_CHARS)
    }
}
