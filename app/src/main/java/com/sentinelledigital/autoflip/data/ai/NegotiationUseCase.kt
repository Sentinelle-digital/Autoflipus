package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** Writes the negotiation messages in French and Dutch. */
internal class NegotiationUseCase(private val api: AiServerApi) {

    suspend fun generate(
        vehicle: Vehicle,
        targetOfferPrice: Double,
        notesContext: String
    ): Result<BilingualNegotiationDraft> {
        val startedAt = System.currentTimeMillis()
        return try {
            val description = "${vehicle.displayTitle} (${vehicle.year}, ${vehicle.mileageKm} km, ${vehicle.fuel}, ${vehicle.gearbox})"
            val obj = api.run(
                "negotiation",
                JSONObject()
                    .put("vehicle", description.take(300))
                    .put("place", "${vehicle.originCountry} ${vehicle.location}".trim().take(160))
                    .put("asking_price", vehicle.askingPrice.toInt().coerceIn(0, MAX_PRICE))
                    .put("target_price", targetOfferPrice.toInt().coerceIn(0, MAX_PRICE))
                    .put("missing", vehicle.missingFields.joinToString(", ").take(1_000))
                    .put("notes", notesContext.trim().take(2_000))
            )
            AiTelemetry.record(AiCallMetric(OP_NEGOTIATION, true, elapsedSince(startedAt)))
            Result.success(
                BilingualNegotiationDraft(
                    frenchMessage = obj.optString("frenchMessage", ""),
                    dutchMessage = obj.optString("dutchMessage", ""),
                    negotiationStrategy = obj.optString("negotiationStrategy", "")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiTelemetry.record(AiCallMetric(OP_NEGOTIATION, false, elapsedSince(startedAt), AiTelemetry.errorKind(e)))
            Log.w(AI_TAG, "Negotiation message generation failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    private companion object {
        const val MAX_PRICE = 100_000_000
    }
}
