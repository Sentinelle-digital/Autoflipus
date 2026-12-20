package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlin.math.roundToInt

data class ScenarioResult(
    val name: String,
    val resalePrice: Double,
    val totalCost: Double,
    val sellingFees: Double,
    val netMargin: Double,
    val roiPercent: Double
)

data class ProfitabilityReport(
    val purchasePrice: Double,
    val totalFeesAndRepairs: Double,
    val totalCost: Double,
    val sellingFees: Double,
    val prudent: ScenarioResult,
    val realistic: ScenarioResult,
    val ambitious: ScenarioResult
)

data class MarketIntelligenceReport(
    val marketCode: String,
    val comparablesCount: Int,
    val lowPrice: Double,
    val medianPrice: Double,
    val highPrice: Double,
    val prudentResale: Double,
    val advisedResale: Double,
    val ambitiousResale: Double,
    val provenanceSummary: String,
    val latestDate: String,
    val isIndicativeOnly: Boolean,
    val commentary: String
)

data class DealStrategy(
    val askingPrice: Double,
    val recommendedNegotiatedBuy: Double,
    val maxBuyCeiling: Double,
    val estimatedFeesReserve: Double,
    val targetResaleClient: Double,
    val estimatedCommissionEur: Double,
    val estimatedRoiPercent: Double,
    val sellerDiscountPercent: Int
)

/**
 * Calculs de marge nette, scénarios de revente prudent/réaliste/ambitieux et stratégie d'offre.
 * Les montants restent indicatifs et dépendent des hypothèses saisies par l'utilisateur.
 */
object ProfitabilityEngine {

    fun calculate(
        vehicle: Vehicle,
        extraExpenses: List<Expense> = emptyList()
    ): ProfitabilityReport {
        val basePurchase = when {
            vehicle.finalPurchasePrice != null && vehicle.finalPurchasePrice > 0.0 -> vehicle.finalPurchasePrice
            vehicle.negotiatedPrice > 0.0 -> vehicle.negotiatedPrice
            else -> vehicle.askingPrice
        }

        val loggedExpensesSum = extraExpenses.sumOf { it.amount.coerceAtLeast(0.0) }
        val feesAndRepairs = (
            vehicle.travelCost +
                vehicle.transportCost +
                vehicle.registrationCost +
                vehicle.inspectionCost +
                vehicle.carPassCost +
                vehicle.repairCost +
                vehicle.cleaningCost +
                vehicle.adminCost +
                vehicle.otherCost +
                loggedExpensesSum
            ).coerceAtLeast(0.0)

        val totalCost = basePurchase + feesAndRepairs
        val sellingFees = vehicle.sellingFees.coerceAtLeast(0.0)

        val fallbackRealistic = if (vehicle.resaleRealistic > 0.0) {
            vehicle.resaleRealistic
        } else if (vehicle.askingPrice > 0.0) {
            suggestDealStrategy(
                askingPrice = vehicle.askingPrice,
                originCountry = vehicle.originCountry
            ).targetResaleClient
        } else {
            totalCost
        }

        val prudentPrice = if (vehicle.resalePrudent > 0.0) {
            vehicle.resalePrudent
        } else if (fallbackRealistic > 0.0) {
            roundPsychologicalRetailPrice(fallbackRealistic * 0.94)
        } else {
            0.0
        }

        val ambitiousPrice = if (vehicle.resaleAmbitious > 0.0) {
            vehicle.resaleAmbitious
        } else if (fallbackRealistic > 0.0) {
            roundPsychologicalRetailPrice(fallbackRealistic * 1.06)
        } else {
            0.0
        }

        return ProfitabilityReport(
            purchasePrice = basePurchase,
            totalFeesAndRepairs = feesAndRepairs,
            totalCost = totalCost,
            sellingFees = sellingFees,
            prudent = buildScenario("Prudent", prudentPrice, totalCost, sellingFees),
            realistic = buildScenario("Réaliste", fallbackRealistic, totalCost, sellingFees),
            ambitious = buildScenario("Ambitieux", ambitiousPrice, totalCost, sellingFees)
        )
    }

    private fun buildScenario(
        name: String,
        resalePrice: Double,
        totalCost: Double,
        sellingFees: Double
    ): ScenarioResult {
        val netMargin = resalePrice - totalCost - sellingFees
        val roiPercent = if (totalCost > 0.0) (netMargin / totalCost) * 100.0 else 0.0
        return ScenarioResult(
            name = name,
            resalePrice = resalePrice,
            totalCost = totalCost,
            sellingFees = sellingFees,
            netMargin = netMargin,
            roiPercent = roiPercent
        )
    }

    /**
     * Rounds a target resale figure to an organic European dealership retail ending
     * (e.g. ...490 or ...900) so the final client price looks natural rather than marked up.
     */
    fun roundPsychologicalRetailPrice(rawPrice: Double): Double {
        if (rawPrice <= 0.0) return 0.0
        if (rawPrice < 3_000.0) {
            val step = (rawPrice / 100.0).roundToInt().coerceAtLeast(6)
            return ((step * 100) - 10).toDouble().coerceAtLeast(500.0)
        }
        val step500 = (rawPrice / 500.0).roundToInt().coerceAtLeast(6)
        val base = step500 * 500.0
        return if (step500 % 2 == 0) {
            (base - 100.0).coerceAtLeast(1_000.0)
        } else {
            (base - 10.0).coerceAtLeast(1_000.0)
        }
    }

    fun estimateDefaultPrepReserve(askingPrice: Double, originCountry: String = "BE"): Double {
        if (askingPrice <= 0.0) return 0.0
        val baseReserve = when {
            askingPrice < 5_000.0 -> 350.0
            askingPrice < 12_000.0 -> 500.0
            askingPrice <= 25_000.0 -> 650.0
            else -> 850.0
        }
        val crossBorderExtra = if (originCountry.uppercase() in listOf("DE", "NL")) 150.0 else 0.0
        return baseReserve + crossBorderExtra
    }

    fun computeMaxNegotiationForTarget(
        targetResaleClient: Double,
        totalFeesAndSelling: Double,
        desiredCommissionEur: Double
    ): Double {
        if (targetResaleClient <= 0.0) return 0.0
        val rawCeiling = (targetResaleClient - totalFeesAndSelling.coerceAtLeast(0.0) - desiredCommissionEur.coerceAtLeast(0.0))
            .coerceAtLeast(0.0)
        return kotlin.math.floor(rawCeiling / 50.0) * 50.0
    }

    fun suggestDealStrategy(
        askingPrice: Double,
        targetMarginPercent: Double = 15.0,
        desiredCommissionEur: Double? = null,
        knownFeesEur: Double? = null,
        originCountry: String = "BE"
    ): DealStrategy {
        if (askingPrice <= 0.0) {
            return DealStrategy(
                askingPrice = 0.0,
                recommendedNegotiatedBuy = 0.0,
                maxBuyCeiling = 0.0,
                estimatedFeesReserve = 0.0,
                targetResaleClient = 0.0,
                estimatedCommissionEur = 0.0,
                estimatedRoiPercent = 0.0,
                sellerDiscountPercent = 0
            )
        }

        val discountFactor = when {
            askingPrice < 5_000.0 -> 0.92
            askingPrice <= 15_000.0 -> 0.93
            else -> 0.94
        }
        val recommendedBuy = (((askingPrice * discountFactor) / 50.0).roundToInt() * 50.0)
            .coerceAtLeast(300.0)
            .coerceAtMost(askingPrice)

        val feesReserve = (knownFeesEur ?: estimateDefaultPrepReserve(askingPrice, originCountry))
            .coerceAtLeast(0.0)

        val desiredNet = desiredCommissionEur?.coerceAtLeast(0.0)
            ?: ((recommendedBuy + feesReserve) * (targetMarginPercent.coerceIn(5.0, 50.0) / 100.0))
                .coerceAtLeast(800.0)

        val rawResale = recommendedBuy + feesReserve + desiredNet
        var targetResale = roundPsychologicalRetailPrice(rawResale)
        if (targetResale < rawResale - 150.0) {
            targetResale = roundPsychologicalRetailPrice(rawResale + 450.0)
        }

        val maxBuyCeiling = computeMaxNegotiationForTarget(
            targetResaleClient = targetResale,
            totalFeesAndSelling = feesReserve,
            desiredCommissionEur = desiredNet
        ).coerceAtMost(askingPrice)

        val netCommission = targetResale - recommendedBuy - feesReserve
        val totalInvested = recommendedBuy + feesReserve
        val roi = if (totalInvested > 0.0) (netCommission / totalInvested) * 100.0 else 0.0
        val sellerDiscountPct = (((askingPrice - recommendedBuy) / askingPrice) * 100.0)
            .roundToInt()
            .coerceAtLeast(0)

        return DealStrategy(
            askingPrice = askingPrice,
            recommendedNegotiatedBuy = recommendedBuy,
            maxBuyCeiling = maxBuyCeiling,
            estimatedFeesReserve = feesReserve,
            targetResaleClient = targetResale,
            estimatedCommissionEur = netCommission,
            estimatedRoiPercent = roi,
            sellerDiscountPercent = sellerDiscountPct
        )
    }

    /**
     * Generates factual, discreet arguments to justify a lower purchase offer to the initial seller,
     * grounded in concrete preparation/inspection expenses without revealing resale targets.
     */
    fun buildDiscreetSellerArguments(
        vehicleTitle: String,
        negotiatedOffer: Double,
        originCountry: String
    ): String {
        val offerStr = formatEuroInt(negotiatedOffer)
        val adminMention = when (originCountry.uppercase()) {
            "BE" -> "contrôle technique de vente, Car-Pass et remise en état"
            "DE", "NL" -> "plaques de transit, formalités d'importation (E705 / quitus) et contrôle technique"
            else -> "contrôle technique, carte grise et révision d'entretien"
        }
        return buildString {
            append("Bonjour, votre $vehicleTitle m'intéresse sérieusement. ")
            append("En tenant compte des frais à prévoir ($adminMention, consommables/révision et préparation complète), ")
            append("je peux me positionner immédiatement à $offerStr € avec paiement rapide et enlèvement sans contrainte. ")
            append("Dites-moi si cette base vous convient pour planifier une visite.")
        }
    }

    /**
     * Generates a clean, key-in-hand client sheet for final buyers with organic retail pricing
     * and zero mention of purchase price, discounts, or internal commission.
     */
    fun buildDiscreetClientPitch(
        vehicle: Vehicle,
        clientPrice: Double
    ): String {
        val priceStr = formatEuroInt(clientPrice)
        val kmStr = if (vehicle.mileageKm > 0) "${formatEuroInt(vehicle.mileageKm.toDouble())} km" else "kilométrage certifié"
        val specs = listOfNotNull(
            vehicle.year.takeIf { it > 1990 }?.toString(),
            kmStr,
            vehicle.fuel.takeIf { it.isNotBlank() && it != "À vérifier" },
            vehicle.gearbox.takeIf { it.isNotBlank() && it != "À vérifier" },
            vehicle.euroStandard.takeIf { it.isNotBlank() && it != "Inconnue" }
        ).joinToString(" • ")

        return buildString {
            appendLine("${vehicle.displayTitle} — $priceStr € tout compris")
            if (specs.isNotBlank()) appendLine(specs)
            appendLine("Inclus clé en main :")
            appendLine("• Véhicule contrôlé et historique kilométrique vérifié")
            appendLine("• Préparation esthétique complète & révision avant livraison")
            appendLine("• Contrôle technique et dossier administratif complet prêts pour immatriculation")
            append("Disponible sur rendez-vous. Contactez-moi pour planifier un essai.")
        }
    }

    fun buildMarketReport(
        marketCode: String,
        comparables: List<MarketComparable>
    ): MarketIntelligenceReport {
        val filtered = comparables
            .filter { it.market.equals(marketCode, ignoreCase = true) && it.price > 0.0 }
            .sortedBy { it.price }

        if (filtered.isEmpty()) {
            return MarketIntelligenceReport(
                marketCode = marketCode,
                comparablesCount = 0,
                lowPrice = 0.0,
                medianPrice = 0.0,
                highPrice = 0.0,
                prudentResale = 0.0,
                advisedResale = 0.0,
                ambitiousResale = 0.0,
                provenanceSummary = "Aucune annonce comparable importée pour ce marché",
                latestDate = "—",
                isIndicativeOnly = true,
                commentary = "Estimation indicative impossible sans comparables : importez des annonces réelles (CSV/JSON ou saisie manuelle) pour calculer la médiane du marché $marketCode."
            )
        }

        val prices = filtered.map { it.price }
        val low = prices.first()
        val high = prices.last()
        val median = if (prices.size % 2 == 1) {
            prices[prices.size / 2]
        } else {
            (prices[prices.size / 2 - 1] + prices[prices.size / 2]) / 2.0
        }

        val p25Index = ((prices.size - 1) * 0.25).roundToInt().coerceIn(0, prices.lastIndex)
        val p75Index = ((prices.size - 1) * 0.75).roundToInt().coerceIn(0, prices.lastIndex)

        val prudent = if (prices.size >= 3) prices[p25Index] else (median * 0.94).roundToInt().toDouble()
        val advised = median.roundToInt().toDouble()
        val ambitious = if (prices.size >= 3) prices[p75Index] else (median * 1.06).roundToInt().toDouble()

        val sources = filtered.map { it.sourceName }.distinct().joinToString(", ")
        val latestDate = filtered.mapNotNull { it.importedDate.takeIf(String::isNotBlank) }.maxOrNull() ?: "Aujourd'hui"

        val commentary = "Sur la base des véhicules comparables disponibles, ce véhicule pourrait être revendu entre ${formatEuroInt(prudent)} € et ${formatEuroInt(ambitious)} €. Un prix de vente conseillé serait de ${formatEuroInt(advised)} €, sous réserve de son état réel et de la demande locale."

        return MarketIntelligenceReport(
            marketCode = marketCode,
            comparablesCount = filtered.size,
            lowPrice = low,
            medianPrice = median,
            highPrice = high,
            prudentResale = prudent,
            advisedResale = advised,
            ambitiousResale = ambitious,
            provenanceSummary = "Estimation indicative — Sources : $sources",
            latestDate = latestDate,
            isIndicativeOnly = true,
            commentary = commentary
        )
    }

    fun formatEuroInt(value: Double): String {
        val rounded = value.roundToInt()
        val absStr = kotlin.math.abs(rounded).toString()
        val grouped = absStr.reversed().chunked(3).joinToString(" ").reversed()
        return if (rounded < 0) "-$grouped" else grouped
    }
}
