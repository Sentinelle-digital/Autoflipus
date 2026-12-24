package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult
import kotlinx.coroutines.CancellationException

/** Live search: reads the listing sites directly, then removes what is no advert and the duplicates. */
internal class LiveSearchUseCase {

    suspend fun search(
        query: String,
        countryFilter: String,
        maxBudget: String,
        includeCommercial: Boolean,
        category: VehicleCategory = VehicleCategory.TOUTES,
        onPartialResult: (suspend (LiveWebSearchResult) -> Unit)? = null
    ): Result<LiveWebSearchResult> {
        val startedAt = System.currentTimeMillis()
        return try {
            val cleanedQuery = query.trim().ifBlank { "voitures occasion et utilitaires bonnes affaires" }
            val found = LiveMarketplaceFetcher.fetchMultiSiteListings(
                query = cleanedQuery,
                countryFilter = countryFilter,
                maxBudget = maxBudget,
                includeCommercial = includeCommercial,
                category = category,
                onPartial = onPartialResult
            ).getOrThrow()
            val adverts = found.listings.filter {
                it.title.isNotBlank() && it.listingUrl.startsWith("http") &&
                    !LiveMarketplaceFetcher.isEditorialOrNewsResult(url = it.listingUrl, title = it.title, snippet = it.summary)
            }
            val deduped = ListingDedupEngine.deduplicate(adverts)
            val pricedOrFb = deduped.listings.filter {
                it.askingPrice >= 400.0 || "facebook" in it.sourceDomain.lowercase()
            }
            // Keep the full scan (up to 300 after the source planner) instead of cutting at 75.
            val listings = (if (pricedOrFb.size >= 5) pricedOrFb else deduped.listings)
                .sortedByDescending { LiveMarketplaceFetcher.listingRelevanceScore(it) }
                .take(300)
                .map { ListingDataQuality.refreshConfidence(it) }
            check(listings.isNotEmpty()) { "Aucune annonce trouvée sur les portails web." }

            AiTelemetry.record(AiCallMetric(OP_LIVE_SEARCH, true, elapsedSince(startedAt), resultCount = listings.size))
            Result.success(
                LiveWebSearchResult(
                    queryUsed = cleanedQuery,
                    listings = listings,
                    verifiedWebSources = (
                        found.verifiedWebSources + listings.map { it.sourceDomain.ifBlank { it.sourcePlatform } }
                        ).filter(String::isNotBlank).distinct(),
                    searchQueriesExecuted = found.searchQueriesExecuted.filter(String::isNotBlank).distinct(),
                    sourceReports = found.sourceReports,
                    duplicatesMerged = deduped.mergedCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiTelemetry.record(AiCallMetric(OP_LIVE_SEARCH, false, elapsedSince(startedAt), AiTelemetry.errorKind(e)))
            Log.w(AI_TAG, "Live search failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }
}
