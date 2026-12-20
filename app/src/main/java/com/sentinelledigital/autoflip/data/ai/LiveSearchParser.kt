package com.sentinelledigital.autoflip.data.ai

import android.util.Log
import com.google.firebase.ai.type.WebGroundingChunk
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.json.JSONArray
import org.json.JSONObject

/**
 * Transforme la réponse texte (JSON ou liens Markdown) et les chunks Google Search d'une
 * recherche IA en annonces [LiveWebListing]. Extrait de AutoFlipAiService pour isoler le
 * parsing de la recherche live et le tester sans Firebase.
 */
internal object LiveSearchParser {
    private const val TAG = "LiveSearchParser"
    private val markdownLinkRegex = Regex("""\[([^\]]{3,140})]\((https?://[^)\s]+)\)""")

    fun parseListingsJsonFromGroundedText(
        rawText: String,
        webChunks: List<WebGroundingChunk>
    ): List<LiveWebListing> {
        val jsonPayload = extractJsonBlock(rawText) ?: return emptyList()
        return runCatching {
            val arr: JSONArray = if (jsonPayload.startsWith("[")) {
                JSONArray(jsonPayload)
            } else {
                val obj = JSONObject(jsonPayload)
                obj.optJSONArray("listings") ?: obj.optJSONArray("items") ?: JSONArray()
            }

            (0 until arr.length()).mapNotNull { i ->
                val item = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = item.optString("title", "").trim()
                val brand = item.optString("brand", "").trim()
                val model = item.optString("model", "").trim()
                if (title.isBlank() && brand.isBlank()) return@mapNotNull null

                val sourcePlatform = item.optString("sourcePlatform", "").trim()
                val rawUrl = item.optString("listingUrl", "").trim()
                val matchedChunk = webChunks.firstOrNull { chunk ->
                    val dom = chunk.domain.orEmpty().lowercase()
                    val t = chunk.title.orEmpty().lowercase()
                    (sourcePlatform.isNotBlank() && dom.isNotBlank() && (dom in sourcePlatform.lowercase() || sourcePlatform.lowercase().substringBefore(".") in dom)) ||
                        (brand.isNotBlank() && brand.lowercase() in t && model.lowercase() in t)
                } ?: webChunks.getOrNull(i)

                val verifiedUrl = when {
                    rawUrl.startsWith("https://") || rawUrl.startsWith("http://") -> rawUrl
                    else -> matchedChunk?.uri.orEmpty()
                }
                val domain = matchedChunk?.domain.orEmpty().ifBlank { extractDomain(verifiedUrl) }
                val platformLabel = sourcePlatform.ifBlank { prettyPlatformName(domain) }
                val price = item.optDouble("askingPrice", 0.0).let { if (it.isNaN() || it < 0) 0.0 else it }
                val origin = item.optString("originCountry", "")
                    .ifBlank { inferCountryFromDomain(domain) }
                    .uppercase()

                LiveWebListing(
                    id = "live_${i}_${(title + platformLabel).hashCode()}",
                    title = title.ifBlank { "$brand $model".trim() },
                    brand = brand.ifBlank { title.split(" ").firstOrNull().orEmpty() },
                    model = model.ifBlank { title.split(" ").drop(1).take(2).joinToString(" ") },
                    version = item.optString("version", ""),
                    year = item.optInt("year", 0).let { if (it in 1950..2035) it else 0 },
                    mileageKm = item.optInt("mileageKm", 0).coerceAtLeast(0),
                    fuel = item.optString("fuel", "À vérifier").ifBlank { "À vérifier" },
                    gearbox = item.optString("gearbox", "À vérifier").ifBlank { "À vérifier" },
                    powerHp = item.optInt("powerHp", 0).coerceAtLeast(0),
                    askingPrice = price,
                    originCountry = origin,
                    location = item.optString("location", ""),
                    sellerType = item.optString("sellerType", "UNKNOWN"),
                    sourcePlatform = platformLabel.ifBlank { "Web Auto" },
                    sourceDomain = domain,
                    listingUrl = verifiedUrl,
                    imageUrl = item.optString("imageUrl", "").trim().takeIf {
                        it.startsWith("http://") || it.startsWith("https://")
                    }.orEmpty(),
                    summary = item.optString("summary", ""),
                    isCommercialOrUtility = item.optBoolean("isCommercialOrUtility", false),
                    retrievedAtMs = System.currentTimeMillis(),
                    extractionMethod = "AI_SEARCH",
                    confidenceScore = 0
                ).let { ListingDataQuality.refreshConfidence(it) }
            }
        }.getOrElse {
            Log.w(TAG, "Failed to parse grounded JSON listings, falling back to groundingChunks", it)
            emptyList()
        }
    }

    fun extractMarkdownLinksFallback(rawText: String): List<LiveWebListing> {
        return markdownLinkRegex.findAll(rawText).take(15).mapIndexed { idx, match ->
            val label = match.groupValues[1].trim()
            val url = match.groupValues[2].trim()
            val domain = extractDomain(url)
            val heuristic = ListingParserEngine.parseFromTextHeuristic(label, domain.ifBlank { "Web" })
            val v = heuristic.vehicle
            LiveWebListing(
                id = "md_${idx}_${url.hashCode()}",
                title = label,
                brand = v.brand.takeIf { it != "À préciser" } ?: domain.substringBefore("."),
                model = v.model.takeIf { it != "À préciser" } ?: "",
                version = "",
                year = if (heuristic.hasYear) v.year else 0,
                mileageKm = if (heuristic.hasMileage) v.mileageKm else 0,
                fuel = if (heuristic.hasFuel) v.fuel else "À vérifier",
                gearbox = if (heuristic.hasGearbox) v.gearbox else "À vérifier",
                powerHp = if (heuristic.hasPower) v.powerHp else 0,
                askingPrice = v.askingPrice,
                originCountry = inferCountryFromDomain(domain),
                location = "",
                sellerType = v.sellerType,
                sourcePlatform = prettyPlatformName(domain),
                sourceDomain = domain,
                listingUrl = url,
                summary = "Résultat web trouvé sur ${prettyPlatformName(domain)}.",
                isCommercialOrUtility = listOf("utilitaire", "fourgon", "camion", "transit", "sprinter", "crafter", "trafic", "truckscout").any {
                    it in label.lowercase() || it in domain.lowercase()
                },
                retrievedAtMs = System.currentTimeMillis(),
                extractionMethod = "SEARCH_SNIPPET",
                confidenceScore = 0
            ).let { ListingDataQuality.refreshConfidence(it) }
        }.toList()
    }

    fun extractJsonBlock(text: String): String? {
        val objStart = text.indexOf('{')
        val objEnd = text.lastIndexOf('}')
        if (objStart >= 0 && objEnd > objStart) {
            return text.substring(objStart, objEnd + 1)
        }
        val arrStart = text.indexOf('[')
        val arrEnd = text.lastIndexOf(']')
        if (arrStart >= 0 && arrEnd > arrStart) {
            return text.substring(arrStart, arrEnd + 1)
        }
        return null
    }

    fun extractDomain(url: String): String {
        return url.removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")
    }

    fun inferCountryFromDomain(domain: String): String {
        val lower = domain.lowercase()
        return when {
            lower.endsWith(".be") || "2ememain" in lower || "gocar" in lower || "autovlan" in lower -> "BE"
            lower.endsWith(".fr") || "leboncoin" in lower || "lacentrale" in lower || "autosphere" in lower -> "FR"
            lower.endsWith(".de") || "mobile.de" in lower || "kleinanzeigen" in lower -> "DE"
            lower.endsWith(".nl") || "marktplaats" in lower || "autotrack" in lower -> "NL"
            lower.endsWith(".lu") -> "LU"
            else -> "BE"
        }
    }

    fun prettyPlatformName(domain: String): String {
        val lower = domain.lowercase()
        return when {
            "autoscout24.be" in lower -> "AutoScout24.be"
            "autoscout24.fr" in lower -> "AutoScout24.fr"
            "autoscout24.de" in lower -> "AutoScout24.de"
            "2ememain" in lower || "2dehands" in lower -> "2ememain.be"
            "gocar" in lower -> "Gocar.be"
            "vroom" in lower -> "Vroom.be"
            "autovlan" in lower -> "Autovlan.be"
            "leboncoin" in lower -> "Leboncoin"
            "lacentrale" in lower -> "La Centrale"
            "autosphere" in lower -> "Autosphere"
            "paruvendu" in lower -> "ParuVendu"
            "mobile.de" in lower -> "mobile.de"
            "kleinanzeigen" in lower -> "Kleinanzeigen"
            "marktplaats" in lower -> "Marktplaats.nl"
            "truckscout" in lower -> "TruckScout24"
            "facebook" in lower -> "Facebook Marketplace"
            domain.isNotBlank() -> domain.removePrefix("www.")
            else -> "Web Auto"
        }
    }
}
