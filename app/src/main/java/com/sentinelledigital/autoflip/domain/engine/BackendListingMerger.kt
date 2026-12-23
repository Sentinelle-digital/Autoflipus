package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.marketplace.SearchSpelling

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import java.text.Normalizer
import java.util.Locale

/**
 * Merges backend-scraped listings (Firestore mirror) into the live web results and keeps
 * only relevant listings for the current search query.
 */
object BackendListingMerger {
    private val separator = Regex("[^a-z0-9]+")
    private val fillerTokens = setOf(
        "voiture", "voitures", "utilitaire", "utilitaires", "occasion", "occasions",
        "bonne", "bonnes", "affaire", "affaires", "pas", "cher", "chers", "auto", "autos",
        "vehicule", "vehicules", "et", "ou", "de", "du", "des", "la", "le", "les", "un",
        "une", "en", "au", "aux", "pour", "avec", "sans", "sur", "dans", "a", "d", "l"
    )

    fun merge(
        primary: List<LiveWebListing>,
        secondary: List<LiveWebListing>,
        maxResults: Int = 300
    ): List<LiveWebListing> {
        val merged = primary.toMutableList()
        val seenUrls = primary.mapNotNull { canonicalUrl(it.listingUrl).takeIf(String::isNotBlank) }.toMutableSet()
        val seenIds = primary.map { it.id }.toMutableSet()
        secondary.forEach { listing ->
            val url = canonicalUrl(listing.listingUrl)
            if (listing.id in seenIds || (url.isNotBlank() && url in seenUrls)) return@forEach
            merged += listing
            seenIds += listing.id
            if (url.isNotBlank()) seenUrls += url
        }
        return merged.take(maxResults.coerceAtLeast(0))
    }

    /** True when the listing matches at least one meaningful word of the search query. */
    fun matchesQuery(listing: LiveWebListing, query: String): Boolean {
        val single = tokens(query).filter { it.length >= 2 && it !in fillerTokens }
        if (single.isEmpty()) return true
        // "T-MAX" also means "TMAX" and the other way round: glued neighbours count as words.
        val tokens = (single + SearchSpelling.wordsWithGluedPairs(query).drop(tokens(query).size)).distinct()
        val haystack = SearchSpelling.wordsWithGluedPairs(
            "${listing.title} ${listing.brand} ${listing.model} ${listing.version} " +
                "${listing.summary} ${listing.fuel} ${listing.gearbox} ${listing.location}"
        )
        return tokens.any { token ->
            haystack.any { word ->
                word == token ||
                    (token.length >= 4 && word.startsWith(token)) ||
                    (word.length >= 4 && token.startsWith(word))
            }
        }
    }

    private fun tokens(raw: String): List<String> {
        val normalized = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return normalized.split(separator).filter { it.isNotBlank() }
    }

    private fun canonicalUrl(url: String): String = runCatching {
        ListingDedupEngine.canonicalUrl(url)
    }.getOrDefault(url.substringBefore("?").lowercase(Locale.ROOT))
}
