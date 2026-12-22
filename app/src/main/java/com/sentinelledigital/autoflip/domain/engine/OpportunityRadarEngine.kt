package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.MarketCountry
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlin.math.floor
import kotlin.math.roundToInt

enum class OpportunityGrade(val label: String) {
    EXCELLENTE_OPPORTUNITE("EXCELLENTE OPPORTUNITÉ"),
    OPPORTUNITE_INTERESSANTE("OPPORTUNITÉ INTÉRESSANTE"),
    A_NEGOCIER("À NÉGOCIER"),
    RISQUE_ELEVE("RISQUE ÉLEVÉ"),
    NON_RENTABLE("NON RENTABLE")
}

data class OpportunityAssessment(
    val grade: OpportunityGrade,
    val askingPrice: Double,
    /** Estimated market reference price. Null when no comparable and price is unusable. */
    val estimatedMarketPrice: Double?,
    /** "COMPARABLES" = median of real imported comparables, "HEURISTIQUE" = formula, "AUCUNE" = no data. */
    val marketEstimateBasis: String,
    val comparablesCount: Int,
    /** (market - asking) / market * 100. Positive = asking below market. */
    val differenceVsMarketPercent: Double?,
    /** Estimated net margin after estimated preparation/selling costs (never guaranteed). */
    val potentialNetMargin: Double,
    val potentialRoiPercent: Double,
    val negotiationPotentialPercent: Double,
    val targetBuyPrice: Double,
    val maxRecommendedBuyPrice: Double,
    val risks: List<String>,
    val missingData: List<String>,
    /** Always true: figures are estimates, not realized profit. */
    val isHypothetical: Boolean = true,
    val explanation: String
)

/**
 * Rules-based sourcing radar. Every grade comes from explicit numbers so the
 * same listing always gets the same grade. No AI impression, no guaranteed profit.
 */
object OpportunityRadarEngine {

    fun evaluate(
        askingPrice: Double,
        marketMedianPrice: Double?,
        comparablesCount: Int = 0,
        year: Int = 0,
        mileageKm: Int = 0,
        originCountry: String = "BE",
        riskLevel: RiskLevel = RiskLevel.MODERATE,
        riskScore: Int = 75,
        targetMarginPercent: Double = 15.0,
        estimatedPrepCost: Double? = null,
        missingData: List<String> = emptyList()
    ): OpportunityAssessment {
        val targetRoi = targetMarginPercent.coerceIn(5.0, 50.0)
        val missing = missingData.toMutableList()
        val risks = mutableListOf<String>()

        val safeAsking = askingPrice.coerceAtLeast(0.0)
        if (safeAsking <= 0.0) missing += "Prix demandé"

        val strategy = ProfitabilityEngine.suggestDealStrategy(
            askingPrice = safeAsking,
            targetMarginPercent = targetRoi,
            originCountry = originCountry
        )
        val prepReserve = estimatedPrepCost ?: strategy.estimatedFeesReserve

        val hasComparables = comparablesCount >= 3 && marketMedianPrice != null && marketMedianPrice > 0.0
        val marketPrice: Double? = when {
            hasComparables -> marketMedianPrice
            strategy.targetResaleClient > 0.0 -> strategy.targetResaleClient
            else -> null
        }
        val basis = when {
            hasComparables -> "COMPARABLES"
            marketPrice != null -> "HEURISTIQUE"
            else -> "AUCUNE"
        }
        if (!hasComparables) {
            risks += "Aucun prix du marché vérifié : estimation par formule (reviens avec de vraies annonces similaires)."
        }
        if (safeAsking > 0.0 && safeAsking < 400.0) {
            risks += "Prix anormalement bas : à vérifier avant tout engagement."
        }
        if (year !in 1950..2035) missing += "Année"
        if (mileageKm <= 0) missing += "Kilométrage"
        if (originCountry.uppercase() !in MarketCountry.SUPPORTED_CODES) {
            risks += "Véhicule hors marché local : frais et formalités d'import à confirmer."
        }
        if (riskLevel == RiskLevel.HIGH || riskScore < 50) {
            risks += "Radar anti-arnaque : risque élevé, ne pas engager de paiement sans vérifications."
        }

        val resale = marketPrice ?: 0.0
        // Estimated costs: prep reserve + a conservative selling fee (2 % of resale, min 120 €).
        val estimatedSellingFee = if (resale > 0.0) maxOf(120.0, resale * 0.02) else 0.0
        val totalCost = safeAsking + prepReserve + estimatedSellingFee
        val netMargin = if (resale > 0.0 && safeAsking > 0.0) resale - totalCost else 0.0
        val roi = if (totalCost > 0.0) (netMargin / totalCost) * 100.0 else 0.0

        val differenceVsMarket = if (marketPrice != null && marketPrice > 0.0 && safeAsking > 0.0) {
            ((marketPrice - safeAsking) / marketPrice) * 100.0
        } else null

        // Target profit = target ROI on total cost. Solve buy price P:
        // resale - (P + prep + fee) = targetRoi/100 * (P + prep + fee)
        val targetProfit = if (resale > 0.0) {
            val fixedCosts = prepReserve + estimatedSellingFee
            val rawCeiling = resale / (1.0 + targetRoi / 100.0) - fixedCosts
            if (rawCeiling > 0.0) rawCeiling else 0.0
        } else 0.0

        // Max buy price = price where net margin is still >= 5 % of resale and ROI >= 8 %.
        val maxBuy = if (resale > 0.0) {
            val fixedCosts = prepReserve + estimatedSellingFee
            val minMarginCeiling = resale - fixedCosts - resale * 0.05
            val minRoiCeiling = resale / 1.08 - fixedCosts
            maxOf(0.0, minOf(minMarginCeiling, minRoiCeiling))
        } else 0.0

        val targetBuy = floor(targetProfit / 50.0) * 50.0
        val maxBuyRounded = floor(maxBuy / 50.0) * 50.0
        val negotiationPotential = if (safeAsking > 0.0 && targetBuy > 0.0) {
            (((safeAsking - targetBuy) / safeAsking) * 100.0).coerceIn(0.0, 50.0)
        } else 0.0

        val grade = when {
            safeAsking <= 0.0 || resale <= 0.0 -> OpportunityGrade.A_NEGOCIER
            riskLevel == RiskLevel.HIGH || riskScore < 50 -> OpportunityGrade.RISQUE_ELEVE
            netMargin <= 0.0 || roi < 5.0 -> OpportunityGrade.NON_RENTABLE
            (differenceVsMarket ?: 0.0) >= 15.0 && roi >= targetRoi && hasComparables ->
                OpportunityGrade.EXCELLENTE_OPPORTUNITE
            (differenceVsMarket ?: 0.0) >= 8.0 && roi >= targetRoi ->
                OpportunityGrade.OPPORTUNITE_INTERESSANTE
            targetBuy in 1.0..(safeAsking - 1.0) && maxBuyRounded > 0.0 && netMargin > 0.0 ->
                OpportunityGrade.A_NEGOCIER
            roi >= targetRoi -> OpportunityGrade.OPPORTUNITE_INTERESSANTE
            else -> OpportunityGrade.NON_RENTABLE
        }

        val explanation = buildString {
            when (grade) {
                OpportunityGrade.EXCELLENTE_OPPORTUNITE ->
                    append("Prix demandé nettement sous la référence marché avec ROI estimé ≥ objectif. ")
                OpportunityGrade.OPPORTUNITE_INTERESSANTE ->
                    append("Écart favorable par rapport à la référence marché et ROI estimé ≥ objectif. ")
                OpportunityGrade.A_NEGOCIER ->
                    append("Marge insuffisante au prix demandé : cibler le prix d'achat conseillé. ")
                OpportunityGrade.RISQUE_ELEVE ->
                    append("Risque anti-arnaque élevé : vérifications obligatoires avant toute offre. ")
                OpportunityGrade.NON_RENTABLE ->
                    append("Aucune marge estimée au prix demandé avec les hypothèses actuelles. ")
            }
            if (marketPrice != null) {
                append("Référence marché ${ProfitabilityEngine.formatEuroInt(marketPrice)} € (${if (hasComparables) "médiane de $comparablesCount comparables" else "formule indicative"}). ")
            }
            append("Marge nette estimée ${ProfitabilityEngine.formatEuroInt(netMargin)} €, ROI estimé ${roi.roundToInt()} %. ")
            append("Estimation hypothétique, pas un bénéfice garanti.")
        }

        return OpportunityAssessment(
            grade = grade,
            askingPrice = safeAsking,
            estimatedMarketPrice = marketPrice,
            marketEstimateBasis = basis,
            comparablesCount = if (hasComparables) comparablesCount else 0,
            differenceVsMarketPercent = differenceVsMarket,
            potentialNetMargin = netMargin,
            potentialRoiPercent = roi,
            negotiationPotentialPercent = negotiationPotential,
            targetBuyPrice = targetBuy,
            maxRecommendedBuyPrice = maxBuyRounded,
            risks = risks.distinct(),
            missingData = missing.distinct(),
            isHypothetical = true,
            explanation = explanation
        )
    }

    /** Evaluation for a live listing, using close same-scan comparables when available. */
    fun evaluateListing(
        listing: LiveWebListing,
        targetMarginPercent: Double = 15.0
    ): OpportunityAssessment {
        val missing = buildList {
            if (listing.year !in 1950..2035) add("Année")
            if (listing.mileageKm <= 0) add("Kilométrage")
            if (listing.askingPrice <= 0.0) add("Prix demandé")
            add("VIN (17 caractères)")
        }
        val risks = buildList {
            if (listing.isPossiblyExpired) add("Annonce absente du dernier scan : vérifier qu'elle est toujours en ligne.")
            if (listing.extractionMethod in listOf("SEARCH_RSS", "SEARCH_SNIPPET", "DUCKDUCKGO", "AI_SEARCH")) {
                add("Données extraites d'un extrait de recherche : à confirmer sur l'annonce d'origine.")
            }
        }
        val base = evaluate(
            askingPrice = listing.askingPrice,
            marketMedianPrice = listing.marketMedianPrice,
            comparablesCount = listing.comparableCount,
            year = listing.year,
            mileageKm = listing.mileageKm,
            originCountry = listing.originCountry,
            riskLevel = when (listing.scamRiskLevel.uppercase()) {
                "HIGH" -> RiskLevel.HIGH
                "LOW" -> RiskLevel.LOW
                else -> RiskLevel.MODERATE
            },
            // scamScore is already a safety score (100 = no visible signal), the same scale
            // as the riskScore parameter of evaluate(). Do not invert it.
            riskScore = listing.scamScore.coerceIn(0, 100),
            targetMarginPercent = targetMarginPercent,
            // Import costs (transport, inspection, registration) are added to the usual reserve.
            estimatedPrepCost = listing.importCostEstimate.takeIf { it > 0.0 }?.let { importCost ->
                ProfitabilityEngine.suggestDealStrategy(
                    askingPrice = listing.askingPrice,
                    targetMarginPercent = targetMarginPercent,
                    originCountry = listing.originCountry
                ).estimatedFeesReserve + importCost
            },
            missingData = missing
        )
        val crossBorder = listing.marketTargetCountry.isNotBlank() &&
            !listing.originCountry.equals(listing.marketTargetCountry, ignoreCase = true)
        val crossBorderRisks = when {
            !crossBorder -> emptyList()
            listing.importCostEstimate > 0.0 -> listOf("Frais d'import vers ${listing.marketTargetCountry} estimés à ~${ProfitabilityEngine.formatEuroInt(listing.importCostEstimate)} € (inclus) : à confirmer par un devis")
            else -> listOf("Transport, immatriculation et fiscalité vers ${listing.marketTargetCountry} à chiffrer")
        }
        val allRisks = (base.risks + risks + crossBorderRisks).distinct()
        if (base.marketEstimateBasis == "COMPARABLES") return base.copy(risks = allRisks)
        // Without real similar adverts the "resale" would be computed from the asking price
        // itself, so every car would look profitable. Keep only an opening offer (usual
        // seller discount) and show no resale, margin or ceiling.
        val openingOffer = ProfitabilityEngine.suggestDealStrategy(
            askingPrice = listing.askingPrice,
            targetMarginPercent = targetMarginPercent,
            originCountry = listing.originCountry
        ).recommendedNegotiatedBuy
        return base.copy(
            grade = if (base.grade == OpportunityGrade.RISQUE_ELEVE) base.grade else OpportunityGrade.A_NEGOCIER,
            estimatedMarketPrice = null,
            marketEstimateBasis = "AUCUNE",
            differenceVsMarketPercent = null,
            potentialNetMargin = 0.0,
            potentialRoiPercent = 0.0,
            targetBuyPrice = openingOffer,
            maxRecommendedBuyPrice = 0.0,
            negotiationPotentialPercent = if (listing.askingPrice > 0.0 && openingOffer > 0.0) {
                ((listing.askingPrice - openingOffer) / listing.askingPrice * 100.0).coerceIn(0.0, 50.0)
            } else 0.0,
            risks = allRisks,
            explanation = "Pas assez d'annonces similaires pour estimer la revente : seule une offre de départ " +
                "(remise habituelle) est proposée. Estimation hypothétique, pas un bénéfice garanti."
        )
    }

    /** Evaluation for a saved vehicle with its imported comparables for one market. */
    fun evaluateVehicle(
        vehicle: Vehicle,
        comparables: List<MarketComparable>,
        targetMarginPercent: Double = 15.0
    ): OpportunityAssessment {
        val market = vehicle.originEnum.code.takeIf { it in MarketCountry.SUPPORTED_CODES } ?: "BE"
        val relevant = comparables.filter {
            it.vehicleId == vehicle.id && it.market.equals(market, ignoreCase = true) && it.price > 0.0
        }
        val sorted = relevant.map { it.price }.sorted()
        val median = if (sorted.isEmpty()) null else if (sorted.size % 2 == 1) sorted[sorted.size / 2]
        else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        val effectiveAsking = when {
            vehicle.finalPurchasePrice != null && vehicle.finalPurchasePrice > 0.0 -> vehicle.finalPurchasePrice
            vehicle.negotiatedPrice > 0.0 -> vehicle.negotiatedPrice
            else -> vehicle.askingPrice
        }
        val missing = buildList {
            if (vehicle.mileageKm <= 0) add("Kilométrage")
            if (vehicle.vin.isBlank()) add("VIN (17 caractères)")
            add("Norme Euro")
        }
        return evaluate(
            askingPrice = effectiveAsking,
            marketMedianPrice = median,
            comparablesCount = sorted.size,
            year = vehicle.year,
            mileageKm = vehicle.mileageKm,
            originCountry = vehicle.originCountry,
            riskLevel = vehicle.riskLevelEnum,
            riskScore = vehicle.riskScore,
            targetMarginPercent = targetMarginPercent,
            missingData = missing
        )
    }
}
