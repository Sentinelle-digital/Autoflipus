package com.sentinelledigital.autoflip.domain.engine

import java.util.Locale

data class VinReport(
    val vin: String,
    val isValidFormat: Boolean,
    val manufacturer: String?,
    /** Model year read from the 10th character, when it agrees with the advert or is unambiguous. */
    val modelYear: Int?,
    /** Problems a buyer must clear before paying (wrong brand, year far off…). */
    val warnings: List<String>,
    val notes: List<String>
)

/**
 * Offline VIN check: format (ISO 3779), manufacturer from the first characters, model year
 * from the 10th character, and consistency with what the advert claims. History reports
 * (km, accidents, theft) need an external service; this only catches obvious mismatches.
 */
object VinDecoder {
    private val vinRegex = Regex("^[A-HJ-NPR-Z0-9]{17}$")
    private val inTextRegex = Regex("(?<![A-Z0-9])([A-HJ-NPR-Z0-9]{17})(?![A-Z0-9])")

    /** World manufacturer identifiers; longest prefix wins. */
    private val wmi: Map<String, String> = mapOf(
        "WAU" to "Audi", "WUA" to "Audi", "TRU" to "Audi", "WA1" to "Audi",
        "WBA" to "BMW", "WBS" to "BMW", "WBY" to "BMW", "WBX" to "BMW", "WMW" to "Mini",
        "WDB" to "Mercedes-Benz", "WDD" to "Mercedes-Benz", "WDC" to "Mercedes-Benz", "WDF" to "Mercedes-Benz",
        "W1K" to "Mercedes-Benz", "W1N" to "Mercedes-Benz", "W1V" to "Mercedes-Benz", "WMX" to "Mercedes-Benz",
        "WVW" to "Volkswagen", "WVG" to "Volkswagen", "WV1" to "Volkswagen", "WV2" to "Volkswagen", "WV3" to "Volkswagen",
        "WP0" to "Porsche", "WP1" to "Porsche", "VSS" to "Seat", "VSV" to "Cupra", "TMB" to "Skoda",
        "VF1" to "Renault", "VF6" to "Renault", "UU1" to "Dacia", "VF3" to "Peugeot", "VR3" to "Peugeot",
        "VF7" to "Citroën", "VR7" to "Citroën", "VR1" to "DS", "W0L" to "Opel", "W0V" to "Opel", "VXK" to "Opel",
        "ZFA" to "Fiat", "ZAR" to "Alfa Romeo", "ZFF" to "Ferrari", "ZHW" to "Lamborghini", "ZAM" to "Maserati",
        "YV1" to "Volvo", "YV4" to "Volvo", "LVY" to "Volvo", "SAL" to "Land Rover", "SAJ" to "Jaguar",
        "WF0" to "Ford", "VS6" to "Ford", "WF1" to "Ford", "TMA" to "Hyundai", "KMH" to "Hyundai", "NLH" to "Hyundai",
        "U5Y" to "Kia", "KNA" to "Kia", "KNE" to "Kia", "JMZ" to "Mazda", "JN1" to "Nissan", "SJN" to "Nissan", "VSK" to "Nissan",
        "JT" to "Toyota", "SB1" to "Toyota", "VNK" to "Toyota", "NMT" to "Toyota", "JTH" to "Lexus",
        "TSM" to "Suzuki", "JS" to "Suzuki", "JHM" to "Honda", "SHH" to "Honda", "5YJ" to "Tesla", "XP7" to "Tesla",
        "LRW" to "Tesla", "ZCF" to "Iveco", "VA0" to "Jeep", "1C4" to "Jeep", "ZAC" to "Jeep"
    )

    private const val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789"

    fun normalize(raw: String): String = raw.uppercase(Locale.ROOT).replace(Regex("[\\s\\-.]"), "")

    /** First VIN-looking token (17 characters, letters and digits) in an advert. */
    fun extract(text: String): String? = inTextRegex.findAll(text.uppercase(Locale.ROOT))
        .map { it.groupValues[1] }
        .firstOrNull { token -> token.any(Char::isDigit) && token.count(Char::isLetter) >= 2 }

    fun manufacturer(vin: String): String? =
        wmi[vin.take(3)] ?: wmi[vin.take(2)]

    /** Both possible years for the 10th character (30-year cycle). */
    fun yearCandidates(vin: String): List<Int> {
        val idx = YEAR_CODES.indexOf(vin.getOrNull(9) ?: return emptyList())
        if (idx < 0) return emptyList()
        val base = 1980 + idx
        return listOf(base, base + 30)
    }

    fun check(
        rawVin: String,
        advertBrand: String = "",
        advertYear: Int = 0,
        currentYear: Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    ): VinReport {
        val vin = normalize(rawVin)
        if (!vinRegex.matches(vin)) {
            val hint = when {
                vin.length != 17 -> "Un VIN fait 17 caractères (ici ${vin.length})."
                vin.any { it in "IOQ" } -> "Un VIN ne contient jamais les lettres I, O ou Q."
                else -> "Caractères invalides."
            }
            return VinReport(vin, false, null, null, listOf("VIN invalide : $hint Redemande-le au vendeur."), emptyList())
        }
        val warnings = mutableListOf<String>()
        val notes = mutableListOf<String>()

        val maker = manufacturer(vin)
        val advertMaker = VehicleModelCatalog.findBrand(advertBrand)?.name ?: advertBrand.trim()
        if (maker != null && advertMaker.isNotBlank() && !sameBrand(maker, advertMaker)) {
            warnings += "Ce VIN est celui d'une $maker, pas d'une $advertMaker : erreur ou fraude, ne paie rien."
        }
        if (maker == null) notes += "Constructeur non reconnu par l'app : vérifie avec un rapport d'historique."

        val candidates = yearCandidates(vin).filter { it <= currentYear + 1 }
        val year = when {
            advertYear in 1950..currentYear + 1 -> candidates.minByOrNull { kotlin.math.abs(it - advertYear) }
            else -> candidates.maxOrNull()
        }
        val yearMismatch = year != null && advertYear in 1950..currentYear + 1 && kotlin.math.abs(year - advertYear) > 1
        if (yearMismatch) {
            notes += "Le VIN indique plutôt $year (annonce : $advertYear). Certaines marques européennes n'encodent pas l'année : demande la carte grise."
        }
        notes += "Pour l'historique (km, accidents, vol), utilise un rapport carVertical ou autoDNA, et le Car-Pass en Belgique."
        return VinReport(vin, true, maker, year.takeUnless { yearMismatch }, warnings, notes)
    }

    /** Brands that legitimately share a manufacturer code (Cupra built as Seat, DS as Citroën…). */
    private val sharedCodes = listOf(setOf("seat", "cupra"), setOf("citroën", "ds"), setOf("peugeot", "ds"))

    private fun sameBrand(a: String, b: String): Boolean {
        fun n(s: String) = s.lowercase(Locale.ROOT).removeSuffix("-benz").replace("citroen", "citroën").trim()
        val x = n(a); val y = n(b)
        return x == y || sharedCodes.any { x in it && y in it }
    }
}
