package com.sentinelledigital.autoflip.data.marketplace

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sentinelledigital.autoflip.domain.engine.VehicleTaxonomy
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Reads the backend listing mirror (Firestore collection `autoflip_listings`, written by
 * FirestoreSyncService) and turns documents into Android LiveWebListing objects.
 * Rules allow read for signed-in users; failures are handled by the caller.
 */
object FirestoreListingReader {
    const val COLLECTION = "autoflip_listings"
    private val isoPatterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
    )

    suspend fun fetchRecent(db: FirebaseFirestore, limit: Int = 60): List<LiveWebListing> {
        val snapshot = db.collection(COLLECTION)
            .orderBy("lastSeen", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(1, 200).toLong())
            .get()
            .await()
        return snapshot.documents.mapNotNull { document ->
            document.data?.let { fields ->
                runCatching { listingFromFields(fields) }.getOrNull()
            }
        }
    }

    internal fun listingFromFields(fields: Map<String, Any?>): LiveWebListing? {
        if (fields["isActive"] == false) return null
        val title = text(fields["title"])
        val url = text(fields["url"]).ifBlank { text(fields["listingUrl"]) }
        if (title.isBlank() || !url.startsWith("http")) return null

        val source = text(fields["source"]).ifBlank { text(fields["sourcePlatform"]) }
        val sourceId = text(fields["sourceId"])
        val id = text(fields["id"]).ifBlank {
            if (source.isNotBlank() || sourceId.isNotBlank()) "$source:$sourceId" else url
        }
        val images = (fields["images"] as? List<*>)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
            .orEmpty()
        val imageUrl = text(fields["imageUrl"]).ifBlank { images.firstOrNull().orEmpty() }
        val description = text(fields["summary"]).ifBlank { text(fields["description"]) }
        val country = text(fields["country"]).ifBlank { text(fields["originCountry"]) }.uppercase(Locale.ROOT)
        val sellerTypeRaw = text(fields["sellerType"]).uppercase(Locale.ROOT)
        val sellerType = if (sellerTypeRaw in setOf("PRIVATE", "DEALER")) sellerTypeRaw else "UNKNOWN"
        val sourceKind = text(fields["sourceKind"]).uppercase(Locale.ROOT).ifBlank {
            when (source.lowercase(Locale.ROOT)) {
                "facebook_marketplace" -> "FACEBOOK_MARKETPLACE"
                "facebook_groups" -> "FACEBOOK_GROUPE"
                else -> "PLATEFORME"
            }
        }
        val sourcePlatform = when (source.lowercase(Locale.ROOT)) {
            "facebook_marketplace" -> "Facebook Marketplace"
            "facebook_groups" -> "Groupe Facebook"
            else -> source.ifBlank { "Serveur Flipus" }
        }
        val bodyType = text(fields["bodyType"])
        val commercial = VehicleTaxonomy.isCommercialOrUtility("$title $bodyType $description $sourcePlatform")

        return LiveWebListing(
            id = id,
            title = title,
            brand = text(fields["brand"]).ifBlank { title.substringBefore(" ").trim() },
            model = text(fields["model"]),
            version = text(fields["version"]),
            year = number(fields["year"])?.toInt() ?: 0,
            mileageKm = number(fields["mileageKm"])?.toInt() ?: 0,
            fuel = text(fields["fuel"]).ifBlank { "À vérifier" },
            gearbox = text(fields["gearbox"]).ifBlank { "À vérifier" },
            powerHp = number(fields["powerHp"])?.toInt() ?: 0,
            askingPrice = number(fields["price"])?.toDouble()?.takeIf { it > 0.0 } ?: 0.0,
            originCountry = country.ifBlank { "OTHER" },
            location = text(fields["location"]),
            sellerType = sellerType,
            sourcePlatform = sourcePlatform,
            sourceDomain = hostOf(url).ifBlank { sourcePlatform },
            listingUrl = url,
            imageUrl = imageUrl,
            sellerPhone = text(fields["sellerPhone"]),
            sellerName = text(fields["sellerName"]),
            summary = description,
            isCommercialOrUtility = commercial,
            retrievedAtMs = parseTimestampMs(fields["lastSeen"]),
            confidenceScore = 85,
            extractionMethod = "BACKEND_FIRESTORE",
            publishedAtMs = parseTimestampMs(fields["firstSeen"]),
            sourceKind = sourceKind
        )
    }

    private fun text(value: Any?): String = when (value) {
        null -> ""
        is String -> value.trim()
        else -> value.toString().trim()
    }

    private fun number(value: Any?): Number? = value as? Number

    private fun hostOf(url: String): String = runCatching {
        java.net.URI(url).host.orEmpty().lowercase(Locale.ROOT).removePrefix("www.")
    }.getOrDefault("")

    private fun parseTimestampMs(value: Any?): Long = when (value) {
        is Timestamp -> value.toDate().time
        is Number -> value.toLong()
        is String -> {
            val raw = value.trim().let { if (it.endsWith("Z")) it.dropLast(1) + "+00:00" else it }
            isoPatterns.asSequence().mapNotNull { pattern ->
                runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(raw)?.time
                }.getOrNull()
            }.firstOrNull() ?: 0L
        }
        else -> 0L
    }
}
