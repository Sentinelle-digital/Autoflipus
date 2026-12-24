package com.sentinelledigital.autoflip.data.ai

import android.graphics.Bitmap
import com.sentinelledigital.autoflip.BuildConfig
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
 *
 * L'IA est coupée par défaut ([BuildConfig.AI_ENABLED]) : aucun appel ne part alors vers Gemini, et
 * la recherche garde ses sources directes.
 */
open class AutoFlipAiService(override val isEnabled: Boolean = BuildConfig.AI_ENABLED) : AiGateway {

    companion object {
        /** True when the optional Firebase AI search cannot run on this build (not a listing source failure). */
        internal fun isAiConfigurationError(t: Throwable): Boolean = AiCallRunner.isConfigurationError(t)
    }

    private val listingExtraction = ListingExtractionUseCase()
    private val negotiation = NegotiationUseCase()
    private val liveSearch = LiveSearchUseCase()
    private val listingAudit = ListingAuditUseCase()

    private inline fun <T> ifEnabled(call: () -> Result<T>): Result<T> =
        if (isEnabled) call() else Result.failure(IllegalStateException("L'IA est coupée dans cette version."))

    open override suspend fun extractListingDetails(rawText: String, sourcePlatform: String): Result<ParsedListingDraft> =
        ifEnabled { listingExtraction.extract(rawText, sourcePlatform) }

    open override suspend fun extractListingFromScreenshot(screenshot: Bitmap): Result<ParsedListingDraft> =
        ifEnabled { listingExtraction.extractFromScreenshot(screenshot) }

    open override suspend fun generateNegotiationMessages(
        vehicle: Vehicle,
        targetOfferPrice: Double,
        notesContext: String
    ): Result<BilingualNegotiationDraft> =
        ifEnabled { negotiation.generate(vehicle, targetOfferPrice, notesContext) }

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
    ): Result<List<com.sentinelledigital.autoflip.domain.engine.QualityRemoval>> =
        if (isEnabled) listingAudit.audit(listings) else Result.success(emptyList())
}
