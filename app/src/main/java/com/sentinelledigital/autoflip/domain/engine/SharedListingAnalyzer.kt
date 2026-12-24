package com.sentinelledigital.autoflip.domain.engine

import android.net.Uri
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the text shared to the app from another application (WhatsApp, Facebook...)
 * until the Compose UI consumes it.
 */
object SharedListingIntake {
    private val _pendingText = MutableStateFlow<String?>(null)
    val pendingText: StateFlow<String?> = _pendingText.asStateFlow()

    fun push(raw: String?) {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isNotBlank()) {
            _pendingText.value = cleaned
        }
    }

    fun consume() {
        _pendingText.value = null
    }

    private val _pendingImage = MutableStateFlow<Uri?>(null)

    /** Screenshot of an advert shared from the gallery or right after taking it. */
    val pendingImage: StateFlow<Uri?> = _pendingImage.asStateFlow()

    fun pushImage(uri: Uri?) {
        if (uri != null) _pendingImage.value = uri
    }

    fun consumeImage() {
        _pendingImage.value = null
    }
}

data class SharedListingAssessment(
    val rawText: String,
    val listing: LiveWebListing,
    val scam: ScamAssessment,
    val isSub1000Gem: Boolean,
    val displayPrice: Double
) {
    val alertTitle: String
        get() = if (isSub1000Gem) "Alerte pépite < 1 000 €" else "Annonce partagée analysée"

    val riskLabel: String
        get() = when (scam.riskLevel) {
            RiskLevel.LOW -> "Risque faible"
            RiskLevel.MODERATE -> "Risque moyen"
            RiskLevel.HIGH -> "Risque élevé"
            else -> scam.riskLevel.name
        }
}

/**
 * Analyses an ad text shared from WhatsApp, Facebook or another Android app:
 * local heuristic extraction + deterministic scam scoring + sub-1000 EUR gem alert.
 */
object SharedListingAnalyzer {

    const val GEM_MAX_PRICE = 1000.0

    private val intlPhoneRegex = Regex(
        """(?<!\d)(?:\+|00)(?:32|33|49|31|352|34)[\s.\-]?(?:\(0\)[\s.\-]?)?[1-9](?:[\s.\-]?\d){7,10}(?!\d)"""
    )
    private val nationalPhoneRegex = Regex("""(?<!\d)0[1-9](?:[\s.\-]?\d{2}){4}(?!\d)""")
    private val urlRegex = Regex("""https?://[^\s<>"']+""")

    fun assess(rawText: String, platformHint: String = "Partage Android"): SharedListingAssessment {
        val text = rawText.trim()
        val lower = text.lowercase()
        val sourceKind = when {
            "whatsapp" in lower || "wa.me/" in lower -> "WHATSAPP"
            "facebook" in lower || "fb.me/" in lower || "m.me/" in lower -> "FACEBOOK_GROUPE"
            "t.me/" in lower || "telegram" in lower -> "TELEGRAM"
            else -> ""
        }
        val platform = when (sourceKind) {
            "WHATSAPP" -> "Partage WhatsApp"
            "FACEBOOK_GROUPE" -> "Partage Facebook"
            "TELEGRAM" -> "Partage Telegram"
            else -> platformHint
        }
        val sourceDomain = when (sourceKind) {
            "WHATSAPP" -> "whatsapp.com"
            "FACEBOOK_GROUPE" -> "facebook.com"
            "TELEGRAM" -> "t.me"
            else -> "partage-android"
        }

        val draft = ListingParserEngine.parseFromTextHeuristic(text, platform)
        val v = draft.vehicle
        val brand = v.brand.takeIf { it != "À préciser" } ?: ""
        val model = v.model.takeIf { it != "À préciser" } ?: ""
        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
        val title = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { firstLine }
            .take(90)
            .ifBlank { "Annonce partagée" }
        val phone = extractPhone(text)
        val link = urlRegex.find(text)?.value.orEmpty()

        val listing = LiveWebListing(
            id = "share_${text.hashCode()}",
            title = title,
            brand = brand,
            model = model,
            version = v.version,
            year = if (draft.hasYear) v.year else 0,
            mileageKm = if (draft.hasMileage) v.mileageKm else 0,
            fuel = if (draft.hasFuel) v.fuel else "À vérifier",
            gearbox = if (draft.hasGearbox) v.gearbox else "À vérifier",
            powerHp = if (draft.hasPower) v.powerHp else 0,
            askingPrice = if (draft.hasPrice) v.askingPrice else 0.0,
            originCountry = v.originCountry,
            location = v.location,
            sellerType = v.sellerType,
            sourcePlatform = platform,
            sourceDomain = sourceDomain,
            listingUrl = link,
            sellerPhone = phone,
            summary = text.take(600),
            isCommercialOrUtility = VehicleTaxonomy.isCommercialOrUtility(text),
            extractionMethod = "SHARED_TEXT",
            sourceKind = sourceKind,
            groupName = platform
        )
        val scam = ListingScamGuard.assess(listing, peerMedianPrice = null)
        val annotated = listing.copy(
            scamScore = scam.score,
            scamRiskLevel = scam.riskLevel.name,
            scamFlags = scam.flags
        )
        val price = annotated.askingPrice
        val isGem = price > 0.0 && price < GEM_MAX_PRICE
        return SharedListingAssessment(
            rawText = text,
            listing = annotated,
            scam = scam,
            isSub1000Gem = isGem,
            displayPrice = price
        )
    }

    internal fun extractPhone(raw: String): String {
        val intl = intlPhoneRegex.find(raw)?.value
        val national = nationalPhoneRegex.find(raw)?.value
        return (intl ?: national).orEmpty().trim()
    }
}
