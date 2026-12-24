package com.sentinelledigital.autoflip.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.engine.ParsedListingDraft
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Reads an advert, as text or as a screenshot, into a [ParsedListingDraft]. */
internal class ListingExtractionUseCase(private val api: AiServerApi) {

    suspend fun extract(rawText: String, sourcePlatform: String): Result<ParsedListingDraft> =
        run("listing", rawText, sourcePlatform) {
            JSONObject()
                .put("text", rawText.trim().take(MAX_TEXT))
                .put("source", sourcePlatform.take(120))
        }

    suspend fun extractFromScreenshot(screenshot: Bitmap): Result<ParsedListingDraft> =
        run("screenshot", "", "Capture d'écran") { JSONObject().put("jpeg", jpegBase64(screenshot)) }

    private suspend fun run(
        kind: String,
        rawText: String,
        sourcePlatform: String,
        payload: () -> JSONObject
    ): Result<ParsedListingDraft> {
        val startedAt = System.currentTimeMillis()
        return try {
            val obj = api.run(kind, payload())
            val askingPrice = obj.optDouble("askingPrice", 0.0).let { if (it.isNaN()) 0.0 else it }
            val vehicle = Vehicle(
                brand = obj.optString("brand", "À préciser").ifBlank { "À préciser" },
                model = obj.optString("model", "À préciser").ifBlank { "À préciser" },
                version = obj.optString("version", ""),
                year = obj.optInt("year", 2020).coerceIn(1950, 2035),
                mileageKm = obj.optInt("mileageKm", 0).coerceAtLeast(0),
                engine = obj.optString("engine", ""),
                fuel = obj.optString("fuel", "À vérifier").ifBlank { "À vérifier" },
                powerHp = obj.optInt("powerHp", 0).coerceAtLeast(0),
                gearbox = obj.optString("gearbox", "À vérifier").ifBlank { "À vérifier" },
                euroStandard = obj.optString("euroStandard", "Inconnue").ifBlank { "Inconnue" },
                originCountry = obj.optString("originCountry", "BE").ifBlank { "BE" },
                location = obj.optString("location", ""),
                sellerType = obj.optString("sellerType", "UNKNOWN").ifBlank { "UNKNOWN" },
                askingPrice = askingPrice,
                negotiatedPrice = (askingPrice * 0.94).toInt().toDouble(),
                vin = obj.optString("vin", ""),
                sourcePlatform = sourcePlatform,
                sellerPhone = LiveMarketplaceFetcher.extractSellerPhone(rawText),
                equipment = obj.optJSONArray("equipment").texts(),
                missingFields = obj.optJSONArray("missingFields").texts()
            )

            AiTelemetry.record(AiCallMetric(OP_EXTRACTION, true, elapsedSince(startedAt)))
            Result.success(
                ParsedListingDraft(
                    vehicle = vehicle,
                    detectedScamHints = obj.optJSONArray("scamHints").texts(),
                    extractionSource = "Analyse IA",
                    hasYear = obj.optInt("year", 0) > 0,
                    hasMileage = vehicle.mileageKm > 0,
                    hasPrice = askingPrice > 0,
                    hasPower = vehicle.powerHp > 0,
                    hasFuel = vehicle.fuel != "À vérifier",
                    hasGearbox = vehicle.gearbox != "À vérifier"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiTelemetry.record(AiCallMetric(OP_EXTRACTION, false, elapsedSince(startedAt), AiTelemetry.errorKind(e)))
            Log.w(AI_TAG, "Listing extraction failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    private fun JSONArray?.texts(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }

    /** Small enough for the server, large enough to read the text of a phone screen. */
    private fun jpegBase64(source: Bitmap): String {
        val scale = MAX_SIDE.toFloat() / maxOf(source.width, source.height)
        val image = if (scale >= 1f) source else Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        )
        val bytes = ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private companion object {
        const val MAX_TEXT = 20_000
        const val MAX_SIDE = 2_000
    }
}
