package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.groups.GroupWatchStore
import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.SharedListingAnalyzer
import com.sentinelledigital.autoflip.domain.engine.VehicleTaxonomy
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCriteria
import com.sentinelledigital.autoflip.domain.marketplace.SourcingLanguage
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpandedVehiclesAndGroupWatchTest {

    @Before
    fun resetGroupWatch() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        GroupWatchStore.clear(context)
        GroupWatchStore.setAutoImportEnabled(context, false)
    }

    @Test
    fun `every vehicle family is recognised from multilingual ads`() {
        val cases = mapOf(
            VehicleCategory.MOTO to listOf(
                "Yamaha MT-07 2020 12 000 km 6 500 €",
                "Motor Kawasaki Z900 te koop 2019",
                "Honda Africa Twin 1100 DCT occasion"
            ),
            VehicleCategory.CAMION to listOf(
                "MAN TGX 18.440 2019 450 000 km 32 000 €",
                "LKW Scania R450 2020 zu verkaufen",
                "Camión Volvo FH tractora 2018"
            ),
            VehicleCategory.CAMPING_CAR to listOf(
                "Camping-car Adria Matrix 2021 60 000 km 38 000 €",
                "Wohnmobil Hymer B-Class 2020",
                "Autocaravana Knaus 2022 diésel"
            ),
            VehicleCategory.REMORQUE to listOf(
                "Remorque porte-voiture plateau 2020 2 500 €",
                "Aanhanger dieplader 2019",
                "Remolque portacoches 2021"
            ),
            VehicleCategory.BUS to listOf(
                "Minibus Mercedes Sprinter 2018 22 places",
                "Autocar MAN Lion's Coach 2017",
                "Reisebus Setra 2016 deutschland"
            ),
            VehicleCategory.ENGIN_CHANTIER to listOf(
                "Mini-pelle Caterpillar 2019 1 500 h",
                "Graafmachine Volvo EC140 2020",
                "Retroexcavadora JCB 2018"
            ),
            VehicleCategory.UTILITAIRE to listOf(
                "Renault Trafic 2019 120 000 km 11 500 €",
                "Bestelwagen Mercedes Sprinter 2020 diesel",
                "Furgoneta Ford Transit 2018"
            )
        )
        cases.forEach { (category, texts) ->
            texts.forEach { text ->
                assertTrue("$category should match: $text", category.matchesText(text))
                assertEquals("detectFromText: $text", category, VehicleCategory.detectFromText(text))
                assertEquals("taxonomy: $text", category, VehicleTaxonomy.detectCategory(text))
            }
        }
    }

    @Test
    fun `short commercial words do not match inside unrelated words`() {
        assertFalse(VehicleCategory.CAMION.matchesText("Camionnette Renault Trafic"))
        assertFalse(VehicleTaxonomy.isCommercialOrUtility("Avantage fiscal et business rentable"))
        assertTrue(VehicleTaxonomy.isCommercialOrUtility("Camion MAN 26.440 6x4"))
        assertTrue(VehicleTaxonomy.isCommercialOrUtility("Van aménagé Ford Transit Custom"))
        assertTrue(VehicleTaxonomy.isCommercialOrUtility("Wohnmobil Hymer 2021"))
        assertFalse(VehicleTaxonomy.isMotorcycleOrLeisure("Volvo XC60 automatique essence"))
        assertTrue(VehicleTaxonomy.isMotorcycleOrLeisure("Yamaha MT-07 125 cc permis A2"))
    }

    @Test
    fun `expanded query uses the local keyword of the detected family`() {
        assertEquals("moto", SourcingCatalogEngine.expandedQuery("", VehicleCategory.MOTO, SourcingLanguage.FR, "Tous"))
        assertEquals("motorrad", SourcingCatalogEngine.expandedQuery("", VehicleCategory.MOTO, SourcingLanguage.DE, "DE"))
        assertEquals("camper", SourcingCatalogEngine.expandedQuery("", VehicleCategory.CAMPING_CAR, SourcingLanguage.NL, "NL"))
        assertEquals("lkw", SourcingCatalogEngine.expandedQuery("", VehicleCategory.CAMION, SourcingLanguage.DE, "DE"))
        assertEquals("camping-car", SourcingCatalogEngine.expandedQuery("", VehicleCategory.CAMPING_CAR, SourcingLanguage.FR, "FR"))
        assertEquals("MAN TGX", SourcingCatalogEngine.expandedQuery("MAN TGX", VehicleCategory.CAMION, SourcingLanguage.FR, "BE"))
    }

    @Test
    fun `commercial families are kept when the family itself is selected`() {
        val truck = sampleListing(id = "truck", title = "MAN TGX 2019", commercial = true)
        val camper = sampleListing(id = "camper", title = "Camping-car Adria 2021", commercial = true)
        val van = sampleListing(id = "van", title = "Renault Trafic 2019", commercial = true)
        val moto = sampleListing(id = "moto", title = "Yamaha MT-07 2020", commercial = false)
        val all = listOf(truck, camper, van, moto)

        val truckFilter = SourcingCriteria(includeCommercial = false, category = VehicleCategory.CAMION)
        assertEquals(listOf("truck"), SourcingCatalogEngine.filterAndSort(all, truckFilter).map { it.id })

        val camperFilter = SourcingCriteria(includeCommercial = false, category = VehicleCategory.CAMPING_CAR)
        assertEquals(listOf("camper"), SourcingCatalogEngine.filterAndSort(all, camperFilter).map { it.id })

        // Vans must not swallow trucks or campers.
        val vanFilter = SourcingCriteria(includeCommercial = false, category = VehicleCategory.UTILITAIRE)
        assertEquals(listOf("van"), SourcingCatalogEngine.filterAndSort(all, vanFilter).map { it.id })

        val allWithoutCommercial = SourcingCriteria(includeCommercial = false, category = VehicleCategory.TOUTES)
        assertEquals(listOf("moto"), SourcingCatalogEngine.filterAndSort(all, allWithoutCommercial).map { it.id })

        val motoFilter = SourcingCriteria(includeCommercial = false, category = VehicleCategory.MOTO)
        assertEquals(listOf("moto"), SourcingCatalogEngine.filterAndSort(all, motoFilter).map { it.id })
    }

    @Test
    fun `parser and shared analyzer identify trucks, campers and motorcycles`() {
        val truck = ListingParserEngine.parseFromTextHeuristic("MAN TGX 2019 450000 km 32000 EUR", "BE").vehicle
        assertEquals("MAN", truck.brand)
        assertEquals(2019, truck.year)
        assertTrue(VehicleTaxonomy.isCommercialOrUtility(truck.displayTitle))

        val camper = SharedListingAnalyzer.assess("Camping-car Adria Matrix 2021 60000 km 38000 € diesel")
        assertTrue(camper.listing.isCommercialOrUtility)
        assertEquals(VehicleCategory.CAMPING_CAR, VehicleCategory.detectFromText(camper.rawText))
        assertTrue("Camper should expose a price", camper.listing.askingPrice > 30000.0)

        val moto = SharedListingAnalyzer.assess("Yamaha MT-07 2020 12000 km 6500 €\nContact 0470 12 34 56")
        assertEquals("Yamaha", moto.listing.brand)
        assertFalse(moto.listing.isCommercialOrUtility)
        assertEquals(VehicleCategory.MOTO, VehicleCategory.detectFromText(moto.rawText))
        assertTrue(moto.listing.scamRiskLevel.isNotBlank())
    }

    @Test
    fun `group watch splits ads, ignores chatter and deduplicates fingerprints`() {
        val pasted = """
            Salut, voici les annonces du jour

            Peugeot 208 2019 90000 km 8500 €
            Contact 06 12 34 56 78

            Renault Clio 2020 70000 km Diesel 12000 €

            ----
            Bonjour à tous
            Bonne journée

            Camping-car Adria Matrix 2021 60000 km 38000 €
            Diesel, 5 places, très bon état
        """.trimIndent()
        val ads = GroupWatchEngine.splitAds(pasted)
        assertEquals(3, ads.size)
        assertTrue(ads[0].contains("Peugeot 208"))
        assertTrue(ads[1].contains("Renault Clio"))
        assertTrue(ads[2].contains("Camping-car Adria"))
        assertFalse(ads.any { it.contains("Bonne journée") })
        assertEquals(
            GroupWatchEngine.fingerprint("  Peugeot 208 2019 90000 km 8500 €\nContact"),
            GroupWatchEngine.fingerprint("Peugeot 208 2019 90000 km 8500 €\nContact   ")
        )
        assertEquals(2, GroupWatchEngine.splitAds("Peugeot 208 2019 90000 km 8500 €\n\nRenault Clio 2020 70000 km 12000 €", maxAds = 2).size)
    }

    @Test
    fun `group watch store records shared ads and remembers auto import`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ad = "Peugeot 208 2019 90000 km 8500 €\nContact 06 12 34 56 78"
        assertNotNull(GroupWatchStore.record(context, ad, "Partage Android"))
        // Same ad shared twice is not duplicated.
        GroupWatchStore.record(context, ad, "Partage Android")
        // Pure chatter is rejected.
        assertEquals(null, GroupWatchStore.record(context, "Bonjour à tous, bonne journée !", "Partage Android"))
        val posts = GroupWatchStore.loadPosts(context)
        assertEquals(1, posts.size)
        assertFalse(posts.first().imported)

        GroupWatchStore.markImported(context, posts.first().id, "vehicle-1")
        val updated = GroupWatchStore.loadPosts(context)
        assertTrue(updated.first().imported)
        assertEquals("vehicle-1", updated.first().importedVehicleId)

        assertFalse(GroupWatchStore.isAutoImportEnabled(context))
        GroupWatchStore.setAutoImportEnabled(context, true)
        assertTrue(GroupWatchStore.isAutoImportEnabled(context))

        GroupWatchStore.clear(context)
        assertTrue(GroupWatchStore.loadPosts(context).isEmpty())
    }

    private fun sampleListing(id: String, title: String, commercial: Boolean): LiveWebListing =
        LiveWebListing(
            id = id,
            title = title,
            brand = title.substringBefore(" "),
            model = title.substringAfter(" ", ""),
            year = 2020,
            mileageKm = 100000,
            fuel = "Diesel",
            gearbox = "Automatique",
            askingPrice = 20000.0,
            location = "Bruxelles",
            originCountry = "BE",
            sourcePlatform = "Test",
            listingUrl = "https://example.test/$id",
            summary = title,
            isCommercialOrUtility = commercial
        )
}
