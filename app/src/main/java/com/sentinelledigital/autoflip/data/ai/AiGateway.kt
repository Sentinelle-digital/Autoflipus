package com.sentinelledigital.autoflip.data.ai

import android.graphics.Bitmap
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.engine.QualityRemoval
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory

/**
 * Contrat des cas d'usage IA utilisés par l'UI : extraction d'annonce, messages de négociation
 * et recherche live. [AutoFlipAiService] l'implémente ; les tests ou un futur service IA
 * alternatif peuvent fournir une autre implémentation sans dépendre de Firebase AI.
 */
interface AiGateway {
    /** False: no call leaves the phone, and the app must not offer AI. */
    val isEnabled: Boolean get() = true

    suspend fun extractListingDetails(rawText: String, sourcePlatform: String): Result<ParsedListingDraft>

    /** Reads the advert shown on a screenshot (sites Flipus cannot open by itself, such as Facebook). */
    suspend fun extractListingFromScreenshot(screenshot: Bitmap): Result<ParsedListingDraft> =
        Result.failure(UnsupportedOperationException("Lecture de capture indisponible"))

    suspend fun generateNegotiationMessages(
        vehicle: Vehicle,
        targetOfferPrice: Double,
        notesContext: String
    ): Result<BilingualNegotiationDraft>

    suspend fun searchLiveWebListings(
        query: String,
        countryFilter: String = "Tous",
        maxBudget: String = "",
        includeCommercial: Boolean = true,
        category: VehicleCategory = VehicleCategory.TOUTES,
        /** Called repeatedly with partial results while sources are still answering. */
        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)? = null
    ): Result<LiveWebSearchResult>

    /**
     * Quality agent (AI part): returns the listings among [listings] that are not a coherent
     * vehicle sale ad. Default: nothing removed (tests, builds without AI).
     */
    suspend fun auditListings(listings: List<LiveWebListing>): Result<List<QualityRemoval>> = Result.success(emptyList())
}
