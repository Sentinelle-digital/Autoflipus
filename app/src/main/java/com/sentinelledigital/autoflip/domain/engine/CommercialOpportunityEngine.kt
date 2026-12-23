package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveMarketComparable
import java.util.Locale
import kotlin.math.roundToInt

/** Explainable commercial score. It deliberately requires real, close peers for a market badge. */
object CommercialOpportunityEngine {
    data class Weights(
        val marketGap: Int = 25,
        val dataQuality: Int = 20,
        val vehicleCompleteness: Int = 15,
        val freshness: Int = 10,
        val sourceBreadth: Int = 10,
        val lowScamRisk: Int = 20
    ) {
        val total: Int get() = marketGap + dataQuality + vehicleCompleteness + freshness + sourceBreadth + lowScamRisk
    }

    val defaultWeights = Weights()

    private data class PeerKeys(
        val listing: LiveWebListing,
        val id: String,
        val brand: String,
        val model: String,
        val countryLower: String,
        val year: Int,
        val mileageKm: Int,
        val askingPrice: Double,
        val fuel: String,
        val gearbox: String,
        val version: String,
        val rawFuel: String,
        val rawGearbox: String,
        val rawVersion: String,
        val powerHp: Int
    )

    /** "Mercedes" and "Mercedes-Benz", "VW" and "Volkswagen" are the same brand. */
    private fun brandKey(listing: LiveWebListing): String =
        VehicleModelCatalog.findBrand("${listing.brand} ${listing.title}")?.name?.let(::norm) ?: norm(listing.brand)

    /**
     * Catalogue model named in the advert ("RS3" for "RS3 Sportback 2.5 TFSI"), so sellers who
     * write the model differently still count as peers. Falls back to the raw model field.
     */
    private fun modelKey(listing: LiveWebListing): String {
        val brand = VehicleModelCatalog.findBrand("${listing.brand} ${listing.title}")
        val found = brand?.let { VehicleModelCatalog.findModels("${listing.model} ${listing.title}", it) }.orEmpty()
        return found.firstOrNull()?.let { VehicleModelCatalog.compact(it) } ?: norm(listing.model.ifBlank { listing.title })
    }

    /** "Audi RS3"-style search term for the car in [listing], or null when the model is not in the catalogue. */
    fun referenceSearchTerm(listing: LiveWebListing): String? {
        val brand = VehicleModelCatalog.findBrand("${listing.brand} ${listing.title}") ?: return null
        val model = VehicleModelCatalog.findModels("${listing.model} ${listing.title}", brand).firstOrNull() ?: return null
        return "${brand.name} $model"
    }

    private fun peerKeys(listing: LiveWebListing): PeerKeys = PeerKeys(
        listing = listing,
        id = listing.id,
        brand = brandKey(listing),
        model = modelKey(listing),
        countryLower = listing.originCountry.lowercase(Locale.ROOT),
        year = listing.year,
        mileageKm = listing.mileageKm,
        askingPrice = listing.askingPrice,
        fuel = norm(listing.fuel),
        gearbox = norm(listing.gearbox),
        version = norm(listing.version),
        rawFuel = listing.fuel,
        rawGearbox = listing.gearbox,
        rawVersion = listing.version,
        powerHp = listing.powerHp
    )

    /** Build same-model peers from the fetched results; duplicate adverts are collapsed before this call. */
    /**
     * [referencePeers] are extra adverts fetched only to price the market (e.g. the same model
     * searched in the resale country); they are used as peers but never returned.
     */
    fun annotateAll(
        listings: List<LiveWebListing>,
        nowMs: Long = System.currentTimeMillis(),
        targetMarket: String = "BE",
        referencePeers: List<LiveWebListing> = emptyList(),
        region: BelgianRegion = BelgianRegion.WALLONIE_BRUXELLES
    ): List<LiveWebListing> {
        val uniquePool = ListingDedupEngine.deduplicate(listings + referencePeers).listings
        // Bucket by (brand, model) once: comparing every listing with the whole pool was O(n^2)
        // with regex normalisation on every pair.
        val buckets = uniquePool.map { peerKeys(it) }.groupBy { it.brand to it.model }
        val marketLower = targetMarket.lowercase(Locale.ROOT)
        return listings.map { listing ->
            val target = peerKeys(listing)
            val peers = if (target.askingPrice <= 0 || target.brand.isBlank() || target.model.isBlank()) {
                emptyList()
            } else {
                buckets[target.brand to target.model].orEmpty().mapNotNull { candidate ->
                    if (candidate.id != target.id && candidate.countryLower == marketLower && isComparable(target, candidate)) {
                        candidate.listing
                    } else {
                        null
                    }
                }
            }
            val median = if (peers.size >= 3) median(peers.map { it.askingPrice }) else null
            assess(listing, median, peers.size, nowMs, comparableListings = peers, targetMarket = targetMarket, region = region)
        }
    }

    fun assess(
        listing: LiveWebListing,
        marketMedian: Double? = null,
        comparableCount: Int = 0,
        nowMs: Long = System.currentTimeMillis(),
        weights: Weights = defaultWeights,
        comparableListings: List<LiveWebListing> = emptyList(),
        targetMarket: String = "BE",
        region: BelgianRegion = BelgianRegion.WALLONIE_BRUXELLES
    ): LiveWebListing {
        require(weights.total > 0)
        val comparableMarket = marketMedian?.takeIf { it > 0 && comparableCount >= 3 }
        val gap = if (listing.askingPrice > 0 && comparableMarket != null) {
            (comparableMarket - listing.askingPrice) / comparableMarket * 100.0
        } else null
        val crossBorder = !listing.originCountry.equals(targetMarket, ignoreCase = true)
        val importCost = if (crossBorder && listing.askingPrice > 0) {
            ImportCostEstimator.estimate(
                originCountry = listing.originCountry, targetCountry = targetMarket,
                askingPrice = listing.askingPrice, year = listing.year,
                mileageKm = listing.mileageKm, powerHp = listing.powerHp, region = region
            ).total
        } else 0.0
        // The market score uses the landed price (asking price + import), not the sticker price.
        val landedGap = if (gap != null && comparableMarket != null) {
            (comparableMarket - listing.askingPrice - importCost) / comparableMarket * 100.0
        } else null
        val marketPart = when {
            landedGap == null -> 0
            landedGap >= 20 -> weights.marketGap
            landedGap >= 12 -> (weights.marketGap * .8).roundToInt()
            landedGap >= 5 -> (weights.marketGap * .6).roundToInt()
            landedGap >= 0 -> (weights.marketGap * .4).roundToInt()
            else -> (weights.marketGap * .15).roundToInt()
        }
        val qualityPart = (weights.dataQuality * (listing.confidenceScore.coerceIn(0, 100) / 100.0)).roundToInt()
        val completeness = listOf(
            listing.brand.isNotBlank() && listing.model.isNotBlank(), listing.year in 1950..2035,
            listing.mileageKm > 0, listing.fuel.isNotBlank() && !listing.fuel.contains("vérifier", true),
            listing.gearbox.isNotBlank() && !listing.gearbox.contains("vérifier", true)
        ).count { it }
        val completenessPart = (weights.vehicleCompleteness * completeness / 5.0).roundToInt()
        val timestamp = if (listing.publishedAtMs > 0) listing.publishedAtMs else listing.retrievedAtMs
        val ageHours = if (timestamp > 0) ((nowMs - timestamp).coerceAtLeast(0) / 3_600_000.0) else Double.POSITIVE_INFINITY
        val freshPart = when { ageHours <= 24 -> weights.freshness; ageHours <= 72 -> (weights.freshness * .7).roundToInt(); ageHours <= 168 -> (weights.freshness * .4).roundToInt(); else -> 0 }
        val sourcePart = (weights.sourceBreadth * (listing.sourceCount.coerceAtMost(3) / 3.0)).roundToInt()
        val riskPart = (weights.lowScamRisk * listing.scamScore.coerceIn(0, 100) / 100.0).roundToInt()
        val raw = marketPart + qualityPart + completenessPart + freshPart + sourcePart + riskPart
        // Missing market evidence caps the score: an attractive heuristic is not a verified deal.
        // There is no completed-sale/stock-turnover feed, so demand and resale ease are unknown.
        // Cross-border costs are likewise unknown unless the vehicle is sourced in the target market.
        val evidenceCap = when {
            comparableMarket == null -> 64
            crossBorder -> 74
            else -> 79
        }
        val score = minOf(raw, evidenceCap).coerceIn(0, 100)
        val reasons = buildList {
            if (gap != null) add("Prix ${gap.roundToInt()} % sous le prix courant de $comparableCount annonces similaires")
            else add("Trop peu d'annonces similaires pour comparer le prix")
            if (listing.scamRiskLevel == "HIGH") add("Alerte arnaque : vérifie bien avant de contacter ou payer")
            else if (listing.scamRiskLevel == "MODERATE") add("Quelques points à vérifier avant de payer")
            if (listing.year !in 1950..2035) add("Année manquante")
            if (listing.mileageKm <= 0) add("Kilométrage manquant")
            add("Pas de données de ventes réelles : la revente reste une estimation")
            if (crossBorder && importCost > 0) {
                add("Frais d'import vers ${targetMarket.uppercase(Locale.ROOT)} estimés ~${ProfitabilityEngine.formatEuroInt(importCost)} € (comptés dans le score)")
                if (landedGap != null) add("Après import : ${landedGap.roundToInt()} % sous le prix courant")
            }
        }
        val breakdown = listOf(
            "Prix/marché $marketPart/${weights.marketGap}",
            "Qualité des données $qualityPart/${weights.dataQuality}",
            "Informations véhicule $completenessPart/${weights.vehicleCompleteness}",
            "Fraîcheur $freshPart/${weights.freshness}",
            "Sources $sourcePart/${weights.sourceBreadth}",
            "Absence de signaux anti-arnaque $riskPart/${weights.lowScamRisk}",
            "Demande/vitesse de revente non notées"
        ) + if (crossBorder) listOf("Import vers ${targetMarket.uppercase(Locale.ROOT)} estimé, pas devisé : plafond appliqué") else emptyList()
        val label = when {
            listing.scamRiskLevel == "HIGH" -> "À vérifier — risque élevé"
            score >= 80 -> "Excellente opportunité"
            score >= 65 -> "Intéressante"
            score >= 45 -> "À analyser"
            else -> "Peu intéressante"
        }
        return listing.copy(commercialScore = score, commercialLabel = label, commercialReasons = reasons,
            commercialBreakdown = breakdown,
            marketMedianPrice = comparableMarket, comparableCount = if (comparableMarket != null) comparableCount else 0,
            belowMarketPercent = gap,
            importCostEstimate = importCost,
            marketTargetRegion = if (targetMarket.equals("BE", ignoreCase = true)) region.name else "",
            marketTargetCountry = targetMarket.uppercase(Locale.ROOT),
            marketComparables = if (comparableMarket != null) comparableListings.take(12).map {
                LiveMarketComparable(it.title, it.askingPrice, it.year, it.mileageKm, it.fuel,
                    it.originCountry, it.sourcePlatform, it.listingUrl, it.retrievedAtMs)
            } else emptyList())
    }

    private fun isComparable(target: PeerKeys, candidate: PeerKeys): Boolean {
        if (target.askingPrice <= 0 || candidate.askingPrice <= 0) return false
        if (target.brand.isBlank() || target.brand != candidate.brand) return false
        if (target.model.isBlank() || candidate.model.isBlank() || target.model != candidate.model) return false
        if (target.year !in 1950..2035 || candidate.year !in 1950..2035 || kotlin.math.abs(target.year - candidate.year) > 2) return false
        if (target.mileageKm > 0 && candidate.mileageKm > 0 && kotlin.math.abs(target.mileageKm - candidate.mileageKm) > maxOf(40_000.0, target.mileageKm * .35)) return false
        if (target.rawFuel.isNotBlank() && candidate.rawFuel.isNotBlank() && target.fuel != candidate.fuel) return false
        if (target.rawGearbox.isNotBlank() && candidate.rawGearbox.isNotBlank() && target.gearbox != candidate.gearbox) return false
        // Version strings are written in many ways; engine power is the reliable difference
        // (a 150 ch and a 300 ch of the same model are not the same market).
        if (target.powerHp > 0 && candidate.powerHp > 0 &&
            kotlin.math.abs(target.powerHp - candidate.powerHp) > maxOf(20.0, target.powerHp * 0.2)
        ) return false
        return true
    }

    private fun norm(value: String) = value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    private fun median(values: List<Double>): Double { val s = values.sorted(); val m = s.size / 2; return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2.0 }

}
