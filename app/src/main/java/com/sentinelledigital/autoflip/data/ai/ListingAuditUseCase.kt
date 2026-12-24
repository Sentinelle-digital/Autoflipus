package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.sentinelledigital.autoflip.domain.engine.QualityRemoval
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * Quality agent, AI part: after each search, a small sample of listings (every doubtful one
 * plus a random pick) is read by a light model, which flags what is not a coherent vehicle sale
 * ad. Only the listing data is sent, never the user's stock.
 */
internal class ListingAuditUseCase(private val api: AiServerApi) {

    suspend fun audit(listings: List<LiveWebListing>): Result<List<QualityRemoval>> {
        val sample = listings.filter { it.id.length in 1..300 }.take(MAX_LISTINGS)
        if (sample.isEmpty()) return Result.success(emptyList())
        return try {
            val byId = sample.associateBy { it.id }
            val items = JSONArray()
            sample.forEach { l ->
                items.put(
                    JSONObject()
                        .put("id", l.id)
                        .put("title", l.title.take(120))
                        .put("price", l.askingPrice.toInt())
                        .put("year", l.year)
                        .put("mileage_km", l.mileageKm)
                        .put("source", l.sourcePlatform.ifBlank { l.sourceDomain }.take(120))
                        .put("text", l.summary.take(220).replace('\n', ' '))
                )
            }
            val verdicts = api.run("audit", JSONObject().put("listings", items)).optJSONArray("verdicts")
            val removals = mutableListOf<QualityRemoval>()
            if (verdicts != null) {
                for (i in 0 until verdicts.length()) {
                    val v = verdicts.optJSONObject(i) ?: continue
                    if (v.optBoolean("keep", true)) continue
                    val listing = byId[v.optString("id")] ?: continue
                    removals += QualityRemoval(
                        title = listing.title,
                        source = listing.sourcePlatform.ifBlank { listing.sourceDomain },
                        url = listing.listingUrl,
                        reason = v.optString("reason").ifBlank { "Jugée hors sujet par l'agent IA" },
                        by = "AI"
                    )
                }
            }
            Result.success(removals)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Never block a search because of the audit: the rule part already ran.
            Log.w(AI_TAG, "Listing audit skipped: ${e.javaClass.simpleName}")
            Result.success(emptyList())
        }
    }

    private companion object {
        const val MAX_LISTINGS = 20
    }
}
