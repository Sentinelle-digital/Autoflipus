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
 * Façade des analyses IA et de la recherche, exposée via [AiGateway]. Les analyses passent par le
 * serveur Flipus ([AiServerApi]) ; la recherche ([LiveSearchUseCase]) lit directement les sites.
 * La classe reste `open` pour que les tests puissent en hériter.
 *
 * L'IA est coupée par défaut ([BuildConfig.AI_ENABLED]) : aucune analyse ne part alors du téléphone.
 */
open class AutoFlipAiService(override val isEnabled: Boolean = BuildConfig.AI_ENABLED) : AiGateway {

    private val api by lazy { AiServerApi() }
    private val listingExtraction by lazy { ListingExtractionUseCase(api) }
    private val negotiation by lazy { NegotiationUseCase(api) }
    private val liveSearch = LiveSearchUseCase()
    private val listingAudit by lazy { ListingAuditUseCase(api) }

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
