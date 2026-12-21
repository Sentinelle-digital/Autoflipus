package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceImageEnricher
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceSourcePlanner
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCriteria
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.ui.components.cleanDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoAndDescriptionCleanupTest {

    @Test
    fun `resolveQueryCategory prefers explicit Moto category over query text`() {
        val resolved = LiveMarketplaceSourcePlanner.resolveQueryCategory("BMW 320d", VehicleCategory.MOTO)
        assertEquals(VehicleCategory.MOTO, resolved)
    }

    @Test
    fun `resolveQueryCategory detects Moto from query when no category given`() {
        val resolved = LiveMarketplaceSourcePlanner.resolveQueryCategory("Yamaha MT-07", VehicleCategory.TOUTES)
        assertEquals(VehicleCategory.MOTO, resolved)
    }

    @Test
    fun `resolveQueryCategory keeps TOUTES for generic car query`() {
        val resolved = LiveMarketplaceSourcePlanner.resolveQueryCategory("voiture occasion", VehicleCategory.TOUTES)
        assertEquals(VehicleCategory.TOUTES, resolved)
    }

    @Test
    fun `moto category rejects a car whose description mentions Motor`() {
        val car = LiveWebListing(
            id = "car", title = "Ford Mustang 2.3 EcoBoost", brand = "Ford", model = "Mustang",
            summary = "Motor: 2.3 Turbo, 6 versnellingen, lederen bekleding", askingPrice = 3_699.0,
            originCountry = "NL", sourcePlatform = "AutoScout24.nl", listingUrl = "https://example.test/car"
        )
        assertFalse(VehicleCategory.MOTO.matches(car))
        val filtered = SourcingCatalogEngine.filterAndSort(listOf(car), SourcingCriteria(category = VehicleCategory.MOTO))
        assertTrue(filtered.isEmpty())
    }

    @Test
    fun `moto category rejects a camper van titled Moto Van`() {
        val van = LiveWebListing(
            id = "van", title = "Opel Vivaro C Stealth Camper Bikevan & Moto Van Rennrad Wohnmobil",
            brand = "Opel", model = "Vivaro", summary = "Wohnmobil Camper mit Platz für Rennrad und Moto Van",
            askingPrice = 45_000.0, originCountry = "DE", sourcePlatform = "Kleinanzeigen",
            listingUrl = "https://example.test/van"
        )
        assertFalse(VehicleCategory.MOTO.matches(van))
        assertEquals(VehicleCategory.CAMPING_CAR, VehicleCategory.detectFromText("${van.title} ${van.summary}"))
    }

    @Test
    fun `moto category keeps a real motorcycle`() {
        val moto = LiveWebListing(
            id = "moto", title = "Yamaha MT-07 ABS 2021", brand = "Yamaha", model = "MT-07",
            summary = "Motorrad in gutem Zustand, 12 000 km", askingPrice = 6_200.0,
            originCountry = "DE", sourcePlatform = "Kleinanzeigen", listingUrl = "https://example.test/moto"
        )
        assertTrue(VehicleCategory.MOTO.matches(moto))
        assertTrue(SourcingCatalogEngine.filterAndSort(listOf(moto), SourcingCriteria(category = VehicleCategory.MOTO)).isNotEmpty())
    }

    @Test
    fun `listing photos are upgraded to high resolution`() {
        assertEquals(
            "https://prod.pictures.autoscout24.net/listing-images/x.jpg/1280x960.jpg",
            LiveMarketplaceImageEnricher.upgradeImageUrl("https://prod.pictures.autoscout24.net/listing-images/x.jpg/250x188.webp")
        )
        assertEquals(
            "https://img.kleinanzeigen.de/api/v1/prod-ads/images/53/x?rule=\$_57.AUTO",
            LiveMarketplaceImageEnricher.upgradeImageUrl("https://img.kleinanzeigen.de/api/v1/prod-ads/images/53/x?rule=\$_59.AUTO")
        )
        assertEquals(
            "https://images.marktplaats.com/api/v1/hz-mp-pro-listing/images/x?rule=ecg_mp_eps\$_#.jpg",
            LiveMarketplaceImageEnricher.upgradeImageUrl("https://images.marktplaats.com/api/v1/hz-mp-pro-listing/images/x?rule=ecg_mp_eps\$_83.jpg")
        )
    }

    @Test
    fun `cleanDescription strips leaked JSON and html`() {
        val raw = """{"title":"Yamaha"} <b>MT-07</b> 2020 12000 km"""
        val cleaned = cleanDescription(raw)
        assertTrue("no braces", !cleaned.contains("{"))
        assertTrue("no tags", !cleaned.contains("<"))
        assertTrue("keeps text", cleaned.contains("MT-07"))
    }

    @Test
    fun `cleanDescription returns empty for blank input`() {
        assertEquals("", cleanDescription("   "))
    }

    @Test
    fun `cleanDescription extracts readable text from nested truncated portal json`() {
        val raw = """{"creditText":"Kleinanzeigen","title":"CF Moto CForce 1000","description":"CFMOTO CFORCE 1000\nSehr gepflegt, TÜV neu"}"""
        val cleaned = cleanDescription(raw)
        assertEquals("CFMOTO CFORCE 1000 Sehr gepflegt, TÜV neu", cleaned)

        val truncated = """{"title":"Yamaha MT-07","description":"Erstzulassung 2021, 12 000 km"""
        assertEquals("Erstzulassung 2021, 12 000 km", cleanDescription(truncated))
    }

    @Test
    fun `cleanDescription removes nested json without description field`() {
        val raw = """{"meta":{"creditText":"Kleinanzeigen"},"title":"Yamaha","price":5900}"""
        assertEquals("", cleanDescription(raw))
    }
}