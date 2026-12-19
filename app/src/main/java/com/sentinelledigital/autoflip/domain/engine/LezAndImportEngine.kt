package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.Vehicle

enum class LezStatus(val label: String) {
    ALLOWED("Autorisé"),
    RESTRICTED("Restreint / Interdit"),
    TO_VERIFY("À vérifier")
}

data class CityLezResult(
    val city: String,
    val status: LezStatus,
    val explanation: String,
    val officialSourceName: String,
    val officialSourceUrl: String
)

data class ImportChecklistResult(
    val originCountry: String,
    val targetCountry: String,
    val estimatedFeesRange: String,
    val formalities: List<String>,
    val officialSourceUrl: String,
    val verificationDate: String
)

object LezAndImportEngine {

    const val VERIFICATION_DATE = "2026-12-13"
    /** Marker for checklists not yet checked against the official source. */
    const val UNVERIFIED = ""

    fun evaluateBelgianLez(vehicle: Vehicle): List<CityLezResult> {
        val fuel = vehicle.fuel.lowercase()
        val euro = vehicle.euroStandard.uppercase().trim()

        val isElectricOrHydrogen = "électrique" in fuel || "electric" in fuel || "hydrog" in fuel
        val isDiesel = "diesel" in fuel
        val isPetrolOrHybrid = "essence" in fuel || "petrol" in fuel || "benzin" in fuel || "hybride" in fuel || "phev" in fuel || "lpg" in fuel || "cng" in fuel

        val euroNumber = Regex("EURO\\s*([1-6])").find(euro)?.groupValues?.get(1)?.toIntOrNull()
        val isEuro6dOrHigher = "6D" in euro || "6E" in euro || "EURO 7" in euro

        val brusselsStatus: LezStatus
        val brusselsNote: String
        val antwerpStatus: LezStatus
        val antwerpNote: String
        val ghentStatus: LezStatus
        val ghentNote: String

        when {
            isElectricOrHydrogen -> {
                brusselsStatus = LezStatus.ALLOWED
                brusselsNote = "Véhicule zéro émission autorisé sans restriction."
                antwerpStatus = LezStatus.ALLOWED
                antwerpNote = "Véhicule zéro émission autorisé."
                ghentStatus = LezStatus.ALLOWED
                ghentNote = "Véhicule zéro émission autorisé."
            }
            euroNumber == null -> {
                brusselsStatus = LezStatus.TO_VERIFY
                brusselsNote = "Norme Euro non renseignée ou incertaine — vérifier sur le certificat de conformité (COC) et le simulateur officiel."
                antwerpStatus = LezStatus.TO_VERIFY
                antwerpNote = "Norme Euro manquante — contrôle requis via plaque/VIN."
                ghentStatus = LezStatus.TO_VERIFY
                ghentNote = "Norme Euro manquante — contrôle requis avant achat."
            }
            isDiesel -> {
                if (euroNumber <= 5) {
                    brusselsStatus = LezStatus.RESTRICTED
                    brusselsNote = "Diesel Euro $euroNumber soumis aux restrictions LEZ Bruxelles (interdiction/transition 2025-2026) — vérifier dérogation ou échéance exacte."
                    antwerpStatus = LezStatus.TO_VERIFY
                    antwerpNote = "Diesel Euro $euroNumber : calendrier d'interdiction/pass payant évolutif — vérifier sur le portail officiel d'Anvers."
                    ghentStatus = LezStatus.TO_VERIFY
                    ghentNote = "Diesel Euro $euroNumber : vérifier l'accès journalier / calendrier Gand."
                } else {
                    brusselsStatus = if (isEuro6dOrHigher) LezStatus.ALLOWED else LezStatus.TO_VERIFY
                    brusselsNote = if (isEuro6dOrHigher) "Diesel Euro 6d/6e autorisé en 2026 (vérifier calendrier 2028+)." else "Diesel Euro 6 (sous-norme non précisée : 6b/6c vs 6d) — vérifier code V.9 sur la carte grise."
                    antwerpStatus = if (isEuro6dOrHigher) LezStatus.ALLOWED else LezStatus.TO_VERIFY
                    antwerpNote = if (isEuro6dOrHigher) "Diesel Euro 6d autorisé." else "Préciser la sous-norme Euro 6 sur le certificat d'immatriculation."
                    ghentStatus = if (isEuro6dOrHigher) LezStatus.ALLOWED else LezStatus.TO_VERIFY
                    ghentNote = if (isEuro6dOrHigher) "Diesel Euro 6d autorisé." else "Préciser la sous-norme Euro 6 avant immatriculation."
                }
            }
            isPetrolOrHybrid -> {
                if (euroNumber <= 2) {
                    brusselsStatus = LezStatus.RESTRICTED
                    brusselsNote = "Essence Euro $euroNumber interdite en LEZ Bruxelles."
                    antwerpStatus = LezStatus.RESTRICTED
                    antwerpNote = "Essence Euro $euroNumber restreinte en LEZ Anvers."
                    ghentStatus = LezStatus.RESTRICTED
                    ghentNote = "Essence Euro $euroNumber restreinte en LEZ Gand."
                } else if (euroNumber == 3) {
                    brusselsStatus = LezStatus.TO_VERIFY
                    brusselsNote = "Essence Euro 3 : restrictions actives depuis 2025/2026 — vérifier échéance exacte sur lez.brussels."
                    antwerpStatus = LezStatus.TO_VERIFY
                    antwerpNote = "Essence Euro 3 : vérifier conditions d'accès 2026 à Anvers."
                    ghentStatus = LezStatus.TO_VERIFY
                    ghentNote = "Essence Euro 3 : vérifier conditions d'accès 2026 à Gand."
                } else {
                    brusselsStatus = LezStatus.ALLOWED
                    brusselsNote = "Essence/Hybride Euro $euroNumber autorisée en 2026 (sous réserve de confirmation carte grise)."
                    antwerpStatus = LezStatus.ALLOWED
                    antwerpNote = "Essence/Hybride Euro $euroNumber autorisée."
                    ghentStatus = LezStatus.ALLOWED
                    ghentNote = "Essence/Hybride Euro $euroNumber autorisée."
                }
            }
            else -> {
                brusselsStatus = LezStatus.TO_VERIFY
                brusselsNote = "Motorisation ou carburant à vérifier."
                antwerpStatus = LezStatus.TO_VERIFY
                antwerpNote = "Motorisation ou carburant à vérifier."
                ghentStatus = LezStatus.TO_VERIFY
                ghentNote = "Motorisation ou carburant à vérifier."
            }
        }

        return listOf(
            CityLezResult(
                city = "Bruxelles (LEZ)",
                status = brusselsStatus,
                explanation = brusselsNote,
                officialSourceName = "Bruxelles Environnement (lez.brussels)",
                officialSourceUrl = "https://lez.brussels/mytax/"
            ),
            CityLezResult(
                city = "Anvers (LEZ)",
                status = antwerpStatus,
                explanation = antwerpNote,
                officialSourceName = "Stad Antwerpen (slimnaarantwerpen.be)",
                officialSourceUrl = "https://www.slimnaarantwerpen.be/en/LEZ"
            ),
            CityLezResult(
                city = "Gand (LEZ)",
                status = ghentStatus,
                explanation = ghentNote,
                officialSourceName = "Stad Gent (stad.gent/lez)",
                officialSourceUrl = "https://stad.gent/nl/mobiliteit-openbare-werken/lage-emissiezone"
            )
        )
    }

    fun evaluateImportFormalities(
        originCountry: String,
        targetMarket: String
    ): ImportChecklistResult {
        val origin = originCountry.uppercase()
        val target = targetMarket.uppercase()

        if (origin == target) {
            return ImportChecklistResult(
                originCountry = origin,
                targetCountry = target,
                estimatedFeesRange = "0 € (achat domestique, hors contrôle technique / Car-Pass)",
                formalities = listOf(
                    "Vérifier le certificat d'immatriculation complet",
                    if (target == "BE") "Car-Pass + contrôle technique occasion (si revente à particulier)" else "Contrôle technique valide < 6 mois",
                    "Facture d'achat ou contrat de vente horodaté"
                ),
                officialSourceUrl = when (target) {
                    "BE" -> "https://mobilit.belgium.be/fr/circulation-routiere/immatriculation-des-vehicules"
                    "FR" -> "https://immatriculation.ants.gouv.fr/"
                    "NL" -> "https://www.rdw.nl/"
                    "LU" -> "https://www.snca.lu/"
                    "ES" -> "https://sede.dgt.gob.es/"
                    else -> "https://www.kba.de/"
                },
                verificationDate = VERIFICATION_DATE
            )
        }

        val checklist = when (target) {
            "BE" -> ImportChecklistResult(
                originCountry = origin,
                targetCountry = "BE",
                estimatedFeesRange = "À vérifier selon puissance/CO₂ (vignette E705 ~0 €, CT import ~80-120 €, plaques transit DE/FR ~120-250 €, COC éventuel 150-300 €, TMC/taxe régionale)",
                formalities = listOf(
                    "1. Obtenir la facture originale + mention TVA (véhicule d'occasion > 6 mois et > 6 000 km pour régime marge/occasion)",
                    "2. Récupérer les 2 volets du certificat d'immatriculation étranger (ex: Teil I & Teil II en Allemagne) + COC européen",
                    "3. Dédouanement E705 via MyMinfin (SPF Finances) avant contrôle technique",
                    "4. Contrôle technique d'importation / occasion + demande Car-Pass si kilométrage étranger",
                    "5. Pré-enregistrement WebDIV / assureur puis immatriculation DIV"
                ),
                officialSourceUrl = "https://finances.belgium.be/fr/particuliers/transport/immatriculation-vehicule-etranger",
                verificationDate = VERIFICATION_DATE
            )
            "FR" -> ImportChecklistResult(
                originCountry = origin,
                targetCountry = "FR",
                estimatedFeesRange = "À vérifier selon CV fiscaux et CO₂ (quitus fiscal 0 €, COC 150-300 €, CT ~80 €, carte grise + malus CO₂ éventuel)",
                formalities = listOf(
                    "1. Facture ou certificat de cession + carte grise étrangère complète (Teil I + II / volets BE)",
                    "2. Quitus fiscal gratuit auprès du SIE (Service des Impôts des Entreprises)",
                    "3. Certificat de conformité européen (COC)",
                    "4. Contrôle technique valide (< 6 mois) si véhicule > 4 ans",
                    "5. Demande d'immatriculation import sur ANTS"
                ),
                officialSourceUrl = "https://www.service-public.fr/particuliers/vosdroits/F1050",
                verificationDate = VERIFICATION_DATE
            )
            "NL" -> ImportChecklistResult(
                originCountry = origin,
                targetCountry = "NL",
                estimatedFeesRange = "À vérifier : BPM selon CO₂ et âge (souvent le poste principal), contrôle d'identification RDW, plaques",
                formalities = listOf(
                    "1. Facture + certificat d'immatriculation étranger complet + COC",
                    "2. Contrôle d'identification (keuring) dans une station RDW",
                    "3. Déclaration et paiement de la BPM auprès de la Belastingdienst (forfait ou rapport d'expertise)",
                    "4. Immatriculation RDW puis assurance avant de rouler"
                ),
                officialSourceUrl = "https://www.rdw.nl/",
                verificationDate = UNVERIFIED
            )
            "LU" -> ImportChecklistResult(
                originCountry = origin,
                targetCountry = "LU",
                estimatedFeesRange = "À vérifier : contrôle technique SNCT, vignette 705 (douanes), taxe d'immatriculation",
                formalities = listOf(
                    "1. Facture + certificat d'immatriculation étranger + COC",
                    "2. Vignette 705 auprès de l'Administration des douanes et accises",
                    "3. Contrôle technique du véhicule importé (SNCT)",
                    "4. Immatriculation auprès de la SNCA avec attestation d'assurance"
                ),
                officialSourceUrl = "https://www.snca.lu/",
                verificationDate = UNVERIFIED
            )
            "ES" -> ImportChecklistResult(
                originCountry = origin,
                targetCountry = "ES",
                estimatedFeesRange = "À vérifier : impôt d'immatriculation (modelo 576) selon CO₂, ITV, taxe DGT, impôt de circulation municipal",
                formalities = listOf(
                    "1. Facture + certificat d'immatriculation étranger + COC",
                    "2. Inspection ITV pour obtenir la fiche technique espagnole",
                    "3. Modelo 576 (impuesto de matriculación) auprès de l'AEAT",
                    "4. Impuesto de circulación (IVTM) à la mairie",
                    "5. Demande d'immatriculation à la DGT"
                ),
                officialSourceUrl = "https://sede.dgt.gob.es/",
                verificationDate = UNVERIFIED
            )
            else -> ImportChecklistResult(
                originCountry = origin,
                targetCountry = target,
                estimatedFeesRange = "À vérifier auprès du Zulassungsstelle / administration locale",
                formalities = listOf(
                    "1. Facture / contrat de vente + documents d'origine complets",
                    "2. Certificat de conformité européen (COC) et contrôle TÜV/HU",
                    "3. Plaques export ou transport plateau assuré"
                ),
                officialSourceUrl = "https://europa.eu/youreurope/citizens/vehicles/registration/formalities/index_fr.htm",
                verificationDate = VERIFICATION_DATE
            )
        }
        if (origin in EU_MEMBER_CODES) return checklist
        // "OTHER" only means "not one of our six markets": it can still be Italy or Poland.
        if (origin.isBlank() || origin == "OTHER") return checklist.copy(
            formalities = listOf(
                "0. Si le véhicule vient d'un pays hors UE (Suisse, Royaume-Uni…) : dédouanement, droits ~10 % et TVA à l'importation avant immatriculation"
            ) + checklist.formalities
        )
        return checklist.copy(
            estimatedFeesRange = "Hors UE : droits de douane (~10 % pour une voiture) + TVA à l'importation du pays d'arrivée, en plus de : " +
                checklist.estimatedFeesRange,
            formalities = listOf(
                "0. Véhicule hors UE : dédouanement obligatoire (déclaration en douane, droits ~10 % et TVA à l'importation) avant toute immatriculation",
                "0. Conserver la quittance douanière (ex. formulaire 705 en Belgique, 846 A en France) : elle est exigée par l'administration"
            ) + checklist.formalities,
            verificationDate = UNVERIFIED
        )
    }

    private val EU_MEMBER_CODES = setOf(
        "AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE", "GR", "HU", "IE", "IT",
        "LV", "LT", "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES", "SE"
    )
}
