package com.sentinelledigital.autoflip.domain.engine

import kotlinx.serialization.Serializable
import java.util.Locale

/** What the advert page says when the app re-opens it. */
enum class ListingPageState { ONLINE, REMOVED, UNKNOWN }

data class ListingPageCheck(val state: ListingPageState, val price: Double? = null)

/** Last known state of a followed advert (stock vehicle), kept between checks. */
@Serializable
data class FollowedListingState(
    val url: String,
    val lastCheckedAtMs: Long = 0L,
    val lastPrice: Double = 0.0,
    val removedAtMs: Long = 0L,
    /** Consecutive checks the site refused (403, timeout…). */
    val failedChecks: Int = 0
)

enum class FollowedEventType { PRICE_DROP, PRICE_UP, REMOVED, BACK_ONLINE }

data class FollowedListingEvent(
    val type: FollowedEventType,
    val vehicleId: String,
    val title: String,
    val url: String,
    val oldPrice: Double = 0.0,
    val newPrice: Double = 0.0
) {
    /** Short French text for the stock reminder and the notification. */
    fun message(dateLabel: String): String = when (type) {
        FollowedEventType.PRICE_DROP ->
            "Prix baissé le $dateLabel : ${ProfitabilityEngine.formatEuroInt(oldPrice)} € → ${ProfitabilityEngine.formatEuroInt(newPrice)} € (−${ProfitabilityEngine.formatEuroInt(oldPrice - newPrice)} €). Relance le vendeur."
        FollowedEventType.PRICE_UP ->
            "Prix remonté le $dateLabel : ${ProfitabilityEngine.formatEuroInt(oldPrice)} € → ${ProfitabilityEngine.formatEuroInt(newPrice)} €."
        FollowedEventType.REMOVED ->
            "Annonce retirée le $dateLabel (vendue ou supprimée) : appelle le vendeur avant de te déplacer."
        FollowedEventType.BACK_ONLINE ->
            "Annonce de nouveau en ligne le $dateLabel${if (newPrice > 0) " à ${ProfitabilityEngine.formatEuroInt(newPrice)} €" else ""}."
    }
}

/**
 * Re-checks adverts the user follows in the stock: reads the price from the page and spots
 * removed adverts. Pure functions; networking lives in the data layer.
 */
object FollowedListingEngine {
    /** Checked at most once per this interval per advert. */
    const val CHECK_INTERVAL_MS = 20L * 60 * 60 * 1000
    const val MAX_CHECKS_PER_RUN = 12

    /** Removal texts in the six markets' languages (lower case). */
    private val removedMarkers = listOf(
        "n'est plus disponible", "n’est plus disponible", "annonce a été supprimée", "annonce n'existe plus",
        "annonce expirée", "cette annonce a expiré", "annonce désactivée",
        "nicht mehr verfügbar", "anzeige ist nicht mehr", "inserat ist nicht mehr", "anzeige wurde gelöscht",
        "fahrzeug ist bereits verkauft", "niet meer beschikbaar", "advertentie is verwijderd",
        "advertentie bestaat niet meer", "ya no está disponible", "anuncio ya no", "el anuncio ha caducado",
        "no longer available", "this ad has expired", "this listing has ended"
    )

    fun analyze(httpCode: Int, html: String?): ListingPageCheck = when {
        httpCode == 404 || httpCode == 410 -> ListingPageCheck(ListingPageState.REMOVED)
        httpCode !in 200..299 || html.isNullOrBlank() -> ListingPageCheck(ListingPageState.UNKNOWN)
        else -> {
            val lower = html.lowercase(Locale.ROOT)
            val price = extractPrice(html)
            // A page can mention "no longer available" for similar ads; only trust the marker
            // when the page shows no price of its own.
            if (price == null && removedMarkers.any { it in lower }) ListingPageCheck(ListingPageState.REMOVED)
            else if (price != null) ListingPageCheck(ListingPageState.ONLINE, price)
            else ListingPageCheck(ListingPageState.UNKNOWN)
        }
    }

    private val metaPriceRegexes = listOf(
        Regex("""<meta[^>]+(?:property|name)=["'](?:product:price:amount|og:price:amount|twitter:data1)["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["'](?:product:price:amount|og:price:amount)["']""", RegexOption.IGNORE_CASE),
        Regex("""itemprop=["']price["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    )
    private val ldJsonRegex = Regex("""<script[^>]+application/ld\+json[^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val jsonPriceRegex = Regex(""""price"\s*:\s*"?([0-9][0-9 .,\u00A0\u202F]*)""")

    /** Asking price of the advert itself (structured data first), or null. */
    fun extractPrice(html: String): Double? {
        ldJsonRegex.findAll(html).forEach { block ->
            jsonPriceRegex.findAll(block.groupValues[1]).forEach { m -> parsePrice(m.groupValues[1])?.let { return it } }
        }
        metaPriceRegexes.forEach { regex ->
            regex.findAll(html).forEach { m -> parsePrice(m.groupValues[1])?.let { return it } }
        }
        return null
    }

    /** "12.500", "12 500", "12500.00", "12,500" → 12500.0; values outside 300..2 000 000 are ignored. */
    internal fun parsePrice(raw: String): Double? {
        val cleaned = raw.replace(Regex("[\\s\u00A0\u202F€]"), "").trimEnd('.', ',')
        if (cleaned.isEmpty()) return null
        val value = when {
            Regex("""^\d+[.,]\d{1,2}$""").matches(cleaned) -> cleaned.replace(',', '.').toDoubleOrNull()
            else -> cleaned.replace(".", "").replace(",", "").toDoubleOrNull()
        } ?: return null
        return value.takeIf { it in 300.0..2_000_000.0 }
    }

    /** True when this advert should be re-checked now. */
    fun isDue(previous: FollowedListingState?, nowMs: Long): Boolean =
        previous == null || nowMs - previous.lastCheckedAtMs >= CHECK_INTERVAL_MS

    /**
     * Compares a fresh page check with the last known state. [currentAskingPrice] is the price
     * stored on the stock vehicle, used the first time the advert is checked.
     */
    fun evaluate(
        vehicleId: String,
        title: String,
        url: String,
        currentAskingPrice: Double,
        previous: FollowedListingState?,
        check: ListingPageCheck,
        nowMs: Long
    ): Pair<FollowedListingState, FollowedListingEvent?> {
        val base = previous ?: FollowedListingState(url = url, lastPrice = currentAskingPrice)
        val known = base.lastPrice.takeIf { it > 0 } ?: currentAskingPrice
        return when (check.state) {
            ListingPageState.UNKNOWN ->
                base.copy(lastCheckedAtMs = nowMs, failedChecks = base.failedChecks + 1) to null
            ListingPageState.REMOVED -> {
                val event = if (base.removedAtMs == 0L) FollowedListingEvent(FollowedEventType.REMOVED, vehicleId, title, url, known) else null
                base.copy(lastCheckedAtMs = nowMs, removedAtMs = base.removedAtMs.takeIf { it > 0 } ?: nowMs, failedChecks = 0) to event
            }
            ListingPageState.ONLINE -> {
                val price = check.price ?: known
                val event = when {
                    base.removedAtMs > 0 -> FollowedListingEvent(FollowedEventType.BACK_ONLINE, vehicleId, title, url, known, price)
                    known > 0 && price < known - 1 -> FollowedListingEvent(FollowedEventType.PRICE_DROP, vehicleId, title, url, known, price)
                    known > 0 && price > known + 1 -> FollowedListingEvent(FollowedEventType.PRICE_UP, vehicleId, title, url, known, price)
                    else -> null
                }
                FollowedListingState(url = url, lastCheckedAtMs = nowMs, lastPrice = price) to event
            }
        }
    }
}
