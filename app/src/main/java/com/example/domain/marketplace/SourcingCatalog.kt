package com.example.domain.marketplace

import com.example.domain.engine.OpportunityRadarEngine
import com.example.domain.engine.OpportunityDossierEngine
import com.example.domain.model.LiveWebListing
import java.util.Locale

enum class SourcingLanguage(val code: String, val label: String) {
    AUTO("auto", "Auto"),
    FR("fr", "Français"),
    NL("nl", "Nederlands"),
    DE("de", "Deutsch"),
    ES("es", "Español");

    companion object {
        fun fromCode(raw: String?): SourcingLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name == raw } ?: AUTO
    }
}

data class MarketOption(
    val code: String,
    val label: String,
    val shortLabel: String,
    val languages: List<SourcingLanguage>
)

object SourcingMarkets {
    val options: List<MarketOption> = listOf(
        MarketOption("Tous", "Tous les marchés", "Tous", listOf(SourcingLanguage.FR, SourcingLanguage.NL, SourcingLanguage.DE, SourcingLanguage.ES)),
        MarketOption("BENELUX", "Benelux (BE / NL / LU)", "Benelux", listOf(SourcingLanguage.FR, SourcingLanguage.NL, SourcingLanguage.DE)),
        MarketOption("BE", "Belgique / België", "BE", listOf(SourcingLanguage.FR, SourcingLanguage.NL)),
        MarketOption("NL", "Pays-Bas / Nederland", "NL", listOf(SourcingLanguage.NL)),
        MarketOption("LU", "Luxembourg / Lëtzebuerg", "LU", listOf(SourcingLanguage.FR, SourcingLanguage.DE, SourcingLanguage.NL)),
        MarketOption("FR", "France", "FR", listOf(SourcingLanguage.FR)),
        MarketOption("DE", "Allemagne / Deutschland", "DE", listOf(SourcingLanguage.DE)),
        MarketOption("ES", "Espagne / España", "ES", listOf(SourcingLanguage.ES))
    )

    fun option(code: String): MarketOption =
        options.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: options.first()

    fun labelFor(code: String): String {
        val upper = code.trim().uppercase(Locale.ROOT)
        return when (upper) {
            "Tous", "TOUS" -> "Tous marchés"
            "BENELUX" -> "Benelux"
            else -> option(upper).shortLabel
        }
    }

    fun matchesCountry(selectedCountry: String, listingCountry: String): Boolean {
        val selected = selectedCountry.trim().uppercase(Locale.ROOT)
        val actual = listingCountry.trim().uppercase(Locale.ROOT)
        if (selected.isBlank() || selected == "TOUS") return true
        if (selected == "BENELUX") return actual in setOf("BE", "NL", "LU")
        return selected == actual
    }

    fun defaultLanguage(country: String): SourcingLanguage = when (country.trim().uppercase(Locale.ROOT)) {
        "NL" -> SourcingLanguage.NL
        "DE" -> SourcingLanguage.DE
        "ES" -> SourcingLanguage.ES
        "FR" -> SourcingLanguage.FR
        "LU" -> SourcingLanguage.FR
        else -> SourcingLanguage.FR
    }
}

enum class VehicleCategory(
    val label: String,
    val icon: String,
    private val keywords: Map<SourcingLanguage, List<String>>
) {
    TOUTES("Toutes catégories", "🚗", emptyMap()),
    CITADINE(
        "Citadine", "🚗",
        mapOf(
            SourcingLanguage.FR to listOf("citadine", "petite voiture", "compacte", "clio", "208", "c3", "polo", "corsa", "fiesta", "yaris", "i10", "i20", "aygo", "107", "twingo", "panda", "500", "micra", "swift", "fabia"),
            SourcingLanguage.NL to listOf("stadsauto", "kleine auto", "compacte auto", "clio", "208", "c3", "polo", "corsa", "fiesta", "yaris", "i10", "i20", "aygo", "twingo", "micra", "swift", "fabia"),
            SourcingLanguage.DE to listOf("kleinwagen", "stadtauto", "kompaktwagen", "clio", "208", "c3", "polo", "corsa", "fiesta", "yaris", "i10", "i20", "aygo", "twingo", "micra", "swift", "fabia"),
            SourcingLanguage.ES to listOf("utilitario", "coche pequeño", "compacto", "clio", "208", "c3", "polo", "corsa", "fiesta", "yaris", "i10", "i20", "aygo", "twingo", "micra", "swift", "fabia")
        )
    ),
    BERLINE(
        "Berline", "🚘",
        mapOf(
            SourcingLanguage.FR to listOf("berline", "sedan", "familiale", "passat", "mondeo", "508", "talisman", "a4", "a6", "serie 3", "classe c", "octavia"),
            SourcingLanguage.NL to listOf("sedan", "berline", "limousine", "passat", "mondeo", "508", "a4", "a6", "3 serie", "c klasse", "octavia"),
            SourcingLanguage.DE to listOf("limousine", "sedan", "stufenheck", "passat", "mondeo", "508", "a4", "a6", "3er", "c-klasse", "octavia"),
            SourcingLanguage.ES to listOf("berlina", "sedan", "turismo", "passat", "mondeo", "508", "a4", "a6", "serie 3", "clase c", "octavia")
        )
    ),
    BREAK(
        "Break / Familiale", "🚙",
        mapOf(
            SourcingLanguage.FR to listOf("break", "familliale", "familiale", "sw", "station wagon", "variant", "touring", "estate", "combi"),
            SourcingLanguage.NL to listOf("stationwagen", "break", "station", "variant", "touring", "estate", "combi"),
            SourcingLanguage.DE to listOf("kombi", "station wagon", "variant", "touring", "estate", "kombinationskraftwagen"),
            SourcingLanguage.ES to listOf("familiar", "ranchera", "station wagon", "variant", "touring", "estate", "combi")
        )
    ),
    SUV(
        "SUV / 4x4", "🚙",
        mapOf(
            SourcingLanguage.FR to listOf("suv", "4x4", "crossover", "qashqai", "tucson", "sportage", "3008", "tiguan", "kuga", "cr-v", "rav4", "duster", "captur", "c-hr", "x1", "q3", "macan"),
            SourcingLanguage.NL to listOf("suv", "4x4", "crossover", "qashqai", "tucson", "sportage", "3008", "tiguan", "kuga", "cr-v", "rav4", "duster", "captur", "c-hr", "x1", "q3", "macan"),
            SourcingLanguage.DE to listOf("suv", "4x4", "crossover", "qashqai", "tucson", "sportage", "3008", "tiguan", "kuga", "cr-v", "rav4", "duster", "captur", "c-hr", "x1", "q3", "macan"),
            SourcingLanguage.ES to listOf("suv", "4x4", "crossover", "qashqai", "tucson", "sportage", "3008", "tiguan", "kuga", "cr-v", "rav4", "duster", "captur", "c-hr", "x1", "q3", "macan")
        )
    ),
    MONOSPACE(
        "Monospace / MPV", "🚐",
        mapOf(
            SourcingLanguage.FR to listOf("monospace", "mpv", "people carrier", "scenic", "espace", "zafira", "touran", "c4 spacetourer", "berlingo", "caddy", "sharan", "galaxy"),
            SourcingLanguage.NL to listOf("mpv", "monospace", "ruimtewagen", "scenic", "espace", "zafira", "touran", "c4 spacetourer", "berlingo", "caddy", "sharan", "galaxy"),
            SourcingLanguage.DE to listOf("van", "mpv", "monospace", "großraumlimousine", "scenic", "espace", "zafira", "touran", "c4 spacetourer", "berlingo", "caddy", "sharan", "galaxy"),
            SourcingLanguage.ES to listOf("monovolumen", "mpv", "familiar", "scenic", "espace", "zafira", "touran", "c4 spacetourer", "berlingo", "caddy", "sharan", "galaxy")
        )
    ),
    COUPE_SPORT(
        "Coupé / Sport", "🏎️",
        mapOf(
            SourcingLanguage.FR to listOf("coupe", "coupé", "sport", "sportive", "gt", "gti", "r32", "r-line", "mustang", "camaro", "supra", "gt86", "mx-5", "370z", "911", "boxster", "tt"),
            SourcingLanguage.NL to listOf("coupe", "coupé", "sport", "sportwagen", "gt", "gti", "r32", "mustang", "camaro", "supra", "gt86", "mx-5", "370z", "911", "boxster", "tt"),
            SourcingLanguage.DE to listOf("coupe", "coupé", "sportwagen", "sport", "gt", "gti", "r32", "mustang", "camaro", "supra", "gt86", "mx-5", "370z", "911", "boxster", "tt"),
            SourcingLanguage.ES to listOf("coupe", "coupé", "deportivo", "sport", "gt", "gti", "r32", "mustang", "camaro", "supra", "gt86", "mx-5", "370z", "911", "boxster", "tt")
        )
    ),
    CABRIOLET(
        "Cabriolet", "☀️",
        mapOf(
            SourcingLanguage.FR to listOf("cabriolet", "convertible", "roadster", "decapotable", "spider", "mx-5", "z4", "boxster", "a3 cabriolet", "c70", "beetle"),
            SourcingLanguage.NL to listOf("cabriolet", "convertible", "roadster", "cabrio", "spider", "mx-5", "z4", "boxster", "a3 cabriolet", "c70", "beetle"),
            SourcingLanguage.DE to listOf("cabrio", "cabriolet", "convertible", "roadster", "spider", "mx-5", "z4", "boxster", "a3 cabriolet", "c70", "beetle"),
            SourcingLanguage.ES to listOf("descapotable", "cabrio", "convertible", "roadster", "spider", "mx-5", "z4", "boxster", "a3 cabriolet", "c70", "beetle")
        )
    ),
    UTILITAIRE(
        "Utilitaire / Fourgon", "🚚",
        mapOf(
            SourcingLanguage.FR to listOf("utilitaire", "fourgon", "camionnette", "van", "trafic", "transit", "sprinter", "crafter", "master", "vivaro", "expert", "jumpy", "ducato", "boxer", "berlingo", "partner", "caddy", "doblo"),
            SourcingLanguage.NL to listOf("bestelwagen", "bestelbus", "bedrijfswagen", "transporter", "trafic", "transit", "sprinter", "crafter", "master", "vivaro", "expert", "jumpy", "ducato", "boxer", "berlingo", "partner", "caddy", "doblo"),
            SourcingLanguage.DE to listOf("transporter", "kastenwagen", "lieferwagen", "nutzfahrzeug", "transit", "sprinter", "crafter", "trafic", "master", "vivaro", "expert", "jumpy", "ducato", "boxer", "berlingo", "partner", "caddy", "doblo"),
            SourcingLanguage.ES to listOf("furgoneta", "furgón", "vehículo comercial", "transit", "sprinter", "crafter", "trafic", "master", "vivaro", "expert", "jumpy", "ducato", "boxer", "berlingo", "partner", "caddy", "doblo")
        )
    ),
    ELECTRIQUE_HYBRIDE(
        "Électrique / Hybride", "⚡",
        mapOf(
            SourcingLanguage.FR to listOf("électrique", "electrique", "electrique", "hybride", "hybride rechargeable", "phev", "zev", "ev", "plug-in", "e-tech", "id.3", "id.4", "tesla", "zoe", "leaf", "e-208", "e-corsa", "prius"),
            SourcingLanguage.NL to listOf("elektrisch", "elektrische", "hybride", "plug-in hybride", "phev", "zev", "ev", "e-tech", "id.3", "id.4", "tesla", "zoe", "leaf", "e-208", "e-corsa", "prius"),
            SourcingLanguage.DE to listOf("elektro", "elektrisch", "elektrofahrzeug", "hybrid", "plug-in-hybrid", "phev", "zev", "ev", "e-tech", "id.3", "id.4", "tesla", "zoe", "leaf", "e-208", "e-corsa", "prius"),
            SourcingLanguage.ES to listOf("eléctrico", "electrico", "híbrido", "hibrido", "híbrido enchufable", "phev", "zev", "ev", "e-tech", "id.3", "id.4", "tesla", "zoe", "leaf", "e-208", "e-corsa", "prius")
        )
    ),
    PREMIUM(
        "Premium", "💎",
        mapOf(
            SourcingLanguage.FR to listOf("premium", "luxe", "bmw", "mercedes", "audi", "lexus", "jaguar", "land rover", "range rover", "porsche", "volvo", "tesla", "maserati", "bentley"),
            SourcingLanguage.NL to listOf("premium", "luxe", "bmw", "mercedes", "audi", "lexus", "jaguar", "land rover", "range rover", "porsche", "volvo", "tesla", "maserati", "bentley"),
            SourcingLanguage.DE to listOf("premium", "luxus", "bmw", "mercedes", "audi", "lexus", "jaguar", "land rover", "range rover", "porsche", "volvo", "tesla", "maserati", "bentley"),
            SourcingLanguage.ES to listOf("premium", "lujo", "bmw", "mercedes", "audi", "lexus", "jaguar", "land rover", "range rover", "porsche", "volvo", "tesla", "maserati", "bentley")
        )
    ),
    YOUNGTIMER(
        "Youngtimer / Collection", "🏁",
        mapOf(
            SourcingLanguage.FR to listOf("youngtimer", "oldtimer", "collection", "classique", "ancienne", "vintage", "young timer"),
            SourcingLanguage.NL to listOf("youngtimer", "oldtimer", "klassieker", "collection", "vintage", "young timer"),
            SourcingLanguage.DE to listOf("youngtimer", "oldtimer", "klassiker", "liebhaber", "vintage", "young timer"),
            SourcingLanguage.ES to listOf("youngtimer", "clásico", "clasico", "colección", "coleccion", "vintage", "young timer")
        )
    ),
    PRO_ENTREPRISE(
        "Flotte pro / Société", "🏢",
        mapOf(
            SourcingLanguage.FR to listOf("flotte", "société", "societe", "entreprise", "leasing", "tva récupérable", "tva recuperable", "vehicule de service"),
            SourcingLanguage.NL to listOf("vloot", "vennootschap", "bedrijfsauto", "zakelijke", "leasing", "btw aftrekbaar"),
            SourcingLanguage.DE to listOf("flotte", "gewerblich", "firmenfahrzeug", "leasing", "vorsteuerabzug", "dienstwagen"),
            SourcingLanguage.ES to listOf("flota", "empresa", "vehículo de empresa", "vehiculo de empresa", "leasing", "iva deducible")
        )
    );

    fun keyword(language: SourcingLanguage): String {
        fun pick(lang: SourcingLanguage): String = keywords[lang]?.firstOrNull().orEmpty()
        return when (language) {
            SourcingLanguage.AUTO -> "voiture occasion"
            else -> pick(language)
        }.ifBlank { "voiture occasion" }
    }

    fun matches(listing: LiveWebListing): Boolean {
        if (this == TOUTES) return true
        val haystack = listOf(
            listing.title,
            listing.brand,
            listing.model,
            listing.version,
            listing.fuel,
            listing.summary
        ).joinToString(" ").lowercase(Locale.ROOT)
        val allKeywords = keywords.values.flatten().distinct()
        if (allKeywords.any { it in haystack }) return true
        if (this == UTILITAIRE && listing.isCommercialOrUtility) return true
        if (this == ELECTRIQUE_HYBRIDE) {
            return listing.fuel.lowercase(Locale.ROOT).let {
                "élect" in it || "elect" in it || "hybrid" in it || "hybr" in it
            }
        }
        return false
    }

    companion object {
        fun fromName(raw: String?): VehicleCategory =
            entries.firstOrNull { it.name == raw || it.label == raw } ?: TOUTES
    }
}

enum class EuroNorm(val label: String, val rank: Int) {
    INCONNUE("Norme Euro inconnue", 0),
    EURO_1("Euro 1", 1),
    EURO_2("Euro 2", 2),
    EURO_3("Euro 3", 3),
    EURO_4("Euro 4", 4),
    EURO_5("Euro 5", 5),
    EURO_6("Euro 6", 6),
    EURO_6D("Euro 6d", 7),
    ZERO_EMISSION("Zéro émission (électrique)", 8)
}

data class EuroNormEstimate(val norm: EuroNorm, val isExplicit: Boolean)

/**
 * Estimates the Euro standard from explicit listing text first, then from the first
 * registration year and fuel. Inferred values are always flagged as estimates: a pro
 * must confirm the norm on the registration certificate before buying or reselling.
 */
object EuroNormEngine {
    private val explicitRegex = Regex(
        """\beuro\s*([1-6])(?:\s*(d|temp))?\b""",
        RegexOption.IGNORE_CASE
    )

    fun infer(listing: LiveWebListing): EuroNormEstimate =
        inferFrom(listing.year, listing.fuel, "${listing.title} ${listing.version} ${listing.summary}")

    fun inferFrom(year: Int, fuel: String, rawText: String = ""): EuroNormEstimate {
        val text = rawText.lowercase(Locale.ROOT)
        val explicit = explicitRegex.find(text)
        if (explicit != null) {
            val digit = explicit.groupValues[1].toIntOrNull() ?: 0
            val suffix = explicit.groupValues[2].lowercase(Locale.ROOT)
            val norm = when {
                digit >= 6 && suffix.isNotBlank() -> EuroNorm.EURO_6D
                digit == 6 -> EuroNorm.EURO_6
                digit == 5 -> EuroNorm.EURO_5
                digit == 4 -> EuroNorm.EURO_4
                digit == 3 -> EuroNorm.EURO_3
                digit == 2 -> EuroNorm.EURO_2
                digit == 1 -> EuroNorm.EURO_1
                else -> EuroNorm.INCONNUE
            }
            if (norm != EuroNorm.INCONNUE) return EuroNormEstimate(norm, isExplicit = true)
        }

        val fuelLower = fuel.lowercase(Locale.ROOT)
        if ("élect" in fuelLower || "elect" in fuelLower) {
            return EuroNormEstimate(EuroNorm.ZERO_EMISSION, isExplicit = false)
        }
        if (year !in 1950..2035) return EuroNormEstimate(EuroNorm.INCONNUE, isExplicit = false)
        val diesel = "diesel" in fuelLower || "dci" in fuelLower || "hdi" in fuelLower || "tdi" in fuelLower
        val hybrid = "hybr" in fuelLower || "phev" in fuelLower
        val norm = if (diesel) {
            when {
                year <= 1996 -> EuroNorm.EURO_2
                year <= 2000 -> EuroNorm.EURO_3
                year <= 2010 -> EuroNorm.EURO_4
                year <= 2015 -> EuroNorm.EURO_5
                else -> EuroNorm.EURO_6
            }
        } else if (hybrid) {
            when {
                year <= 2005 -> EuroNorm.EURO_4
                year <= 2010 -> EuroNorm.EURO_4
                year <= 2015 -> EuroNorm.EURO_5
                else -> EuroNorm.EURO_6
            }
        } else {
            when {
                year <= 1996 -> EuroNorm.EURO_2
                year <= 1999 -> EuroNorm.EURO_3
                year <= 2010 -> EuroNorm.EURO_4
                year <= 2014 -> EuroNorm.EURO_5
                else -> EuroNorm.EURO_6
            }
        }
        return EuroNormEstimate(norm, isExplicit = false)
    }

    fun label(estimate: EuroNormEstimate): String = when {
        estimate.norm == EuroNorm.INCONNUE -> estimate.norm.label
        estimate.isExplicit -> estimate.norm.label
        else -> "${estimate.norm.label} (estimé)"
    }
}

enum class EuroFilter(val label: String, val shortLabel: String) {
    TOUTES("Toutes les normes", "Toutes"),
    EURO_5_PLUS("Euro 5 et plus", "Euro 5+"),
    EURO_6_PLUS("Euro 6 et plus", "Euro 6+"),
    EURO_6D("Euro 6d / 6d-TEMP", "Euro 6d"),
    ZERO_EMISSION("Zéro émission (électrique)", "Zéro émission"),
    AVANT_EURO_5("Avant Euro 5", "Avant Euro 5");

    fun matches(estimate: EuroNormEstimate): Boolean = when (this) {
        TOUTES -> true
        EURO_5_PLUS -> estimate.norm.rank >= EuroNorm.EURO_5.rank
        EURO_6_PLUS -> estimate.norm.rank >= EuroNorm.EURO_6.rank
        EURO_6D -> estimate.norm.rank >= EuroNorm.EURO_6D.rank
        ZERO_EMISSION -> estimate.norm == EuroNorm.ZERO_EMISSION
        AVANT_EURO_5 -> estimate.norm.rank in 1 until EuroNorm.EURO_5.rank
    }
}

enum class SourceKind(val label: String) {
    TOUTES("Toutes sources"),
    PLATEFORME("Plateformes & portails"),
    FACEBOOK_MARKETPLACE("Facebook Marketplace"),
    FACEBOOK_GROUPE("Groupes Facebook"),
    WHATSAPP("WhatsApp / canaux publics"),
    TELEGRAM("Canaux Telegram"),
    AUTRE("Autres web");

    companion object {
        fun fromListing(listing: LiveWebListing): SourceKind {
            if (listing.sourceKind.isNotBlank()) {
                return entries.firstOrNull { it.name == listing.sourceKind } ?: PLATEFORME
            }
            return fromUrl(listing.listingUrl)
        }

        fun fromUrl(url: String): SourceKind {
            val lower = url.lowercase(Locale.ROOT)
            return when {
                "facebook.com/groups" in lower -> FACEBOOK_GROUPE
                "facebook.com/marketplace" in lower -> FACEBOOK_MARKETPLACE
                "whatsapp.com" in lower || "wa.me" in lower -> WHATSAPP
                "t.me/" in lower || "telegram.me/" in lower -> TELEGRAM
                else -> PLATEFORME
            }
        }

        fun groupNameFromUrl(url: String): String {
            val lower = url.lowercase(Locale.ROOT)
            return when {
                "facebook.com/groups/" in lower -> {
                    url.substringAfter("facebook.com/groups/", "")
                        .substringBefore("/")
                        .substringBefore("?")
                        .replace('-', ' ')
                        .replace('_', ' ')
                        .replace('.', ' ')
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(50)
                }
                "whatsapp.com/channel/" in lower -> {
                    url.substringAfter("whatsapp.com/channel/", "")
                        .substringBefore("/")
                        .substringBefore("?")
                        .take(30)
                }
                "chat.whatsapp.com/" in lower -> "Invitation WhatsApp"
                "t.me/s/" in lower -> {
                    url.substringAfter("t.me/s/", "")
                        .substringBefore("/")
                        .substringBefore("?")
                        .take(40)
                }
                "t.me/" in lower -> {
                    url.substringAfter("t.me/", "")
                        .substringBefore("/")
                        .substringBefore("?")
                        .take(40)
                }
                else -> ""
            }
        }
    }
}

enum class SourcingSort(val label: String, val shortLabel: String) {
    PERTINENCE("Pertinence", "Pertinence"),
    PRIX_CROISSANT("Prix croissant", "Prix ↑"),
    PRIX_DECROISSANT("Prix décroissant", "Prix ↓"),
    MEILLEURE_AFFAIRE("Meilleures affaires", "Meilleures"),
    PRIX_SOUS_MARCHE("Prix sous le marché", "Sous marché"),
    MARGE_ESTIMEE("Marge nette estimée", "Marge"),
    ROI_ESTIME("ROI estimé (indicatif)", "ROI"),
    RISQUE_FAIBLE("Risque anti-arnaque le plus faible", "Risque faible"),
    NOUVEAUTES("Annonces les plus récentes", "Nouveautés"),
    ANNEE_RECENTE("Année la plus récente", "Année ↓"),
    KILOMETRAGE_CROISSANT("Kilométrage croissant", "Km ↑"),
    PUISSANCE_DESC("Puissance décroissante", "Puissance ↓");

    companion object {
        fun fromName(raw: String?): SourcingSort =
            entries.firstOrNull { it.name == raw || it.label == raw } ?: PERTINENCE
    }
}

data class SourcingCriteria(
    val query: String = "",
    val country: String = "Tous",
    val language: SourcingLanguage = SourcingLanguage.AUTO,
    val category: VehicleCategory = VehicleCategory.TOUTES,
    val minPrice: String = "",
    val maxPrice: String = "",
    val minYear: String = "",
    val maxYear: String = "",
    val maxMileageKm: String = "",
    val fuel: String = "Tous",
    val gearbox: String = "Toutes",
    val sellerFilter: String = "Tous",
    val euroFilter: EuroFilter = EuroFilter.TOUTES,
    val sourceKind: SourceKind = SourceKind.TOUTES,
    val includeCommercial: Boolean = true,
    val sort: SourcingSort = SourcingSort.PERTINENCE
)

data class CatalogPage(
    val platformId: MarketplacePlatformId,
    val countryLabel: String,
    val url: String
)

object SourcingCatalogEngine {

    fun categoriesForMarket(country: String): List<VehicleCategory> = VehicleCategory.entries

    fun expandedQuery(
        rawQuery: String,
        category: VehicleCategory,
        language: SourcingLanguage,
        country: String
    ): String {
        val base = rawQuery.trim()
        if (category == VehicleCategory.TOUTES) return base
        val lang = if (language == SourcingLanguage.AUTO) SourcingMarkets.defaultLanguage(country) else language
        if (base.isNotBlank()) return base
        return category.keyword(lang).trim()
    }

    fun filterAndSort(
        listings: List<LiveWebListing>,
        criteria: SourcingCriteria,
        targetMarginPercent: Double = 15.0
    ): List<LiveWebListing> {
        val minPrice = criteria.minPrice.trim().toIntOrNull()
        val maxPrice = criteria.maxPrice.trim().toIntOrNull()
        val minYear = criteria.minYear.trim().toIntOrNull()
        val maxYear = criteria.maxYear.trim().toIntOrNull()
        val maxKm = criteria.maxMileageKm.trim().toIntOrNull()

        val filtered = listings.filter { listing ->
            if (!SourcingMarkets.matchesCountry(criteria.country, listing.originCountry)) return@filter false
            if (!criteria.includeCommercial && listing.isCommercialOrUtility && criteria.category != VehicleCategory.UTILITAIRE) {
                return@filter false
            }
            if (!criteria.category.matches(listing)) return@filter false
            if (!criteria.sourceKind.matches(listing)) return@filter false

            if (listing.askingPrice > 0.0) {
                if (minPrice != null && listing.askingPrice < minPrice) return@filter false
                if (maxPrice != null && listing.askingPrice > maxPrice) return@filter false
            }
            if (listing.year > 0 && minYear != null && listing.year < minYear) return@filter false
            if (listing.year > 0 && maxYear != null && listing.year > maxYear) return@filter false
            if (listing.mileageKm > 0 && maxKm != null && listing.mileageKm > maxKm) return@filter false

            if (criteria.fuel != "Tous") {
                if (!fuelMatches(criteria.fuel, listing.fuel)) return@filter false
            }
            if (criteria.gearbox != "Toutes") {
                if (!gearboxMatches(criteria.gearbox, listing.gearbox)) return@filter false
            }
            if (criteria.sellerFilter == "Particulier") {
                if (listing.sellerType.uppercase(Locale.ROOT) != "PRIVATE") return@filter false
            } else if (criteria.sellerFilter == "Professionnel") {
                if (listing.sellerType.uppercase(Locale.ROOT) != "DEALER") return@filter false
            }
            if (!criteria.euroFilter.matches(EuroNormEngine.infer(listing))) return@filter false
            true
        }

        return when (criteria.sort) {
            SourcingSort.PRIX_CROISSANT -> filtered.sortedWith(
                compareBy<LiveWebListing> { if (it.askingPrice > 0.0) 0 else 1 }
                    .thenBy { if (it.askingPrice > 0.0) it.askingPrice else Double.MAX_VALUE }
                    .thenByDescending { it.confidenceScore }
            )
            SourcingSort.PRIX_DECROISSANT -> filtered.sortedWith(
                compareBy<LiveWebListing> { if (it.askingPrice > 0.0) 0 else 1 }
                    .thenByDescending { it.askingPrice }
            )
            SourcingSort.MEILLEURE_AFFAIRE -> filtered.sortedWith(
                compareByDescending<LiveWebListing> { it.commercialScore }
                    .thenByDescending { bestDealScore(it, targetMarginPercent) }
                    .thenByDescending { it.confidenceScore }
            )
            SourcingSort.MARGE_ESTIMEE -> filtered.sortedWith(
                compareByDescending<LiveWebListing> { comparableMargin(it, targetMarginPercent) }
                    .thenByDescending { it.confidenceScore }
            )
            SourcingSort.PRIX_SOUS_MARCHE -> filtered.sortedWith(
                compareBy<LiveWebListing> { if (it.scamRiskLevel == "HIGH") 1 else 0 }
                    .thenBy { if (it.comparableCount >= 3 && it.belowMarketPercent != null) 0 else 1 }
                    .thenByDescending { it.belowMarketPercent ?: Double.NEGATIVE_INFINITY }
                    .thenByDescending { it.commercialScore }
            )
            SourcingSort.ROI_ESTIME -> filtered.sortedWith(
                compareBy<LiveWebListing> { if (it.scamRiskLevel == "HIGH") 1 else 0 }
                    .thenByDescending { comparableRoi(it, targetMarginPercent) }
                    .thenByDescending { it.confidenceScore }
            )
            SourcingSort.RISQUE_FAIBLE -> filtered.sortedWith(
                compareBy<LiveWebListing> { if (it.scamRiskLevel == "HIGH") 1 else 0 }
                    .thenByDescending { it.scamScore }
                    .thenByDescending { it.confidenceScore }
            )
            SourcingSort.NOUVEAUTES -> filtered.sortedWith(
                compareByDescending<LiveWebListing> { if (it.publishedAtMs > 0L) it.publishedAtMs else it.retrievedAtMs }
                    .thenByDescending { it.isFreshDrop }
            )
            SourcingSort.ANNEE_RECENTE -> filtered.sortedWith(
                compareByDescending<LiveWebListing> { it.year }
                    .thenBy { if (it.mileageKm > 0) it.mileageKm else Int.MAX_VALUE }
            )
            SourcingSort.KILOMETRAGE_CROISSANT -> filtered.sortedWith(
                compareBy<LiveWebListing> { if (it.mileageKm > 0) 0 else 1 }
                    .thenBy { if (it.mileageKm > 0) it.mileageKm else Int.MAX_VALUE }
            )
            SourcingSort.PUISSANCE_DESC -> filtered.sortedWith(
                compareByDescending<LiveWebListing> { it.powerHp }
                    .thenByDescending { it.confidenceScore }
            )
            SourcingSort.PERTINENCE -> filtered.sortedWith(
                compareByDescending<LiveWebListing> { it.commercialScore }
                    .thenByDescending { relevanceScore(it) }
            )
        }
    }

    private fun fuelMatches(filter: String, listingFuel: String): Boolean {
        val actual = listingFuel.lowercase(Locale.ROOT)
        if (actual.isBlank() || actual.contains("vérifier") || actual.contains("inconn")) return false
        return when (filter) {
            "Essence" -> actual.contains("essence") || actual.contains("benzine") || actual.contains("benzin") || actual.contains("gasolina") || actual.contains("petrol")
            "Diesel" -> actual.contains("diesel") || actual.contains("gasoil") || actual.contains("gasóleo")
            "Hybride" -> actual.contains("hybr") || actual.contains("phev")
            "Électrique" -> actual.contains("élect") || actual.contains("elect") || actual.contains("electric")
            "GPL" -> actual.contains("gpl") || actual.contains("lpg") || actual.contains("glp")
            else -> true
        }
    }

    private fun gearboxMatches(filter: String, listingGearbox: String): Boolean {
        val actual = listingGearbox.lowercase(Locale.ROOT)
        if (actual.isBlank() || actual.contains("vérifier") || actual.contains("inconn")) return false
        return when (filter) {
            "Automatique" -> actual.contains("auto") || actual.contains("dsg") || actual.contains("dct") || actual.contains("cvt") || actual.contains("edc") || actual.contains("eat")
            "Manuelle" -> actual.contains("manuel") || actual.contains("manual") || actual.contains("handgeschakeld") || actual.contains("schalt")
            else -> true
        }
    }

    private fun SourceKind.matches(listing: LiveWebListing): Boolean {
        if (this == SourceKind.TOUTES) return true
        val actual = SourceKind.fromListing(listing)
        return when (this) {
            SourceKind.TOUTES -> true
            SourceKind.PLATEFORME -> actual == SourceKind.PLATEFORME
            SourceKind.FACEBOOK_MARKETPLACE -> actual == SourceKind.FACEBOOK_MARKETPLACE
            SourceKind.FACEBOOK_GROUPE -> actual == SourceKind.FACEBOOK_GROUPE
            SourceKind.WHATSAPP -> actual == SourceKind.WHATSAPP
            SourceKind.TELEGRAM -> actual == SourceKind.TELEGRAM
            SourceKind.AUTRE -> actual == SourceKind.AUTRE
        }
    }

    private fun relevanceScore(listing: LiveWebListing): Int {
        var score = listing.confidenceScore
        if (listing.askingPrice >= 400.0) score += 40
        if (listing.imageUrl.startsWith("http")) score += 20
        if (listing.year in 1950..2035) score += 10
        if (listing.mileageKm > 0) score += 10
        if (listing.originCountry.isNotBlank()) score += 5
        if (listing.isPossiblyExpired) score -= 15
        if (com.example.domain.engine.ListingScamGuard.isUnder1000Gem(listing)) score += 15
        score += (listing.scamScore - 100) / 2
        if (listing.scamRiskLevel == "HIGH") score -= 40
        return score
    }

    private fun bestDealScore(listing: LiveWebListing, targetMarginPercent: Double): Double {
        if (listing.askingPrice <= 0.0) return -1000.0
        val assessment = OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent)
        val gradeWeight = when (assessment.grade.name) {
            "EXCELLENTE_OPPORTUNITE" -> 400.0
            "OPPORTUNITE_INTERESSANTE" -> 300.0
            "A_NEGOCIER" -> 200.0
            "RISQUE_ELEVE" -> 0.0
            else -> 50.0
        }
        val riskPenalty = if (assessment.risks.any { "anormalement bas" in it }) -150.0 else 0.0
        return gradeWeight + assessment.potentialRoiPercent.coerceIn(-100.0, 200.0) + listing.confidenceScore * 0.5 + riskPenalty
    }

    private fun estimatedMargin(listing: LiveWebListing, targetMarginPercent: Double): Double {
        if (listing.askingPrice <= 0.0) return -1_000_000.0
        return OpportunityRadarEngine.evaluateListing(listing, targetMarginPercent).potentialNetMargin
    }

    private fun comparableMargin(listing: LiveWebListing, targetMarginPercent: Double): Double =
        OpportunityDossierEngine.build(listing, targetMarginPercent).profitability?.realistic?.netMargin
            ?: Double.NEGATIVE_INFINITY

    private fun comparableRoi(listing: LiveWebListing, targetMarginPercent: Double): Double =
        OpportunityDossierEngine.build(listing, targetMarginPercent).profitability?.realistic?.roiPercent
            ?: Double.NEGATIVE_INFINITY

    fun catalogPages(filters: SearchFilters, country: String = filters.regionOrCountry): List<CatalogPage> {
        val adapters = MarketplaceRegistry.adaptersFor(country)
        return adapters.map { adapter ->
            CatalogPage(
                platformId = adapter.platformId,
                countryLabel = adapter.platformId.countryTag,
                url = adapter.buildSearchUrl(filters.copy(regionOrCountry = country))
            )
        }
    }

    fun categoryLabel(category: VehicleCategory, language: SourcingLanguage = SourcingLanguage.FR): String =
        if (language == SourcingLanguage.AUTO || language == SourcingLanguage.FR) category.label
        else when (language) {
            SourcingLanguage.NL -> when (category) {
                VehicleCategory.TOUTES -> "Alle categorieën"
                VehicleCategory.CITADINE -> "Stadsauto"
                VehicleCategory.BERLINE -> "Sedan"
                VehicleCategory.BREAK -> "Stationwagen"
                VehicleCategory.UTILITAIRE -> "Bestelwagen"
                VehicleCategory.ELECTRIQUE_HYBRIDE -> "Elektrisch / Hybride"
                VehicleCategory.PREMIUM -> "Premium"
                VehicleCategory.YOUNGTIMER -> "Youngtimer / Oldtimer"
                VehicleCategory.PRO_ENTREPRISE -> "Vloot / Vennootschap"
                VehicleCategory.MONOSPACE -> "MPV"
                VehicleCategory.COUPE_SPORT -> "Coupé / Sport"
                VehicleCategory.CABRIOLET -> "Cabriolet"
                VehicleCategory.SUV -> "SUV / 4x4"
            }
            SourcingLanguage.DE -> when (category) {
                VehicleCategory.TOUTES -> "Alle Kategorien"
                VehicleCategory.CITADINE -> "Kleinwagen"
                VehicleCategory.BERLINE -> "Limousine"
                VehicleCategory.BREAK -> "Kombi"
                VehicleCategory.UTILITAIRE -> "Transporter / Kastenwagen"
                VehicleCategory.ELECTRIQUE_HYBRIDE -> "Elektro / Hybrid"
                VehicleCategory.PREMIUM -> "Premium"
                VehicleCategory.YOUNGTIMER -> "Youngtimer / Oldtimer"
                VehicleCategory.PRO_ENTREPRISE -> "Flotte / Firma"
                VehicleCategory.MONOSPACE -> "Van / MPV"
                VehicleCategory.COUPE_SPORT -> "Coupé / Sport"
                VehicleCategory.CABRIOLET -> "Cabriolet"
                VehicleCategory.SUV -> "SUV / 4x4"
            }
            SourcingLanguage.ES -> when (category) {
                VehicleCategory.TOUTES -> "Todas las categorías"
                VehicleCategory.CITADINE -> "Utilitario"
                VehicleCategory.BERLINE -> "Berlina"
                VehicleCategory.BREAK -> "Familiar"
                VehicleCategory.UTILITAIRE -> "Furgoneta"
                VehicleCategory.ELECTRIQUE_HYBRIDE -> "Eléctrico / Híbrido"
                VehicleCategory.PREMIUM -> "Premium"
                VehicleCategory.YOUNGTIMER -> "Clásico / Youngtimer"
                VehicleCategory.PRO_ENTREPRISE -> "Flota / Empresa"
                VehicleCategory.MONOSPACE -> "Monovolumen"
                VehicleCategory.COUPE_SPORT -> "Coupé / Deportivo"
                VehicleCategory.CABRIOLET -> "Descapotable"
                VehicleCategory.SUV -> "SUV / 4x4"
            }
            else -> category.label
        }
}
