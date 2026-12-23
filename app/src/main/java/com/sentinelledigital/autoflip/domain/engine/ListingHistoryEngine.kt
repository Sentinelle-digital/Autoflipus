package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.Serializable

/** What the app remembers about one advert between scans (keyed by canonical URL). */
@Serializable
data class ListingHistoryEntry(
    val firstSeenAtMs: Long,
    val lastSeenAtMs: Long,
    val firstPrice: Double = 0.0,
    val lastPrice: Double = 0.0,
    val previousPrice: Double = 0.0,
    val lastChangeAtMs: Long = 0L,
    val priceChanges: Int = 0,
    /** "brand model" in lower case, used for the market speed of the model ("" = unknown). */
    val modelKey: String = ""
)

/** How long adverts of one model stay in the searches before they disappear. */
data class ModelMarketSpeed(val medianDays: Int, val removedCount: Int)

/**
 * Price history and time online. Portals rarely show when an advert was posted, so the app
 * keeps its own record: the first time it saw the advert and every price change since.
 */
object ListingHistoryEngine {
    const val MAX_ENTRIES = 4_000
    /** An advert counts as gone when same-model adverts were seen this long after its last sighting. */
    const val GONE_AFTER_MS = 2L * 24 * 60 * 60 * 1000
    /** Adverts the app saw for less than this are ignored (one scan says nothing about speed). */
    private const val MIN_TRACKED_MS = 24L * 60 * 60 * 1000
    const val MIN_REMOVED_FOR_SPEED = 3

    fun modelKey(listing: LiveWebListing): String =
        CommercialOpportunityEngine.referenceSearchTerm(listing)?.lowercase(java.util.Locale.ROOT).orEmpty()

    /**
     * Median time online of the adverts of each model that left the searches. An advert is gone
     * when it was not seen again while other adverts of the same model were seen [GONE_AFTER_MS]
     * later. Gone does not always mean sold (the seller may have removed it).
     */
    fun modelSpeeds(history: Map<String, ListingHistoryEntry>): Map<String, ModelMarketSpeed> =
        history.values.filter { it.modelKey.isNotBlank() }.groupBy { it.modelKey }.mapNotNull { (model, entries) ->
            val latest = entries.maxOf { it.lastSeenAtMs }
            val days = entries
                .filter { latest - it.lastSeenAtMs >= GONE_AFTER_MS && it.lastSeenAtMs - it.firstSeenAtMs >= MIN_TRACKED_MS }
                .map { ((it.lastSeenAtMs - it.firstSeenAtMs) / DAY_MS).toInt() }
                .sorted()
            if (days.size < MIN_REMOVED_FOR_SPEED) return@mapNotNull null
            val median = if (days.size % 2 == 1) days[days.size / 2] else (days[days.size / 2 - 1] + days[days.size / 2]) / 2
            model to ModelMarketSpeed(median.coerceAtLeast(1), days.size)
        }.toMap()
    private const val MAX_AGE_MS = 120L * 24 * 60 * 60 * 1000
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun key(listing: LiveWebListing): String =
        ListingDedupEngine.canonicalUrl(listing.listingUrl).ifBlank { listing.id }

    /** Records [listings] in [history] and returns the updated history and the enriched adverts. */
    fun observe(
        history: Map<String, ListingHistoryEntry>,
        listings: List<LiveWebListing>,
        nowMs: Long
    ): Pair<Map<String, ListingHistoryEntry>, List<LiveWebListing>> {
        val updated = HashMap(history)
        val keyed = listings.map { listing ->
            val key = key(listing)
            if (key.isBlank()) return@map listing to null
            val price = listing.askingPrice.takeIf { it > 0.0 } ?: 0.0
            val old = updated[key]
            val model = old?.modelKey?.takeIf { it.isNotBlank() } ?: modelKey(listing)
            val entry = when {
                old == null -> ListingHistoryEntry(
                    firstSeenAtMs = nowMs, lastSeenAtMs = nowMs, firstPrice = price, lastPrice = price, modelKey = model
                )
                price > 0.0 && old.lastPrice > 0.0 && price != old.lastPrice -> old.copy(
                    lastSeenAtMs = nowMs,
                    previousPrice = old.lastPrice,
                    lastPrice = price,
                    lastChangeAtMs = nowMs,
                    priceChanges = old.priceChanges + 1,
                    modelKey = model
                )
                else -> old.copy(
                    lastSeenAtMs = nowMs,
                    firstPrice = old.firstPrice.takeIf { it > 0.0 } ?: price,
                    lastPrice = if (price > 0.0) price else old.lastPrice,
                    modelKey = model
                )
            }
            updated[key] = entry
            listing to entry
        }
        val pruned = prune(updated, nowMs)
        val speeds = modelSpeeds(pruned)
        val enriched = keyed.map { (listing, entry) -> if (entry == null) listing else apply(listing, entry, speeds) }
        return pruned to enriched
    }

    fun apply(
        listing: LiveWebListing,
        entry: ListingHistoryEntry,
        speeds: Map<String, ModelMarketSpeed> = emptyMap()
    ): LiveWebListing {
        val speed = speeds[entry.modelKey.ifBlank { modelKey(listing) }]
        return listing.copy(
            firstSeenAtMs = entry.firstSeenAtMs,
            initialAskingPrice = entry.firstPrice,
            previousAskingPrice = entry.previousPrice,
            lastPriceChangeAtMs = entry.lastChangeAtMs,
            modelDaysOnMarketMedian = speed?.medianDays ?: 0,
            modelRemovedCount = speed?.removedCount ?: 0
        )
    }

    /** One-line market speed text, or null when the app has not seen enough adverts leave. */
    fun marketSpeedText(listing: LiveWebListing): String? {
        if (listing.modelRemovedCount < MIN_REMOVED_FOR_SPEED || listing.modelDaysOnMarketMedian <= 0) return null
        val pace = when {
            listing.modelDaysOnMarketMedian <= 10 -> "se vend vite"
            listing.modelDaysOnMarketMedian <= 30 -> "rythme normal"
            else -> "se vend lentement"
        }
        return "Ce modèle $pace : les annonces vues par l'app restent ~${listing.modelDaysOnMarketMedian} j en ligne (médiane de ${listing.modelRemovedCount} annonces disparues ; disparue ≠ forcément vendue)."
    }

    private fun prune(history: Map<String, ListingHistoryEntry>, nowMs: Long): Map<String, ListingHistoryEntry> {
        val fresh = history.filterValues { nowMs - it.lastSeenAtMs <= MAX_AGE_MS }
        if (fresh.size <= MAX_ENTRIES) return fresh
        return fresh.entries.sortedByDescending { it.value.lastSeenAtMs }.take(MAX_ENTRIES).associate { it.toPair() }
    }

    /** Days the advert has been online: the portal date when known, otherwise our first sighting. */
    fun daysOnline(listing: LiveWebListing, nowMs: Long): Int? {
        val since = when {
            listing.publishedAtMs in 1..nowMs -> listing.publishedAtMs
            listing.firstSeenAtMs in 1..nowMs -> listing.firstSeenAtMs
            else -> return null
        }
        return ((nowMs - since) / DAY_MS).toInt()
    }

    /** True when [daysOnline] comes from the portal itself rather than from the app's first sighting. */
    fun isPublishedDateKnown(listing: LiveWebListing, nowMs: Long): Boolean = listing.publishedAtMs in 1..nowMs

    /** Total drop since the first price the app saw (positive = cheaper now), or null. */
    fun totalDrop(listing: LiveWebListing): Double? {
        val first = listing.initialAskingPrice
        val now = listing.askingPrice
        if (first <= 0.0 || now <= 0.0 || now >= first) return null
        return first - now
    }

    /** One-line negotiation hint from time online and price history, or null. */
    fun negotiationHint(listing: LiveWebListing, nowMs: Long): String? {
        val days = daysOnline(listing, nowMs)
        val drop = totalDrop(listing)
        return when {
            drop != null && days != null && days >= 30 ->
                "Déjà baissée et en ligne depuis $days jours : le vendeur veut vendre, négocie franchement."
            drop != null -> "Le vendeur a déjà baissé son prix : il est ouvert à la négociation."
            days != null && days >= 45 -> "En ligne depuis $days jours : peu de demande, propose plus bas."
            days != null && days >= 21 -> "En ligne depuis $days jours : une offre un peu sous le prix passe souvent."
            else -> null
        }
    }
}
