package com.sentinelledigital.autoflip.data.ai

import android.graphics.Bitmap
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.Vehicle

data class BilingualNegotiationDraft(
    val frenchMessage: String,
    val dutchMessage: String,
    val negotiationStrategy: String
)

/**
 * Façade des appels Firebase AI / Gemini, exposée via [AiGateway]. Chaque cas d'usage vit dans sa
 * propre classe : [ListingExtractionUseCase] (extraction d'annonce), [NegotiationUseCase]
 * (négociation FR/NL) et [LiveSearchUseCase] (recherche web Google Search + fusion directe).
 *
 * Chaque cas d'usage garde son modèle principal et son repli, ses timeouts et sa trace dans
 * [AiTelemetry] (sans journaliser le texte des annonces). Les classes restent `open` pour que les
 * tests puissent substituer une implémentation de [AiGateway] ou hériter de cette façade.
 */
open class AutoFlipAiService : AiGateway {

    companion object {
        /** True when the optional Firebase AI search cannot run on this build (not a listing source failure). */
        internal fun isAiConfigurationError(t: Throwable): Boolean = AiCallRunner.isConfigurationError(t)
    }

    private val listingExtraction = ListingExtractionUseCase()
    private val negotiation = NegotiationUseCase()
    private val liveSearch = LiveSearchUseCase()
    private val listingAudit = ListingAuditUseCase()

    open override suspend fun extractListingDetails(rawText: String, sourcePlatform: String): Result<ParsedListingDraft> =
        listingExtraction.extract(rawText, sourcePlatform)

    open override suspend fun extractListingFromScreenshot(screenshot: Bitmap): Result<ParsedListingDraft> =
        listingExtraction.extractFromScreenshot(screenshot)

    open override suspend fun generateNegotiationMessages(
        vehicle: Vehicle,
        targetOfferPrice: Double,
        notesContext: String
    ): Result<BilingualNegotiationDraft> =
        negotiation.generate(vehicle, targetOfferPrice, notesContext)

    open override suspend fun searchLiveWebListings(
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)?
    ): Result<LiveWebSearchResult> =
        liveSearch.search(query, countryFilter, maxBudget, includeCommercial, category, onPartialResult)

    open override suspend fun auditListings(
        listings: List<com.sentinelledigital.autoflip.domain.model.LiveWebListing>
    ): Result<List<com.sentinelledigital.autoflip.domain.engine.QualityRemoval>> = listingAudit.audit(listings)
}
