package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceSourcePlanner
import com.sentinelledigital.autoflip.domain.engine.BackendListingMerger
import com.sentinelledigital.autoflip.domain.engine.ListingSpecHighlighter
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.SpecTone
import com.sentinelledigital.autoflip.domain.marketplace.SearchSpelling
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCriteria
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmaxSpellingSearchTest {
    private fun ad(title: String, km: Int = 20_000, summary: String = "") = LiveWebListing(
        id = title, title = title, brand = "", model = "", year = 2018, mileageKm = km,
        fuel = "Essence", gearbox = "Automatique", askingPrice = 8000.0, originCountry = "BE",
        sellerType = "PRIVATE", sourcePlatform = "2dehands", sourceDomain = "2dehands.be",
        listingUrl = "https://www.2dehands.be/v/${title.hashCode()}", summary = summary
    )

    private val queries = listOf("TMAX", "T-MAX", "t max", "Tmax 530", "Yamaha TMAX", "yamaha t-max 560", "T.MAX")
    private val ads = listOf("Yamaha T-Max 530 DX", "TMAX 560 Tech Max", "T MAX 500", "t-max 530", "Yamaha Tmax", "T.Max 500")

    @Test
    fun everySpellingIsAMotoSearch() {
        queries.forEach { q ->
            assertEquals(q, VehicleCategory.MOTO, LiveMarketplaceSourcePlanner.resolveQueryCategory(q, VehicleCategory.TOUTES))
        }
    }

    @Test
    fun everySpellingFindsEveryWayTheAdIsWritten() {
        queries.forEach { q ->
            val criteria = SourcingCriteriaParser.parse(q)
            val category = LiveMarketplaceSourcePlanner.resolveQueryCategory(q, VehicleCategory.TOUTES)
            ads.map(::ad).forEach { listing ->
                assertTrue("$q / ${listing.title} criteria", SourcingCriteriaParser.matches(listing, criteria))
                assertTrue("$q / ${listing.title} moto", VehicleCategory.MOTO.matches(listing))
                assertTrue("$q / ${listing.title} server", BackendListingMerger.matchesQuery(listing, q))
                val kept = SourcingCatalogEngine.filterAndSort(listOf(listing), SourcingCriteria(query = q, category = category))
                assertEquals("$q / ${listing.title} filters", 1, kept.size)
            }
        }
    }

    @Test
    fun portalsGetTheGluedSpelling() {
        assertEquals("tmax 560", SearchSpelling.portalQuery("T-MAX 560"))
        assertEquals("tmax", SearchSpelling.portalQuery("t max"))
        assertEquals("Yamaha tmax techmax", SearchSpelling.portalQuery("Yamaha TMAX Tech-Max"))
        assertEquals("xmax 125", SearchSpelling.portalQuery("X-Max 125"))
        assertEquals("Golf GTI", SearchSpelling.portalQuery("Golf GTI"))
    }

    @Test
    fun carsStayCars() {
        assertTrue(!VehicleCategory.MOTO.matches(ad("Volkswagen Golf 1.6 TDI")))
    }

    @Test
    fun mileageIsAlwaysOnTheCardFront() {
        val known = ListingSpecHighlighter.chips(ad("Yamaha TMAX", km = 32_148))
        assertEquals("32 148 km".replace(" ", ""), known.first().text.replace(Regex("\\s"), ""))
        val fromText = ListingSpecHighlighter.chips(ad("YAMAHA TMAX 530 * 2012 * 32.148 km", km = 0))
        assertTrue(fromText.first().text.replace(Regex("\\s"), "").startsWith("32"))
        val unknown = ListingSpecHighlighter.chips(ad("Yamaha TMAX", km = 0))
        assertEquals("Km ?", unknown.first().text)
        assertEquals(SpecTone.CAUTION, unknown.first().tone)
        assertEquals(250_000, ListingSpecHighlighter.mileageOf(ad("Peugeot", km = 0, summary = "bj 2012 km 250000")))
    }
}

class MarktplaatsAttributesTest {
    @org.junit.Test
    fun yearAndMileageComeFromAttributes() {
        val json = """
            {"props":{"pageProps":{"searchRequestAndResponse":{"listings":[{
              "title":"Yamaha TMAX 560 Tech MAX ABS",
              "vipUrl":"/v/motoren/scooters-yamaha/m1/yamaha-tmax",
              "priceInfo":{"priceCents":1380000},
              "categorySpecificDescription":"Yamaha t-max tech max 2025 garantie 801Km gereden",
              "attributes":[{"key":"constructionYear","value":"2025"},{"key":"mileage","value":"801","unit":"km"}]
            }]}}}}
        """.trimIndent()
        val listing = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplacePortalParsers.extractListingsFromNextData(
            json, "https://www.marktplaats.nl/l/motoren/q/tmax/", "Marktplaats.nl", "marktplaats.nl", "NL"
        ).single()
        org.junit.Assert.assertEquals(801, listing.mileageKm)
        org.junit.Assert.assertEquals(2025, listing.year)
        org.junit.Assert.assertEquals(13800.0, listing.askingPrice, 0.1)
        org.junit.Assert.assertTrue(listing.summary.contains("801"))
    }
}
