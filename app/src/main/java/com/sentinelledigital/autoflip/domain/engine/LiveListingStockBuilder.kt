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

    fun build(listing: LiveWebListing, targetMarginPercent: Double = 15.0): Built {
        val dossier = OpportunityDossierEngine.build(listing, targetMarginPercent)
        val baseVehicle = listing.toVehicle(targetMarginPercent = targetMarginPercent)
        val vehicle = baseVehicle.copy(
            negotiatedPrice = dossier.negotiationTarget ?: 0.0,
            resalePrudent = dossier.profitability?.pessimistic?.resalePrice ?: 0.0,
            resaleRealistic = dossier.profitability?.realistic?.resalePrice ?: 0.0,
            resaleAmbitious = dossier.profitability?.optimistic?.resalePrice ?: 0.0,
            riskScore = listing.scamScore.coerceIn(0, 100),
            riskLevel = listing.scamRiskLevel.ifBlank { "MODERATE" },
            missingFields = (baseVehicle.missingFields + buildList {
                if (dossier.profitability == null) add("Prix de revente fiable : comparables insuffisants")
                if (listing.scamFlags.isNotEmpty()) addAll(listing.scamFlags.map { "Vigilance : $it" })
            }).distinct(),
            // Short, actionable reminder only: source, scores and URL already live in the listing record.
            reminderText = when {
                listing.scamFlags.isNotEmpty() -> "Vérifier avant contact : ${listing.scamFlags.take(2).joinToString(" ; ")}"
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
