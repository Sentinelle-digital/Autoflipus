package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.ListingProvenance
import java.util.Locale

/**
 * Scores how much we can trust the facts extracted for a listing.
 * It is deliberately capped below 100: no automatic extraction can certify a listing.
 */
object ListingDataQuality {

    const val MAX_SCORE = 98

    fun scoreListing(listing: LiveWebListing): Int {
        val base = when (listing.extractionMethod.uppercase(Locale.ROOT)) {
            "JSON_LD" -> 70
            "NEXT_DATA" -> 68
            "STRUCTURED_API" -> 72
            "PORTAL_HTML" -> 55
            "SEARCH_RSS" -> 48
            "SEARCH_SNIPPET" -> 40
            "DUCKDUCKGO" -> 36
            "AI_SEARCH" -> 34
            else -> 40
        }
        var score = base
        if (listing.askingPrice > 0.0) score += 12
        if (listing.mileageKm > 0) score += 8
        if (listing.year in 1950..2035) score += 6
        if (listing.brand.isNotBlank() && listing.model.isNotBlank()) score += 4
        if (listing.imageUrl.startsWith("http")) score += 4
        if (listing.sellerPhone.isNotBlank()) score += 4
        if (listing.location.isNotBlank()) score += 3
        if (listing.sellerType == "PRIVATE" || listing.sellerType == "DEALER") score += 3
        if (listing.sourceDomain.isNotBlank() && listing.listingUrl.startsWith("http")) score += 3
        return score.coerceIn(0, MAX_SCORE)
    }

    fun refreshConfidence(listing: LiveWebListing): LiveWebListing =
        listing.copy(confidenceScore = scoreListing(listing))

    fun describeMethod(method: String): String = when (method.uppercase(Locale.ROOT)) {
        "JSON_LD" -> "Données structurées JSON-LD"
        "NEXT_DATA" -> "Données structurées Next.js"
        "STRUCTURED_API" -> "API structurée"
        "PORTAL_HTML" -> "Carte d'annonce HTML"
        "SEARCH_RSS" -> "Résultat de recherche RSS"
        "SEARCH_SNIPPET" -> "Extrait de recherche"
        "DUCKDUCKGO" -> "Extrait de recherche DuckDuckGo"
        "AI_SEARCH" -> "Recherche IA (à confirmer)"
        else -> "Méthode inconnue"
    }
}

/**
 * Deterministic deduplication across sources.
 * Matching order: same canonical URL, same VIN, same source + title, then close
 * cross-source match (same brand/model/year, mileage within 2 %, price within 2 %).
 * When two records merge, the most confident one stays primary and the other
 * source is kept in [LiveWebListing.alternativeSources].
 */
object ListingDedupEngine {

    data class DedupOutcome(
        val listings: List<LiveWebListing>,
        val mergedCount: Int
    )

    private val trackingParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "fbclid", "gclid", "ref", "referrer", "position", "page", "sort", "desc", "source"
    )

    fun canonicalUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase(Locale.ROOT)
        val schemeEnd = lower.indexOf("://")
        val withoutScheme = if (schemeEnd >= 0) trimmed.substring(schemeEnd + 3) else trimmed
        val queryStart = withoutScheme.indexOf('?')
        val pathPart = if (queryStart >= 0) withoutScheme.substring(0, queryStart) else withoutScheme
        val queryPart = if (queryStart >= 0) withoutScheme.substring(queryStart + 1) else ""
        val hostAndPath = pathPart.removePrefix("www.").trimEnd('/')
        val keptParams = queryPart.split('&')
            .filter { it.isNotBlank() }
            .map { it.substringBefore('=').lowercase(Locale.ROOT) to it }
            .filterNot { (key, _) -> key in trackingParams || key.startsWith("utm_") }
            .sortedBy { it.first }
            .joinToString("&") { it.second }
        return if (keptParams.isBlank()) hostAndPath.lowercase(Locale.ROOT)
        else "${hostAndPath.lowercase(Locale.ROOT)}?$keptParams"
    }

    fun extractValidVin(listing: LiveWebListing): String {
        val haystack = "${listing.title} ${listing.summary} ${listing.version}".uppercase(Locale.ROOT)
        return Regex("\\b([A-HJ-NPR-Z0-9]{17})\\b").find(haystack)
            ?.groupValues?.get(1)
            ?.takeIf { AntiScamRadarEngine.isValidVinFormat(it) }
            .orEmpty()
    }

    private fun normalizeText(text: String): String =
        text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9àâäéèêëîïôöùûüç ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun modelToken(listing: LiveWebListing): String {
        val source = listing.model.ifBlank { listing.title }
        val cleaned = normalizeText(source)
            .replace(normalizeBrand(listing.brand), "")
            .trim()
        return cleaned.split(" ").firstOrNull { it.length >= 2 }.orEmpty()
    }

    private fun normalizeBrand(brand: String): String = when (normalizeText(brand)) {
        "vw" -> "volkswagen"
        "mercedes" -> "mercedes-benz"
        "skoda" -> "skoda"
        else -> normalizeText(brand)
    }

    private fun brandOf(listing: LiveWebListing): String {
        val b = normalizeBrand(listing.brand)
        if (b.isNotBlank() && b != "a preciser") return b
        val title = normalizeText(listing.title)
        return listOf(
            "volkswagen", "bmw", "mercedes-benz", "audi", "peugeot", "renault", "citroen",
            "dacia", "opel", "ford", "toyota", "volvo", "skoda", "seat", "cupra", "hyundai",
            "kia", "nissan", "mazda", "fiat", "tesla", "land rover", "jeep", "porsche"
        ).firstOrNull { it in title }.orEmpty()
    }

    private fun withinRatio(a: Double, b: Double, ratio: Double, minTolerance: Double): Boolean {
        if (a <= 0.0 || b <= 0.0) return false
        return kotlin.math.abs(a - b) <= kotlin.math.max(minTolerance, kotlin.math.max(a, b) * ratio)
    }

    private data class DedupKeys(
        val url: String,
        val vin: String,
        val sourcePlatformLower: String,
        val titleKey: String,
        val brand: String,
        val model: String,
        val year: Int,
        val mileageKm: Int,
        val askingPrice: Double
    )

    private fun keysOf(listing: LiveWebListing): DedupKeys = DedupKeys(
        url = canonicalUrl(listing.listingUrl),
        vin = extractValidVin(listing),
        sourcePlatformLower = listing.sourcePlatform.lowercase(Locale.ROOT),
        titleKey = normalizeText(listing.title).take(48),
        brand = brandOf(listing),
        model = modelToken(listing),
        year = listing.year,
        mileageKm = listing.mileageKm,
        askingPrice = listing.askingPrice
    )

    private fun isCrossSourceDuplicate(a: DedupKeys, b: DedupKeys): Boolean {
        if (a.brand.isBlank() || a.brand != b.brand) return false
        if (a.model.isBlank() || a.model != b.model) return false
        if (a.year !in 1950..2035 || a.year != b.year) return false
        if (!withinRatio(a.mileageKm.toDouble(), b.mileageKm.toDouble(), 0.02, 1500.0)) return false
        return withinRatio(a.askingPrice, b.askingPrice, 0.02, 250.0)
    }

    private fun matchesExisting(existing: DedupKeys, incoming: DedupKeys): Boolean {
        val sameUrl = incoming.url.isNotBlank() && existing.url.isNotBlank() && incoming.url == existing.url
        val sameVin = incoming.vin.isNotBlank() && incoming.vin == existing.vin
        val sameSourceTitle = existing.sourcePlatformLower == incoming.sourcePlatformLower &&
            incoming.titleKey.length >= 12 && incoming.titleKey == existing.titleKey
        return sameUrl || sameVin || sameSourceTitle || isCrossSourceDuplicate(existing, incoming)
    }

    private fun sourceTitleIndexKey(keys: DedupKeys): String =
        if (keys.titleKey.length >= 12) "${keys.sourcePlatformLower}|${keys.titleKey}" else ""

    private fun crossDuplicateIndexKey(keys: DedupKeys): String =
        if (keys.brand.isNotBlank() && keys.model.isNotBlank() && keys.year in 1950..2035) {
            "${keys.brand}|${keys.model}|${keys.year}"
        } else ""

    private fun merge(primary: LiveWebListing, duplicate: LiveWebListing): LiveWebListing {
        val primaryUrl = canonicalUrl(primary.listingUrl)
        val allSources = buildList {
            add(primary.provenance())
            addAll(primary.alternativeSources)
            add(duplicate.provenance())
            addAll(duplicate.alternativeSources)
        }.filter { it.sourcePlatform.isNotBlank() || it.listingUrl.isNotBlank() }
            .distinctBy { "${it.sourceDomain}|${canonicalUrl(it.listingUrl)}|${it.sourcePlatform}" }
        val otherSources = allSources.filterNot {
            it.sourcePlatform == primary.sourcePlatform && canonicalUrl(it.listingUrl) == primaryUrl
        }

        return primary.copy(
            year = if (primary.year in 1950..2035) primary.year else duplicate.year,
            mileageKm = if (primary.mileageKm > 0) primary.mileageKm else duplicate.mileageKm,
            askingPrice = if (primary.askingPrice > 0.0) primary.askingPrice else duplicate.askingPrice,
            fuel = if (primary.fuel.isNotBlank() && primary.fuel != "À vérifier") primary.fuel else duplicate.fuel,
            gearbox = if (primary.gearbox.isNotBlank() && primary.gearbox != "À vérifier") primary.gearbox else duplicate.gearbox,
            powerHp = if (primary.powerHp > 0) primary.powerHp else duplicate.powerHp,
            imageUrl = primary.imageUrl.ifBlank { duplicate.imageUrl },
            sellerPhone = primary.sellerPhone.ifBlank { duplicate.sellerPhone },
            sellerName = primary.sellerName.ifBlank { duplicate.sellerName },
            location = primary.location.ifBlank { duplicate.location },
            summary = primary.summary.ifBlank { duplicate.summary },
            sellerType = if (primary.sellerType != "UNKNOWN") primary.sellerType else duplicate.sellerType,
            retrievedAtMs = maxOf(primary.retrievedAtMs, duplicate.retrievedAtMs),
            publishedAtMs = maxOf(primary.publishedAtMs, duplicate.publishedAtMs),
            extractionMethod = primary.extractionMethod,
            confidenceScore = maxOf(primary.confidenceScore, duplicate.confidenceScore),
            alternativeSources = otherSources,
            isFreshDrop = primary.isFreshDrop || duplicate.isFreshDrop,
            isPossiblyExpired = false
        )
    }

    fun deduplicate(
        listings: List<LiveWebListing>,
        preserveOrder: Boolean = true
    ): DedupOutcome {
        fun addToIndex(index: MutableMap<String, MutableList<Int>>, key: String, position: Int) {
            if (key.isBlank()) return
            index.getOrPut(key) { mutableListOf() } += position
        }

        fun removeFromIndex(index: MutableMap<String, MutableList<Int>>, key: String, position: Int) {
            if (key.isBlank()) return
            index[key]?.let { positions ->
                positions.remove(position)
                if (positions.isEmpty()) index.remove(key)
            }
        }

        val merged = mutableListOf<LiveWebListing>()
        val keyByIdx = mutableListOf<DedupKeys>()
        val urlIndex = mutableMapOf<String, MutableList<Int>>()
        val vinIndex = mutableMapOf<String, MutableList<Int>>()
        val titleIndex = mutableMapOf<String, MutableList<Int>>()
        val crossIndex = mutableMapOf<String, MutableList<Int>>()
        var mergedCount = 0

        fun addIndexes(position: Int, keys: DedupKeys) {
            addToIndex(urlIndex, keys.url, position)
            addToIndex(vinIndex, keys.vin, position)
            addToIndex(titleIndex, sourceTitleIndexKey(keys), position)
            addToIndex(crossIndex, crossDuplicateIndexKey(keys), position)
        }

        fun removeIndexes(position: Int, keys: DedupKeys) {
            removeFromIndex(urlIndex, keys.url, position)
            removeFromIndex(vinIndex, keys.vin, position)
            removeFromIndex(titleIndex, sourceTitleIndexKey(keys), position)
            removeFromIndex(crossIndex, crossDuplicateIndexKey(keys), position)
        }

        listings.forEach { incoming ->
            val incomingKeys = keysOf(incoming)
            // Precomputed indexes replace the old O(n^2) scan (and its repeated regex work):
            // every entry that can match is in at least one of the four buckets.
            val candidates = sortedSetOf<Int>()
            if (incomingKeys.url.isNotBlank()) urlIndex[incomingKeys.url]?.let { candidates.addAll(it) }
            if (incomingKeys.vin.isNotBlank()) vinIndex[incomingKeys.vin]?.let { candidates.addAll(it) }
            titleIndex[sourceTitleIndexKey(incomingKeys)]?.let { candidates.addAll(it) }
            crossIndex[crossDuplicateIndexKey(incomingKeys)]?.let { candidates.addAll(it) }

            val matchIndex = candidates.firstOrNull { idx -> matchesExisting(keyByIdx[idx], incomingKeys) } ?: -1

            if (matchIndex < 0) {
                val position = merged.size
                merged += incoming
                keyByIdx += incomingKeys
                addIndexes(position, incomingKeys)
            } else {
                mergedCount++
                val existing = merged[matchIndex]
                val (primary, secondary) = if (incoming.confidenceScore > existing.confidenceScore) {
                    incoming to existing
                } else {
                    existing to incoming
                }
                val mergedListing = merge(primary, secondary)
                merged[matchIndex] = mergedListing
                val oldKeys = keyByIdx[matchIndex]
                val newKeys = keysOf(mergedListing)
                if (oldKeys != newKeys) {
                    removeIndexes(matchIndex, oldKeys)
                    keyByIdx[matchIndex] = newKeys
                    addIndexes(matchIndex, newKeys)
                }
            }
        }

        return DedupOutcome(
            listings = if (preserveOrder) merged else merged.sortedByDescending { it.confidenceScore },
            mergedCount = mergedCount
        )
    }
}

/** Freshness helpers: we only display what we know (retrieval time, publication time). */
object ListingFreshness {

    fun freshnessLabel(listing: LiveWebListing, nowMs: Long = System.currentTimeMillis()): String {
        val reference = if (listing.publishedAtMs > 0L) listing.publishedAtMs else listing.retrievedAtMs
        if (reference <= 0L) return "Date de récupération inconnue"
        val diffMs = (nowMs - reference).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val prefix = if (listing.publishedAtMs > 0L) "Publiée" else "Récupérée"
        return when {
            minutes < 1 -> "$prefix à l'instant"
            minutes < 60 -> "$prefix il y a $minutes min"
            minutes < 24 * 60 -> "$prefix il y a ${minutes / 60} h"
            else -> "$prefix il y a ${minutes / (24 * 60)} j"
        }
    }

    fun isRecentlyPublished(listing: LiveWebListing, nowMs: Long, thresholdHours: Long = 24L): Boolean {
        val reference = listing.publishedAtMs
        if (reference <= 0L) return false
        return nowMs - reference in 0..(thresholdHours * 3_600_000L)
    }

    /**
     * Reconciles the previous result set with a new scan of the same query.
     * A listing that disappeared is kept but flagged [LiveWebListing.isPossiblyExpired]
     * ("absente du dernier scan"), never silently presented as still available.
     * An empty incoming scan never expires everything (source outage safety).
     */
    fun reconcileWithPreviousScan(
        previous: List<LiveWebListing>,
        incoming: List<LiveWebListing>,
        maxRetainedExpired: Int = 15
    ): List<LiveWebListing> {
        if (incoming.isEmpty()) return previous
        val incomingKeys = incoming.map { ListingDedupEngine.canonicalUrl(it.listingUrl) }.toSet()
        val retainedExpired = previous.asSequence()
            .filter { ListingDedupEngine.canonicalUrl(it.listingUrl) !in incomingKeys }
            .map { it.copy(isPossiblyExpired = true, isFreshDrop = false) }
            .take(maxRetainedExpired)
            .toList()
        return incoming + retainedExpired
    }
}

/** Structured search criteria parsed from a free-text query and optional budget field. */
data class SourcingCriteria(
    val rawQuery: String = "",
    val brand: String? = null,
    /** Catalogue models named in the query (e.g. "RS3"); every listing must name all of them. */
    val models: List<String> = emptyList(),
    val minYear: Int? = null,
    val maxYear: Int? = null,
    val maxMileageKm: Int? = null,
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val fuel: String? = null,
    val gearbox: String? = null,
    val sellerType: String? = null,
    val includeCommercial: Boolean = true
) {
    val hasStructuredFilters: Boolean
        get() = brand != null || models.isNotEmpty() || minYear != null || maxYear != null || maxMileageKm != null ||
            minPrice != null || maxPrice != null || fuel != null || gearbox != null || sellerType != null
}

object SourcingCriteriaParser {

    private val brands = listOf(
        "land rover", "alfa romeo", "mercedes-benz", "volkswagen", "citroen", "citroën",
        "peugeot", "renault", "dacia", "porsche", "toyota", "hyundai", "nissan", "mazda",
        "skoda", "škoda", "volvo", "cupra", "opel", "ford", "audi", "seat", "mini", "fiat",
        "tesla", "jeep", "kia", "bmw", "vw"
    )

    private fun parseAmount(raw: String): Double? {
        val cleaned = raw.lowercase(Locale.ROOT)
            .replace(Regex("[\\s.,']"), "")
            .replace("k", "000")
        return cleaned.toDoubleOrNull()
    }

    fun parse(query: String, maxBudget: String = "", includeCommercial: Boolean = true): SourcingCriteria {
        val lower = query.lowercase(Locale.ROOT)
        val compact = lower.replace('\u00A0', ' ')

        val brand = brands.firstOrNull { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(compact) }
            ?.let { if (it == "vw") "Volkswagen" else it.split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } } }
            ?.let { if (it.equals("Citroen", true)) "Citroën" else it }
            ?: VehicleModelCatalog.findBrand(compact)?.name
        val models = VehicleModelCatalog.findModels(query)

        var minYear: Int? = null
        var maxYear: Int? = null
        Regex("(?:apres|après|depuis|min|>=|à partir de|a partir de)\\s*(19[89]\\d|20[0-2]\\d)").find(compact)?.let {
            minYear = it.groupValues[1].toIntOrNull()
        }
        Regex("(?:avant|max|<=|jusqu'?a|jusqu'?à)\\s*(19[89]\\d|20[0-2]\\d)").find(compact)?.let {
            maxYear = it.groupValues[1].toIntOrNull()
        }
        if (minYear == null && maxYear == null) {
            Regex("\\b(19[89]\\d|20[0-2]\\d)\\b").find(compact)?.let { m ->
                val after = compact.substring(m.range.last + 1).trimStart()
                if (!after.startsWith("km") && !after.startsWith("€") && !after.startsWith("eur")) {
                    minYear = m.groupValues[1].toIntOrNull()
                    maxYear = minYear
                }
            }
        }

        val maxMileageKm = Regex("(?:moins de|max|<|<=)\\s*([\\d\\s.,']+)\\s*(?:km|kilometres|kilomètres)").find(compact)
            ?.let { parseAmount(it.groupValues[1])?.toInt() }
            ?.takeIf { it in 500..1_500_000 }

        var minPrice: Double? = null
        var maxPrice: Double? = null
        Regex("(?:moins de|max|<=|budget)\\s*([\\d\\s.,']+)\\s*(?:€|eur|euros?)").find(compact)
            ?.let { parseAmount(it.groupValues[1])?.takeIf { p -> p >= 300.0 } }
            ?.let { maxPrice = it }
        Regex("(?:des|a partir de|à partir de|min|>=)\\s*([\\d\\s.,']+)\\s*(?:€|eur|euros?)").find(compact)
            ?.let { parseAmount(it.groupValues[1])?.takeIf { p -> p >= 300.0 } }
            ?.let { minPrice = it }
        maxBudget.trim().toDoubleOrNull()?.takeIf { it >= 300.0 }?.let { maxPrice = it }

        val fuel = when {
            Regex("\\b(hybride|hybrid|phev)\\b").containsMatchIn(compact) -> "Hybride"
            Regex("\\b(electrique|électrique|electric|ev)\\b").containsMatchIn(compact) -> "Électrique"
            Regex("\\b(diesel|tdi|hdi|dci|cdi)\\b").containsMatchIn(compact) -> "Diesel"
            Regex("\\b(essence|benzin|petrol|tsi|tfsi)\\b").containsMatchIn(compact) -> "Essence"
            else -> null
        }
        val gearbox = when {
            Regex("\\b(automatique|automatik|automaat|dsg|bva)\\b").containsMatchIn(compact) -> "Automatique"
            Regex("\\b(manuelle|manuelle|schaltgetriebe|handgeschakeld|bvm)\\b").containsMatchIn(compact) -> "Manuelle"
            else -> null
        }
        val sellerType = when {
            Regex("\\b(particulier|privat|private)\\b").containsMatchIn(compact) -> "PRIVATE"
            Regex("\\b(professionnel|pro|dealer|garage|concession)\\b").containsMatchIn(compact) -> "DEALER"
            else -> null
        }

        return SourcingCriteria(
            rawQuery = query,
            brand = brand,
            models = models,
            minYear = minYear,
            maxYear = maxYear,
            maxMileageKm = maxMileageKm,
            minPrice = minPrice,
            maxPrice = maxPrice,
            fuel = fuel,
            gearbox = gearbox,
            sellerType = sellerType,
            includeCommercial = includeCommercial
        )
    }

    /**
     * Applies local criteria after the remote fetch.
     * Known values that contradict a criterion are excluded. Unknown values (0 / "À vérifier")
     * are kept because they cannot be confirmed nor contradicted here.
     */
    /**
     * Exact model filter: "RS3" keeps only listings whose title, model or version names an RS3
     * (an "A3" or "S3" is dropped). The description is ignored because sellers often compare
     * their car with another model there.
     */
    fun matchesModels(listing: LiveWebListing, models: List<String>): Boolean {
        if (models.isEmpty()) return true
        val text = "${listing.title} ${listing.model} ${listing.version}"
        return models.all { VehicleModelCatalog.listingMatchesModel(text, it) }
    }

    fun matches(listing: LiveWebListing, criteria: SourcingCriteria): Boolean {
        if (!criteria.includeCommercial && listing.isCommercialOrUtility) return false

        criteria.brand?.let { wanted ->
            val haystack = " ${listing.brand} ${listing.title} ".lowercase(Locale.ROOT)
            val catalogBrand = VehicleModelCatalog.brands.firstOrNull {
                it.name.equals(wanted, ignoreCase = true) || it.aliases.any { a -> a.equals(wanted, ignoreCase = true) }
            }
            val brandMatched = if (catalogBrand != null) {
                val words = VehicleModelCatalog.words(haystack)
                (listOf(catalogBrand.name) + catalogBrand.aliases)
                    .any { VehicleModelCatalog.containsPhrase(words, it) }
            } else {
                haystack.contains(wanted.lowercase(Locale.ROOT))
            }
            if (!brandMatched) return false
        }
        if (!matchesModels(listing, criteria.models)) return false
        criteria.minYear?.let { minY ->
            if (listing.year in 1950..2035 && listing.year < minY) return false
        }
        criteria.maxYear?.let { maxY ->
            if (listing.year in 1950..2035 && listing.year > maxY) return false
        }
        criteria.maxMileageKm?.let { maxKm ->
            if (listing.mileageKm > 0 && listing.mileageKm > maxKm) return false
        }
        criteria.minPrice?.let { minP ->
            if (listing.askingPrice > 0.0 && listing.askingPrice < minP) return false
        }
        criteria.maxPrice?.let { maxP ->
            if (listing.askingPrice > 0.0 && listing.askingPrice > maxP) return false
        }
        criteria.fuel?.let { wantedFuel ->
            val fuel = listing.fuel
            if (fuel.isNotBlank() && fuel != "À vérifier" && !fuel.equals(wantedFuel, ignoreCase = true)) {
                // Hybrid listings also match an electric-only query? No: keep strict on known fuel.
                return false
            }
        }
        criteria.gearbox?.let { wantedGearbox ->
            val gearbox = listing.gearbox
            if (gearbox.isNotBlank() && gearbox != "À vérifier" && !gearbox.equals(wantedGearbox, ignoreCase = true)) {
                return false
            }
        }
        criteria.sellerType?.let { wantedSeller ->
            if (listing.sellerType != "UNKNOWN" && listing.sellerType != wantedSeller) return false
        }
        return true
    }
}
