package com.example

import com.example.data.marketplace.LiveMarketplaceFetcher
import com.example.domain.marketplace.EuroFilter
import com.example.domain.marketplace.EuroNorm
import com.example.domain.marketplace.EuroNormEngine
import com.example.domain.engine.AdvancedProfitabilityEngine
import com.example.domain.engine.AntiScamRadarEngine
import com.example.domain.engine.FindingStatus
import com.example.domain.engine.ListingDataQuality
import com.example.domain.engine.ListingDedupEngine
import com.example.domain.engine.ListingFreshness
import com.example.domain.engine.ListingParserEngine
import com.example.domain.engine.OpportunityGrade
import com.example.domain.engine.OpportunityRadarEngine
import com.example.domain.engine.ProfitabilityAssumptions
import com.example.domain.engine.ScamFlag
import com.example.domain.engine.SourcingCriteriaParser
import com.example.domain.engine.VatRegime
import com.example.domain.model.LiveWebListing
import com.example.domain.model.RiskLevel
import com.example.domain.model.RiskRecommendation
import com.example.domain.model.Vehicle
import com.example.domain.model.VehicleCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcingIntelligenceTest {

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
        assertEquals(com.example.domain.engine.CostStatus.ESTIMATED, report.purchaseStatus)
        // Confirmed lines: travel 100 + transport 200 + registration/admin 200 + inspection/carPass 115 + repairs 500
        assertEquals(1_115.0, report.confirmedCosts, 0.01)
        // Estimated: purchase 14000 (negotiated) + prep provision 260 + selling provision 370 + financing 76
        assertEquals(260.0, report.costLines.first { it.key == "prep" }.amount!!, 0.01)
        assertEquals(com.example.domain.engine.CostStatus.ESTIMATED, report.costLines.first { it.key == "selling" }.status)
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
        assertTrue(heuristic.risks.any { it.contains("Aucune cote vérifiée") })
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

    @Test
    fun `anti scam only marks a check verified when the user completed it and never auto proceeds`() {
        val cleanVehicle = Vehicle(
            id = "veh-clean",
            brand = "Volkswagen",
            model = "Golf",
            originCountry = "BE",
            askingPrice = 15_000.0,
            mileageKm = 80_000,
            vin = "WVWZZZAUZLW123456",
            sellerName = "Garage Test",
            sellerPhone = "+32475123456"
        )
        val text = "VW Golf 2020, 80 000 km, Car-Pass disponible, entretien complet."
        val report = AntiScamRadarEngine.analyze(cleanVehicle, text, 15_000.0, emptyList())
        assertEquals(RiskRecommendation.VERIFY, report.recommendation)
        assertTrue(report.findings.none { it.status == FindingStatus.VERIFIED })
        assertTrue(report.elementsAvailable.any { it.contains("Car-Pass") })

        val checks = AntiScamRadarEngine.standardChecklist.map { tpl ->
            VehicleCheck(
                vehicleId = "veh-clean",
                checkKey = tpl.key,
                label = tpl.label,
                completed = tpl.key == "car_pass_checked" || tpl.key == "vin_on_vehicle"
            )
        }
        val withChecks = AntiScamRadarEngine.analyze(cleanVehicle, text, 15_000.0, checks)
        assertEquals(FindingStatus.VERIFIED, withChecks.findings.first { it.key == "check_car_pass_checked" }.status)
        assertEquals(FindingStatus.UNVERIFIED, withChecks.findings.first { it.key == "check_test_drive_done" }.status)
    }

    // ---------- Fetcher provenance ----------

    @Test
    fun `bing rss listings carry retrieval method confidence and publication date`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <rss version="2.0"><channel>
              <item>
                <title>Volkswagen Golf 8 1.5 eTSI - 18 900 € - AutoScout24</title>
                <link>https://www.autoscout24.be/fr/offres/vw-golf-8-etsi</link>
                <description>2021 - 64 000 km - Essence - Automatique - Bruxelles - 18 900 €</description>
                <pubDate>Wed, 16 Dec 2026 10:00:00 GMT</pubDate>
              </item>
            </channel></rss>
        """.trimIndent()
        val listings = LiveMarketplaceFetcher.parseBingRssXml(xml, "BE")
        assertEquals(1, listings.size)
        val listing = listings.first()
        assertEquals("SEARCH_RSS", listing.extractionMethod)
        assertTrue(listing.retrievedAtMs > 0L)
        assertNotNull(LiveMarketplaceFetcher.parseRssDate("Wed, 16 Dec 2026 10:00:00 GMT"))
        assertTrue(listing.publishedAtMs > 0L)
        assertTrue(listing.confidenceScore in 1..ListingDataQuality.MAX_SCORE)
        assertEquals("AutoScout24.be", listing.sourcePlatform)
    }

    @Test
    fun `bing rss rejects non automotive domains and keeps allowed marketplaces`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <rss version="2.0"><channel>
              <item>
                <title>Welcome to Norm Reeves Volkswagen Irvine CA | Norm Reeves Volkswagen</title>
                <link>https://www.normreevesvw.com/</link>
                <description>New Volkswagen for Sale Irvine CA</description>
              </item>
              <item>
                <title>Volkswagen Golf 2021 - 18 900 €</title>
                <link>https://learn.microsoft.com/en-us/training/volkswagen-golf</link>
                <description>2021 - 64 000 km - Essence - 18 900 €</description>
              </item>
              <item>
                <title>French lessons for beginners</title>
                <link>https://www.frenchlearner.com/lessons/</link>
                <description>Learn French online</description>
              </item>
              <item>
                <title>Volkswagen Golf 2020 - 15 000 €</title>
                <link>https://www.vw.com/en/models/golf.html</link>
                <description>2020 - 50 000 km - Essence - 15 000 €</description>
              </item>
              <item>
                <title>Volkswagen Golf 8 1.5 eTSI - 18 900 €</title>
                <link>https://www.autoscout24.es/es/offers/vw-golf-8-etsi</link>
                <description>2021 - 64 000 km - Essence - Automatique - Madrid - 18 900 €</description>
              </item>
            </channel></rss>
        """.trimIndent()

        val listings = LiveMarketplaceFetcher.parseBingRssXml(xml, "ES")
        assertEquals(1, listings.size)
        assertEquals("AutoScout24.es", listings.first().sourcePlatform)
        assertEquals("autoscout24.es", listings.first().sourceDomain)
        assertEquals("ES", listings.first().originCountry)
        assertFalse(LiveMarketplaceFetcher.isAllowedSearchResultDomain("normreevesvw.com"))
        assertFalse(LiveMarketplaceFetcher.isAllowedSearchResultDomain("learn.microsoft.com"))
        assertFalse(LiveMarketplaceFetcher.isAllowedSearchResultDomain("frenchlearner.com"))
        assertFalse(LiveMarketplaceFetcher.isAllowedSearchResultDomain("vw.com"))
        assertTrue(LiveMarketplaceFetcher.isAllowedSearchResultDomain("www.autoscout24.de"))
        assertTrue(LiveMarketplaceFetcher.isAllowedSearchResultDomain("m.facebook.com"))
    }

    @Test
    fun `autoscout24 de next data extracts registration year so euro filters work`() {
        val nextData = """
            {"props":{"pageProps":{"listings":[
              {
                "title":"Volkswagen Tiguan Allspace",
                "url":"/angebote/tiguan",
                "price":{"priceFormatted":"€ 34.980"},
                "vehicle":{"make":"Volkswagen","model":"Tiguan Allspace","fuel":"Diesel","transmission":"Automatik","mileageInKm":"76.500 km"},
                "vehicleDetails":[
                  {"data":"76.500 km","iconName":"mileage_odometer","ariaLabel":"Kilometerstand"},
                  {"data":"06/2023","iconName":"calendar","ariaLabel":"Erstzulassung"},
                  {"data":"Diesel","iconName":"gas_pump","ariaLabel":"Kraftstoff"}
                ],
                "location":{"city":"Würzburg"}
              },
              {
                "title":"Volkswagen Passat 2.0 TDI",
                "url":"/angebote/passat",
                "price":{"priceFormatted":"€ 9.900"},
                "vehicle":{"make":"Volkswagen","model":"Passat","fuel":"Diesel","transmission":"Schaltgetriebe","mileageInKm":"180.000 km"},
                "vehicleDetails":[
                  {"data":"03/2014","iconName":"calendar","ariaLabel":"Erstzulassung"}
                ],
                "location":{"city":"Berlin"}
              },
              {
                "title":"Volkswagen ID.4 Pro",
                "url":"/angebote/id4",
                "price":{"priceFormatted":"€ 29.500"},
                "vehicle":{"make":"Volkswagen","model":"ID.4","fuel":"Elektro","transmission":"Automatik","mileageInKm":"30.000 km"},
                "vehicleDetails":[
                  {"data":"05/2022","iconName":"calendar","ariaLabel":"Erstzulassung"}
                ],
                "location":{"city":"München"}
              }
            ]}}}
        """.trimIndent()
        val html = """<html><body><script id="__NEXT_DATA__" type="application/json">$nextData</script></body></html>"""

        val listings = LiveMarketplaceFetcher.parsePortalHtml(
            html = html,
            baseUrl = "https://www.autoscout24.de/lst",
            sourceName = "AutoScout24.de",
            domain = "autoscout24.de",
            country = "DE"
        )
        assertEquals(3, listings.size)

        val diesel2023 = listings.first { it.title.contains("Tiguan") }
        assertEquals(2023, diesel2023.year)
        assertEquals("Diesel", diesel2023.fuel)
        assertEquals("Automatique", diesel2023.gearbox)
        assertEquals(76_500, diesel2023.mileageKm)
        assertEquals(34_980.0, diesel2023.askingPrice, 0.01)
        val euro2023 = EuroNormEngine.infer(diesel2023)
        assertEquals(EuroNorm.EURO_6, euro2023.norm)
        assertTrue(EuroFilter.EURO_6_PLUS.matches(euro2023))

        val diesel2014 = listings.first { it.title.contains("Passat") }
        assertEquals(2014, diesel2014.year)
        val euro2014 = EuroNormEngine.infer(diesel2014)
        assertEquals(EuroNorm.EURO_5, euro2014.norm)
        assertTrue(EuroFilter.EURO_5_PLUS.matches(euro2014))
        assertFalse(EuroFilter.EURO_6_PLUS.matches(euro2014))

        val electric = listings.first { it.title.contains("ID.4") }
        assertEquals(2022, electric.year)
        assertEquals("Électrique", electric.fuel)
        assertEquals(EuroNorm.ZERO_EMISSION, EuroNormEngine.infer(electric).norm)

        assertEquals(3, listings.count { EuroFilter.EURO_5_PLUS.matches(EuroNormEngine.infer(it)) })
        assertEquals(2, listings.count { EuroFilter.EURO_6_PLUS.matches(EuroNormEngine.infer(it)) })
    }

    @Test
    fun `rss listing without year keeps year unknown instead of inventing 2020`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <rss version="2.0"><channel>
              <item>
                <title>Renault Trafic Utilitaire - 16 400 €</title>
                <link>https://www.leboncoin.fr/voitures/987654321.htm</link>
                <description>Fourgon utilitaire Diesel 112 000 km Lille</description>
              </item>
            </channel></rss>
        """.trimIndent()
        val listings = LiveMarketplaceFetcher.parseBingRssXml(xml, "FR")
        assertEquals(1, listings.size)
        assertEquals(0, listings.first().year)
        val vehicle = listings.first().toVehicle(15.0)
        assertTrue("Année" in vehicle.missingFields)
    }
}
