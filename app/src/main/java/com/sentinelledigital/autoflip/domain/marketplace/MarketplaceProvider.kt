package com.sentinelledigital.autoflip.domain.marketplace

import java.net.URLEncoder
import java.util.Locale

data class SearchFilters(
    val brandAndModel: String = "",
    val minPrice: String = "",
    val maxPrice: String = "",
    val minYear: String = "",
    val maxYear: String = "",
    val maxMileageKm: String = "",
    val fuel: String = "Tous",
    val gearbox: String = "Toutes",
    val regionOrCountry: String = "Tous (BE/FR/DE/NL)",
    val sellerFilter: String = "Tous",
    val includeCommercial: Boolean = true,
    val category: VehicleCategory = VehicleCategory.TOUTES,
    val euroFilter: EuroFilter = EuroFilter.TOUTES,
    val sort: SourcingSort = SourcingSort.PERTINENCE,
    val sourceKind: SourceKind = SourceKind.TOUTES,
    val language: SourcingLanguage = SourcingLanguage.AUTO
) {
    fun languageFor(default: SourcingLanguage): SourcingLanguage =
        if (language == SourcingLanguage.AUTO) default else language

    fun searchTerm(language: SourcingLanguage): String {
        val base = brandAndModel.trim()
        val categoryTerm = if (category != VehicleCategory.TOUTES && base.isBlank()) category.keyword(language) else ""
        return listOf(base, categoryTerm).filter { it.isNotBlank() }.joinToString(" ").trim()
    }
}

enum class MarketplacePlatformId(
    val displayName: String,
    val domain: String,
    val countryTag: String,
    val description: String
) {
    AUTOSCOUT24_BE("AutoScout24 BE", "autoscout24.be", "BE", "Référence Belgique (particuliers & pros)"),
    DEUXIEME_MAIN("2ememain.be", "2ememain.be", "BE", "Petites annonces belges locales"),
    GOCAR_BE("Gocar.be", "gocar.be", "BE", "Annonces auto & utilitaires Belgique"),
    VROOM_BE("Vroom.be", "vroom.be", "BE", "Occasions vérifiées en Belgique"),
    AUTOVLAN_BE("Autovlan.be", "autovlan.be", "BE", "Marché belge particuliers & concessions"),
    LEBONCOIN_FR("Leboncoin", "leboncoin.fr", "FR", "Plus grand volume particuliers & utilitaires FR"),
    LACENTRALE_FR("La Centrale", "lacentrale.fr", "FR", "Référence cote & annonces France"),
    AUTOSCOUT24_FR("AutoScout24 FR", "autoscout24.fr", "FR", "Comparables et sourcing France"),
    AUTOSPHERE_FR("Autosphere", "autosphere.fr", "FR", "Stock concessions & reprise pro France"),
    PARUVENDU_FR("ParuVendu", "paruvendu.fr", "FR", "Petites annonces auto & utilitaires FR"),
    MOBILE_DE("mobile.de", "mobile.de", "DE", "Premier portail allemand (voitures & utilitaires)"),
    KLEINANZEIGEN_DE("Kleinanzeigen", "kleinanzeigen.de", "DE", "Particuliers allemands & bonnes affaires frontalières"),
    AUTOSCOUT24_DE("AutoScout24 DE", "autoscout24.de", "DE", "Marché allemand complet"),
    MARKTPLAATS_NL("Marktplaats.nl", "marktplaats.nl", "NL", "Occasions & commerce Pays-Bas"),
    AUTOSCOUT24_NL("AutoScout24 NL", "autoscout24.nl", "NL", "Marché néerlandais voitures & utilitaires"),
    AUTOSCOUT24_LU("AutoScout24 LU", "autoscout24.lu", "LU", "Marché luxembourgeois voitures & pros"),
    LUXAUTO_LU("Luxauto.lu", "luxauto.lu", "LU", "Annonces auto & utilitaires Luxembourg"),
    AUTOSCOUT24_ES("AutoScout24 ES", "autoscout24.es", "ES", "Marché espagnol complet"),
    WALLAPOP_ES("Wallapop", "wallapop.com", "ES", "Particuliers & pros Espagne"),
    MILANUNCIOS_ES("Milanuncios", "milanuncios.com", "ES", "Petites annonces auto Espagne"),
    COCHES_NET_ES("Coches.net", "coches.net", "ES", "Référence occasions & pros Espagne"),
    MOTO_OCCASION_BE("Moto-Occasion.be", "moto-occasion.be", "BE", "Annonces moto, scooter & quad Belgique / Luxembourg"),
    OCCASIONS_MOTOS_BE("Occasions Motos", "occasions-motos.be", "BE", "Stock occasions moto, reprise & achat (Belgique)"),
    MOTODOC_BE("Motodoc", "motodoc.be", "BE", "Occasions moto BMW, Ducati, Honda… (Wavre, Belgique)"),
    BEAUTOS_BE("BeAutos", "beautos.be", "BE", "Occasions des concessionnaires belges"),
    VIABOVAG_NL("viaBOVAG.nl", "viabovag.nl", "NL", "Occasions BOVAG auto & moto (Pays-Bas)"),
    GASPEDAAL_NL("Gaspedaal.nl", "gaspedaal.nl", "NL", "Agrégateur d'occasions auto (Pays-Bas)"),
    TRUCKSCOUT24("TruckScout24", "truckscout24.de", "EU", "Utilitaires, fourgons et véhicules de commerce"),
    FACEBOOK_MARKETPLACE("Facebook Marketplace", "facebook.com", "EU", "Opportunités locales rapides entre particuliers"),
    FACEBOOK_GROUPS("Groupes Facebook Auto", "facebook.com", "EU", "Groupes publics d'achat-vente automobile"),
    WHATSAPP_CHANNELS("WhatsApp (canaux publics)", "whatsapp.com", "EU", "Canaux publics indexés sur le web (pas les groupes privés)");

    val supportedMarkets: Set<String>
        get() = when (countryTag.uppercase(Locale.ROOT)) {
            "EU" -> setOf("BE", "NL", "LU", "FR", "DE", "ES")
            else -> countryTag.split("/").map { it.trim().uppercase(Locale.ROOT) }.filter { it.length == 2 }.toSet()
        }
}

interface MarketplaceProviderAdapter {
    val platformId: MarketplacePlatformId
    val supportsOfficialApi: Boolean
    val integrationNote: String
    /** Moto-only portal: listed in the catalog directory only when the Moto category is selected. */
    val motoOnly: Boolean get() = false
    /** False for car-only portals so Moto catalog links never point to car listings. */
    val supportsMoto: Boolean get() = true
    fun buildSearchUrl(filters: SearchFilters): String
}

private fun buildUrlWithQuery(baseUrl: String, params: List<Pair<String, String>>): String {
    if (params.isEmpty()) return baseUrl
    val query = params.joinToString("&") { (k, v) ->
        "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
    }
    return "$baseUrl?$query"
}

private fun localizedTerm(filters: SearchFilters, language: SourcingLanguage, fr: String, nl: String, de: String, es: String): String =
    when (filters.languageFor(language)) {
        SourcingLanguage.NL -> nl
        SourcingLanguage.DE -> de
        SourcingLanguage.ES -> es
        SourcingLanguage.FR -> fr
        SourcingLanguage.AUTO -> fr
    }

private fun localeCode(filters: SearchFilters): String? = when (filters.language) {
    SourcingLanguage.AUTO -> null
    SourcingLanguage.FR -> "fr_FR"
    SourcingLanguage.NL -> "nl_NL"
    SourcingLanguage.DE -> "de_DE"
    SourcingLanguage.ES -> "es_ES"
}

private fun autoscoutSort(filters: SearchFilters): List<Pair<String, String>> = when (filters.sort) {
    SourcingSort.PRIX_CROISSANT -> listOf("sort" to "price", "desc" to "0")
    SourcingSort.PRIX_DECROISSANT -> listOf("sort" to "price", "desc" to "1")
    SourcingSort.KILOMETRAGE_CROISSANT -> listOf("sort" to "mileage", "desc" to "0")
    SourcingSort.PUISSANCE_DESC -> listOf("sort" to "power", "desc" to "1")
    SourcingSort.ANNEE_RECENTE -> listOf("sort" to "regdate", "desc" to "1")
    else -> listOf("sort" to "age", "desc" to "1")
}

private fun autoScoutCommonParams(filters: SearchFilters, language: SourcingLanguage): MutableList<Pair<String, String>> {
    val term = filters.searchTerm(language)
    return buildList {
        if (term.isNotBlank()) add("q" to term)
        filters.minPrice.toIntOrNull()?.let { add("pricefrom" to it.toString()) }
        filters.maxPrice.toIntOrNull()?.let { add("priceto" to it.toString()) }
        filters.minYear.toIntOrNull()?.let { add("fregfrom" to it.toString()) }
        filters.maxYear.toIntOrNull()?.let { add("fregto" to it.toString()) }
        filters.maxMileageKm.toIntOrNull()?.let { add("kmto" to it.toString()) }
        when (filters.fuel) {
            "Essence" -> add("fuel" to "B")
            "Diesel" -> add("fuel" to "D")
            "Hybride" -> add("fuel" to "2")
            "Électrique" -> add("fuel" to "E")
            "GPL" -> add("fuel" to "L")
        }
        when (filters.gearbox) {
            "Automatique" -> add("gear" to "A")
            "Manuelle" -> add("gear" to "M")
        }
        when (filters.sellerFilter) {
            "Particulier" -> add("custtype" to "P")
            "Professionnel" -> add("custtype" to "D")
        }
    }.toMutableList()
}

class AutoScout24BeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSCOUT24_BE
    override val supportsOfficialApi = false
    override val integrationNote = "AutoScout24 Belgique"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.FR).let {
            if (it == SourcingLanguage.NL) SourcingLanguage.NL else SourcingLanguage.FR
        }
        val params = autoScoutCommonParams(filters, lang) + autoscoutSort(filters)
        val section = if (filters.category == VehicleCategory.MOTO) "lst-moto" else "lst"
        return buildUrlWithQuery("https://www.autoscout24.be/${lang.code}/$section", params)
    }
}

class DeuxiemeMainAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.DEUXIEME_MAIN
    override val supportsOfficialApi = false
    override val integrationNote = "2ememain.be"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.FR).let {
            if (it == SourcingLanguage.NL) SourcingLanguage.NL else SourcingLanguage.FR
        }
        val query = buildList {
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add(term)
            if (filters.fuel != "Tous") add(localizedFuel(filters.fuel, lang))
            if (filters.gearbox != "Toutes") add(localizedGearbox(filters.gearbox, lang))
        }.joinToString(" ")
        val params = buildList {
            if (query.isNotBlank()) add("q" to query)
            filters.minPrice.toIntOrNull()?.let { add("priceFrom" to (it * 100).toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("priceTo" to (it * 100).toString()) }
        }
        val path = if (lang == SourcingLanguage.NL) "nl" else "fr"
        val section = if (filters.category == VehicleCategory.MOTO) "motos" else "autos"
        return buildUrlWithQuery("https://www.2ememain.be/$path/l/$section/", params)
    }
}

private fun localizedFuel(fuel: String, language: SourcingLanguage): String = when (fuel) {
    "Essence" -> when (language) {
        SourcingLanguage.NL -> "benzine"
        SourcingLanguage.DE -> "benzin"
        SourcingLanguage.ES -> "gasolina"
        else -> "essence"
    }
    "Diesel" -> when (language) {
        SourcingLanguage.NL -> "diesel"
        SourcingLanguage.DE -> "diesel"
        SourcingLanguage.ES -> "diesel"
        else -> "diesel"
    }
    "Hybride" -> when (language) {
        SourcingLanguage.NL -> "hybride"
        SourcingLanguage.DE -> "hybrid"
        SourcingLanguage.ES -> "híbrido"
        else -> "hybride"
    }
    "Électrique" -> when (language) {
        SourcingLanguage.NL -> "elektrisch"
        SourcingLanguage.DE -> "elektro"
        SourcingLanguage.ES -> "eléctrico"
        else -> "électrique"
    }
    else -> fuel
}

private fun localizedGearbox(gearbox: String, language: SourcingLanguage): String = when (gearbox) {
    "Automatique" -> when (language) {
        SourcingLanguage.NL -> "automaat"
        SourcingLanguage.DE -> "automatik"
        SourcingLanguage.ES -> "automático"
        else -> "automatique"
    }
    "Manuelle" -> when (language) {
        SourcingLanguage.NL -> "handgeschakeld"
        SourcingLanguage.DE -> "schaltgetriebe"
        SourcingLanguage.ES -> "manual"
        else -> "manuelle"
    }
    else -> gearbox
}

class GocarBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.GOCAR_BE
    override val supportsOfficialApi = false
    override val integrationNote = "Gocar.be"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.FR).let {
            if (it == SourcingLanguage.NL) SourcingLanguage.NL else SourcingLanguage.FR
        }
        val params = buildList {
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add("q" to term)
            filters.minPrice.toIntOrNull()?.let { add("price_min" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("price_max" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("mileage_max" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("year_min" to it.toString()) }
        }
        val path = if (lang == SourcingLanguage.NL) "nl/autos" else "fr/voitures"
        return buildUrlWithQuery("https://gocar.be/$path", params)
    }
}

class VroomBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.VROOM_BE
    override val supportsOfficialApi = false
    override val integrationNote = "Vroom.be"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.NL).let {
            if (it == SourcingLanguage.NL) SourcingLanguage.NL else SourcingLanguage.FR
        }
        val params = buildList {
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add("q" to term)
            filters.minPrice.toIntOrNull()?.let { add("priceMin" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("priceMax" to it.toString()) }
        }
        val path = if (lang == SourcingLanguage.NL) "nl/occasions" else "fr/voitures-occasion"
        return buildUrlWithQuery("https://www.vroom.be/$path", params)
    }
}

class AutovlanBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOVLAN_BE
    override val supportsOfficialApi = false
    override val integrationNote = "Autovlan.be"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.NL).let {
            if (it == SourcingLanguage.NL) SourcingLanguage.NL else SourcingLanguage.FR
        }
        val params = buildList {
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add("q" to term)
            filters.minPrice.toIntOrNull()?.let { add("price_min" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("price_max" to it.toString()) }
        }
        val path = if (lang == SourcingLanguage.NL) "nl/tweedehands-wagen" else "fr/voiture-occasion"
        return buildUrlWithQuery("https://www.autovlan.be/$path", params)
    }
}

class LeboncoinFrAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.LEBONCOIN_FR
    override val supportsOfficialApi = false
    override val integrationNote = "Leboncoin France"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            add("category" to if (filters.category == VehicleCategory.MOTO) "3" else "2")
            val term = filters.searchTerm(SourcingLanguage.FR)
            if (term.isNotBlank()) add("text" to term)
            val minP = filters.minPrice.ifBlank { "min" }
            val maxP = filters.maxPrice.ifBlank { "max" }
            if (filters.minPrice.isNotBlank() || filters.maxPrice.isNotBlank()) {
                add("price" to "$minP-$maxP")
            }
            if (filters.minYear.isNotBlank() || filters.maxYear.isNotBlank()) {
                add("regdate" to "${filters.minYear.ifBlank { "min" }}-${filters.maxYear.ifBlank { "max" }}")
            }
            filters.maxMileageKm.toIntOrNull()?.let { add("mileage" to "min-$it") }
            when (filters.gearbox) {
                "Automatique" -> add("gearbox" to "2")
                "Manuelle" -> add("gearbox" to "1")
            }
            when (filters.fuel) {
                "Essence" -> add("fuel" to "1")
                "Diesel" -> add("fuel" to "2")
                "Hybride" -> add("fuel" to "3")
                "Électrique" -> add("fuel" to "4")
                "GPL" -> add("fuel" to "5")
            }
            when (filters.sort) {
                SourcingSort.PRIX_CROISSANT -> { add("sort" to "price"); add("order" to "asc") }
                SourcingSort.PRIX_DECROISSANT -> { add("sort" to "price"); add("order" to "desc") }
                SourcingSort.ANNEE_RECENTE -> { add("sort" to "time"); add("order" to "desc") }
                else -> Unit
            }
        }
        return buildUrlWithQuery("https://www.leboncoin.fr/recherche", params)
    }
}

class LaCentraleFrAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.LACENTRALE_FR
    override val supportsOfficialApi = false
    override val integrationNote = "La Centrale"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.FR)
            if (term.isNotBlank()) add("makesModelsCommercialNames" to term)
            filters.minPrice.toIntOrNull()?.let { add("priceMin" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("priceMax" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("yearMin" to it.toString()) }
            filters.maxYear.toIntOrNull()?.let { add("yearMax" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("mileageMax" to it.toString()) }
            when (filters.fuel) {
                "Essence" -> add("fuel" to "ESS")
                "Diesel" -> add("fuel" to "DIE")
                "Hybride" -> add("fuel" to "HYB")
                "Électrique" -> add("fuel" to "ELEC")
            }
            when (filters.gearbox) {
                "Automatique" -> add("gearbox" to "AUTO")
                "Manuelle" -> add("gearbox" to "MANU")
            }
            when (filters.sort) {
                SourcingSort.PRIX_CROISSANT -> add("sortBy" to "priceAsc")
                SourcingSort.PRIX_DECROISSANT -> add("sortBy" to "priceDesc")
                SourcingSort.ANNEE_RECENTE -> add("sortBy" to "yearDesc")
                SourcingSort.KILOMETRAGE_CROISSANT -> add("sortBy" to "mileageAsc")
                else -> Unit
            }
        }
        return buildUrlWithQuery("https://www.lacentrale.fr/listing", params)
    }
}

class AutoScout24FrAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSCOUT24_FR
    override val supportsOfficialApi = false
    override val integrationNote = "AutoScout24 France"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = autoScoutCommonParams(filters, SourcingLanguage.FR) + autoscoutSort(filters)
        val base = if (filters.category == VehicleCategory.MOTO) "https://www.autoscout24.fr/lst-moto" else "https://www.autoscout24.fr/lst"
        return buildUrlWithQuery(base, params)
    }
}

class AutosphereFrAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSPHERE_FR
    override val supportsOfficialApi = false
    override val integrationNote = "Autosphere France"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.FR)
            if (term.isNotBlank()) add("q" to term)
            filters.minPrice.toIntOrNull()?.let { add("price_min" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("price_max" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("mileage_max" to it.toString()) }
        }
        return buildUrlWithQuery("https://www.autosphere.fr/recherche", params)
    }
}

class ParuVenduFrAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.PARUVENDU_FR
    override val supportsOfficialApi = false
    override val integrationNote = "ParuVendu Auto"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.FR)
            if (term.isNotBlank()) add("kw" to term)
            filters.minPrice.toIntOrNull()?.let { add("px0" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("px1" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("an0" to it.toString()) }
            filters.maxYear.toIntOrNull()?.let { add("an1" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("km1" to it.toString()) }
        }
        return buildUrlWithQuery("https://www.paruvendu.fr/auto-moto/listefo/default/default", params)
    }
}

class MobileDeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.MOBILE_DE
    override val supportsOfficialApi = false
    override val integrationNote = "mobile.de"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.DE)
        val params = buildList {
            add("dam" to "false")
            add("isSearchRequest" to "true")
            add("s" to "Car")
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add("q" to term)
            val minP = filters.minPrice.toIntOrNull()
            val maxP = filters.maxPrice.toIntOrNull()
            when {
                minP != null && maxP != null -> add("p" to "$minP:$maxP")
                minP != null -> add("p" to "$minP:")
                maxP != null -> add("p" to ":$maxP")
            }
            filters.maxMileageKm.toIntOrNull()?.let { add("ml" to ":$it") }
            filters.minYear.toIntOrNull()?.let { add("fr" to "$it:") }
            when (filters.fuel) {
                "Essence" -> add("fuel" to "PETROL")
                "Diesel" -> add("fuel" to "DIESEL")
                "Hybride" -> add("fuel" to "HYBRID")
                "Électrique" -> add("fuel" to "ELECTRIC")
                "GPL" -> add("fuel" to "LPG")
            }
            when (filters.gearbox) {
                "Automatique" -> add("gear" to "AUTOMATIC")
                "Manuelle" -> add("gear" to "MANUAL")
            }
            when (filters.sort) {
                SourcingSort.PRIX_CROISSANT -> add("sortOption" to "PRICE_ASC")
                SourcingSort.PRIX_DECROISSANT -> add("sortOption" to "PRICE_DESC")
                SourcingSort.KILOMETRAGE_CROISSANT -> add("sortOption" to "MILEAGE_ASC")
                SourcingSort.ANNEE_RECENTE -> add("sortOption" to "FIRST_REGISTRATION_DESC")
                SourcingSort.PUISSANCE_DESC -> add("sortOption" to "POWER_DESC")
                else -> Unit
            }
        }
        return buildUrlWithQuery("https://suchen.mobile.de/fahrzeuge/search.html", params)
    }
}

class KleinanzeigenDeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.KLEINANZEIGEN_DE
    override val supportsOfficialApi = false
    override val integrationNote = "Kleinanzeigen.de"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.DE)
        val term = filters.searchTerm(lang).ifBlank { "auto" }
        val encoded = URLEncoder.encode(term, "UTF-8")
        val priceSuffix = buildString {
            filters.minPrice.toIntOrNull()?.let { append("-preis:$it:") }
            filters.maxPrice.toIntOrNull()?.let { append("-preis::$it") }
        }
        val section = if (filters.category == VehicleCategory.MOTO) "s-motorraeder-roller" else "s-autos"
        val categoryId = if (filters.category == VehicleCategory.MOTO) "k0c305" else "k0c216"
        return "https://www.kleinanzeigen.de/$section/$encoded/$categoryId$priceSuffix"
    }
}

class AutoScout24DeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSCOUT24_DE
    override val supportsOfficialApi = false
    override val integrationNote = "AutoScout24 Allemagne"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = autoScoutCommonParams(filters, SourcingLanguage.DE) + autoscoutSort(filters)
        val base = if (filters.category == VehicleCategory.MOTO) "https://www.autoscout24.de/lst-moto" else "https://www.autoscout24.de/lst"
        return buildUrlWithQuery(base, params)
    }
}

class MarktplaatsNlAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.MARKTPLAATS_NL
    override val supportsOfficialApi = false
    override val integrationNote = "Marktplaats Pays-Bas"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.NL)
            if (term.isNotBlank()) add("query" to term)
            filters.minPrice.toIntOrNull()?.let { add("priceFromCents" to (it * 100).toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("priceToCents" to (it * 100).toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("mileageTo" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("yearFrom" to it.toString()) }
            filters.maxYear.toIntOrNull()?.let { add("yearTo" to it.toString()) }
            when (filters.fuel) {
                "Essence" -> add("fuel" to "benzine")
                "Diesel" -> add("fuel" to "diesel")
                "Hybride" -> add("fuel" to "hybride")
                "Électrique" -> add("fuel" to "elektrisch")
            }
            when (filters.gearbox) {
                "Automatique" -> add("transmission" to "automaat")
                "Manuelle" -> add("transmission" to "handgeschakeld")
            }
            when (filters.sort) {
                SourcingSort.PRIX_CROISSANT -> add("sortBy" to "PRICE")
                SourcingSort.PRIX_DECROISSANT -> add("sortBy" to "PRICE_DESC")
                SourcingSort.ANNEE_RECENTE -> add("sortBy" to "DATE")
                else -> Unit
            }
        }
        val section = if (filters.category == VehicleCategory.MOTO) "motoren" else "auto-s"
        return buildUrlWithQuery("https://www.marktplaats.nl/l/$section/", params)
    }
}

class AutoScout24NlAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSCOUT24_NL
    override val supportsOfficialApi = false
    override val integrationNote = "AutoScout24 Pays-Bas"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = autoScoutCommonParams(filters, SourcingLanguage.NL) + autoscoutSort(filters)
        val base = if (filters.category == VehicleCategory.MOTO) "https://www.autoscout24.nl/lst-moto" else "https://www.autoscout24.nl/lst"
        return buildUrlWithQuery(base, params)
    }
}

class AutoScout24LuAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSCOUT24_LU
    override val supportsOfficialApi = false
    override val integrationNote = "AutoScout24 Luxembourg"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = when (filters.languageFor(SourcingLanguage.FR)) {
            SourcingLanguage.DE -> SourcingLanguage.DE
            SourcingLanguage.NL -> SourcingLanguage.NL
            else -> SourcingLanguage.FR
        }
        val params = autoScoutCommonParams(filters, lang) + autoscoutSort(filters)
        val base = if (filters.category == VehicleCategory.MOTO) "https://www.autoscout24.lu/lst-moto" else "https://www.autoscout24.lu/${lang.code}/lst"
        return buildUrlWithQuery(base, params)
    }
}

class LuxautoLuAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.LUXAUTO_LU
    override val supportsOfficialApi = false
    override val integrationNote = "Luxauto Luxembourg"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = when (filters.languageFor(SourcingLanguage.FR)) {
            SourcingLanguage.DE -> SourcingLanguage.DE
            SourcingLanguage.NL -> SourcingLanguage.NL
            else -> SourcingLanguage.FR
        }
        val params = buildList {
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add("q" to term)
            filters.minPrice.toIntOrNull()?.let { add("price_min" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("price_max" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("km_max" to it.toString()) }
        }
        return buildUrlWithQuery("https://www.luxauto.lu/${lang.code}/recherche.html", params)
    }
}

class AutoScout24EsAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.AUTOSCOUT24_ES
    override val supportsOfficialApi = false
    override val integrationNote = "AutoScout24 Espagne"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = autoScoutCommonParams(filters, SourcingLanguage.ES) + autoscoutSort(filters)
        val base = if (filters.category == VehicleCategory.MOTO) "https://www.autoscout24.es/lst-moto" else "https://www.autoscout24.es/es/lst"
        return buildUrlWithQuery(base, params)
    }
}

class WallapopEsAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.WALLAPOP_ES
    override val supportsOfficialApi = false
    override val integrationNote = "Wallapop Espagne"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.ES).ifBlank { "coches de segunda mano" }
            add("keywords" to term)
            filters.minPrice.toIntOrNull()?.let { add("min_sale_price" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("max_sale_price" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("max_km" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("min_year" to it.toString()) }
            when (filters.sort) {
                SourcingSort.PRIX_CROISSANT -> add("sort_by" to "price_low_to_high")
                SourcingSort.PRIX_DECROISSANT -> add("sort_by" to "price_high_to_low")
                SourcingSort.ANNEE_RECENTE -> add("sort_by" to "newest")
                else -> add("sort_by" to "distance")
            }
        }
        return buildUrlWithQuery("https://es.wallapop.com/search", params)
    }
}

class MilanunciosEsAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.MILANUNCIOS_ES
    override val supportsOfficialApi = false
    override val integrationNote = "Milanuncios Espagne"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.ES)
            if (term.isNotBlank()) add("s" to term)
            filters.minPrice.toIntOrNull()?.let { add("desde" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("hasta" to it.toString()) }
        }
        val base = if (filters.category == VehicleCategory.MOTO) "https://www.milanuncios.com/motos-de-segunda-mano/" else "https://www.milanuncios.com/coches-de-segunda-mano/"
        return buildUrlWithQuery(base, params)
    }
}

class CochesNetEsAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.COCHES_NET_ES
    override val supportsOfficialApi = false
    override val integrationNote = "Coches.net Espagne"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.ES)
            if (term.isNotBlank()) add("Text" to term)
            filters.minPrice.toIntOrNull()?.let { add("PriceFrom" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("PriceTo" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("KmsTo" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("YearFrom" to it.toString()) }
            when (filters.sort) {
                SourcingSort.PRIX_CROISSANT -> add("Order" to "1")
                SourcingSort.PRIX_DECROISSANT -> add("Order" to "2")
                SourcingSort.ANNEE_RECENTE -> add("Order" to "3")
                else -> Unit
            }
        }
        return buildUrlWithQuery("https://www.coches.net/segunda-mano/", params)
    }
}

class TruckScout24Adapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.TRUCKSCOUT24
    override val supportsOfficialApi = false
    override val integrationNote = "Utilitaires & véhicules de commerce EU"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(filters.languageFor(SourcingLanguage.DE))
            if (term.isNotBlank()) add("search" to term)
            filters.minPrice.toIntOrNull()?.let { add("priceFrom" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("priceTo" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("mileageTo" to it.toString()) }
        }
        return buildUrlWithQuery("https://www.truckscout24.de/lkw-nutzfahrzeuge", params)
    }
}

class MotoOccasionBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.MOTO_OCCASION_BE
    override val supportsOfficialApi = false
    override val integrationNote = "Moto-Occasion.be (Belgique / Luxembourg)"
    override val motoOnly = true

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            filters.maxPrice.toIntOrNull()?.let { add("car_price_max" to it.toString()) }
        }
        return buildUrlWithQuery("https://www.moto-occasion.be/annonces/", params)
    }
}

class OccasionsMotosBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.OCCASIONS_MOTOS_BE
    override val supportsOfficialApi = false
    override val integrationNote = "Occasions Motos (Belgique)"
    override val motoOnly = true

    override fun buildSearchUrl(filters: SearchFilters): String =
        "https://occasions-motos.be/achat-de-motos-doccasion/"
}

class MotodocBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.MOTODOC_BE
    override val supportsOfficialApi = false
    override val integrationNote = "Motodoc (Wavre, Belgique)"
    override val motoOnly = true

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.FR)
            if (term.isNotBlank()) add("s" to term)
        }
        return buildUrlWithQuery("https://motodoc.be/motos/", params)
    }
}

class BeautosBeAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.BEAUTOS_BE
    override val supportsOfficialApi = false
    override val integrationNote = "BeAutos (Belgique)"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingLanguage.FR).let {
            if (it == SourcingLanguage.NL) SourcingLanguage.NL else SourcingLanguage.FR
        }
        val params = buildList {
            val term = filters.searchTerm(lang)
            if (term.isNotBlank()) add("q" to term)
            filters.maxPrice.toIntOrNull()?.let { add("price_max" to it.toString()) }
        }
        val path = if (lang == SourcingLanguage.NL) "nl" else "fr"
        return buildUrlWithQuery("https://beautos.be/$path/autos", params)
    }
}

class ViaBovagNlAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.VIABOVAG_NL
    override val supportsOfficialApi = false
    override val integrationNote = "viaBOVAG.nl (Pays-Bas)"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.NL)
            if (term.isNotBlank()) add("Keywords" to term)
            filters.minPrice.toIntOrNull()?.let { add("PriceFrom" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("PriceTo" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("YearFrom" to it.toString()) }
            filters.maxYear.toIntOrNull()?.let { add("YearTo" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("MileageTo" to it.toString()) }
        }
        val base = if (filters.category == VehicleCategory.MOTO) {
            "https://www.viabovag.nl/motoren/occasion"
        } else {
            "https://www.viabovag.nl/auto/occasion"
        }
        return buildUrlWithQuery(base, params)
    }
}

class GaspedaalNlAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.GASPEDAAL_NL
    override val supportsOfficialApi = false
    override val integrationNote = "Gaspedaal.nl (Pays-Bas)"
    override val supportsMoto = false

    override fun buildSearchUrl(filters: SearchFilters): String {
        val params = buildList {
            val term = filters.searchTerm(SourcingLanguage.NL)
            if (term.isNotBlank()) add("trefw" to term)
            filters.minPrice.toIntOrNull()?.let { add("pmin" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("pmax" to it.toString()) }
        }
        return buildUrlWithQuery("https://www.gaspedaal.nl/aanbod", params)
    }
}

class FacebookMarketplaceAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.FACEBOOK_MARKETPLACE
    override val supportsOfficialApi = false
    override val integrationNote = "Facebook Marketplace"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val market = when (filters.regionOrCountry.trim().uppercase(Locale.ROOT)) {
            "NL" -> "nl"
            "LU" -> "lu"
            "FR" -> "fr"
            "DE" -> "de"
            "ES" -> "es"
            else -> "be"
        }
        val params = buildList {
            val term = filters.searchTerm(filters.languageFor(SourcingMarkets.defaultLanguage(market)))
            if (term.isNotBlank()) add("query" to term)
            filters.minPrice.toIntOrNull()?.let { add("minPrice" to it.toString()) }
            filters.maxPrice.toIntOrNull()?.let { add("maxPrice" to it.toString()) }
            filters.minYear.toIntOrNull()?.let { add("minYear" to it.toString()) }
            filters.maxYear.toIntOrNull()?.let { add("maxYear" to it.toString()) }
            filters.maxMileageKm.toIntOrNull()?.let { add("maxMileage" to it.toString()) }
            localeCode(filters)?.let { add("locale" to it) }
        }
        return buildUrlWithQuery("https://www.facebook.com/marketplace/$market/search/", params)
    }
}

class FacebookGroupsAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.FACEBOOK_GROUPS
    override val supportsOfficialApi = false
    override val integrationNote = "Groupes Facebook Auto"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingMarkets.defaultLanguage(filters.regionOrCountry))
        val geo = when (filters.regionOrCountry.trim().uppercase(Locale.ROOT)) {
            "BE" -> localizedTerm(filters, lang, "Belgique", "België", "Belgien", "Bélgica")
            "NL" -> localizedTerm(filters, lang, "Pays-Bas", "Nederland", "Niederlande", "Países Bajos")
            "LU" -> localizedTerm(filters, lang, "Luxembourg", "Luxemburg", "Luxemburg", "Luxemburgo")
            "FR" -> localizedTerm(filters, lang, "France", "Frankrijk", "Frankreich", "Francia")
            "DE" -> localizedTerm(filters, lang, "Allemagne", "Duitsland", "Deutschland", "Alemania")
            "ES" -> localizedTerm(filters, lang, "Espagne", "Spanje", "Spanien", "España")
            "BENELUX" -> "Benelux"
            else -> localizedTerm(filters, lang, "Belgique France Allemagne", "Benelux", "Benelux", "España Benelux")
        }
        val autoTerm = localizedTerm(filters, lang, "voiture occasion", "auto occasion", "Gebrauchtwagen", "coche de segunda mano")
        val term = listOf(autoTerm, filters.searchTerm(lang), geo)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val params = buildList {
            add("q" to term)
            localeCode(filters)?.let { add("locale" to it) }
        }
        return buildUrlWithQuery("https://www.facebook.com/search/groups/", params)
    }
}

class WhatsAppChannelsAdapter : MarketplaceProviderAdapter {
    override val platformId = MarketplacePlatformId.WHATSAPP_CHANNELS
    override val supportsOfficialApi = false
    override val integrationNote = "Canaux WhatsApp publics seulement (les groupes privés ne sont pas lisibles automatiquement)"

    override fun buildSearchUrl(filters: SearchFilters): String {
        val lang = filters.languageFor(SourcingMarkets.defaultLanguage(filters.regionOrCountry))
        val autoTerm = localizedTerm(filters, lang, "voiture occasion", "auto occasion", "Gebrauchtwagen", "coche de segunda mano")
        val term = filters.searchTerm(lang)
        val query = "(site:whatsapp.com/channel OR site:chat.whatsapp.com) ($autoTerm OR $term)"
        return buildUrlWithQuery("https://www.google.com/search", listOf("q" to query))
    }
}

object MarketplaceRegistry {
    val adapters: List<MarketplaceProviderAdapter> = listOf(
        AutoScout24BeAdapter(),
        DeuxiemeMainAdapter(),
        GocarBeAdapter(),
        VroomBeAdapter(),
        AutovlanBeAdapter(),
        MotoOccasionBeAdapter(),
        OccasionsMotosBeAdapter(),
        MotodocBeAdapter(),
        BeautosBeAdapter(),
        LeboncoinFrAdapter(),
        LaCentraleFrAdapter(),
        AutoScout24FrAdapter(),
        AutosphereFrAdapter(),
        ParuVenduFrAdapter(),
        MobileDeAdapter(),
        KleinanzeigenDeAdapter(),
        AutoScout24DeAdapter(),
        MarktplaatsNlAdapter(),
        AutoScout24NlAdapter(),
        ViaBovagNlAdapter(),
        GaspedaalNlAdapter(),
        AutoScout24LuAdapter(),
        LuxautoLuAdapter(),
        AutoScout24EsAdapter(),
        WallapopEsAdapter(),
        MilanunciosEsAdapter(),
        CochesNetEsAdapter(),
        TruckScout24Adapter(),
        FacebookMarketplaceAdapter(),
        FacebookGroupsAdapter(),
        WhatsAppChannelsAdapter()
    )

    fun adaptersFor(country: String): List<MarketplaceProviderAdapter> {
        val code = country.trim().uppercase(Locale.ROOT)
        return when (code) {
            "", "TOUS" -> adapters
            "BENELUX" -> adapters.filter { adapter ->
                adapter.platformId.supportedMarkets.any { it in setOf("BE", "NL", "LU") }
            }
            else -> adapters.filter { code in it.platformId.supportedMarkets }
        }
    }
}
