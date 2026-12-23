package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.Vehicle

/**
 * Converts a live or shared listing into the vehicle dossier stored in the stock, with the
 * negotiation target, resale scenarios, risk level and missing-field reminders. Shared by the
 * in-app live watch and the background worker so both create identical dossiers.
 */
object LiveListingStockBuilder {

    data class Built(val vehicle: Vehicle, val rawSummary: String)

    /** Marks a vehicle whose transport/inspection/registration costs are the app's import estimate. */
    const val IMPORT_ESTIMATE_NOTE = "Frais d'import estimés par l'app"

    fun build(listing: LiveWebListing, targetMarginPercent: Double = 15.0): Built {
        val dossier = OpportunityDossierEngine.build(listing, targetMarginPercent)
        val baseVehicle = listing.toVehicle(targetMarginPercent = targetMarginPercent)
        val target = listing.marketTargetCountry.ifBlank { "BE" }
        val importEstimate = if (!listing.originCountry.equals(target, ignoreCase = true) && listing.askingPrice > 0) {
            ImportCostEstimator.estimate(
                originCountry = listing.originCountry, targetCountry = target, askingPrice = listing.askingPrice,
                year = listing.year, mileageKm = listing.mileageKm, powerHp = listing.powerHp,
                region = BelgianRegion.fromName(listing.marketTargetRegion)
            )
        } else null
        // Counted import items go into the matching cost fields so the stock margin includes them.
        val counted = importEstimate?.items.orEmpty().filter { it.counted && (it.amount ?: 0.0) > 0.0 }
        fun sumOf(predicate: (ImportCostItem) -> Boolean) = counted.filter(predicate).sumOf { it.amount ?: 0.0 }
        val transport = sumOf { it.label.startsWith("Transport") }
        val inspection = sumOf { !it.label.startsWith("Transport") && !it.label.startsWith("TVA") && (it.label.contains("Contrôle") || it.label.startsWith("ITV")) }
        val vat = sumOf { it.label.startsWith("TVA") }
        val registration = counted.sumOf { it.amount ?: 0.0 } - transport - inspection - vat
        val drop = ListingHistoryEngine.totalDrop(listing)
        val vehicle = baseVehicle.copy(
            transportCost = maxOf(baseVehicle.transportCost, transport),
            inspectionCost = maxOf(baseVehicle.inspectionCost, inspection),
            registrationCost = maxOf(baseVehicle.registrationCost, registration),
            otherCost = baseVehicle.otherCost + vat,
            negotiatedPrice = dossier.negotiationTarget ?: 0.0,
            resalePrudent = dossier.profitability?.pessimistic?.resalePrice ?: 0.0,
            resaleRealistic = dossier.profitability?.realistic?.resalePrice ?: 0.0,
            resaleAmbitious = dossier.profitability?.optimistic?.resalePrice ?: 0.0,
            riskScore = listing.scamScore.coerceIn(0, 100),
            riskLevel = listing.scamRiskLevel.ifBlank { "MODERATE" },
            missingFields = (baseVehicle.missingFields + buildList {
                if (dossier.profitability == null) add("Prix de revente fiable : comparables insuffisants")
                if (listing.scamFlags.isNotEmpty()) addAll(listing.scamFlags.map { "Vigilance : $it" })
                if (importEstimate != null && counted.isNotEmpty()) {
                    add("$IMPORT_ESTIMATE_NOTE (${counted.joinToString(", ") { "${it.label.lowercase()} ${ProfitabilityEngine.formatEuroInt(it.amount ?: 0.0)} €" }}) : remplace-les par tes devis")
                }
                importEstimate?.unknowns?.forEach { add("$it : à calculer avant d'acheter") }
            }).distinct(),
            // Short, actionable reminder only: source, scores and URL already live in the listing record.
            reminderText = when {
                listing.scamFlags.isNotEmpty() -> "Vérifier avant contact : ${listing.scamFlags.take(2).joinToString(" ; ")}"
                drop != null -> "Prix déjà baissé de ${ProfitabilityEngine.formatEuroInt(drop)} € : le vendeur est ouvert à la négociation"
                listing.comparableCount < 3 -> "Voir plus d'annonces similaires avant de fixer l'offre"
                else -> ""
            }.take(160)
        )
        val rawSummary = "${listing.title} | ${listing.sourcePlatform} | ${listing.askingPrice.toInt()} EUR | ${listing.mileageKm} km | ${listing.location} | Score commercial ${listing.commercialScore}/100 | anti-arnaque ${listing.scamScore}/100 ${listing.scamFlags.joinToString("; ")} | Comparables ${listing.comparableCount} | ${listing.summary} | ${listing.listingUrl}"
        return Built(vehicle, rawSummary)
    }

    /** Stable key used to skip duplicates already present in the stock. */
    fun fingerprint(vehicle: Vehicle): String = listOf(
        vehicle.brand.trim().lowercase(),
        vehicle.model.trim().lowercase(),
        vehicle.year,
        vehicle.askingPrice.toLong()
    ).joinToString("|")
}
