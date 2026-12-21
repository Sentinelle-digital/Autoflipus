package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import java.util.Locale

data class ScamAssessment(
    val score: Int,
    val riskLevel: RiskLevel,
    val flags: List<String>,
    val summary: String
)

/**
 * Deterministic scam-signal scoring for live sourcing listings.
 * It only uses facts visible in the listing (text, price vs. peers, photo, contact, source).
 * It never certifies a listing as safe: a low score means "no visible signal", not "verified".
 */
object ListingScamGuard {

    const val GEM_MAX_PRICE = 1000.0

    /** True for a cheap listing (under 1 000 EUR) that is not flagged HIGH scam risk. */
    fun isUnder1000Gem(listing: LiveWebListing): Boolean =
        listing.askingPrice > 0.0 &&
            listing.askingPrice < GEM_MAX_PRICE &&
            listing.scamRiskLevel != "HIGH"

    private val redFlagPatterns: List<Pair<String, List<String>>> = listOf(
        "Acompte ou paiement demandé avant visite" to listOf(
            "acompte", "virement avant", "western union", "moneygram", "anzahlung",
            "aanbetaling", "señal", "senal", "deposito", "deposit", "vorkasse"
        ),
        "Paiement hors circuit traçable" to listOf(
            "crypto", "bitcoin", "usdt", "paysafecard", "cash app", "mandat cash",
            "espèces uniquement", "especes uniquement", "solo efectivo", "nur bar",
            "alleen contant", "transferencia bancaria directa"
        ),
        "Livraison ou transport payé d'avance" to listOf(
            "transporteur", "shipping", "versand", "expédition", "expedition",
            "envío", "envio", "verzend", "livraison incluse", "livraison payée d'avance",
            "paiement avant livraison", "livraison avant paiement", "envoi avant paiement"
        ),
        "Refus de visite ou d'essai" to listOf(
            "pas de visite", "sans visite", "pas d'essai", "keine besichtigung",
            "keine probefahrt", "geen bezichtiging", "geen proefrit", "no viewing",
            "no test drive", "no se puede ver", "sin ver", "pas sérieux s'abstenir"
        ),
        "Urgence ou pression pour conclure" to listOf(
            "urgent aujourd'hui", "urgent départ", "dernier prix", "sous 24h",
            "premier arrivé", "aujourd'hui seulement", "dringend", "vandaag weg",
            "último precio", "ultimo precio", "hoy mismo"
        ),
        "Kilométrage douteux ou non garanti" to listOf(
            "compteur trafiqué", "km non garanti", "kilométrage non garanti",
            "mileage not guaranteed", "tacho manipul", "kilometraje no garantizado",
            "km niet gegarandeerd"
        ),
        "Contact imposé hors plateforme" to listOf(
            "whatsapp uniquement", "only whatsapp", "solo whatsapp",
            "contact par mail uniquement", "email only", "solo por correo"
        )
    )

    private val brandCleanRegex = Regex("[^a-z0-9]")
    private val phonePrefixRegex = Regex("^\\s*\\+(\\d{1,3})")
    private val hpRegex = Regex("\\b(\\d{3,4})\\s*(?:ch|cv|hp|ps)\\b", RegexOption.IGNORE_CASE)
    private val yearRegex = Regex("\\b(?:19[89]\\d|20[0-3]\\d)\\b")
    private val kmRegex = Regex("\\b(\\d{1,3}(?:[ .\\u00A0,]\\d{3})+|\\d{5,6})\\s*(?:km|kms|kilomet(?:re|er|ros))\\b", RegexOption.IGNORE_CASE)

    fun assess(
        listing: LiveWebListing,
        peerMedianPrice: Double? = null
    ): ScamAssessment {
        var score = 100
        val flags = mutableListOf<String>()
        val haystack = "${listing.title} ${listing.version} ${listing.summary}"
            .lowercase(Locale.ROOT)

        redFlagPatterns.forEach { (label, keywords) ->
            if (keywords.any { it in haystack }) {
                flags += label
                score -= 24
            }
        }

        if (peerMedianPrice != null && peerMedianPrice > 0.0 && listing.askingPrice > 0.0) {
            val ratio = listing.askingPrice / peerMedianPrice
            if (ratio <= 0.60) {
                flags += "Prix anormalement bas (-${((1.0 - ratio) * 100).toInt()} % vs médiane comparable)"
                score -= 28
            } else if (ratio <= 0.78) {
                flags += "Prix nettement sous la médiane comparable"
                score -= 14
            }
        }

        // A shared text (WhatsApp/Facebook) never carries the photo: do not penalise it for that.
        if (listing.imageUrl.isBlank() && listing.extractionMethod != "SHARED_TEXT") {
            flags += "Aucune photo vérifiable"
            score -= 8
        }
        if (listing.sellerPhone.isBlank() && listing.sellerName.isBlank()) {
            flags += "Aucun contact vendeur public"
            score -= 4
        }
        if (listing.sourceDomain.isBlank()) {
            flags += "Source web non identifiable"
            score -= 15
        }

        if (listing.year !in 1950..2035) {
            flags += "Année du véhicule manquante ou non reconnue"
            score -= 6
        }
        if (listing.mileageKm <= 0) {
            flags += "Kilométrage non communiqué"
            score -= 6
        }
        val descriptionText = listing.summary.trim()
        if (descriptionText.length < 24 && listing.extractionMethod in listOf("PORTAL_HTML", "JSON_LD", "NEXT_DATA", "STRUCTURED_API")) {
            flags += "Description très courte : état et historique non documentés"
            score -= 7
        }
        val phoneDigits = listing.sellerPhone.filter(Char::isDigit)
        if (listing.sellerPhone.isNotBlank() && (phoneDigits.length !in 7..15 || listing.sellerPhone.any { it.isLetter() })) {
            flags += "Téléphone affiché au format incohérent"
            score -= 12
        }
        val internationalCode = phonePrefixRegex.find(listing.sellerPhone)?.groupValues?.getOrNull(1)
        val expectedCodes = mapOf("BE" to setOf("32"), "NL" to setOf("31"), "LU" to setOf("352"), "FR" to setOf("33"), "DE" to setOf("49"), "ES" to setOf("34"))
        val expected = expectedCodes[listing.originCountry.uppercase(Locale.ROOT)]
        if (internationalCode != null && expected != null && listing.sourceDomain.isNotBlank() && expected.none { internationalCode.startsWith(it) }) {
            flags += "Indicatif téléphone différent du pays annoncé (à confirmer)"
            score -= 5
        }
        val hp = hpRegex.find(haystack)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (hp != null && hp !in 20..1500) {
            flags += "Puissance annoncée inhabituelle : vérifier la fiche technique"
            score -= 8
        }

        val explicitYears = yearRegex.findAll(listing.summary)
            .mapNotNull { it.value.toIntOrNull() }.distinct().toList()
        if (listing.year in 1950..2035 && explicitYears.isNotEmpty() && explicitYears.none { kotlin.math.abs(it - listing.year) <= 1 }) {
            flags += "Année du champ véhicule en contradiction avec le texte de l'annonce"
            score -= 10
        }
        val explicitKm = kmRegex
            .findAll(haystack).mapNotNull { match -> match.groupValues[1].filter(Char::isDigit).toIntOrNull() }
            .filter { it in 1_000..2_000_000 }.toList()
        if (listing.mileageKm > 0 && explicitKm.any { kotlin.math.abs(it - listing.mileageKm) > maxOf(5_000, (listing.mileageKm * .20).toInt()) }) {
            flags += "Kilométrage du champ véhicule en contradiction avec le texte de l'annonce"
            score -= 12
        }
        val normalizedSummary = listing.summary.lowercase(Locale.ROOT)
        val summarySaysDiesel = listOf("diesel", "gasoil", "gazole", "t diesel").any { it in normalizedSummary }
        val summarySaysPetrol = listOf("essence", "benzine", "benzin", "gasolina", "petrol").any { it in normalizedSummary }
        val listingDiesel = listOf("diesel", "gasoil", "gazole").any { it in listing.fuel.lowercase(Locale.ROOT) }
        val listingPetrol = listOf("essence", "benzine", "benzin", "gasolina", "petrol").any { it in listing.fuel.lowercase(Locale.ROOT) }
        if ((summarySaysDiesel && listingPetrol) || (summarySaysPetrol && listingDiesel)) {
            flags += "Carburant du champ véhicule en contradiction avec la description"
            score -= 10
        }
        val summaryAuto = listOf("automatique", "automatic", "automaat", "automática", "dsg", "cvt").any { it in normalizedSummary }
        val summaryManual = listOf("manuelle", "manual", "handgeschakeld", "schaltgetriebe", "bvm").any { it in normalizedSummary }
        val listingAuto = listOf("auto", "dsg", "dct", "cvt").any { it in listing.gearbox.lowercase(Locale.ROOT) }
        val listingManual = listOf("manuel", "manual", "handgeschakeld", "schalt").any { it in listing.gearbox.lowercase(Locale.ROOT) }
        if ((summaryAuto && listingManual) || (summaryManual && listingAuto)) {
            flags += "Boîte du champ véhicule en contradiction avec la description"
            score -= 8
        }

        val clamped = score.coerceIn(0, 100)
        val level = when {
            clamped >= 80 -> RiskLevel.LOW
            clamped >= 55 -> RiskLevel.MODERATE
            else -> RiskLevel.HIGH
        }
        val summary = if (flags.isEmpty()) {
            "Aucun signal d'arnaque visible dans l'annonce. Vérifications sur place restent obligatoires."
        } else {
            "Signaux à vérifier avant tout engagement : ${flags.joinToString(" ; ")}"
        }
        return ScamAssessment(clamped, level, flags, summary)
    }

    private fun brandKey(listing: LiveWebListing): String =
        listing.brand.lowercase(Locale.ROOT).replace(brandCleanRegex, "")

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /**
     * Annotates each listing with a scam score, risk level and flags.
     * Peer medians are computed on the same fetched result set (same brand, at least 3 peers).
     */
    fun annotateAll(listings: List<LiveWebListing>): List<LiveWebListing> {
        val priced = listings.filter { it.askingPrice >= 400.0 }
        // Brand keys and prices are computed once instead of once per listing pair.
        val pricedByBrand = priced.groupBy { brandKey(it) }
        val allPriced = priced.map { it.id to it.askingPrice }
        return listings.map { listing ->
            val key = brandKey(listing)
            val sameBrandPeers = if (key.isBlank()) {
                emptyList()
            } else {
                pricedByBrand[key].orEmpty().filter { it.id != listing.id }
            }
            val peerMedian = if (sameBrandPeers.size >= 3) {
                median(sameBrandPeers.map { it.askingPrice })
            } else {
                val broadPeers = allPriced.filter { it.first != listing.id }
                if (broadPeers.size >= 5) median(broadPeers.map { it.second }) else null
            }
            val assessment = assess(listing, peerMedian)
            listing.copy(
                scamScore = assessment.score,
                scamRiskLevel = assessment.riskLevel.name,
                scamFlags = assessment.flags
            )
        }
    }
}
