package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine
import com.sentinelledigital.autoflip.domain.marketplace.MarketplacePlatformId
import com.sentinelledigital.autoflip.domain.marketplace.MarketplaceRegistry
import com.sentinelledigital.autoflip.domain.marketplace.SearchFilters
import com.sentinelledigital.autoflip.domain.marketplace.SourceKind
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCriteria
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.SourcingMarkets
import com.sentinelledigital.autoflip.domain.marketplace.SourcingSort
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcingCatalogTest {

    @Test
    fun `new radar sort modes prioritize supported evidence and put high scam risk last`() {
        val recentSafe = listing("safe-new", "Toyota Yaris", price = 12_000.0).copy(
            retrievedAtMs = 3_000, scamScore = 92, scamRiskLevel = "LOW", confidenceScore = 85,
            commercialScore = 76, commercialLabel = "Intéressante"
        )
        val marketDeal = listing("market-deal", "Toyota Yaris", price = 13_000.0).copy(
            retrievedAtMs = 1_000, scamScore = 78, scamRiskLevel = "MODERATE", confidenceScore = 85,
            commercialScore = 82, comparableCount = 4, marketMedianPrice = 18_000.0,
            belowMarketPercent = 27.7
        )
        val riskyCheap = listing("risky", "Toyota Yaris", price = 500.0).copy(
            retrievedAtMs = 4_000, scamScore = 20, scamRiskLevel = "HIGH", confidenceScore = 90,
            commercialScore = 35, comparableCount = 4, marketMedianPrice = 18_000.0,
            belowMarketPercent = 97.2
        )
        val all = listOf(recentSafe, marketDeal, riskyCheap)
        val byMarket = SourcingCatalogEngine.filterAndSort(all, SourcingCriteria(sort = SourcingSort.PRIX_SOUS_MARCHE))
        assertEquals("market-deal", byMarket.first().id)
        val byRisk = SourcingCatalogEngine.filterAndSort(all, SourcingCriteria(sort = SourcingSort.RISQUE_FAIBLE))
        assertEquals("risky", byRisk.last().id)
        val byNew = SourcingCatalogEngine.filterAndSort(all, SourcingCriteria(sort = SourcingSort.NOUVEAUTES))
        assertEquals("risky", byNew.first().id)
    }

    private fun listing(
        id: String,
        title: String,
        year: Int = 2020,
        mileageKm: Int = 80_000,
        price: Double = 10_000.0,
        fuel: String = "Essence",
        gearbox: String = "Manuelle",
        country: String = "BE",
        seller: String = "UNKNOWN",
        url: String = "https://www.autoscout24.be/fr/offres/$id",
        commercial: Boolean = false
    ) = LiveWebListing(
        id = id,
        title = title,
        brand = title.substringBefore(" "),
        model = title.substringAfter(" ", ""),
        year = year,
        mileageKm = mileageKm,
        fuel = fuel,
        gearbox = gearbox,
        askingPrice = price,
        originCountry = country,
        sellerType = seller,
        sourcePlatform = "Test",
        sourceDomain = "autoscout24.be",
        listingUrl = url,
        isCommercialOrUtility = commercial,
        confidenceScore = 70
    )

    @Test
    fun `catalog covers all six markets and benelux with 31 platform pages`() {
        val codes = SourcingMarkets.options.map { it.code }
        assertTrue(codes.containsAll(listOf("Tous", "BENELUX", "BE", "NL", "LU", "FR", "DE", "ES")))
        assertEquals(31, MarketplaceRegistry.adapters.size)

        val es = MarketplaceRegistry.adaptersFor("ES").map { it.platformId }
        assertTrue(
            es.containsAll(
                listOf(
                    MarketplacePlatformId.WALLAPOP_ES,
                    MarketplacePlatformId.MILANUNCIOS_ES,
                    MarketplacePlatformId.COCHES_NET_ES,
                    MarketplacePlatformId.AUTOSCOUT24_ES
                )
            )
        )
        assertFalse(MarketplacePlatformId.AUTOSCOUT24_BE in es)

        val lu = MarketplaceRegistry.adaptersFor("LU").map { it.platformId }
        assertTrue(lu.containsAll(listOf(MarketplacePlatformId.AUTOSCOUT24_LU, MarketplacePlatformId.LUXAUTO_LU)))

        val benelux = MarketplaceRegistry.adaptersFor("BENELUX").map { it.platformId }
        assertTrue(
            benelux.containsAll(
                listOf(
                    MarketplacePlatformId.AUTOSCOUT24_BE,
                    MarketplacePlatformId.MARKTPLAATS_NL,
                    MarketplacePlatformId.AUTOSCOUT24_LU
                )
            )
        )
        assertFalse(MarketplacePlatformId.LEBONCOIN_FR in benelux)
        assertFalse(MarketplacePlatformId.WALLAPOP_ES in benelux)

        val pages = SourcingCatalogEngine.catalogPages(
            SearchFilters(category = VehicleCategory.UTILITAIRE, language = SourcingLanguage.NL),
            country = "BENELUX"
        )
        assertTrue(pages.isNotEmpty())
        assertTrue(pages.all { it.url.startsWith("https://") })

        val be = MarketplaceRegistry.adaptersFor("BE").map { it.platformId }
        assertTrue(
            be.containsAll(
                listOf(
                    MarketplacePlatformId.MOTO_OCCASION_BE,
                    MarketplacePlatformId.OCCASIONS_MOTOS_BE,
                    MarketplacePlatformId.MOTODOC_BE,
                    MarketplacePlatformId.BEAUTOS_BE
                )
            )
        )
        val nl = MarketplaceRegistry.adaptersFor("NL").map { it.platformId }
        assertTrue(nl.containsAll(listOf(MarketplacePlatformId.VIABOVAG_NL, MarketplacePlatformId.GASPEDAAL_NL)))

        val motoPages = SourcingCatalogEngine.catalogPages(
            SearchFilters(category = VehicleCategory.MOTO),
            country = "TOUS"
        ).map { it.platformId }
        assertTrue(
            motoPages.containsAll(
                listOf(
                    MarketplacePlatformId.MOTO_OCCASION_BE,
                    MarketplacePlatformId.OCCASIONS_MOTOS_BE,
                    MarketplacePlatformId.MOTODOC_BE,
                    MarketplacePlatformId.VIABOVAG_NL
                )
            )
        )
        assertFalse(MarketplacePlatformId.GASPEDAAL_NL in motoPages)
        assertFalse(MarketplacePlatformId.BEAUTOS_BE in motoPages)
        val carPages = SourcingCatalogEngine.catalogPages(
            SearchFilters(category = VehicleCategory.CITADINE),
            country = "TOUS"
        ).map { it.platformId }
        assertFalse(MarketplacePlatformId.MOTODOC_BE in carPages)
    }

    @Test
    fun `moto category points catalog links to motorcycle sections`() {
        val motoFilters = SearchFilters(category = VehicleCategory.MOTO)
        val urls = MarketplaceRegistry.adapters.associate { adapter ->
            adapter.platformId to adapter.buildSearchUrl(motoFilters.copy(regionOrCountry = "BE"))
        }
        assertTrue("autoscout24.be/fr/lst-moto" in urls.getValue(MarketplacePlatformId.AUTOSCOUT24_BE))
        assertTrue("autoscout24.fr/lst-moto" in urls.getValue(MarketplacePlatformId.AUTOSCOUT24_FR))
        assertTrue("/l/motos/" in urls.getValue(MarketplacePlatformId.DEUXIEME_MAIN))
        assertTrue("category=3" in urls.getValue(MarketplacePlatformId.LEBONCOIN_FR))
        assertTrue("s-motorraeder-roller" in urls.getValue(MarketplacePlatformId.KLEINANZEIGEN_DE))
        assertTrue("/l/motoren/" in urls.getValue(MarketplacePlatformId.MARKTPLAATS_NL))
        assertTrue("motos-de-segunda-mano" in urls.getValue(MarketplacePlatformId.MILANUNCIOS_ES))
        assertTrue("viabovag.nl/motoren/occasion" in urls.getValue(MarketplacePlatformId.VIABOVAG_NL))
        assertTrue("moto-occasion.be/annonces" in urls.getValue(MarketplacePlatformId.MOTO_OCCASION_BE))

        val fr = MarketplaceRegistry.adapters.first { it.platformId == MarketplacePlatformId.AUTOSCOUT24_FR }
        val carUrl = fr.buildSearchUrl(motoFilters.copy(category = VehicleCategory.CITADINE))
        assertFalse("/fr/lst" in carUrl)
        assertTrue("autoscout24.fr/lst" in carUrl)
    }

    @Test
    fun `search filters carry category language price year seller and sort into generated urls`() {
        val filters = SearchFilters(
            brandAndModel = "",
            minPrice = "8000",
            maxPrice = "15000",
            minYear = "2018",
            maxYear = "2023",
            maxMileageKm = "120000",
            fuel = "Diesel",
            gearbox = "Automatique",
            sellerFilter = "Professionnel",
            category = VehicleCategory.CITADINE,
            euroFilter = EuroFilter.EURO_6_PLUS,
            sort = SourcingSort.PRIX_CROISSANT,
            language = SourcingLanguage.ES,
            regionOrCountry = "ES"
        )
        val urls = MarketplaceRegistry.adaptersFor("ES").associate { it.platformId to it.buildSearchUrl(filters) }
        val autoScout = urls.getValue(MarketplacePlatformId.AUTOSCOUT24_ES)
        assertTrue("autoscout24.es/es/lst" in autoScout)
        assertTrue("q=utilitario" in autoScout)
        assertTrue("fuel=D" in autoScout)
        assertTrue("gear=A" in autoScout)
        assertTrue("custtype=D" in autoScout)
        assertTrue("pricefrom=8000" in autoScout)
        assertTrue("priceto=15000" in autoScout)
        assertTrue("fregfrom=2018" in autoScout)
        assertTrue("kmto=120000" in autoScout)
        assertTrue("sort=price" in autoScout)

        val wallapop = urls.getValue(MarketplacePlatformId.WALLAPOP_ES)
        assertTrue("keywords=utilitario" in wallapop)
        assertTrue("sort_by=price_low_to_high" in wallapop)

        val fb = MarketplaceRegistry.adapters
            .first { it.platformId == MarketplacePlatformId.FACEBOOK_MARKETPLACE }
            .buildSearchUrl(filters.copy(regionOrCountry = "ES", language = SourcingLanguage.ES))
        assertTrue("facebook.com/marketplace/es/search" in fb)
        assertTrue("locale=es_ES" in fb)
    }

    @Test
    fun `euro norm engine separates explicit norms from year estimates`() {
        val explicit = EuroNormEngine.inferFrom(2014, "Diesel", "VW Passat Euro 6d-TEMP")
        assertEquals(EuroNorm.EURO_6D, explicit.norm)
        assertTrue(explicit.isExplicit)
        assertTrue(EuroFilter.EURO_6_PLUS.matches(explicit))

        val diesel2014 = EuroNormEngine.inferFrom(2014, "Diesel")
        assertEquals(EuroNorm.EURO_5, diesel2014.norm)
        assertFalse(diesel2014.isExplicit)
        assertTrue(EuroFilter.EURO_5_PLUS.matches(diesel2014))
        assertFalse(EuroFilter.EURO_6_PLUS.matches(diesel2014))

        val diesel2018 = EuroNormEngine.inferFrom(2018, "Diesel")
        assertEquals(EuroNorm.EURO_6, diesel2018.norm)
        assertTrue(EuroFilter.EURO_6_PLUS.matches(diesel2018))

        val petrol2010 = EuroNormEngine.inferFrom(2010, "Essence")
        assertEquals(EuroNorm.EURO_4, petrol2010.norm)
        assertTrue(EuroFilter.AVANT_EURO_5.matches(petrol2010))

        val electric = EuroNormEngine.inferFrom(2021, "Électrique")
        assertEquals(EuroNorm.ZERO_EMISSION, electric.norm)
        assertTrue(EuroFilter.ZERO_EMISSION.matches(electric))

        assertEquals(EuroNorm.INCONNUE, EuroNormEngine.inferFrom(0, "Diesel").norm)
    }

    @Test
    fun `sourcing filter applies benelux country euro pro budget and sort`() {
        val beBmw = listing("be-bmw", "BMW 320d", year = 2019, price = 12_000.0, fuel = "Diesel", mileageKm = 90_000, country = "BE")
        val nlClio = listing("nl-clio", "Renault Clio", year = 2018, price = 9_000.0, fuel = "Essence", mileageKm = 60_000, country = "NL")
        val luVan = listing("lu-van", "Renault Trafic", year = 2017, price = 15_000.0, fuel = "Diesel", mileageKm = 140_000, country = "LU", commercial = true)
        val esTesla = listing("es-tesla", "Tesla Model 3", year = 2021, price = 20_000.0, fuel = "Électrique", country = "ES")
        val oldDiesel = listing("be-old", "Peugeot 308", year = 2008, price = 4_000.0, fuel = "Diesel", country = "BE")

        val criteria = SourcingCriteria(
            country = "BENELUX",
            includeCommercial = false,
            euroFilter = EuroFilter.EURO_6_PLUS,
            sort = SourcingSort.PRIX_CROISSANT
        )
        val result = SourcingCatalogEngine.filterAndSort(listOf(beBmw, nlClio, luVan, esTesla, oldDiesel), criteria)
        assertEquals(listOf("nl-clio", "be-bmw"), result.map { it.id })

        val utilOnly = SourcingCatalogEngine.filterAndSort(
            listOf(beBmw, luVan),
            SourcingCriteria(country = "BENELUX", category = VehicleCategory.UTILITAIRE)
        )
        assertEquals(listOf("lu-van"), utilOnly.map { it.id })
    }

    @Test
    fun `source kind detects facebook groups whatsapp and filters provenance`() {
        val group = listing(
            id = "fb-group",
            title = "Volkswagen Golf 7",
            url = "https://www.facebook.com/groups/annonces.auto.belgique/permalink/42"
        )
        val whatsapp = listing(
            id = "wa-channel",
            title = "Audi A3",
            url = "https://www.whatsapp.com/channel/0029VaAuto"
        )
        val portal = listing("portal", "Peugeot 208")

        assertEquals(SourceKind.FACEBOOK_GROUPE, SourceKind.fromListing(group))
        assertEquals("annonces auto belgique", SourceKind.groupNameFromUrl(group.listingUrl))
        assertEquals(SourceKind.WHATSAPP, SourceKind.fromListing(whatsapp))
        assertEquals("0029VaAuto", SourceKind.groupNameFromUrl(whatsapp.listingUrl))
        assertEquals(SourceKind.PLATEFORME, SourceKind.fromListing(portal))

        val groupsOnly = SourcingCatalogEngine.filterAndSort(
            listOf(group, whatsapp, portal),
            SourcingCriteria(sourceKind = SourceKind.FACEBOOK_GROUPE)
        )
        assertEquals(listOf("fb-group"), groupsOnly.map { it.id })
    }

    @Test
    fun `sort puts cheapest first best deals first and unknown prices last`() {
        val cheap = listing("cheap", "Dacia Sandero", year = 2017, price = 5_000.0, mileageKm = 110_000)
        val expensive = listing("expensive", "BMW Série 3", year = 2021, price = 28_000.0, mileageKm = 30_000)
        val unknown = listing("unknown", "Renault Clio", year = 2019, price = 0.0, mileageKm = 0)

        val cheapest = SourcingCatalogEngine.filterAndSort(
            listOf(unknown, expensive, cheap),
            SourcingCriteria(sort = SourcingSort.PRIX_CROISSANT)
        )
        assertEquals(listOf("cheap", "expensive", "unknown"), cheapest.map { it.id })

        val recent = SourcingCatalogEngine.filterAndSort(
            listOf(cheap, expensive, unknown),
            SourcingCriteria(sort = SourcingSort.ANNEE_RECENTE)
        )
        assertEquals("expensive", recent.first().id)

        val lowKm = SourcingCatalogEngine.filterAndSort(
            listOf(cheap, expensive, unknown),
            SourcingCriteria(sort = SourcingSort.KILOMETRAGE_CROISSANT)
        )
        assertEquals(listOf("expensive", "cheap", "unknown"), lowKm.map { it.id })

        val best = SourcingCatalogEngine.filterAndSort(
            listOf(cheap, expensive),
            SourcingCriteria(sort = SourcingSort.MEILLEURE_AFFAIRE)
        )
        assertEquals(2, best.size)
    }

    @Test
    fun `empty query expands to the localized category keyword only when needed`() {
        assertEquals(
            "utilitario",
            SourcingCatalogEngine.expandedQuery("", VehicleCategory.CITADINE, SourcingLanguage.ES, "ES")
        )
        assertEquals(
            "Golf",
            SourcingCatalogEngine.expandedQuery("Golf", VehicleCategory.CITADINE, SourcingLanguage.ES, "ES")
        )
        assertEquals(
            "",
            SourcingCatalogEngine.expandedQuery("", VehicleCategory.TOUTES, SourcingLanguage.FR, "BE")
        )
    }
}
