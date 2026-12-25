package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.AlertFrequency
import com.sentinelledigital.autoflip.domain.engine.AlertType
import com.sentinelledigital.autoflip.domain.engine.BelgianRegion
import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.domain.engine.ImportCostEstimator
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossierEngine
import com.sentinelledigital.autoflip.domain.engine.RealDealEngine
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchAlertEngine
import com.sentinelledigital.autoflip.domain.engine.SearchAlertState
import com.sentinelledigital.autoflip.domain.engine.VinDecoder
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResaleIntelligenceTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_780_000_000_000L

    private fun car(
        id: String,
        price: Double,
        country: String = "BE",
        title: String = "Audi RS3 Sportback 2.5 TFSI quattro",
        model: String = "RS3 Sportback",
        year: Int = 2020,
        km: Int = 60_000,
        hp: Int = 400
    ) = LiveWebListing(
        id = id, title = title, brand = "Audi", model = model, year = year, mileageKm = km,
        powerHp = hp, askingPrice = price, originCountry = country, fuel = "Essence", gearbox = "Automatique",
        // One portal per advert: same title on the same portal is treated as a duplicate.
        listingUrl = "https://example.com/ad/$id", sourcePlatform = "Portal $id"
    )

    // --- 1. Comparables from the resale country -------------------------------------------

    @Test
    fun foreignAdvertGetsMarketPriceFromReferencePeersWithoutReturningThem() {
        val german = car("de1", 40_000.0, country = "DE")
        val belgianPeers = listOf(
            car("be1", 48_000.0, model = "RS 3", km = 55_000), car("be2", 50_000.0, model = "RS3", km = 62_000),
            car("be3", 52_000.0, title = "Audi RS3 Limousine", model = "RS3 Berline", km = 48_000)
        )
        val alone = CommercialOpportunityEngine.annotateAll(listOf(german), targetMarket = "BE").single()
        assertEquals(0, alone.comparableCount)

        val result = CommercialOpportunityEngine.annotateAll(listOf(german), targetMarket = "BE", referencePeers = belgianPeers)
        assertEquals(1, result.size)
        val scored = result.single()
        assertEquals(3, scored.comparableCount)
        assertEquals(50_000.0, scored.marketMedianPrice!!, 0.01)
        assertTrue(scored.importCostEstimate > 0.0)
    }

    @Test
    fun differentPowerIsNotAComparable() {
        val rs3 = car("a", 40_000.0)
        val peers = listOf(car("b", 30_000.0, hp = 150, km = 50_000), car("c", 31_000.0, hp = 150, km = 55_000), car("d", 32_000.0, hp = 150, km = 65_000))
        assertEquals(0, CommercialOpportunityEngine.annotateAll(listOf(rs3) + peers).first().comparableCount)
    }

    @Test
    fun referenceSearchTermUsesCatalogueNames() {
        assertEquals("Audi RS3", CommercialOpportunityEngine.referenceSearchTerm(car("a", 1.0)))
    }

    // --- 2. Import cost ------------------------------------------------------------------

    @Test
    fun sameCountryHasNoImportCost() {
        val e = ImportCostEstimator.estimate("BE", "BE", 20_000.0, 2018, 90_000, currentYear = 2026)
        assertFalse(e.isCrossBorder)
        assertEquals(0.0, e.total, 0.0)
    }

    @Test
    fun germanyToBelgiumCountsTransportAndInspectionButNotTheBuyersRegistrationTax() {
        val e = ImportCostEstimator.estimate("DE", "BE", 20_000.0, 2018, 90_000, currentYear = 2026)
        assertEquals(360.0, ImportCostEstimator.transportCost("DE", "BE"), 0.0)
        // The TMC and the plate are paid by whoever registers the car (as for any Belgian
        // used car): shown, never deducted.
        assertEquals(360.0 + 130.0, e.total, 0.01)
        assertNull(e.informational.single { it.label == "Taxe de mise en circulation" }.amount)
        assertTrue(e.unknowns.isEmpty())
        assertTrue(e.vatNote.contains("pas de TVA"))
    }

    @Test
    fun flandersShowsBivWithTheOfficialSimulator() {
        val e = ImportCostEstimator.estimate("DE", "BE", 20_000.0, 2018, 90_000, currentYear = 2026,
            region = BelgianRegion.FLANDRE)
        val biv = e.informational.single { it.label.startsWith("BIV") }
        assertNull(biv.amount)
        assertEquals(ImportCostEstimator.FLANDERS_BIV_URL, biv.officialUrl)
        assertEquals(490.0, e.total, 0.01)
    }

    @Test
    fun dutchBpmIsCountedButUnknownAndLinksToTheTaxOffice() {
        val e = ImportCostEstimator.estimate("BE", "NL", 20_000.0, 2018, 90_000, currentYear = 2026)
        val bpm = e.items.single { it.label == "BPM" }
        assertTrue(bpm.counted)
        assertEquals(ImportCostEstimator.NL_BPM_URL, bpm.officialUrl)
        val old = ImportCostEstimator.estimate("BE", "NL", 5_000.0, 2006, 200_000, currentYear = 2026)
        assertEquals(0.0, old.items.single { it.label == "BPM" }.amount!!, 0.0)
    }

    @Test
    fun nearlyNewCarPaysDestinationVat() {
        val e = ImportCostEstimator.estimate("DE", "BE", 30_000.0, 2026, 2_000, currentYear = 2026)
        assertTrue(e.items.any { it.label.startsWith("TVA") && it.amount == 6_300.0 })
    }

    @Test
    fun belgianRegistrationTaxIsLeftToTheCalculatorOfEachRegion() {
        mapOf(
            BelgianRegion.WALLONIE to ImportCostEstimator.WALLONIA_TMC_URL,
            BelgianRegion.BRUXELLES to ImportCostEstimator.BRUSSELS_TMC_URL,
            BelgianRegion.WALLONIE_BRUXELLES to ""
        ).forEach { (region, url) ->
            val e = ImportCostEstimator.estimate("LU", "BE", 40_000.0, 2020, 40_000, currentYear = 2026, region = region)
            val tmc = e.informational.single { it.label == "Taxe de mise en circulation" }
            assertNull(tmc.amount)
            assertEquals(url, tmc.officialUrl)
        }
    }

    @Test
    fun franceImportMalusIsCountedButCarteGriseIsNot() {
        val e = ImportCostEstimator.estimate("BE", "FR", 20_000.0, 2018, 90_000, currentYear = 2026)
        assertTrue("Malus écologique (import)" in e.unknowns)
        assertTrue(e.informational.any { it.label == "Carte grise" })
    }

    @Test
    fun netherlandsBpmIsFlaggedAsUnknown() {
        val e = ImportCostEstimator.estimate("BE", "NL", 20_000.0, 2018, 90_000, currentYear = 2026)
        assertTrue("BPM" in e.unknowns)
    }

    @Test
    fun importCostIsDeductedInTheDossier() {
        val peers = listOf(car("be1", 48_000.0, km = 55_000), car("be2", 50_000.0, km = 62_000), car("be3", 52_000.0, km = 48_000))
        val local = CommercialOpportunityEngine.annotateAll(listOf(car("x", 40_000.0)), targetMarket = "BE", referencePeers = peers).single()
        val foreign = CommercialOpportunityEngine.annotateAll(listOf(car("y", 40_000.0, country = "DE")), targetMarket = "BE", referencePeers = peers).single()
        val localMargin = OpportunityDossierEngine.build(local).profitability!!.realistic.netMargin
        val foreignMargin = OpportunityDossierEngine.build(foreign).profitability!!.realistic.netMargin
        assertTrue(foreign.importCostEstimate > 0.0)
        assertTrue("import must lower the margin", foreignMargin < localMargin - foreign.importCostEstimate * 0.9)
    }

    // --- 3/4. Price history and days online ----------------------------------------------

    @Test
    fun priceDropIsRecordedAcrossScans() {
        val (h1, first) = ListingHistoryEngine.observe(emptyMap(), listOf(car("a", 20_000.0)), t0)
        assertEquals(t0, first.single().firstSeenAtMs)
        assertNull(ListingHistoryEngine.totalDrop(first.single()))

        val (_, later) = ListingHistoryEngine.observe(h1, listOf(car("a", 18_500.0)), t0 + 10 * day)
        val listing = later.single()
        assertEquals(1_500.0, ListingHistoryEngine.totalDrop(listing)!!, 0.0)
        assertEquals(20_000.0, listing.previousAskingPrice, 0.0)
        assertEquals(10, ListingHistoryEngine.daysOnline(listing, t0 + 10 * day))
        assertFalse(ListingHistoryEngine.isPublishedDateKnown(listing, t0 + 10 * day))
        assertTrue(ListingHistoryEngine.negotiationHint(listing, t0 + 10 * day)!!.contains("baissé"))
    }

    @Test
    fun portalDateWinsAndLongListingsGetAHint() {
        val listing = car("a", 20_000.0).copy(publishedAtMs = t0 - 50 * day, firstSeenAtMs = t0 - 2 * day)
        assertEquals(50, ListingHistoryEngine.daysOnline(listing, t0))
        assertTrue(ListingHistoryEngine.isPublishedDateKnown(listing, t0))
        assertTrue(ListingHistoryEngine.negotiationHint(listing, t0)!!.contains("50 jours"))
        assertNull(ListingHistoryEngine.negotiationHint(car("b", 1.0).copy(firstSeenAtMs = t0 - day), t0))
    }

    // --- 5. VIN ---------------------------------------------------------------------------

    @Test
    fun vinIsExtractedAndDecoded() {
        val vin = VinDecoder.extract("Superbe RS3, carnet complet. VIN : WAUZZZ8V0LA012345, CT ok")
        assertEquals("WAUZZZ8V0LA012345", vin)
        val report = VinDecoder.check(vin!!, advertBrand = "Audi", advertYear = 2020)
        assertTrue(report.isValidFormat)
        assertEquals("Audi", report.manufacturer)
        assertEquals(2020, report.modelYear)
        assertTrue(report.warnings.isEmpty())
    }

    @Test
    fun vinOfAnotherBrandIsAWarning() {
        val report = VinDecoder.check("WBA8E9C50LK123456", advertBrand = "Audi", advertYear = 2020)
        assertEquals("BMW", report.manufacturer)
        assertTrue(report.warnings.single().contains("BMW"))
    }

    @Test
    fun invalidVinIsRejected() {
        assertFalse(VinDecoder.check("WAUZZZ8V0LA01234").isValidFormat)
        assertFalse(VinDecoder.check("WAUZZZ8V0LAO12345").isValidFormat)
        assertNull(VinDecoder.extract("Pas de numéro ici, appelez le 0475123456"))
        assertTrue(VinDecoder.check("wauzzz8v0la012345", "Audi").isValidFormat)
    }

    // --- 6. Real deals ---------------------------------------------------------------------

    private val bePeers = listOf(
        car("be1", 48_000.0, km = 55_000), car("be2", 50_000.0, km = 62_000), car("be3", 52_000.0, km = 48_000)
    )

    private fun scored(listing: LiveWebListing) =
        CommercialOpportunityEngine.annotateAll(listOf(listing), targetMarket = "BE", referencePeers = bePeers).single()

    @Test
    fun realDealNeedsComparablesGapMarginAndNoScam() {
        val deal = scored(car("a", 40_000.0))
        assertTrue(RealDealEngine.isRealDeal(deal))
        assertFalse(RealDealEngine.isRealDeal(deal.copy(comparableCount = 2)))
        assertFalse(RealDealEngine.isRealDeal(deal.copy(scamRiskLevel = "HIGH")))
        // 8 % under the market: not enough.
        assertFalse(RealDealEngine.isRealDeal(scored(car("b", 46_000.0))))
        // 20 % under the market, but import eats it down to 8 %.
        assertFalse(RealDealEngine.isRealDeal(deal.copy(importCostEstimate = 6_000.0)))
        // Without the peer list the margin cannot be checked: no claim.
        assertFalse(RealDealEngine.isRealDeal(deal.copy(marketComparables = emptyList())))
    }

    @Test
    fun vinYearDefaultsToTheCurrentYear() {
        // 'R' = 1994 or 2024; with no advert year the most recent plausible one wins.
        assertEquals(2024, VinDecoder.check("WAUZZZ8V0RA012345").modelYear)
    }

    @Test
    fun serverAlertIsOffWhenOnlyRealDealsAreWanted() {
        val search = SavedSearch(id = "s", name = "x", query = "golf", onlyRealDeals = true)
        val json = com.sentinelledigital.autoflip.data.alerts.ServerAlertSync.alertPayloadJson(search, fcmToken = "")
        assertEquals("false", json["enabled"].toString())
    }

    @Test
    fun savedSearchOnlyRealDealsSkipsPlainNewListings() {
        val search = SavedSearch(
            id = "s", name = "Golf", query = "golf", frequency = AlertFrequency.HORAIRE,
            alertOnNewListing = true, alertOnBelowMarket = true, alertOnBudget = false, onlyRealDeals = true
        )
        fun golf(id: String, price: Double, km: Int) = LiveWebListing(
            id = id, title = "Volkswagen Golf 7 1.6 TDI", brand = "Volkswagen", model = "Golf", year = 2016,
            mileageKm = km, askingPrice = price, listingUrl = "https://example.com/g/$id", originCountry = "BE",
            fuel = "Diesel", gearbox = "Manuelle", sourcePlatform = "Portal $id"
        )
        // The runner scores listings exactly like the Sourcing screen before evaluating.
        fun scan(vararg l: LiveWebListing) = CommercialOpportunityEngine.annotateAll(l.toList(), targetMarket = "BE")
        val baseline = arrayOf(golf("a", 15_000.0, 110_000), golf("b", 15_500.0, 120_000), golf("c", 16_000.0, 130_000))
        val first = SavedSearchAlertEngine.evaluate(search, scan(*baseline), SearchAlertState("s"), t0)
        val ordinary = SavedSearchAlertEngine.evaluate(search, scan(*baseline, golf("d", 15_200.0, 115_000)), first.updatedState, t0 + day)
        assertTrue(ordinary.events.isEmpty())
        val bargain = SavedSearchAlertEngine.evaluate(search, scan(*baseline, golf("e", 11_000.0, 118_000)), first.updatedState, t0 + day)
        val event = bargain.events.single { AlertType.BELOW_MARKET in it.types }
        assertTrue(event.message, event.message.startsWith("Vraie bonne affaire"))
        assertTrue(event.differenceVsMarketPercent!! >= 10.0)
    }

    // --- Seller message, stock and profitability ---------------------------------------------

    @Test
    fun sellerMessageUsesNegotiationLeversInTheSellersLanguage() {
        val german = car("de", 40_000.0, country = "DE").copy(
            marketTargetCountry = "BE", publishedAtMs = t0 - 40 * day, initialAskingPrice = 42_000.0
        )
        val msg = OpportunityDossierEngine.build(german, nowMs = t0).editableMessage
        assertTrue(msg, msg.contains("schon eine Weile online"))
        assertTrue(msg, msg.contains("Preis bereits gesenkt"))
        assertTrue(msg, msg.contains("Ich komme aus Belgien"))

        val luxembourg = car("lu", 40_000.0, country = "LU").copy(marketTargetCountry = "BE")
        assertTrue(OpportunityDossierEngine.build(luxembourg, nowMs = t0).editableMessage.contains("Je viens de Belgique"))

        val local = car("be", 40_000.0).copy(marketTargetCountry = "BE")
        val plain = OpportunityDossierEngine.build(local, nowMs = t0).editableMessage
        assertFalse(plain.contains("Je viens"))
        assertFalse(plain.contains("en ligne depuis"))
    }

    @Test
    fun followingAForeignAdvertCarriesEstimatedImportCostsIntoTheStock() {
        val german = scored(car("de", 40_000.0, country = "DE")).copy(initialAskingPrice = 41_500.0)
        val built = com.sentinelledigital.autoflip.domain.engine.LiveListingStockBuilder.build(german).vehicle
        assertEquals(360.0, built.transportCost, 0.0)
        assertEquals(130.0, built.inspectionCost, 0.0)
        assertTrue(built.missingFields.any { it.startsWith("Frais d'import estimés par l'app") })
        assertTrue(built.reminderText.contains("1 500"))

        val report = com.sentinelledigital.autoflip.domain.engine.AdvancedProfitabilityEngine.calculate(built)
        assertFalse(report.costLines.any { it.key == "import" && it.amount == null })
    }
}
