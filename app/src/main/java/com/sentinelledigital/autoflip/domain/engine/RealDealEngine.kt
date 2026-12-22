package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing

/**
 * "Vraie bonne affaire": the only adverts worth an alert. The price must be compared with
 * real adverts of the same car, stay at least [MIN_GAP_PERCENT] below them once import costs
 * are paid, leave a positive realistic margin, and show no serious scam signal.
 */
object RealDealEngine {
    const val MIN_GAP_PERCENT = 10.0
    const val MIN_COMPARABLES = 3

    /** Gap to the market after import costs, in percent, or null without real comparables. */
    fun landedGapPercent(listing: LiveWebListing): Double? {
        val median = listing.marketMedianPrice ?: return null
        if (median <= 0.0 || listing.askingPrice <= 0.0 || listing.comparableCount < MIN_COMPARABLES) return null
        return (median - listing.askingPrice - listing.importCostEstimate) / median * 100.0
    }

    fun isRealDeal(listing: LiveWebListing, minGapPercent: Double = MIN_GAP_PERCENT): Boolean {
        if (listing.scamRiskLevel == "HIGH") return false
        val gap = landedGapPercent(listing) ?: return false
        if (gap < minGapPercent) return false
        // The price gap must survive every cost (prep, import, selling, financing): the
        // realistic resale scenario of the deal sheet must still leave money.
        val margin = OpportunityDossierEngine.build(listing).profitability?.realistic?.netMargin ?: return false
        return margin > 0.0
    }

    fun filter(listings: List<LiveWebListing>, minGapPercent: Double = MIN_GAP_PERCENT): List<LiveWebListing> =
        listings.filter { isRealDeal(it, minGapPercent) }
}
