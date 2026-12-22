package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.ai.AutoFlipAiService
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.marketplace.EuroFilter
import com.sentinelledigital.autoflip.domain.marketplace.EuroNorm
import com.sentinelledigital.autoflip.domain.marketplace.EuroNormEngine
import com.sentinelledigital.autoflip.domain.engine.AdvancedProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.FindingStatus
import com.sentinelledigital.autoflip.domain.engine.ListingDataQuality
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.engine.ListingFreshness
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ListingScamGuard
import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.domain.engine.OpportunityDossierEngine
import com.sentinelledigital.autoflip.domain.engine.OpportunityGrade
import com.sentinelledigital.autoflip.domain.engine.OpportunityRadarEngine
import com.sentinelledigital.autoflip.domain.engine.ProfessionalValueEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityAssumptions
import com.sentinelledigital.autoflip.domain.engine.ScamFlag
import com.sentinelledigital.autoflip.domain.engine.SharedListingAnalyzer
import com.sentinelledigital.autoflip.domain.engine.SourcingCriteriaParser
import com.sentinelledigital.autoflip.domain.engine.VatRegime
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.RiskRecommendation
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcingIntelligenceTest {

    @Test
    fun `opportunity dossier refuses resale estimate without comparables and provides evidence based checklist`() {
        val listing = LiveWebListing(
            id = "dossier", title = "Volkswagen Golf", brand = "Volkswagen", model = "Golf",
            year = 2020, mileageKm = 60_000, fuel = "Diesel", gearbox = "Manuelle",
            askingPrice = 12_000.0, originCountry = "DE", confidenceScore = 82,
            scamRiskLevel = "MODERATE", scamScore = 66, scamFlags = listOf("Acompte demandé"),
            sourcePlatform = "Portal DE", sourceDomain = "cars.example", listingUrl = "https://cars.example/ad/1"
        )
        val dossier = OpportunityDossierEngine.build(listing)
        assertNull(dossier.profitability)
        assertTrue(dossier.marketReliabilityLabel.contains("peu fiable", ignoreCase = true))
        assertTrue(dossier.maximumBuyPrice == null)
        assertTrue(dossier.risks.any { "annonces similaires" in it })
        assertTrue(dossier.sellerQuestions.any { "FIN" in it })
        assertTrue(dossier.beforePurchaseChecks.isNotEmpty())
        assertTrue(dossier.editableMessage.contains("Guten Tag"))
        assertFalse(dossier.editableMessage.contains("Zielpreis"))
    }

    @Test
    fun `seller negotiation prompts follow seller language and avoid an invented offer price`() {
        val base = LiveWebListing(
            id = "language", title = "Volkswagen Golf", brand = "Volkswagen", model = "Golf",
            year = 2020, mileageKm = 60_000, askingPrice = 12_000.0, confidenceScore = 80,
            sourcePlatform = "Portal", listingUrl = "https://example.test/ad"
        )
        val german = OpportunityDossierEngine.build(base.copy(originCountry = "DE", marketTargetCountry = "DE"))
        assertTrue(german.sellerQuestions.any { it.startsWith("Können Sie") })
        assertTrue(german.editableMessage.contains("Nach Besichtigung"))
        assertFalse(german.sellerQuestions.any { it.contains("Ausfuhrunterlagen") })

        val dutch = OpportunityDossierEngine.build(base.copy(originCountry = "NL", marketTargetCountry = "BE"))
        assertTrue(dutch.sellerQuestions.any { it.startsWith("Kunt u") })
        assertTrue(dutch.sellerQuestions.any { it.contains("exportdocumenten") })
        assertTrue(dutch.editableMessage.contains("Na bezichtiging"))

        val spanish = OpportunityDossierEngine.build(base.copy(originCountry = "ES", marketTargetCountry = "BE"))
        assertTrue(spanish.sellerQuestions.any { it.startsWith("¿Puede") })
        assertTrue(spanish.editableMessage.contains("Después de revisar"))
    }

    @Test
    fun `opportunity dossier uses real comparables in all three advanced scenarios`() {
        val target = LiveWebListing(
            id = "golf-target", title = "Volkswagen Golf 2.0 TDI", brand = "Volkswagen", model = "Golf",
            year = 2021, mileageKm = 55_000, fuel = "Diesel", gearbox = "Automatique",
            askingPrice = 16_000.0, originCountry = "DE", confidenceScore = 90, scamScore = 90,
            sourceDomain = "cars.example", retrievedAtMs = 1_800_000_000_000
        )
        val peers = listOf(17_000.0, 18_000.0, 19_000.0).mapIndexed { i, price ->
            target.copy(id = "peer-$i", askingPrice = price, mileageKm = 58_000 + i * 1_000,
                originCountry = "BE", sourcePlatform = "Portal ${i + 1}", listingUrl = "https://cars.example/ad/$i")
        }
        val assessed = CommercialOpportunityEngine.annotateAll(listOf(target) + peers, nowMs = target.retrievedAtMs).first()
        val dossier = OpportunityDossierEngine.build(assessed)
        val report = dossier.profitability
        assertNotNull(report)
        // Quartiles of the peer asking prices, minus 5 % for the final buyer's negotiation.
        assertEquals(17_500.0 * 0.95, report!!.pessimistic.resalePrice, 0.01)
        assertEquals(18_000.0 * 0.95, report.realistic.resalePrice, 0.01)
        assertEquals(18_500.0 * 0.95, report.optimistic.resalePrice, 0.01)
        assertTrue(report.isHypothetical)
        // DE → BE import is now estimated (transport, inspection, registration) and deducted.
        assertTrue(report.costLines.any { it.key == "import" && (it.amount ?: 0.0) > 0.0 })
        assertTrue(dossier.editableMessage.contains("€"))
        assertEquals("COMPARABLES", dossier.pricingBasis)
        assertNotNull(dossier.negotiationTarget)
        assertNotNull(dossier.maximumBuyPrice)
        assertTrue(dossier.negotiationBasis.contains("prix affichés"))
    }

    @Test
    fun `professional value calculator uses operator assumptions and exposes break even`() {
        val estimate = ProfessionalValueEngine.estimate(
            monthlySubscriptionFee = 99.0,
            dealsPerMonth = 5,
            hoursSavedPerDeal = 2.0,
            loadedHourlyCost = 35.0
        )!!
        assertEquals(70.0, estimate.valuePerDeal, 0.001)
        assertEquals(350.0, estimate.monthlyTimeValue, 0.001)
        assertEquals(251.0, estimate.estimatedNetValue, 0.001)
        assertEquals(2, estimate.dealsToBreakEven)
        assertNull(ProfessionalValueEngine.estimate(99.0, 0, 2.0, 35.0))
        assertNull(ProfessionalValueEngine.estimate(99.0, 5, 2.0, 0.0))
    }

    @Test
    fun `commercial radar requires independent close comparables for market badge and caps risk`() {
        val base = LiveWebListing(
            id = "target", title = "Volkswagen Golf", brand = "Volkswagen", model = "Golf",
            year = 2020, mileageKm = 60_000, fuel = "Essence", gearbox = "Automatique",
            askingPrice = 12_000.0, confidenceScore = 90, scamScore = 92,
            retrievedAtMs = 1_800_000_000_000, sourceDomain = "example.test"
        )
        val noMarket = CommercialOpportunityEngine.assess(base, marketMedian = 18_000.0, comparableCount = 2, nowMs = base.retrievedAtMs)
        assertEquals(0, noMarket.comparableCount)
        assertNull(noMarket.belowMarketPercent)
        assertTrue(noMarket.commercialScore <= 64)

        val comparablePrices = listOf(17_000.0, 18_000.0, 19_000.0)
        val assessed = CommercialOpportunityEngine.assess(base, marketMedian = 18_000.0, comparableCount = comparablePrices.size, nowMs = base.retrievedAtMs)
        assertEquals(3, assessed.comparableCount)
        assertEquals(33.3, assessed.belowMarketPercent!!, 0.2)
        assertTrue(assessed.commercialScore > noMarket.commercialScore)
    }

    @Test
    fun `high scam risk blocks excellent commercial label even with market gap`() {
        val risky = LiveWebListing(
            id = "risky", title = "BMW 320", brand = "BMW", model = "320", year = 2021,
            mileageKm = 45_000, fuel = "Diesel", askingPrice = 8_000.0, confidenceScore = 95,
            scamScore = 20, scamRiskLevel = "HIGH", sourceDomain = "example.test",
            retrievedAtMs = 1_800_000_000_000
        )
        val result = CommercialOpportunityEngine.assess(risky, 20_000.0, 4, risky.retrievedAtMs)
        assertTrue(result.commercialLabel.contains("risque élevé"))
        assertTrue(result.commercialScore < 80)
    }

    @Test
    fun `scam radar reports missing identity data malformed phone and thin structured description`() {
        val incomplete = LiveWebListing(
            id = "incomplete", title = "Peugeot 208", brand = "Peugeot", model = "208",
            askingPrice = 9_000.0, extractionMethod = "PORTAL_HTML", summary = "Voiture bon état",
            sellerPhone = "call-me-123", sourceDomain = "cars.example", listingUrl = "https://cars.example/ad/2"
        )
        val assessment = ListingScamGuard.assess(incomplete)
        assertTrue(assessment.flags.any { "Année" in it })
        assertTrue(assessment.flags.any { "Kilométrage" in it })
        assertTrue(assessment.flags.any { "Description très courte" in it })
        assertTrue(assessment.flags.any { "Téléphone" in it })
        assertTrue(assessment.summary.contains("Signaux à vérifier"))
    }

    @Test
    fun `scam radar detects conflicting year mileage fuel and gearbox between fields and description`() {
        val contradictory = LiveWebListing(
            id = "conflict", title = "Volkswagen Golf 2019 80 000 km", brand = "Volkswagen", model = "Golf",
            year = 2019, mileageKm = 80_000, fuel = "Diesel", gearbox = "Automatique",
            askingPrice = 10_000.0, summary = "Année 2016, 150 000 km, essence, boîte manuelle.",
            extractionMethod = "JSON_LD", sourceDomain = "cars.example", listingUrl = "https://cars.example/ad/3"
        )
        val assessment = ListingScamGuard.assess(contradictory)
        assertTrue(assessment.flags.any { "Année" in it && "contradiction" in it })
        assertTrue(assessment.flags.any { "Kilométrage" in it && "contradiction" in it })
        assertTrue(assessment.flags.any { "Carburant" in it && "contradiction" in it })
        assertTrue(assessment.flags.any { "Boîte" in it && "contradiction" in it })
    }

    // ---------- Data quality & provenance ----------

    @Test
    fun `structured extraction scores higher than search snippet and never reaches 100`() {
        val structured = LiveWebListing(
            id = "s1",
            title = "Audi A4 Avant",
            brand = "Audi",
            model = "A4",
            year = 2021,
            mileageKm = 78000,
            askingPrice = 23400.0,
            sourcePlatform = "AutoScout24.be",
            sourceDomain = "autoscout24.be",
            listingUrl = "https://www.autoscout24.be/fr/offres/a4",
            imageUrl = "https://cdn.example/img.jpg",
            sellerPhone = "+32475123456",
            location = "Bruxelles",
            sellerType = "DEALER",
            extractionMethod = "JSON_LD"
        )
        val snippet = structured.copy(
            id = "s2",
            extractionMethod = "SEARCH_SNIPPET",
            imageUrl = "",
            sellerPhone = "",
            mileageKm = 0,
            year = 0
        )
        val structuredScore = ListingDataQuality.scoreListing(structured)
        val snippetScore = ListingDataQuality.scoreListing(snippet)
        assertTrue(structuredScore in 75..ListingDataQuality.MAX_SCORE)
        assertTrue(snippetScore < structuredScore)
        assertEquals(ListingDataQuality.MAX_SCORE, ListingDataQuality.scoreListing(structured.copy(extractionMethod = "STRUCTURED_API")))
    }

    // ---------- Deduplication ----------

    @Test
    fun `dedup merges cross source duplicates keeps provenance and never merges different prices`() {
        val autoscout = LiveWebListing(
            id = "a1",
            title = "Volkswagen Golf 8 1.5 eTSI",
            brand = "Volkswagen",
            model = "Golf",
            year = 2021,
            mileageKm = 64000,
            askingPrice = 18900.0,
            sourcePlatform = "AutoScout24.be",
            sourceDomain = "autoscout24.be",
            listingUrl = "https://www.autoscout24.be/fr/offres/golf?utm_source=mail",
            extractionMethod = "JSON_LD",
            confidenceScore = 86,
            retrievedAtMs = 1_000L
        )
        val twoMain = autoscout.copy(
            id = "a2",
            title = "VW Golf 1.5 eTSI 2021",
            mileageKm = 64500,
            askingPrice = 19000.0,
            sourcePlatform = "2ememain.be",
            sourceDomain = "2ememain.be",
            listingUrl = "https://www.2ememain.be/v/autos/golf-etsi",
            extractionMethod = "PORTAL_HTML",
            confidenceScore = 62,
            imageUrl = "https://img.2ememain.be/golf.jpg",
            retrievedAtMs = 2_000L
        )
        val differentPrice = autoscout.copy(
            id = "a3",
            title = "Volkswagen Golf 8 1.5 eTSI",
            sourcePlatform = "Gocar.be",
            sourceDomain = "gocar.be",
            listingUrl = "https://www.gocar.be/fr/voiture/golf",
            askingPrice = 24500.0,
            confidenceScore = 60
        )

        val outcome = ListingDedupEngine.deduplicate(listOf(autoscout, twoMain, differentPrice))
        assertEquals(2, outcome.listings.size)
        assertEquals(1, outcome.mergedCount)

        val merged = outcome.listings.first { it.id == "a1" }
        assertEquals("AutoScout24.be", merged.sourcePlatform)
        assertEquals("https://www.autoscout24.be/fr/offres/golf?utm_source=mail", merged.listingUrl)
        assertEquals(86, merged.confidenceScore)
        assertEquals("https://img.2ememain.be/golf.jpg", merged.imageUrl)
        assertEquals(2, merged.sourceCount)
        assertTrue(merged.alternativeSources.any { it.sourcePlatform == "2ememain.be" })
        assertFalse(merged.alternativeSources.any { it.sourcePlatform == "AutoScout24.be" })
    }

    @Test
    fun `canonical url ignores tracking parameters and www`() {
        val a = ListingDedupEngine.canonicalUrl("https://www.autoscout24.be/fr/offres/golf/?utm_source=x&fbclid=y")
        val b = ListingDedupEngine.canonicalUrl("https://autoscout24.be/fr/offres/golf")
        assertEquals(a, b)
    }

    @Test
    fun `dedup merges listings sharing the same VIN`() {
        val withVin = LiveWebListing(
            id = "v1",
            title = "BMW 320d Touring",
            brand = "BMW",
            model = "320d",
            year = 2020,
            mileageKm = 89000,
            askingPrice = 19500.0,
            summary = "VIN WVWZZZAUZLW123456",
            sourcePlatform = "AutoScout24.be",
            listingUrl = "https://www.autoscout24.be/fr/offres/bmw-320d",
            confidenceScore = 70
        )
        val otherSource = withVin.copy(
            id = "v2",
            summary = "VIN WVWZZZAUZLW123456, particulier",
            sourcePlatform = "Leboncoin",
            originCountry = "FR",
            listingUrl = "https://www.leboncoin.fr/voitures/123.htm",
            confidenceScore = 40
        )
        val outcome = ListingDedupEngine.deduplicate(listOf(withVin, otherSource))
        assertEquals(1, outcome.listings.size)
        assertEquals("AutoScout24.be", outcome.listings.first().sourcePlatform)
    }

    // ---------- Freshness & expired listings ----------

    @Test
    fun `freshness label is honest about missing dates and reconciles disappeared listings`() {
        val now = 1_700_000_000_000L
        val unknown = LiveWebListing(id = "u", title = "Test", brand = "Audi", model = "A3")
        assertEquals("Date de récupération inconnue", ListingFreshness.freshnessLabel(unknown, now))

        val retrieved = unknown.copy(retrievedAtMs = now - 5 * 60_000L)
        assertTrue(ListingFreshness.freshnessLabel(retrieved, now).contains("il y a 5 min"))

        val published = unknown.copy(publishedAtMs = now - 2 * 3_600_000L)
        assertTrue(ListingFreshness.freshnessLabel(published, now).startsWith("Publiée"))
        assertTrue(ListingFreshness.isRecentlyPublished(published.copy(publishedAtMs = now - 3_600_000L), now))

        val kept = LiveWebListing(
            id = "kept",
            title = "Audi A3",
            brand = "Audi",
            model = "A3",
            sourcePlatform = "AutoScout24.be",
            listingUrl = "https://www.autoscout24.be/fr/offres/a3",
            retrievedAtMs = now - 3_600_000L
        )
        val gone = kept.copy(
            id = "gone",
            listingUrl = "https://www.autoscout24.be/fr/offres/a3-gone"
        )
        val reconciled = ListingFreshness.reconcileWithPreviousScan(listOf(kept, gone), listOf(kept))
        assertEquals(2, reconciled.size)
        assertFalse(reconciled.first { it.id == "kept" }.isPossiblyExpired)
        assertTrue(reconciled.first { it.id == "gone" }.isPossiblyExpired)

        // Empty scan never expires everything (source outage safety).
        val afterOutage = ListingFreshness.reconcileWithPreviousScan(listOf(kept, gone), emptyList())
        assertTrue(afterOutage.none { it.isPossiblyExpired })
    }

    // ---------- Structured sourcing criteria ----------

    @Test
    fun `criteria parser extracts brand year mileage price fuel and gearbox and filters listings`() {
        val criteria = SourcingCriteriaParser.parse(
            query = "BMW série 3 après 2020 moins de 120 000 km essence automatique max 25 000 €"
        )
        assertEquals("BMW", criteria.brand?.uppercase())
        assertEquals(2020, criteria.minYear)
        assertEquals(120_000, criteria.maxMileageKm)
        assertEquals(25_000.0, criteria.maxPrice!!, 0.01)
        assertEquals("Essence", criteria.fuel)
        assertEquals("Automatique", criteria.gearbox)
        assertTrue(criteria.hasStructuredFilters)

        val matching = LiveWebListing(
            id = "ok",
            title = "BMW Série 3 320i",
            brand = "BMW",
            model = "Série 3",
            year = 2021,
            mileageKm = 100_000,
            askingPrice = 22_000.0,
            fuel = "Essence",
            gearbox = "Automatique",
            sourcePlatform = "AutoScout24.be",
            listingUrl = "https://www.autoscout24.be/fr/offres/bmw-320i"
        )
        assertTrue(SourcingCriteriaParser.matches(matching, criteria))
        assertFalse(SourcingCriteriaParser.matches(matching.copy(fuel = "Diesel"), criteria))
        assertFalse(SourcingCriteriaParser.matches(matching.copy(year = 2019), criteria))
        assertFalse(SourcingCriteriaParser.matches(matching.copy(mileageKm = 130_000), criteria))
        assertFalse(SourcingCriteriaParser.matches(matching.copy(askingPrice = 26_000.0), criteria))
        assertFalse(SourcingCriteriaParser.matches(matching.copy(brand = "Audi", title = "Audi A4"), criteria))

        // Unknown values are kept because they cannot be confirmed nor contradicted.
        val unknown = matching.copy(year = 0, mileageKm = 0, askingPrice = 0.0, fuel = "À vérifier", gearbox = "À vérifier")
        assertTrue(SourcingCriteriaParser.matches(unknown, criteria))
    }

    @Test
    fun `parser extracts plain five digit prices and mileage and reports missing fields`() {
        val draft = ListingParserEngine.parseFromTextHeuristic(
            "BMW 320d 2021 95000 km 18900 € Diesel Automatique",
            "AutoScout24.be"
        )
        assertEquals(2021, draft.vehicle.year)
        assertEquals(95_000, draft.vehicle.mileageKm)
        assertEquals(18_900.0, draft.vehicle.askingPrice, 0.01)
        assertTrue(draft.hasYear && draft.hasMileage && draft.hasPrice)

        val incomplete = ListingParserEngine.parseFromTextHeuristic("Annonce véhicule 50000 km", "Test")
        assertEquals(50_000, incomplete.vehicle.mileageKm)
        assertFalse(incomplete.hasYear)
        assertFalse(incomplete.hasPrice)
        assertTrue("Année" in incomplete.vehicle.missingFields)
        assertTrue("Prix demandé" in incomplete.vehicle.missingFields)
    }

    // ---------- Advanced profitability ----------

    private fun sampleVehicle() = Vehicle(
        brand = "Volkswagen",
        model = "Golf",
        year = 2020,
        mileageKm = 80_000,
        askingPrice = 15_000.0,
        negotiatedPrice = 14_000.0,
        sellerType = "PRIVATE",
        originCountry = "BE",
        travelCost = 100.0,
        transportCost = 200.0,
        registrationCost = 150.0,
        adminCost = 50.0,
        inspectionCost = 90.0,
        carPassCost = 25.0,
        repairCost = 500.0,
        cleaningCost = 0.0,
        sellingFees = 0.0,
        resalePrudent = 17_000.0,
        resaleRealistic = 18_500.0,
        resaleAmbitious = 20_000.0
    )

    @Test
    fun `advanced profitability separates confirmed estimated unknown and applies margin vat`() {
        val assumptions = ProfitabilityAssumptions(
            vatRegime = VatRegime.MARGIN,
            vatRatePercent = 21.0,
            capitalDays = 30,
            capitalAnnualRatePercent = 6.0,
            targetMarginPercent = 15.0
        )
        val report = AdvancedProfitabilityEngine.calculate(sampleVehicle(), emptyList(), assumptions)

        assertEquals(14_000.0, report.purchasePrice, 0.01)
        assertEquals(com.sentinelledigital.autoflip.domain.engine.CostStatus.ESTIMATED, report.purchaseStatus)
        // Confirmed lines: travel 100 + transport 200 + registration/admin 200 + inspection/carPass 115 + repairs 500
        assertEquals(1_115.0, report.confirmedCosts, 0.01)
        // Estimated: purchase 14000 (negotiated) + prep provision 260 + selling provision 370 + financing 76
        assertEquals(260.0, report.costLines.first { it.key == "prep" }.amount!!, 0.01)
        assertEquals(com.sentinelledigital.autoflip.domain.engine.CostStatus.ESTIMATED, report.costLines.first { it.key == "selling" }.status)
        assertEquals(76.0, report.financingCost, 0.01)
        assertTrue(report.estimatedCosts > 14_000.0)
        assertTrue(report.unknownCategories.isEmpty())

        val realisticBeforeVat = 18_500.0 - 14_000.0 - (1_115.0 + 260.0 + 370.0 + 76.0)
        val expectedVat = realisticBeforeVat * 21.0 / 121.0
        assertEquals(expectedVat, report.realistic.vatAdjustment, 0.5)
        assertEquals(realisticBeforeVat - expectedVat, report.realistic.netMargin, 1.0)
        assertTrue(report.vatNote.contains("marge"))
        assertTrue(report.pessimistic.netMargin < report.realistic.netMargin)
        assertTrue(report.realistic.netMargin < report.optimistic.netMargin)
        assertTrue(report.isHypothetical)
        assertTrue(report.targetBuyPrice > 0.0)
        assertTrue(report.maxBuyPrice > 0.0)
        // Target buy price (aiming the target ROI) is at or below the absolute max buy ceiling.
        assertTrue(report.targetBuyPrice <= report.maxBuyPrice)
        assertTrue(report.maxBuyPrice < report.purchasePrice)
    }

    @Test
    fun `advanced profitability handles deductible vat unknown vat regime and unknown costs`() {
        val vehicle = sampleVehicle()

        val margin = AdvancedProfitabilityEngine.calculate(
            vehicle,
            assumptions = ProfitabilityAssumptions(vatRegime = VatRegime.MARGIN, capitalDays = 30, capitalAnnualRatePercent = 6.0)
        )
        val standard = AdvancedProfitabilityEngine.calculate(
            vehicle,
            assumptions = ProfitabilityAssumptions(vatRegime = VatRegime.STANDARD_DEDUCTIBLE, capitalDays = 30, capitalAnnualRatePercent = 6.0)
        )
        assertTrue(standard.realistic.netMargin < margin.realistic.netMargin)
        assertTrue(standard.realistic.vatAdjustment > 0.0)

        val unknownRegime = AdvancedProfitabilityEngine.calculate(
            vehicle.copy(repairCost = 0.0, sellerType = "DEALER", originCountry = "DE"),
            assumptions = ProfitabilityAssumptions(vatRegime = VatRegime.UNKNOWN, capitalDays = 30, capitalAnnualRatePercent = 6.0)
        )
        assertTrue(unknownRegime.vatNote.contains("NON RENSEIGNÉ"))
        assertTrue(unknownRegime.unknownCategories.any { it.contains("Réparations") })
        assertTrue(unknownRegime.unknownCategories.any { it.contains("Garantie") })
        assertTrue(unknownRegime.unknownCategories.any { it.contains("import", ignoreCase = true) })
    }

    // ---------- Opportunity radar ----------

    @Test
    fun `opportunity radar grades explicit cases and never guarantees profit`() {
        val excellent = OpportunityRadarEngine.evaluate(
            askingPrice = 14_000.0,
            marketMedianPrice = 20_000.0,
            comparablesCount = 6,
            year = 2021,
            mileageKm = 60_000,
            riskLevel = RiskLevel.LOW,
            riskScore = 90,
            targetMarginPercent = 15.0,
            estimatedPrepCost = 800.0
        )
        assertEquals(OpportunityGrade.EXCELLENTE_OPPORTUNITE, excellent.grade)
        assertEquals("COMPARABLES", excellent.marketEstimateBasis)
        assertEquals(6, excellent.comparablesCount)
        assertEquals(30.0, excellent.differenceVsMarketPercent!!, 0.1)
        assertEquals(4_800.0, excellent.potentialNetMargin, 0.01)
        assertTrue(excellent.targetBuyPrice > 0.0)
        assertTrue(excellent.maxRecommendedBuyPrice > 0.0)
        assertEquals(16_150.0, excellent.targetBuyPrice, 0.01)
        assertEquals(17_300.0, excellent.maxRecommendedBuyPrice, 0.01)
        assertTrue(excellent.isHypothetical)
        assertTrue(excellent.explanation.contains("pas un bénéfice garanti"))

        val risky = OpportunityRadarEngine.evaluate(
            askingPrice = 14_000.0,
            marketMedianPrice = 20_000.0,
            comparablesCount = 6,
            year = 2021,
            mileageKm = 60_000,
            riskLevel = RiskLevel.HIGH,
            riskScore = 35,
            estimatedPrepCost = 800.0
        )
        assertEquals(OpportunityGrade.RISQUE_ELEVE, risky.grade)

        val notProfitable = OpportunityRadarEngine.evaluate(
            askingPrice = 19_500.0,
            marketMedianPrice = 20_000.0,
            comparablesCount = 6,
            year = 2021,
            mileageKm = 60_000,
            riskLevel = RiskLevel.LOW,
            riskScore = 90,
            estimatedPrepCost = 800.0
        )
        assertEquals(OpportunityGrade.NON_RENTABLE, notProfitable.grade)
        assertTrue(notProfitable.potentialNetMargin < 0.0)

        val negotiate = OpportunityRadarEngine.evaluate(
            askingPrice = 17_800.0,
            marketMedianPrice = 20_000.0,
            comparablesCount = 6,
            year = 2021,
            mileageKm = 60_000,
            riskLevel = RiskLevel.LOW,
            riskScore = 90,
            estimatedPrepCost = 800.0
        )
        assertEquals(OpportunityGrade.A_NEGOCIER, negotiate.grade)
        assertTrue(negotiate.targetBuyPrice < 17_800.0)

        val heuristic = OpportunityRadarEngine.evaluate(
            askingPrice = 15_000.0,
            marketMedianPrice = null,
            comparablesCount = 0,
            year = 2020,
            mileageKm = 90_000,
            estimatedPrepCost = 600.0
        )
        assertEquals("HEURISTIQUE", heuristic.marketEstimateBasis)
        assertTrue(heuristic.risks.any { it.contains("Aucun prix du marché vérifié") })
    }

    @Test
    fun `safe live listing is not graded risky because of its scam score`() {
        val safe = LiveWebListing(
            id = "safe", title = "Peugeot 208 2021", brand = "Peugeot", model = "208",
            year = 2021, mileageKm = 40_000, fuel = "Essence", gearbox = "Manuelle",
            askingPrice = 14_000.0, originCountry = "BE", confidenceScore = 95,
            scamScore = 92, scamRiskLevel = "LOW", sourceDomain = "autoscout24.be",
            listingUrl = "https://www.autoscout24.be/offres/1",
            retrievedAtMs = System.currentTimeMillis(),
            marketMedianPrice = 20_000.0, comparableCount = 5
        )
        val assessment = OpportunityRadarEngine.evaluateListing(safe, 15.0)
        assertTrue(assessment.grade != OpportunityGrade.RISQUE_ELEVE)
        assertTrue(assessment.risks.none { it.contains("risque élevé", ignoreCase = true) })

        val unsafe = safe.copy(id = "unsafe", scamScore = 40, scamRiskLevel = "HIGH")
        val risky = OpportunityRadarEngine.evaluateListing(unsafe, 15.0)
        assertEquals(OpportunityGrade.RISQUE_ELEVE, risky.grade)
    }

    @Test
    fun `opportunity radar flags sourced listings from snippets as unconfirmed`() {
        val listing = LiveWebListing(
            id = "l1",
            title = "Peugeot 308 2021",
            brand = "Peugeot",
            model = "308",
            year = 2021,
            mileageKm = 0,
            askingPrice = 13_900.0,
            originCountry = "FR",
            sourcePlatform = "Leboncoin",
            listingUrl = "https://www.leboncoin.fr/voitures/123.htm",
            extractionMethod = "SEARCH_RSS",
            retrievedAtMs = System.currentTimeMillis(),
            isPossiblyExpired = true
        )
        val assessment = OpportunityRadarEngine.evaluateListing(listing, 15.0)
        assertTrue(assessment.risks.any { it.contains("extrait de recherche", ignoreCase = true) })
        assertTrue(assessment.risks.any { it.contains("dernier scan", ignoreCase = true) })
        assertTrue(assessment.missingData.any { it.contains("Kilométrage") })
        assertTrue(assessment.isHypothetical)
    }

    // ---------- Anti-scam radar ----------

    @Test
    fun `anti scam detects new red flags and builds evidence table without certifying reliability`() {
        val vehicle = Vehicle(
            id = "veh-risk",
            brand = "Audi",
            model = "A4",
            originCountry = "BE",
            askingPrice = 8_000.0,
            mileageKm = 120_000,
            vin = "",
            sellerType = "PRIVATE"
        )
        val text = "Véhicule en Allemagne, transporteur avec acompte par virement, paiement crypto, pas de visite possible, compteur douteux."
        val flags = AntiScamRadarEngine.autoDetectFlags(vehicle, 15_000.0, text)
        assertTrue(ScamFlag.ABNORMALLY_LOW_PRICE.key in flags)
        assertTrue(ScamFlag.DEPOSIT_BEFORE_VISIT.key in flags)
        assertTrue(ScamFlag.OFF_PLATFORM_PAYMENT.key in flags)
        assertTrue(ScamFlag.REFUSES_PHYSICAL_VISIT.key in flags)
        assertTrue(ScamFlag.ABROAD_DOUBTFUL_PAYMENT.key in flags)
        assertTrue(ScamFlag.SUSPICIOUS_MILEAGE.key in flags)
        assertTrue(ScamFlag.VIN_MISSING_OR_INVALID.key in flags)

        val report = AntiScamRadarEngine.analyze(vehicle, text, 15_000.0, emptyList(), flags)
        assertEquals(RiskLevel.HIGH, report.riskLevel)
        assertEquals(RiskRecommendation.HOLD, report.recommendation)
        val anomaly = report.findings.first { it.key == ScamFlag.DEPOSIT_BEFORE_VISIT.key }
        assertEquals(FindingStatus.ANOMALY_DETECTED, anomaly.status)
        assertTrue(anomaly.evidence.isNotBlank())
        assertTrue(anomaly.verificationToDo.isNotBlank())
        assertTrue(report.findings.any { it.key == "photos_coherence" && it.status == FindingStatus.UNVERIFIED })
        assertTrue(report.findings.none { it.status == FindingStatus.VERIFIED })
        assertTrue(report.disclaimer.contains("ne certifie"))
    }
}
