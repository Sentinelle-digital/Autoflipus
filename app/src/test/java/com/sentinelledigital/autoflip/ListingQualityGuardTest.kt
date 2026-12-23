package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.GroupWatchEngine
import com.sentinelledigital.autoflip.domain.engine.ListingAuditPlan
import com.sentinelledigital.autoflip.domain.engine.ListingQualityGuard
import com.sentinelledigital.autoflip.domain.engine.QualityAction
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ListingQualityGuardTest {
    private fun ad(
        title: String, price: Double = 6500.0, year: Int = 0, km: Int = 0, summary: String = "",
        kind: String = "FACEBOOK_GROUPE", brand: String = ""
    ) = LiveWebListing(
        id = title.hashCode().toString(), title = title, brand = brand, model = "", year = year, mileageKm = km,
        askingPrice = price, summary = summary, sourceKind = kind, sourcePlatform = "Groupe Facebook",
        listingUrl = "https://www.facebook.com/groups/x/posts/${title.hashCode()}"
    )

    private fun action(l: LiveWebListing) = ListingQualityGuard.check(l, currentYear = 2026).action

    @Test
    fun offTopicPostsAreRemoved() {
        assertEquals(QualityAction.REJECT, action(ad("Funérailles de notre frère Ahmed, cagnotte", price = 500.0)))
        assertEquals(QualityAction.REJECT, action(ad("Uitvaart van onze vader", price = 0.0)))
        assertEquals(QualityAction.REJECT, action(ad("Appartement 2 chambres à louer Anderlecht", price = 950.0)))
        assertEquals(QualityAction.REJECT, action(ad("Chiots berger allemand", price = 600.0)))
        assertEquals(QualityAction.REJECT, action(ad("iPhone 15 Pro comme neuf", price = 700.0)))
    }

    @Test
    fun wantedPartsRentAndLeaseAreRemoved() {
        assertEquals(QualityAction.REJECT, action(ad("Je cherche une Golf 7 diesel", price = 8000.0)))
        assertEquals(QualityAction.REJECT, action(ad("Jantes BMW 18 pouces", price = 400.0, kind = "")))
        assertEquals(QualityAction.REJECT, action(ad("TMAX 560 uitlaat Akrapovic", price = 450.0, kind = "")))
        assertEquals(QualityAction.REJECT, action(ad("Peugeot 208 à 199 €/mois sans apport", price = 199.0)))
        assertEquals(QualityAction.REJECT, action(ad("Voiture à louer 35 € par jour", price = 35.0)))
    }

    @Test
    fun realVehiclesStay() {
        assertEquals(QualityAction.KEEP, action(ad("Peugeot 208 1.2 PureTech", 6500.0, 2016, 120_000)))
        assertEquals(QualityAction.KEEP, action(ad("Mercedes C 220 CDI Avantgarde", 9900.0, 2014, 180_000, kind = "")))
        assertEquals(QualityAction.KEEP, action(ad("Golf 7 GPS clim jantes alu", 9500.0, 2015, 140_000, kind = "")))
        assertEquals(
            QualityAction.KEEP,
            action(ad("Hymer B-Klasse camping-car frigo douche", 39000.0, 2017, 90_000, kind = ""))
        )
    }

    @Test
    fun impossibleValuesAreCleared() {
        val fixed = ListingQualityGuard.check(ad("Audi A4 Avant TDI", 9000.0, 2099, 9_999_999), 2026).listing
        assertEquals(0, fixed.year)
        assertEquals(0, fixed.mileageKm)
    }

    @Test
    fun groupPostsWithAPriceButNoVehicleAreNotAds() {
        assertFalse(GroupWatchEngine.isLikelyVehicleAd("Funérailles de Mohamed ce samedi, participation 20 € par famille"))
        assertTrue(GroupWatchEngine.isLikelyVehicleAd("Golf 7 1.6 TDI 2015 140.000 km prix 9500 €"))
    }

    @Test
    fun auditSampleTakesEveryDoubtfulOneAndRandomOthers() {
        val listings = (1..30).map { ad("Renault Clio $it", 5000.0, 2015, 100_000) }
        val suspects = listings.take(2)
        val sample = ListingAuditPlan.pick(listings, suspects, Random(1))
        assertTrue(sample.containsAll(suspects))
        assertTrue(sample.size in 5..15)
    }
}
