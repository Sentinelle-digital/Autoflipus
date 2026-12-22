package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.OpportunityGrade
import com.sentinelledigital.autoflip.domain.engine.OpportunityRadarEngine
import com.sentinelledigital.autoflip.domain.engine.SellerEmailExtractor
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingHonestyTest {

    private val rs3 = LiveWebListing(
        id = "rs3", title = "Audi RS3 8V", brand = "Audi", model = "RS3",
        year = 2019, mileageKm = 75_000, askingPrice = 36_000.0, originCountry = "DE"
    )

    @Test
    fun noComparablesMeansNoInventedResaleOrProfit() {
        val a = OpportunityRadarEngine.evaluateListing(rs3, 15.0)
        assertNull(a.estimatedMarketPrice)
        assertEquals(0.0, a.potentialNetMargin, 0.0)
        assertEquals(0.0, a.maxRecommendedBuyPrice, 0.0)
        assertEquals(OpportunityGrade.A_NEGOCIER, a.grade)
        assertTrue(a.targetBuyPrice in 30_000.0..35_999.0)
    }

    @Test
    fun comparablesStillGiveAMarketBasedEstimate() {
        val a = OpportunityRadarEngine.evaluateListing(
            rs3.copy(marketMedianPrice = 42_000.0, comparableCount = 6), 15.0
        )
        assertEquals("COMPARABLES", a.marketEstimateBasis)
        assertEquals(42_000.0, a.estimatedMarketPrice!!, 0.0)
        assertTrue(a.potentialNetMargin > 0.0)
    }

    @Test
    fun sellerEmailSkipsPortalAndNoReplyAddresses() {
        assertEquals("garage.dupont@gmail.com",
            SellerEmailExtractor.extract("Contact : noreply@autoscout24.be ou garage.dupont@gmail.com", "autoscout24.be"))
        assertEquals("", SellerEmailExtractor.extract("support@leboncoin.fr logo@2x.png", "leboncoin.fr"))
        assertEquals("info@auto-peeters.be",
            SellerEmailExtractor.extract("<a href=\"mailto:info@auto-peeters.be?subject=x\">", "2ememain.be"))
    }
}
