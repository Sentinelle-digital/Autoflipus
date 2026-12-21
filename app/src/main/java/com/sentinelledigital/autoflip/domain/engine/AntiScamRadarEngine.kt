package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.RiskRecommendation
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck

enum class ScamFlag(
    val key: String,
    val label: String,
    val penalty: Int,
    val motif: String
) {
    ABNORMALLY_LOW_PRICE(
        key = "abnormally_low_price",
        label = "Prix beaucoup plus bas que les autres annonces",
        penalty = 20,
        motif = "Prix demandé bien plus bas (>25 %) que le prix courant des annonces similaires."
    ),
    DEPOSIT_BEFORE_VISIT(
        key = "deposit_before_visit",
        label = "Demande d'acompte avant visite",
        penalty = 30,
        motif = "Le vendeur réclame un versement ou acompte avant toute inspection physique."
    ),
    OFF_PLATFORM_PAYMENT(
        key = "off_platform_payment",
        label = "Paiement hors circuit traçable",
        penalty = 25,
        motif = "Demande de paiement en espèces non justifié, crypto ou virement tiers non vérifié."
    ),
    REFUSES_PHYSICAL_VISIT(
        key = "refuses_visit",
        label = "Refus de visite physique",
        penalty = 30,
        motif = "Impossible d'examiner le véhicule sur place avant engagement."
    ),
    REFUSES_TEST_DRIVE(
        key = "refuses_test_drive",
        label = "Refus d'essai routier",
        penalty = 18,
        motif = "Le vendeur refuse un essai sur route (risque mécanique ou administratif)."
    ),
    VIN_MISSING_OR_INVALID(
        key = "vin_invalid",
        label = "Numéro de châssis (VIN) absent ou incohérent",
        penalty = 15,
        motif = "Numéro de châssis (VIN) non communiqué ou au mauvais format (17 caractères)."
    ),
    DOCUMENTS_MISSING(
        key = "documents_missing",
        label = "Documents de bord manquants",
        penalty = 15,
        motif = "Certificat d'immatriculation, conformité COC ou factures absents."
    ),
    SELLER_IDENTITY_MISMATCH(
        key = "seller_identity_mismatch",
        label = "Identité vendeur incohérente avec les documents",
        penalty = 25,
        motif = "Le nom sur la carte grise / facture ne correspond pas au vendeur sans mandat clair."
    ),
    CAR_PASS_MISSING_OR_DOUBTFUL(
        key = "car_pass_missing",
        label = "Car-Pass absent ou douteux (BE)",
        penalty = 15,
        motif = "Absence de Car-Pass valide ou rupture suspecte dans le relevé kilométrique."
    ),
    GENERIC_OR_DUPLICATE_PHOTOS(
        key = "generic_photos",
        label = "Photos génériques ou dupliquées",
        penalty = 10,
        motif = "Visuels catalogue, filigranes tiers ou photos issues d'autres annonces."
    ),
    EXCESSIVE_PRESSURE(
        key = "excessive_pressure",
        label = "Pression excessive pour conclure vite",
        penalty = 12,
        motif = "Urgence artificielle invoquée pour court-circuiter les vérifications."
    ),
    DOUBTFUL_DELIVERY_CARRIER(
        key = "doubtful_delivery",
        label = "Transporteur ou livraison à distance douteuse",
        penalty = 25,
        motif = "Proposition d'envoi par transporteur tiers contre paiement préalable."
    ),
    INCONSISTENT_HISTORY(
        key = "inconsistent_history",
        label = "Historique du véhicule incohérent",
        penalty = 18,
        motif = "Kilométrage, entretiens, date de mise en circulation ou équipements contradictoires."
    ),
    ABROAD_DOUBTFUL_PAYMENT(
        key = "abroad_doubtful_payment",
        label = "Véhicule à l'étranger avec paiement douteux",
        penalty = 25,
        motif = "Le véhicule est présenté à l'étranger avec transport ou paiement à distance avant inspection."
    ),
    SUSPICIOUS_MILEAGE(
        key = "suspicious_mileage",
        label = "Kilométrage suspect ou non garanti",
        penalty = 16,
        motif = "L'annonce signale un kilométrage non garanti, un compteur douteux ou incohérent."
    ),
    CONTRADICTORY_INFO(
        key = "contradictory_info",
        label = "Informations contradictoires dans l'annonce",
        penalty = 14,
        motif = "Plusieurs informations de l'annonce se contredisent (année, carburant, boîte, prix)."
    ),
    PHOTOS_DESCRIPTION_MISMATCH(
        key = "photos_description_mismatch",
        label = "Incohérence possible entre photos et description",
        penalty = 8,
        motif = "La cohérence entre les photos et la description doit être contrôlée manuellement."
    )
}

data class ChecklistTemplate(
    val key: String,
    val label: String
)

data class VigilanceEvaluation(
    val vigilanceScore: Int,
    val riskLevel: RiskLevel,
    val recommendation: RiskRecommendation,
    val detectedFlags: List<String>,
    val triggeredMotifs: List<String>,
    val pendingVerifications: List<String>
)

enum class FindingStatus(val label: String) {
    VERIFIED("Vérifié"),
    UNVERIFIED("À vérifier"),
    ANOMALY_DETECTED("Problème repéré")
}

data class RiskFinding(
    val key: String,
    val risk: String,
    val evidence: String,
    val severity: RiskLevel,
    val verificationToDo: String,
    val status: FindingStatus
)

data class AntiScamReport(
    val vigilanceScore: Int,
    val riskLevel: RiskLevel,
    val recommendation: RiskRecommendation,
    val findings: List<RiskFinding>,
    val activeFlagKeys: List<String>,
    val pendingVerifications: List<String>,
    val elementsAvailable: List<String>,
    val disclaimer: String
)

/**
 * Détection déterministe des signaux d'arnaque (acompte, pression, documents absents…) et
 * génération de la checklist de vérification affichée sur la fiche véhicule.
 */
object AntiScamRadarEngine {

    val standardChecklist: List<ChecklistTemplate> = listOf(
        ChecklistTemplate("seen_physically", "Voiture vue en vrai"),
        ChecklistTemplate("vin_on_vehicle", "Numéro de châssis vérifié sur la voiture"),
        ChecklistTemplate("vin_vs_docs", "Numéro de châssis comparé aux documents"),
        ChecklistTemplate("car_pass_checked", "Car-Pass contrôlé"),
        ChecklistTemplate("registration_checked", "Carte grise vérifiée"),
        ChecklistTemplate("seller_identity_checked", "Identité du vendeur contrôlée"),
        ChecklistTemplate("history_invoices_checked", "Historique et factures consultés"),
        ChecklistTemplate("test_drive_done", "Essai sur route réalisé"),
        ChecklistTemplate("independent_inspection", "Contrôle par un tiers effectué")
    )

    fun isValidVinFormat(vin: String): Boolean {
        val cleaned = vin.trim().uppercase()
        if (cleaned.length != 17) return false
        return cleaned.all { ch -> ch in '0'..'9' || (ch in 'A'..'Z' && ch !in setOf('I', 'O', 'Q')) }
    }

    fun autoDetectFlags(
        vehicle: Vehicle,
        marketMedianPrice: Double?,
        rawListingText: String = ""
    ): Set<String> {
        val flags = mutableSetOf<String>()
        val lower = rawListingText.lowercase()

        if (marketMedianPrice != null && marketMedianPrice > 0.0 && vehicle.askingPrice > 0.0) {
            if (vehicle.askingPrice < marketMedianPrice * 0.75) {
                flags += ScamFlag.ABNORMALLY_LOW_PRICE.key
            }
        }
        if (vehicle.vin.isBlank() || !isValidVinFormat(vehicle.vin)) {
            flags += ScamFlag.VIN_MISSING_OR_INVALID.key
        }
        if (vehicle.originCountry == "BE" && ("car-pass" !in lower && "carpass" !in lower) && rawListingText.isNotBlank()) {
            flags += ScamFlag.CAR_PASS_MISSING_OR_DOUBTFUL.key
        }
        if (listOf("acompte", "virement avant", "western union", "anzahlung").any { it in lower }) {
            flags += ScamFlag.DEPOSIT_BEFORE_VISIT.key
        }
        if (listOf("transporteur", "livraison", "mandataire inconnu", "shipping").any { it in lower }) {
            flags += ScamFlag.DOUBTFUL_DELIVERY_CARRIER.key
        }
        if (listOf("urgent aujourd'hui", "premier arrivé", "urgent départ", "dernier prix", "aujourd'hui seulement", "sous 24h").any { it in lower }) {
            flags += ScamFlag.EXCESSIVE_PRESSURE.key
        }
        if (listOf("crypto", "bitcoin", "usdt", "espèces uniquement", "especes uniquement", "mandat cash", "paysafecard", "cash app", "paiement hors circuit").any { it in lower }) {
            flags += ScamFlag.OFF_PLATFORM_PAYMENT.key
        }
        if (listOf("pas de visite", "impossible de visiter", "aucune visite", "keine besichtigung", "geen bezichtiging").any { it in lower }) {
            flags += ScamFlag.REFUSES_PHYSICAL_VISIT.key
        }
        if (listOf("pas d'essai", "sans essai", "keine probefahrt", "geen proefrit", "no test drive").any { it in lower }) {
            flags += ScamFlag.REFUSES_TEST_DRIVE.key
        }
        if (listOf("compteur trafiqué", "compteur douteux", "km non garanti", "kilométrage non garanti", "mileage not guaranteed", "tacho manipul").any { it in lower }) {
            flags += ScamFlag.SUSPICIOUS_MILEAGE.key
        }
        if (listOf("transporteur", "livraison", "shipping", "versand", "expédition", "expedition").any { it in lower } &&
            listOf("étranger", "etranger", "ausland", "allemagne", "deutschland", "espagne", "italie", "pologne", "roumanie").any { it in lower } &&
            listOf("acompte", "anzahlung", "virement", "paiement", "payment", "western union", "crypto").any { it in lower }
        ) {
            flags += ScamFlag.ABROAD_DOUBTFUL_PAYMENT.key
        }
        if (vehicle.vin.isNotBlank() && !isValidVinFormat(vehicle.vin)) {
            flags += ScamFlag.VIN_MISSING_OR_INVALID.key
        }
        return flags
    }

    /**
     * Builds a readable risk table: detected risk, evidence, severity, verification to do, status.
     * Status is never "verified" unless the user actually completed the field check.
     */
    fun analyze(
        vehicle: Vehicle,
        rawListingText: String = "",
        marketMedianPrice: Double? = null,
        checks: List<VehicleCheck> = emptyList(),
        activeFlagsOverride: Set<String>? = null
    ): AntiScamReport {
        val activeFlags = activeFlagsOverride ?: autoDetectFlags(vehicle, marketMedianPrice, rawListingText)
        val checksForEval = if (checks.isEmpty()) {
            standardChecklist.map { VehicleCheck(vehicleId = vehicle.id, checkKey = it.key, label = it.label, completed = false) }
        } else checks
        val eval = evaluate(activeFlags, checksForEval)
        val lower = rawListingText.lowercase()

        val findings = mutableListOf<RiskFinding>()
        val elementsAvailable = mutableListOf<String>()

        // 1. Detected anomalies, each with the factual element that triggered it.
        ScamFlag.entries.filter { it.key in activeFlags }.forEach { flag ->
            findings += RiskFinding(
                key = flag.key,
                risk = flag.label,
                evidence = evidenceFor(flag, vehicle, rawListingText, marketMedianPrice, lower),
                severity = severityFor(flag),
                verificationToDo = verificationFor(flag, vehicle),
                status = FindingStatus.ANOMALY_DETECTED
            )
        }

        // 2. Facts really available in the data (never called verified by the app itself).
        if (isValidVinFormat(vehicle.vin)) {
            elementsAvailable += "VIN fourni au format valide (${vehicle.vin.uppercase()})"
            findings += RiskFinding(
                key = "vin_format",
                risk = "Format du numéro de châssis (VIN)",
                evidence = "VIN ${vehicle.vin.uppercase()} : format 17 caractères conforme",
                severity = RiskLevel.LOW,
                verificationToDo = "Comparer le numéro de châssis à la voiture et aux documents",
                status = FindingStatus.UNVERIFIED
            )
        } else {
            elementsAvailable += "Aucun numéro de châssis valide disponible"
        }
        if (marketMedianPrice != null && marketMedianPrice > 0.0) {
            elementsAvailable += "Prix comparé à un prix courant de $marketMedianPrice €"
        } else {
            elementsAvailable += "Aucun prix courant de comparaison disponible"
        }
        if (rawListingText.contains("car-pass", ignoreCase = true) || rawListingText.contains("carpass", ignoreCase = true)) {
            elementsAvailable += "Mention Car-Pass présente dans l'annonce (non contrôlée)"
            findings += RiskFinding(
                key = "car_pass_claim",
                risk = "Car-Pass mentionné dans l'annonce",
                evidence = "Le texte de l'annonce mentionne le Car-Pass",
                severity = RiskLevel.LOW,
                verificationToDo = "Demander le Car-Pass original et vérifier la cohérence du kilométrage",
                status = FindingStatus.UNVERIFIED
            )
        }
        if (vehicle.sellerName.isNotBlank() || vehicle.sellerPhone.isNotBlank()) {
            elementsAvailable += "Contact vendeur fourni (identité non vérifiée)"
            findings += RiskFinding(
                key = "seller_identity",
                risk = "Identité du vendeur",
                evidence = listOf(vehicle.sellerName, vehicle.sellerPhone).filter { it.isNotBlank() }.joinToString(" • "),
                severity = RiskLevel.MODERATE,
                verificationToDo = "Comparer le nom du vendeur avec la carte grise et une pièce d'identité",
                status = FindingStatus.UNVERIFIED
            )
        }
        findings += RiskFinding(
            key = "photos_coherence",
            risk = "Photos et description se correspondent-elles ?",
            evidence = if (vehicle.imageUrl.startsWith("http")) "Une photo est disponible mais n'est pas analysée automatiquement" else "Aucune photo vérifiable",
            severity = RiskLevel.LOW,
            verificationToDo = "Comparer les photos à la description et demander des photos datées (plaque, compteur, VIN)",
            status = FindingStatus.UNVERIFIED
        )

        // 3. Field checklist: verified only when the user actually checked it.
        checksForEval.forEach { check ->
            val done = check.completed
            findings += RiskFinding(
                key = "check_${check.checkKey}",
                risk = check.label,
                evidence = if (done) "Contrôlé sur place (coché par toi)" else "Pas encore vérifié",
                severity = if (done) RiskLevel.LOW else RiskLevel.MODERATE,
                verificationToDo = if (done) "—" else check.label.replaceFirstChar { it.uppercase() },
                status = if (done) FindingStatus.VERIFIED else FindingStatus.UNVERIFIED
            )
        }

        return AntiScamReport(
            vigilanceScore = eval.vigilanceScore,
            riskLevel = eval.riskLevel,
            recommendation = eval.recommendation,
            findings = findings,
            activeFlagKeys = eval.detectedFlags,
            pendingVerifications = eval.pendingVerifications,
            elementsAvailable = elementsAvailable,
            disclaimer = "Analyse automatique à partir des seuls éléments disponibles. Elle ne certifie ni la voiture ni le vendeur : l'achat reste sous ta responsabilité."
        )
    }

    private fun severityFor(flag: ScamFlag): RiskLevel = when {
        flag.penalty >= 25 -> RiskLevel.HIGH
        flag.penalty >= 14 -> RiskLevel.MODERATE
        else -> RiskLevel.LOW
    }

    private fun evidenceFor(
        flag: ScamFlag,
        vehicle: Vehicle,
        rawListingText: String,
        marketMedianPrice: Double?,
        lower: String
    ): String = when (flag) {
        ScamFlag.ABNORMALLY_LOW_PRICE -> {
            if (marketMedianPrice != null && marketMedianPrice > 0.0) {
                "Prix demandé ${vehicle.askingPrice.toInt()} € contre une médiane de ${marketMedianPrice.toInt()} €"
            } else "Prix demandé ${vehicle.askingPrice.toInt()} € très bas"
        }
        ScamFlag.VIN_MISSING_OR_INVALID ->
            if (vehicle.vin.isBlank()) "Aucun VIN dans l'annonce" else "VIN fourni invalide : ${vehicle.vin.take(40)}"
        ScamFlag.CAR_PASS_MISSING_OR_DOUBTFUL ->
            "Aucune mention Car-Pass dans une annonce belge"
        ScamFlag.SELLER_IDENTITY_MISMATCH ->
            "Vendeur déclaré : ${vehicle.sellerName.ifBlank { "non renseigné" }}"
        ScamFlag.SUSPICIOUS_MILEAGE ->
            "Kilométrage annoncé : ${vehicle.mileageKm} km"
        else -> matchedKeywordEvidence(lower, flag.key)
    }

    private fun matchedKeywordEvidence(lower: String, flagKey: String): String {
        val keywords = when (flagKey) {
            ScamFlag.DEPOSIT_BEFORE_VISIT.key -> listOf("acompte", "virement avant", "western union", "anzahlung")
            ScamFlag.OFF_PLATFORM_PAYMENT.key -> listOf("crypto", "bitcoin", "usdt", "espèces uniquement", "mandat cash", "paysafecard", "cash app", "paiement hors circuit")
            ScamFlag.REFUSES_PHYSICAL_VISIT.key -> listOf("pas de visite", "impossible de visiter", "aucune visite", "keine besichtigung")
            ScamFlag.REFUSES_TEST_DRIVE.key -> listOf("pas d'essai", "sans essai", "keine probefahrt", "geen proefrit")
            ScamFlag.EXCESSIVE_PRESSURE.key -> listOf("urgent aujourd'hui", "premier arrivé", "urgent départ", "dernier prix", "sous 24h")
            ScamFlag.DOUBTFUL_DELIVERY_CARRIER.key -> listOf("transporteur", "livraison", "shipping", "versand")
            ScamFlag.ABROAD_DOUBTFUL_PAYMENT.key -> listOf("étranger", "allemagne", "espagne", "italie", "pologne", "roumanie", "transporteur", "acompte", "virement")
            ScamFlag.GENERIC_OR_DUPLICATE_PHOTOS.key -> listOf("photo", "image", "illustration")
            ScamFlag.INCONSISTENT_HISTORY.key -> listOf("historique", "entretien", "km")
            ScamFlag.DOCUMENTS_MISSING.key -> listOf("carte grise", "facture", "coc")
            else -> emptyList()
        }
        val found = keywords.filter { it in lower }
        return if (found.isNotEmpty()) "Termes relevés dans l'annonce : ${found.joinToString(", ")}" else "Signal déclaré manuellement"
    }

    private fun verificationFor(flag: ScamFlag, vehicle: Vehicle): String = when (flag) {
        ScamFlag.ABNORMALLY_LOW_PRICE -> "Comparer à des annonces comparables et vérifier l'état réel avant toute offre"
        ScamFlag.DEPOSIT_BEFORE_VISIT -> "Refuser tout versement avant visite physique et essai"
        ScamFlag.OFF_PLATFORM_PAYMENT -> "Payer uniquement par virement bancaire traçable après livraison des documents"
        ScamFlag.REFUSES_PHYSICAL_VISIT -> "Exiger une visite sur place ou faire inspecter le véhicule par un tiers"
        ScamFlag.REFUSES_TEST_DRIVE -> "Exiger un essai routier avec assurance avant achat"
        ScamFlag.VIN_MISSING_OR_INVALID -> "Demander le VIN 17 caractères et le comparer aux documents"
        ScamFlag.DOCUMENTS_MISSING -> "Demander carte grise, facture, COC et Car-Pass"
        ScamFlag.SELLER_IDENTITY_MISMATCH -> "Vérifier pièce d'identité et mandat de vente"
        ScamFlag.CAR_PASS_MISSING_OR_DOUBTFUL -> "Demander le Car-Pass pour un véhicule belge"
        ScamFlag.GENERIC_OR_DUPLICATE_PHOTOS -> "Demander des photos datées et une preuve de présence du véhicule"
        ScamFlag.EXCESSIVE_PRESSURE -> "Prendre le temps des vérifications, ignorer l'urgence annoncée"
        ScamFlag.DOUBTFUL_DELIVERY_CARRIER -> "Refuser la livraison payée d'avance par transporteur"
        ScamFlag.INCONSISTENT_HISTORY -> "Croiser kilométrage, entretien et historique administratif"
        ScamFlag.ABROAD_DOUBTFUL_PAYMENT -> "Se déplacer ou mandater un inspecteur avant tout paiement"
        ScamFlag.SUSPICIOUS_MILEAGE -> "Vérifier le kilométrage via Car-Pass, contrôle technique et factures"
        ScamFlag.CONTRADICTORY_INFO -> "Demander copies des documents et clarifier les contradictions"
        ScamFlag.PHOTOS_DESCRIPTION_MISMATCH -> "Comparer chaque photo à la description écrite"
    }

    fun evaluate(
        activeFlagKeys: Set<String>,
        checks: List<VehicleCheck>
    ): VigilanceEvaluation {
        val activeFlags = ScamFlag.entries.filter { it.key in activeFlagKeys }
        val totalPenalty = activeFlags.sumOf { it.penalty }

        val completedCount = checks.count { it.completed }
        val totalChecks = standardChecklist.size.coerceAtLeast(1)
        // Base 90 so an unverified vehicle always starts with verification headroom up to 100
        val verificationBonus = ((completedCount.toDouble() / totalChecks) * 10.0).toInt()
        val rawScore = (90 + verificationBonus - totalPenalty).coerceIn(0, 100)

        val hasCriticalFlag = activeFlags.any {
            it == ScamFlag.DEPOSIT_BEFORE_VISIT ||
                it == ScamFlag.REFUSES_PHYSICAL_VISIT ||
                it == ScamFlag.DOUBTFUL_DELIVERY_CARRIER ||
                it == ScamFlag.SELLER_IDENTITY_MISMATCH
        }

        val riskLevel = when {
            hasCriticalFlag || rawScore < 50 -> RiskLevel.HIGH
            rawScore < 78 || activeFlags.isNotEmpty() -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }

        val recommendation = when {
            hasCriticalFlag || rawScore < 50 -> RiskRecommendation.HOLD
            completedCount < 5 || activeFlags.isNotEmpty() -> RiskRecommendation.VERIFY
            else -> RiskRecommendation.PROCEED
        }

        val pending = checks
            .filter { !it.completed }
            .map { it.label }
            .ifEmpty {
                if (checks.isEmpty()) standardChecklist.map { it.label } else emptyList()
            }

        return VigilanceEvaluation(
            vigilanceScore = rawScore,
            riskLevel = riskLevel,
            recommendation = recommendation,
            detectedFlags = activeFlags.map { it.key },
            triggeredMotifs = activeFlags.map { it.motif },
            pendingVerifications = pending
        )
    }
}
