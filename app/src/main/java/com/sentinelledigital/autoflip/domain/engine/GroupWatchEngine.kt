package com.sentinelledigital.autoflip.domain.engine

/**
 * Splits a pasted or shared block of group messages into separate vehicle ads and filters
 * out chatter. Used by the group-watch inbox (WhatsApp / Facebook ads shared to the app).
 */
object GroupWatchEngine {

    const val MAX_ADS = 20
    private const val MAX_AD_LENGTH = 4_000

    private val explicitSeparator = Regex("""(?m)^\s*(?:[-_=*•]{3,}|—{2,})\s*$""")
    private val priceSignal = Regex("""(?:\d[\d\s.,']{2,})\s*(?:€|eur(?:os)?\b|e\b)""", RegexOption.IGNORE_CASE)
    private val mileageSignal = Regex("""\b\d[\d\s.,']{1,}\s*(?:k\s*)?(?:km|kms|klm|kilom[eè]tres?|kilometers?)\b""", RegexOption.IGNORE_CASE)
    private val yearSignal = Regex("""\b(19[5-9]\d|20[0-3]\d)\b""")
    private val vehicleWords = listOf(
        "voiture", "auto", "coche", "wagen", "occasion", "utilitaire", "fourgon", "camionnette",
        "camion", "poids lourd", "lkw", "vrachtwagen", "camión", "camping-car", "mobilhome",
        "motorhome", "wohnmobil", "camper", "autocaravana", "moto", "scooter", "quad", "bus",
        "minibus", "autocar", "remorque", "aanhanger", "anhänger", "remolque", "tractopelle",
        "mini-pelle", "bagger", "graafmachine", "engin", "tracteur", "tractor", "traktor",
        "volkswagen", "vw", "bmw", "mercedes", "audi", "peugeot", "renault", "citroën", "citroen",
        "dacia", "opel", "ford", "toyota", "volvo", "skoda", "seat", "cupra", "hyundai", "kia",
        "nissan", "mazda", "fiat", "tesla", "porsche", "yamaha", "honda", "suzuki", "kawasaki",
        "ktm", "ducati", "triumph", "piaggio", "vespa", "man", "scania", "daf", "iveco",
        "adria", "hymer", "knaus", "pilote", "lexus", "jaguar", "land rover", "range rover", "mini", "smart",
        "mitsubishi", "subaru", "jeep", "alfa", "ds", "mg", "byd", "polestar", "maserati", "lancia", "chevrolet",
        "bestelwagen", "transporter", "bakwagen", "pick-up", "pickup", "4x4", "suv", "motor", "brommer",
        "à vendre", "a vendre", "te koop", "zu verkaufen", "se vende", "for sale", "export"
    )
    private val vehiclePatterns: List<Regex> by lazy {
        vehicleWords.map { word -> Regex("(?<![a-z0-9])${Regex.escape(word)}(?![a-z0-9])") }
    }

    private fun hasVehicleWord(text: String): Boolean = vehiclePatterns.any { it.containsMatchIn(text) }

    fun splitAds(raw: String, maxAds: Int = MAX_ADS): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isBlank()) return emptyList()
        val results = mutableListOf<String>()
        explicitSeparator.split(normalized).forEach { part ->
            results += splitByBlankLines(part)
        }
        return results
            .map { it.trim().take(MAX_AD_LENGTH) }
            .filter { isLikelyVehicleAd(it) }
            .distinctBy { it.lowercase().replace(Regex("\\s+"), " ") }
            .take(maxAds.coerceIn(1, MAX_ADS))
    }

    /**
     * A blank line starts a new ad only once the current block already carries a price or
     * a vehicle signal. Introductory lines (e.g. "Salut, voici les dispos") stay with the first ad.
     */
    private fun splitByBlankLines(raw: String): List<String> {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n")
        val blocks = mutableListOf<String>()
        val current = StringBuilder()
        var blankRun = 0
        fun flush() {
            val text = current.toString().trim()
            if (text.isNotBlank()) blocks += text
            current.clear()
            blankRun = 0
        }
        lines.forEach { line ->
            if (line.isBlank()) {
                blankRun++
                if (current.isNotEmpty()) current.append('\n')
            } else {
                if (blankRun > 0 && current.isNotEmpty()) {
                    val existing = current.toString().trim()
                    if (isCompleteAd(existing) || isCompleteAd(line)) {
                        flush()
                    }
                    current.append(line)
                } else {
                    current.append(line)
                }
                if (current.isNotEmpty() && !current.endsWith("\n")) current.append('\n')
                blankRun = 0
            }
        }
        flush()
        return blocks
    }

    private fun isCompleteAd(text: String): Boolean {
        if (text.length < 16) return false
        val lower = text.lowercase()
        return priceSignal.containsMatchIn(text) ||
            (mileageSignal.containsMatchIn(text) && yearSignal.containsMatchIn(text)) ||
            (yearSignal.containsMatchIn(text) && hasVehicleWord(lower))
    }

    /** True when the text carries at least one concrete vehicle signal; pure chatter is rejected. */
    fun isLikelyVehicleAd(raw: String): Boolean {
        val text = raw.replace(Regex("[\\u00A0\\u202F\\u2007\\u2009]"), " ").trim()
        if (text.length < 16) return false
        val lower = text.lowercase()
        val hasWord = hasVehicleWord(lower)
        val hasPrice = priceSignal.containsMatchIn(text)
        val hasKm = mileageSignal.containsMatchIn(text)
        val hasYear = yearSignal.containsMatchIn(text)
        if (!(hasPrice || (hasWord && (hasYear || hasKm)))) return false
        // A price alone is not enough (a fundraiser or a flat also has one): the quality agent decides.
        return ListingQualityGuard.check(asGroupListing(text)).action != QualityAction.REJECT
    }

    /** The post seen as a group listing, for the quality agent. */
    fun asGroupListing(text: String): com.sentinelledigital.autoflip.domain.model.LiveWebListing {
        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty().take(120)
        return com.sentinelledigital.autoflip.domain.model.LiveWebListing(
            id = fingerprint(text).hashCode().toString(),
            title = firstLine,
            brand = "",
            model = "",
            year = Regex("\\b(19[5-9]\\d|20[0-3]\\d)\\b").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
            mileageKm = ListingParserEngine.parseKm(text),
            askingPrice = ListingParserEngine.parsePrice(text),
            summary = text,
            sourceKind = "FACEBOOK_GROUPE"
        )
    }

    /** Builds a stable key for deduplication across share intents and pasted blocks. */
    fun fingerprint(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ").take(600)
}
