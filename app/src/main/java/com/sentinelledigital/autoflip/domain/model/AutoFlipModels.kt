package com.sentinelledigital.autoflip.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

enum class MarketCountry(val code: String, val label: String) {
    BE("BE", "Belgique"),
    NL("NL", "Pays-Bas"),
    LU("LU", "Luxembourg"),
    FR("FR", "France"),
    DE("DE", "Allemagne"),
    ES("ES", "Espagne"),
    OTHER("OTHER", "Autre");

    companion object {
        /** Country codes of the six supported resale/sourcing markets. */
        val SUPPORTED_CODES: Set<String> = setOf("BE", "NL", "LU", "FR", "DE", "ES")

        fun fromRaw(raw: String?): MarketCountry =
            entries.firstOrNull { it.name == raw } ?: BE

        /** Origin code for storage: one of the six markets, else [fallback] ("OTHER" by default). */
        fun normalizeOrigin(raw: String?, fallback: String = "OTHER"): String =
            raw?.trim()?.uppercase()?.takeIf { it in SUPPORTED_CODES || it == "OTHER" } ?: fallback
    }
}

enum class SellerType(val label: String) {
    PRIVATE("Particulier"),
    DEALER("Professionnel"),
    UNKNOWN("Inconnu");

    companion object {
        fun fromRaw(raw: String?): SellerType =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class CrmStatus(val label: String, val order: Int) {
    TO_CONTACT("À contacter", 0),
    VISIT_PLANNED("Visite prévue", 1),
    NEGOTIATING("En négociation", 2),
    PURCHASED("Acheté", 3),
    IN_PREP("En préparation", 4),
    FOR_SALE("En vente", 5),
    SOLD("Vendu", 6),
    ABANDONED("Abandonné", 7);

    companion object {
        fun fromRaw(raw: String?): CrmStatus =
            entries.firstOrNull { it.name == raw } ?: TO_CONTACT
    }
}

enum class RiskLevel(val label: String) {
    LOW("Risque faible"),
    MODERATE("Vigilance modérée"),
    HIGH("Risque élevé");

    companion object {
        fun fromRaw(raw: String?): RiskLevel =
            entries.firstOrNull { it.name == raw } ?: MODERATE
    }
}

enum class RiskRecommendation(val label: String) {
    PROCEED("Poursuivre"),
    VERIFY("Vérifier avant engagement"),
    HOLD("Suspendre l'achat");

    companion object {
        fun fromRaw(raw: String?): RiskRecommendation =
            entries.firstOrNull { it.name == raw } ?: VERIFY
    }
}

enum class ListingSourceFormat {
    TEXT, CSV, JSON, MANUAL;

    companion object {
        fun fromRaw(raw: String?): ListingSourceFormat =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class TransactionType(val label: String) {
    DEPOSIT("Acompte"),
    PURCHASE("Achat"),
    SALE("Vente"),
    REFUND("Remboursement");

    companion object {
        fun fromRaw(raw: String?): TransactionType =
            entries.firstOrNull { it.name == raw } ?: PURCHASE
    }
}

enum class DocumentType(val label: String) {
    PHOTO("Photo"),
    DOCUMENT("Document");

    companion object {
        fun fromRaw(raw: String?): DocumentType =
            entries.firstOrNull { it.name == raw } ?: DOCUMENT
    }
}

enum class NoteType(val label: String) {
    NOTE("Note interne"),
    EXCHANGE("Échange vendeur"),
    NEGOTIATION_FR("Négo FR"),
    NEGOTIATION_NL("Négo NL");

    companion object {
        fun fromRaw(raw: String?): NoteType =
            entries.firstOrNull { it.name == raw } ?: NOTE
    }
}

enum class NotificationSeverity {
    INFO, WARNING, CRITICAL;

    companion object {
        fun fromRaw(raw: String?): NotificationSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class DataConfidence(val label: String) {
    HIGH("Confiance élevée"),
    MEDIUM("Confiance moyenne"),
    LOW("Confiance faible");

    companion object {
        fun fromScore(score: Int): DataConfidence = when {
            score >= 75 -> HIGH
            score >= 50 -> MEDIUM
            else -> LOW
        }
    }
}

enum class SourceStatus(val label: String) {
    OK("OK"),
    EMPTY("Aucun résultat"),
    HTTP_ERROR("Erreur HTTP"),
    NETWORK_ERROR("Réseau indisponible"),
    PARSE_ERROR("Extraction impossible");

    val isFailure: Boolean
        get() = this != OK
}

/** Provenance of one listing observation (one source, one retrieval time, one extraction method). */
data class ListingProvenance(
    val sourcePlatform: String,
    val sourceDomain: String = "",
    val listingUrl: String = "",
    val retrievedAtMs: Long = 0L,
    val extractionMethod: String = "UNKNOWN",
    val confidenceScore: Int = 0
)

/** A distinct advert from the current scan used as a market comparable. */
data class LiveMarketComparable(
    val title: String,
    val price: Double,
    val year: Int,
    val mileageKm: Int,
    val fuel: String,
    val country: String,
    val source: String,
    val url: String,
    val retrievedAtMs: Long
)

/** Per-source outcome of a multi-site fetch. Failed sources never fail the whole search. */
data class SourceFetchReport(
    val sourceId: String,
    val label: String,
    val country: String,
    val status: SourceStatus,
    val resultCount: Int = 0,
    val httpCode: Int? = null,
    val message: String = "",
    val durationMs: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val defaultMarket: String = "BE",
    val targetMarginPercent: Double = 15.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Vehicle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val brand: String = "",
    val model: String = "",
    val version: String = "",
    val year: Int = 2020,
    val mileageKm: Int = 0,
    val engine: String = "",
    val fuel: String = "Essence",
    val powerHp: Int = 0,
    val gearbox: String = "Manuelle",
    val euroStandard: String = "Inconnue",
    val originCountry: String = "BE",
    val location: String = "",
    val sellerType: String = "UNKNOWN",
    val askingPrice: Double = 0.0,
    val negotiatedPrice: Double = 0.0,
    val offeredPrice: Double? = null,
    val finalPurchasePrice: Double? = null,
    val salePrice: Double? = null,
    val resalePrudent: Double = 0.0,
    val resaleRealistic: Double = 0.0,
    val resaleAmbitious: Double = 0.0,
    val travelCost: Double = 0.0,
    val transportCost: Double = 0.0,
    val registrationCost: Double = 0.0,
    val inspectionCost: Double = 0.0,
    val carPassCost: Double = 0.0,
    val repairCost: Double = 0.0,
    val cleaningCost: Double = 0.0,
    val adminCost: Double = 0.0,
    val sellingFees: Double = 0.0,
    val otherCost: Double = 0.0,
    val crmStatus: String = "TO_CONTACT",
    val riskScore: Int = 75,
    val riskLevel: String = "MODERATE",
    val vin: String = "",
    val firstRegistration: String = "",
    val sourcePlatform: String = "Manuel",
    val listingUrl: String = "",
    val imageUrl: String = "",
    val sellerPhone: String = "",
    val sellerName: String = "",
    val equipment: List<String> = emptyList(),
    val missingFields: List<String> = emptyList(),
    val reminderText: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val displayTitle: String
        get() = listOf(brand, model, version).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Véhicule sans titre" }

    val statusEnum: CrmStatus
        get() = CrmStatus.fromRaw(crmStatus)

    val riskLevelEnum: RiskLevel
        get() = RiskLevel.fromRaw(riskLevel)

    val originEnum: MarketCountry
        get() = MarketCountry.fromRaw(originCountry)

    val sellerEnum: SellerType
        get() = SellerType.fromRaw(sellerType)

    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "brand" to brand.ifBlank { "Inconnu" }.take(80),
            "model" to model.ifBlank { "Modèle" }.take(80),
            "version" to version.take(120).ifBlank { null },
            "year" to year.coerceIn(1950, 2035),
            "mileageKm" to mileageKm.coerceIn(0, 2_000_000),
            "engine" to engine.take(80).ifBlank { null },
            "fuel" to fuel.ifBlank { "Inconnu" }.take(40),
            "powerHp" to powerHp.coerceIn(0, 2500),
            "gearbox" to gearbox.take(40).ifBlank { null },
            "euroStandard" to euroStandard.take(30).ifBlank { null },
            "originCountry" to MarketCountry.normalizeOrigin(originCountry),
            "location" to location.take(120).ifBlank { null },
            "sellerType" to if (sellerType in listOf("PRIVATE", "DEALER", "UNKNOWN")) sellerType else "UNKNOWN",
            "askingPrice" to askingPrice.coerceAtLeast(0.0),
            "negotiatedPrice" to negotiatedPrice.coerceAtLeast(0.0),
            "offeredPrice" to offeredPrice?.coerceAtLeast(0.0),
            "finalPurchasePrice" to finalPurchasePrice?.coerceAtLeast(0.0),
            "salePrice" to salePrice?.coerceAtLeast(0.0),
            "resalePrudent" to resalePrudent.coerceAtLeast(0.0),
            "resaleRealistic" to resaleRealistic.coerceAtLeast(0.0),
            "resaleAmbitious" to resaleAmbitious.coerceAtLeast(0.0),
            "travelCost" to travelCost.coerceAtLeast(0.0),
            "transportCost" to transportCost.coerceAtLeast(0.0),
            "registrationCost" to registrationCost.coerceAtLeast(0.0),
            "inspectionCost" to inspectionCost.coerceAtLeast(0.0),
            "carPassCost" to carPassCost.coerceAtLeast(0.0),
            "repairCost" to repairCost.coerceAtLeast(0.0),
            "cleaningCost" to cleaningCost.coerceAtLeast(0.0),
            "adminCost" to adminCost.coerceAtLeast(0.0),
            "sellingFees" to sellingFees.coerceAtLeast(0.0),
            "otherCost" to otherCost.coerceAtLeast(0.0),
            "crmStatus" to CrmStatus.fromRaw(crmStatus).name,
            "riskScore" to riskScore.coerceIn(0, 100),
            "riskLevel" to RiskLevel.fromRaw(riskLevel).name,
            "vin" to vin.take(40).ifBlank { null },
            "firstRegistration" to firstRegistration.take(40).ifBlank { null },
            "sourcePlatform" to sourcePlatform.take(80).ifBlank { null },
            "listingUrl" to listingUrl.take(500).ifBlank { null },
            "imageUrl" to imageUrl.take(700).ifBlank { null },
            "sellerPhone" to sellerPhone.take(40).ifBlank { null },
            "sellerName" to sellerName.take(120).ifBlank { null },
            "equipment" to equipment.take(40),
            "missingFields" to missingFields.take(25),
            "reminderText" to reminderText.take(300).ifBlank { null },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class Listing(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val sourcePlatform: String = "",
    val sourceFormat: String = "TEXT",
    val rawContent: String = "",
    val extractionMode: String = "GEMINI",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MarketComparable(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val market: String = "BE",
    val title: String = "",
    val year: Int = 2020,
    val mileageKm: Int = 0,
    val price: Double = 0.0,
    val sourceName: String = "Import utilisateur",
    val sourceUrl: String = "",
    val region: String = "",
    val conditionNote: String = "",
    val importedDate: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RiskAssessment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val vigilanceScore: Int = 75,
    val riskLevel: String = "MODERATE",
    val recommendation: String = "VERIFY",
    val detectedFlags: List<String> = emptyList(),
    val triggeredMotifs: List<String> = emptyList(),
    val pendingVerifications: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VehicleCheck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val checkKey: String = "",
    val label: String = "",
    val completed: Boolean = false,
    val detailNote: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val category: String = "",
    val label: String = "",
    val amount: Double = 0.0,
    val country: String = "BE",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Transaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val txType: String = "PURCHASE",
    val amount: Double = 0.0,
    val counterparty: String = "",
    val reference: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DocumentItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val docType: String = "DOCUMENT",
    val title: String = "",
    val uriString: String = "",
    val mimeType: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Note(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val noteType: String = "NOTE",
    val content: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleId: String = "",
    val severity: String = "INFO",
    val title: String = "",
    val message: String = "",
    val readFlag: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class LiveWebListing(
    val id: String,
    val title: String,
    val brand: String,
    val model: String,
    val version: String = "",
    val year: Int = 0,
    val mileageKm: Int = 0,
    val fuel: String = "À vérifier",
    val gearbox: String = "À vérifier",
    val powerHp: Int = 0,
    val askingPrice: Double = 0.0,
    val originCountry: String = "BE",
    val location: String = "",
    val sellerType: String = "UNKNOWN",
    val sourcePlatform: String = "",
    val sourceDomain: String = "",
    val listingUrl: String = "",
    val imageUrl: String = "",
    val sellerPhone: String = "",
    val sellerName: String = "",
    /** Seller e-mail when the advert shows one publicly (dealer pages mostly). */
    val sellerEmail: String = "",
    val summary: String = "",
    val isCommercialOrUtility: Boolean = false,
    val isFreshDrop: Boolean = false,
    /** Epoch millis when this listing was fetched from the source. 0 = unknown. */
    val retrievedAtMs: Long = 0L,
    /** 0..100 score based on extraction method and how many facts were really extracted. */
    val confidenceScore: Int = 55,
    /** How the facts were read: JSON_LD, NEXT_DATA, PORTAL_HTML, SEARCH_RSS, SEARCH_SNIPPET, AI_SEARCH, MANUAL... */
    val extractionMethod: String = "UNKNOWN",
    /** Optional source publication date (RSS pubDate, JSON-LD datePosted). 0 = unknown. */
    val publishedAtMs: Long = 0L,
    /** Other source observations merged into this listing by the deduplication engine. */
    val alternativeSources: List<ListingProvenance> = emptyList(),
    /** True when the listing was present on an earlier same-query scan and missing from the latest one. */
    val isPossiblyExpired: Boolean = false,
    /** Origin type: PLATEFORME, FACEBOOK_MARKETPLACE, FACEBOOK_GROUPE, WHATSAPP... */
    val sourceKind: String = "",
    /** Public group or channel name when the listing comes from Facebook or WhatsApp. */
    val groupName: String = "",
    /** 0..100 scam-risk score: 100 = no visible signal, lower = riskier. */
    val scamScore: Int = 100,
    /** LOW, MODERATE or HIGH (from ListingScamGuard). */
    val scamRiskLevel: String = "",
    /** Human-readable scam signals detected in the listing text or price. */
    val scamFlags: List<String> = emptyList(),
    /** Commercial opportunity score; distinct from the scam score. 0 means not assessed. */
    val commercialScore: Int = 0,
    val commercialLabel: String = "",
    val commercialReasons: List<String> = emptyList(),
    val commercialBreakdown: List<String> = emptyList(),
    val marketMedianPrice: Double? = null,
    val comparableCount: Int = 0,
    val belowMarketPercent: Double? = null,
    val marketComparables: List<LiveMarketComparable> = emptyList(),
    val marketTargetCountry: String = "BE",
    /** First time the app saw this advert (epoch ms, 0 = never recorded). */
    val firstSeenAtMs: Long = 0L,
    /** First price the app saw for this advert, to show the total drop. */
    val initialAskingPrice: Double = 0.0,
    /** Price before the last change seen by the app. */
    val previousAskingPrice: Double = 0.0,
    val lastPriceChangeAtMs: Long = 0L,
    /** Estimated cost to bring the car to [marketTargetCountry] (0 = same country or unknown). */
    val importCostEstimate: Double = 0.0,
    /** Belgian region used for the registration tax (BelgianRegion name), "" outside Belgium. */
    val marketTargetRegion: String = "",
    /** Median days the app saw adverts of the same model before they left the searches (0 = unknown). */
    val modelDaysOnMarketMedian: Int = 0,
    /** Number of adverts of the same model behind [modelDaysOnMarketMedian]. */
    val modelRemovedCount: Int = 0
) {
    val confidenceEnum: DataConfidence
        get() = DataConfidence.fromScore(confidenceScore)

    val hasReliableStructuredData: Boolean
        get() = extractionMethod in listOf("JSON_LD", "NEXT_DATA", "STRUCTURED_API")

    val sourceCount: Int
        get() = 1 + alternativeSources.size

    fun provenance(): ListingProvenance = ListingProvenance(
        sourcePlatform = sourcePlatform,
        sourceDomain = sourceDomain,
        listingUrl = listingUrl,
        retrievedAtMs = retrievedAtMs,
        extractionMethod = extractionMethod,
        confidenceScore = confidenceScore
    )

    fun toVehicle(targetMarginPercent: Double = 15.0): Vehicle {
        val safeOrigin = if (originCountry.uppercase() in listOf("BE", "NL", "LU", "FR", "DE", "ES")) originCountry.uppercase() else "OTHER"
        val euroEstimate = com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine.infer(this)
        val safeAsking = askingPrice.coerceAtLeast(0.0)
        val strategy = com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine.suggestDealStrategy(
            askingPrice = safeAsking,
            targetMarginPercent = targetMarginPercent,
            originCountry = safeOrigin
        )
        val realist = strategy.targetResaleClient
        val prudent = com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine.roundPsychologicalRetailPrice(realist * 0.94)
        val ambitious = com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine.roundPsychologicalRetailPrice(realist * 1.06)

        return Vehicle(
            brand = brand.ifBlank { title.split(" ").firstOrNull() ?: "Véhicule" },
            model = model.ifBlank { title.split(" ").drop(1).take(2).joinToString(" ").ifBlank { "Modèle" } },
            version = version,
            year = if (year in 1950..2035) year else 2020,
            mileageKm = mileageKm.coerceAtLeast(0),
            fuel = fuel.ifBlank { "À vérifier" },
            powerHp = powerHp.coerceAtLeast(0),
            gearbox = gearbox.ifBlank { "À vérifier" },
            euroStandard = com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine.label(euroEstimate),
            originCountry = safeOrigin,
            location = location,
            sellerType = if (sellerType in listOf("PRIVATE", "DEALER", "UNKNOWN")) sellerType else "UNKNOWN",
            askingPrice = safeAsking,
            negotiatedPrice = strategy.recommendedNegotiatedBuy,
            resalePrudent = prudent,
            resaleRealistic = realist,
            resaleAmbitious = ambitious,
            sourcePlatform = sourcePlatform.ifBlank { sourceDomain.ifBlank { "Web Live" } },
            listingUrl = listingUrl,
            imageUrl = imageUrl,
            sellerPhone = sellerPhone,
            sellerName = sellerName,
            missingFields = buildList {
                if (askingPrice <= 0.0) add("Prix demandé")
                if (year !in 1950..2035) add("Année")
                if (mileageKm <= 0) add("Kilométrage")
                add("VIN (17 caractères)")
                if (euroEstimate.norm == com.sentinelledigital.autoflip.domain.marketplace.EuroNorm.INCONNUE) add("Norme Euro")
                if (extractionMethod in listOf("AI_SEARCH", "SEARCH_SNIPPET", "SEARCH_RSS", "UNKNOWN")) {
                    add("Données à confirmer sur l'annonce d'origine")
                }
            }
        )
    }
}

data class LiveWebSearchResult(
    val queryUsed: String,
    val listings: List<LiveWebListing>,
    val verifiedWebSources: List<String>,
    val searchQueriesExecuted: List<String>,
    val sourceReports: List<SourceFetchReport> = emptyList(),
    val duplicatesMerged: Int = 0,
    /** Listings the quality agent took out (off-topic, parts, rentals...), shown on demand. */
    val qualityRemoved: List<com.sentinelledigital.autoflip.domain.engine.QualityRemoval> = emptyList(),
    /** Ids of kept listings the AI part of the quality agent should double-check. */
    val qualitySuspectIds: List<String> = emptyList()
)

