package com.sentinelledigital.autoflip.domain.engine

import java.util.Calendar
import kotlin.math.roundToInt

/**
 * One cost of bringing a car into the resale country. A null amount means "cannot be
 * estimated". [counted] = false marks taxes paid by whoever registers the car (usually the
 * final buyer, as for any local used car): shown for information, never deducted.
 */
data class ImportCostItem(
    val label: String,
    val amount: Double?,
    val note: String = "",
    val counted: Boolean = true,
    /** Official calculator for amounts the app cannot compute (CO₂-based taxes). */
    val officialUrl: String = ""
)

/** Where in Belgium the reseller registers cars; only the registration tax differs. */
enum class BelgianRegion(val label: String) {
    WALLONIE_BRUXELLES("Non précisée"),
    WALLONIE("Wallonie"),
    BRUXELLES("Bruxelles"),
    FLANDRE("Flandre");

    companion object {
        fun fromName(raw: String?): BelgianRegion = entries.firstOrNull { it.name == raw } ?: WALLONIE_BRUXELLES
    }
}

data class ImportCostEstimate(
    val originCountry: String,
    val targetCountry: String,
    val items: List<ImportCostItem>,
    val vatNote: String
) {
    val isCrossBorder: Boolean get() = !originCountry.equals(targetCountry, ignoreCase = true)

    /** Sum of the counted items that could be estimated. */
    val total: Double get() = items.filter { it.counted }.sumOf { it.amount ?: 0.0 }

    /** Counted costs that exist but could not be estimated (e.g. BPM). */
    val unknowns: List<String> get() = items.filter { it.counted && it.amount == null }.map { it.label }

    /** Taxes paid at registration, shown for information only. */
    val informational: List<ImportCostItem> get() = items.filter { !it.counted }

    val summary: String
        get() = if (!isCrossBorder) "Achat dans ton pays : pas de frais d'import" else buildString {
            append("Import $originCountry → $targetCountry : ~${ProfitabilityEngine.formatEuroInt(total)} €")
            if (unknowns.isNotEmpty()) append(" + ${unknowns.joinToString(", ")} à chiffrer")
        }
}

/**
 * Order-of-magnitude import costs between the six markets: car transporter, technical
 * inspection, plates and registration taxes, plus the VAT rule. Amounts are indicative
 * public tariffs (checked December 2026) and must be confirmed for each car.
 */
object ImportCostEstimator {
    private val co2Regexes = listOf(
        Regex("""co\s*[2₂](?:[- ]?(?:emissions?|emission|ausstoß|ausstoss|uitstoot|émissions?|emisiones))?[^0-9\n]{0,40}?(\d{2,3})(?:[.,]\d)?\s*g\s*/\s*km""", RegexOption.IGNORE_CASE),
        Regex("""(\d{2,3})(?:[.,]\d)?\s*g\s*/\s*km\s*(?:de\s*)?co\s*[2₂]""", RegexOption.IGNORE_CASE)
    )

    /** CO₂ emissions (g/km) written in the advert, or null. Used by the official tax calculators. */
    fun extractCo2(text: String): Int? {
        co2Regexes.forEach { regex ->
            regex.findAll(text).forEach { m ->
                m.groupValues[1].toIntOrNull()?.takeIf { it in 20..500 }?.let { return it }
            }
        }
        return null
    }


    /** Approximate road distance in km between the main car markets of two countries. */
    private val distanceKm: Map<Set<String>, Int> = mapOf(
        setOf("BE", "NL") to 200, setOf("BE", "LU") to 220, setOf("BE", "FR") to 320, setOf("BE", "DE") to 450,
        setOf("BE", "ES") to 1_500, setOf("NL", "LU") to 400, setOf("NL", "FR") to 500, setOf("NL", "DE") to 400,
        setOf("NL", "ES") to 1_800, setOf("LU", "FR") to 350, setOf("LU", "DE") to 300, setOf("LU", "ES") to 1_400,
        setOf("FR", "DE") to 600, setOf("FR", "ES") to 1_000, setOf("DE", "ES") to 1_900,
        setOf("IT", "BE") to 1_000, setOf("IT", "NL") to 1_100, setOf("IT", "LU") to 750, setOf("IT", "FR") to 850,
        setOf("IT", "DE") to 900, setOf("IT", "ES") to 1_500,
        setOf("AT", "BE") to 1_100, setOf("AT", "NL") to 1_150, setOf("AT", "LU") to 900, setOf("AT", "FR") to 1_200,
        setOf("AT", "DE") to 600, setOf("AT", "ES") to 2_300,
        setOf("PT", "BE") to 2_050, setOf("PT", "NL") to 2_250, setOf("PT", "LU") to 2_050, setOf("PT", "FR") to 1_750,
        setOf("PT", "DE") to 2_600, setOf("PT", "ES") to 630
    )

    /** Car-transporter price: about 0.80 €/km for one car, 250 € minimum. */
    fun transportCost(origin: String, target: String): Double {
        val km = distanceKm[setOf(origin.uppercase(), target.uppercase())] ?: 800
        return (maxOf(250.0, km * 0.8) / 10.0).roundToInt() * 10.0
    }

    const val NL_BPM_URL = "https://www.belastingdienst.nl/wps/wcm/connect/nl/bpm/content/personenauto-bpm-tarief-berekenen"
    const val FLANDERS_BIV_URL = "https://belastingen.fenb.be/ui/public/simulaties/vkb"
    const val FR_REGISTRATION_URL = "https://www.service-public.gouv.fr/particuliers/vosdroits/F34300"

    /**
     * Registration tax in Belgium. It is due at every registration, for local used cars too,
     * by whoever registers the car: never counted as an import cost.
     */
    private fun belgianRegistrationTax(region: BelgianRegion, powerKw: Int, age: Int): ImportCostItem {
        val payer = "payée par celui qui immatricule (ton acheteur si tu revends sans l'immatriculer à ton nom)"
        return when {
            region == BelgianRegion.FLANDRE -> ImportCostItem(
                "BIV (Flandre)", null, "Calculée selon le CO₂, la norme Euro et l'âge, $payer",
                counted = false, officialUrl = FLANDERS_BIV_URL
            )
            powerKw > 0 && age >= 0 -> ImportCostItem(
                "Taxe de mise en circulation", belgianTmc(powerKw, age),
                "Barème Wallonie/Bruxelles, $payer" + if (region == BelgianRegion.WALLONIE) ". Wallonie : éco-malus possible selon le CO₂" else "",
                counted = false
            )
            age >= 0 -> ImportCostItem(
                "Taxe de mise en circulation", null,
                "Puissance inconnue : entre 62 € et ${ProfitabilityEngine.formatEuroInt(belgianTmc(Int.MAX_VALUE, age))} € pour ce millésime, $payer",
                counted = false
            )
            else -> ImportCostItem("Taxe de mise en circulation", null, "Dépend de la puissance (kW) et de l'âge, $payer", counted = false)
        }
    }

    private val vatRates = mapOf("BE" to 21.0, "FR" to 20.0, "NL" to 21.0, "DE" to 19.0, "LU" to 17.0, "ES" to 21.0)

    /**
     * Belgian registration tax (TMC, Wallonia/Brussels scale) from power in kW and age in
     * years. Flanders uses a CO₂-based formula, so the figure is only an estimate there.
     */
    fun belgianTmc(powerKw: Int, ageYears: Int): Double {
        val base = when {
            powerKw <= 70 -> 61.50
            powerKw <= 85 -> 123.0
            powerKw <= 100 -> 495.0
            powerKw <= 110 -> 867.0
            powerKw <= 120 -> 1_239.0
            powerKw <= 155 -> 2_478.0
            else -> 4_957.0
        }
        val factor = when (ageYears.coerceAtLeast(0)) {
            0 -> 1.0; 1 -> 0.9; 2 -> 0.8; 3 -> 0.7; 4 -> 0.6; 5 -> 0.55; 6 -> 0.5; 7 -> 0.45
            8 -> 0.4; 9 -> 0.35; 10 -> 0.3; 11 -> 0.25; 12 -> 0.2; 13 -> 0.15; 14 -> 0.1
            else -> 0.0
        }
        return maxOf(61.50, (base * factor * 100).roundToInt() / 100.0)
    }

    fun estimate(
        originCountry: String,
        targetCountry: String,
        askingPrice: Double,
        year: Int = 0,
        mileageKm: Int = 0,
        powerHp: Int = 0,
        currentYear: Int = Calendar.getInstance().get(Calendar.YEAR),
        /** Belgian region of the reseller (registration tax rules differ). */
        region: BelgianRegion = BelgianRegion.WALLONIE_BRUXELLES
    ): ImportCostEstimate {
        val origin = originCountry.uppercase().ifBlank { targetCountry.uppercase() }
        val target = targetCountry.uppercase().ifBlank { "BE" }
        if (origin == target) return ImportCostEstimate(origin, target, emptyList(), "Achat dans ton pays : pas de TVA en plus.")

        val age = if (year in 1950..currentYear) currentYear - year else -1
        val powerKw = if (powerHp > 0) (powerHp * 0.7355).roundToInt() else 0
        val items = mutableListOf(
            ImportCostItem("Transport camion", transportCost(origin, target), "Le chercher toi-même : plaques de transit + carburant, souvent moins cher")
        )
        when (target) {
            "BE" -> {
                items += ImportCostItem("Contrôle technique d'importation", 130.0, "Formulaire 705 de la douane (gratuit) puis visite d'immatriculation et Car-Pass")
                items += belgianRegistrationTax(region, powerKw, age)
                items += ImportCostItem("Plaque DIV", 30.0, "Payée par celui qui immatricule", counted = false)
            }
            "FR" -> {
                items += ImportCostItem("Contrôle technique", if (age in 0..3) 0.0 else 80.0, "Obligatoire si plus de 4 ans")
                items += ImportCostItem(
                    "Malus écologique (import)", null,
                    "Dû à la 1re immatriculation en France d'un véhicule importé, selon le CO₂, réduit de 10 % par année d'âge",
                    officialUrl = FR_REGISTRATION_URL
                )
                items += ImportCostItem(
                    "Carte grise", null, "CV fiscaux × tarif de la région, payée par celui qui immatricule",
                    counted = false, officialUrl = FR_REGISTRATION_URL
                )
            }
            "NL" -> {
                items += ImportCostItem("Contrôle RDW + plaques", 110.0)
                items += ImportCostItem(
                    "BPM", if (age >= 18) 0.0 else null,
                    if (age >= 18) "Plus de BPM après 17 ans et 10 mois" else "Selon le CO₂ et l'âge, souvent le plus gros poste : calcule-la avant d'acheter",
                    officialUrl = NL_BPM_URL
                )
            }
            "DE" -> items += ImportCostItem("Zulassung + plaques", 110.0, "Vollabnahme TÜV en plus sans COC")
            "LU" -> items += ImportCostItem("Contrôle SNCT + immatriculation", 150.0)
            "ES" -> {
                items += ImportCostItem("ITV + DGT", 250.0)
                items += ImportCostItem("Impuesto de matriculación", null, "0 à 14,75 % selon le CO₂")
            }
        }

        // EU rule: a "new means of transport" (< 6 months or < 6 000 km) pays VAT in the
        // destination country, whoever sells it. Age in months is unknown here, so the current
        // model year with low mileage is treated as new.
        val looksNew = (age == 0 && mileageKm in 1 until 6_000) || (mileageKm in 1 until 1_000 && age in 0..1)
        val rate = vatRates[target] ?: 21.0
        val vatNote = if (looksNew && askingPrice > 0.0) {
            items += ImportCostItem("TVA véhicule neuf (${rate.toInt()} %)", askingPrice * rate / 100.0, "Moins de 6 mois ou 6 000 km : TVA due dans le pays d'arrivée")
            "Véhicule presque neuf : TVA de ${rate.toInt()} % à payer en $target."
        } else {
            "Occasion dans l'UE : pas de TVA à payer à l'arrivée. Si tu es pro et que le vendeur facture hors TVA, tu l'autoliquides."
        }
        return ImportCostEstimate(origin, target, items, vatNote)
    }
}
