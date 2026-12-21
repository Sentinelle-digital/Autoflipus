package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.AntiScamRadarEngine
import com.sentinelledigital.autoflip.domain.engine.LezAndImportEngine
import com.sentinelledigital.autoflip.domain.engine.LezStatus
import com.sentinelledigital.autoflip.domain.engine.ListingParserEngine
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import com.sentinelledigital.autoflip.domain.engine.ScamFlag
import com.sentinelledigital.autoflip.domain.marketplace.MarketplaceRegistry
import com.sentinelledigital.autoflip.domain.marketplace.SearchFilters
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.RiskLevel
import com.sentinelledigital.autoflip.domain.model.RiskRecommendation
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.domain.model.VehicleCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFlipEnginesTest {

    @Test
    fun `profitability engine computes total cost net margin and ROI across 3 scenarios`() {
        val vehicle = Vehicle(
            brand = "Volkswagen",
            model = "Golf",
            askingPrice = 15_000.0,
            negotiatedPrice = 14_000.0,
            travelCost = 120.0,
            transportCost = 280.0,
            registrationCost = 150.0,
            inspectionCost = 90.0,
            carPassCost = 25.0,
            repairCost = 450.0,
            cleaningCost = 85.0,
            adminCost = 60.0,
            sellingFees = 140.0,
            otherCost = 40.0,
            resalePrudent = 17_200.0,
            resaleRealistic = 18_400.0,
            resaleAmbitious = 19_600.0
        )
        val extra = listOf(Expense(label = "Pneus avant", amount = 200.0))
        val report = ProfitabilityEngine.calculate(vehicle, extra)

        assertEquals(14_000.0, report.purchasePrice, 0.01)
        assertEquals(1_500.0, report.totalFeesAndRepairs, 0.01)
        assertEquals(15_500.0, report.totalCost, 0.01)
        assertEquals(140.0, report.sellingFees, 0.01)

        assertEquals(1_560.0, report.prudent.netMargin, 0.01)
        assertEquals(2_760.0, report.realistic.netMargin, 0.01)
        assertEquals(3_960.0, report.ambitious.netMargin, 0.01)
        assertTrue(report.realistic.roiPercent > 17.0)
    }

    @Test
    fun `market intelligence report computes quartiles median and commentary`() {
        val comparables = listOf(
            MarketComparable(market = "BE", title = "Golf A", price = 16_000.0, sourceName = "AutoScout24 BE"),
            MarketComparable(market = "BE", title = "Golf B", price = 17_000.0, sourceName = "2ememain"),
            MarketComparable(market = "BE", title = "Golf C", price = 18_000.0, sourceName = "AutoScout24 BE"),
            MarketComparable(market = "BE", title = "Golf D", price = 19_500.0, sourceName = "2ememain"),
            MarketComparable(market = "FR", title = "Ignored FR", price = 21_000.0, sourceName = "AutoScout24 FR")
        )

        val report = ProfitabilityEngine.buildMarketReport("BE", comparables)
        assertEquals(4, report.comparablesCount)
        assertEquals(16_000.0, report.lowPrice, 0.01)
        assertEquals(17_500.0, report.medianPrice, 0.01)
        assertEquals(19_500.0, report.highPrice, 0.01)
        assertTrue(report.isIndicativeOnly)
        assertTrue(report.commentary.contains("prix de vente conseillé"))
    }

    @Test
    fun `anti scam radar penalizes critical flags and validates VIN`() {
        assertTrue(AntiScamRadarEngine.isValidVinFormat("WVWZZZAUZLW123456"))
        assertFalse(AntiScamRadarEngine.isValidVinFormat("INVALIDVIN"))
        assertFalse(AntiScamRadarEngine.isValidVinFormat("WVWZZZAUZLO123456"))

        val riskyVehicle = Vehicle(
            originCountry = "BE",
            askingPrice = 8_000.0,
            vin = ""
        )
        val detected = AntiScamRadarEngine.autoDetectFlags(
            vehicle = riskyVehicle,
            marketMedianPrice = 15_000.0,
            rawListingText = "Urgent départ, acompte Western Union demandé avant visite."
        )
        assertTrue(ScamFlag.ABNORMALLY_LOW_PRICE.key in detected)
        assertTrue(ScamFlag.DEPOSIT_BEFORE_VISIT.key in detected)
        assertTrue(ScamFlag.VIN_MISSING_OR_INVALID.key in detected)

        val eval = AntiScamRadarEngine.evaluate(detected, emptyList())
        assertEquals(RiskLevel.HIGH, eval.riskLevel)
        assertEquals(RiskRecommendation.HOLD, eval.recommendation)
        assertTrue(eval.vigilanceScore < 50)

        val cleanChecks = AntiScamRadarEngine.standardChecklist.map {
            VehicleCheck(checkKey = it.key, label = it.label, completed = true)
        }
        val cleanEval = AntiScamRadarEngine.evaluate(emptySet(), cleanChecks)
        assertEquals(100, cleanEval.vigilanceScore)
        assertEquals(RiskLevel.LOW, cleanEval.riskLevel)
        assertEquals(RiskRecommendation.PROCEED, cleanEval.recommendation)
    }

    @Test
    fun `lez and import engine handles diesel euro 5 restriction and unknown euro`() {
        val dieselEuro5 = Vehicle(fuel = "Diesel", euroStandard = "Euro 5")
        val results = LezAndImportEngine.evaluateBelgianLez(dieselEuro5)
        assertEquals(3, results.size)
        assertEquals(LezStatus.RESTRICTED, results.first { it.city.contains("Bruxelles") }.status)

        val unknownEuro = Vehicle(fuel = "Essence", euroStandard = "Inconnue")
        val unknownResults = LezAndImportEngine.evaluateBelgianLez(unknownEuro)
        assertTrue(unknownResults.all { it.status == LezStatus.TO_VERIFY })

        val importDeToBe = LezAndImportEngine.evaluateImportFormalities("DE", "BE")
        assertTrue(importDeToBe.formalities.any { it.contains("E705") })
        assertTrue(importDeToBe.estimatedFeesRange.contains("À vérifier"))
    }

    @Test
    fun `listing parser extracts text and csv reliably`() {
        val textDraft = ListingParserEngine.parseFromTextHeuristic(
            rawText = "BMW 320d Touring 2021 - 98 500 km - 21 900 €\nDiesel 190 ch Automatique Euro 6d Liège Belgique Car-Pass OK",
            platformHint = "AutoScout24 Belgique"
        )
        assertEquals("BMW", textDraft.vehicle.brand)
        assertEquals(2021, textDraft.vehicle.year)
        assertEquals(98_500, textDraft.vehicle.mileageKm)
        assertEquals(21_900.0, textDraft.vehicle.askingPrice, 0.01)
        assertEquals("Diesel", textDraft.vehicle.fuel)
        assertEquals(190, textDraft.vehicle.powerHp)

        val csv = """
            brand;model;year;km;price;fuel;country
            Audi;A3 Sportback;2020;74000;18500;Essence;DE
        """.trimIndent()
        val csvVehicles = ListingParserEngine.parseVehiclesFromJsonOrCsv(csv)
        assertEquals(1, csvVehicles.size)
        assertEquals("Audi", csvVehicles.first().brand)
        assertEquals("DE", csvVehicles.first().originCountry)

        val compCsv = """
            market;title;year;km;price;source
            BE;Audi A3 35 TFSI;2020;72000;20400;AutoScout24 BE
            BE;Audi A3 S-Line;2020;79000;19800;2ememain
        """.trimIndent()
        val comps = ListingParserEngine.parseComparablesFromCsvOrJson(compCsv, "veh-1", "BE", "2026-12-13")
        assertEquals(2, comps.size)
        assertEquals(20_400.0, comps.first().price, 0.01)
    }

    @Test
    fun `marketplace adapters build filtered URLs across all 31 automotive commercial social and European sites`() {
        val filters = SearchFilters(
            brandAndModel = "VW Golf",
            minPrice = "10000",
            maxPrice = "18000",
            minYear = "2019",
            maxMileageKm = "120000",
            fuel = "Essence"
        )
        val urls = MarketplaceRegistry.adapters.map { it.buildSearchUrl(filters) }
        assertEquals(31, urls.size)
        assertTrue(urls.any { "autoscout24.be" in it && "pricefrom=10000" in it })
        assertTrue(urls.any { "2ememain.be" in it })
        assertTrue(urls.any { "gocar.be" in it })
        assertTrue(urls.any { "leboncoin.fr" in it })
        assertTrue(urls.any { "lacentrale.fr" in it })
        assertTrue(urls.any { "mobile.de" in it && "p=10000%3A18000" in it })
        assertTrue(urls.any { "kleinanzeigen.de" in it })
        assertTrue(urls.any { "marktplaats.nl" in it })
        assertTrue(urls.any { "truckscout24.de" in it })
        assertTrue(urls.any { "facebook.com/marketplace" in it })
        assertTrue(urls.any { "facebook.com/search/groups" in it })
        assertTrue(urls.any { "autoscout24.lu" in it })
        assertTrue(urls.any { "luxauto.lu" in it })
        assertTrue(urls.any { "wallapop.com" in it })
        assertTrue(urls.any { "milanuncios.com" in it })
        assertTrue(urls.any { "coches.net" in it })
        assertTrue(urls.any { "autoscout24.es" in it })
        assertTrue(urls.any { "whatsapp.com%2Fchannel" in it })
        assertTrue(urls.any { "moto-occasion.be" in it })
        assertTrue(urls.any { "occasions-motos.be" in it })
        assertTrue(urls.any { "motodoc.be" in it })
        assertTrue(urls.any { "beautos.be" in it })
        assertTrue(urls.any { "viabovag.nl" in it })
        assertTrue(urls.any { "gaspedaal.nl" in it })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewModel initializes cleanly in open-access mode without startup NPE`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val fakeRepo = FakeAutoFlipDataSource()
                val fakeAi = object : com.sentinelledigital.autoflip.data.ai.AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult) -> Unit)?
                    ): Result<com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult> = Result.success(
                        com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                            queryUsed = query,
                            listings = listOf(
                                com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                    id = "live-1",
                                    title = "VW Golf 7 1.5 TSI",
                                    brand = "Volkswagen",
                                    model = "Golf",
                                    askingPrice = 14900.0,
                                    sourcePlatform = "AutoScout24.be",
                                    listingUrl = "https://www.autoscout24.be/fr/offres/golf"
                                )
                            ),
                            verifiedWebSources = listOf("autoscout24.be"),
                            searchQueriesExecuted = emptyList()
                        )
                    )
                }

                val vm = com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel(
                    repository = fakeRepo,
                    aiService = fakeAi,
                    currentUserId = "local_open_user"
                )

                val liveState = vm.liveListingsState.value
                assertTrue(liveState is com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState.Success)
                val result = (liveState as com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState.Success).data
                assertEquals(1, result.listings.size)
                assertEquals("AutoScout24.be", result.listings.first().sourcePlatform)

                var savedId: String? = null
                vm.followLiveListing(result.listings.first()) { savedId = it }
                assertEquals("veh-1", savedId)
                assertEquals("veh-1", vm.selectedVehicleId.value)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `changing a live filter refilters instantly without a new network call`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                var fetchCount = 0
                val fakeRepo = FakeAutoFlipDataSource()
                val fakeAi = object : com.sentinelledigital.autoflip.data.ai.AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult) -> Unit)?
                    ): Result<com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult> {
                        fetchCount += 1
                        return Result.success(
                            com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                                queryUsed = query,
                                listings = listOf(
                                    com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                        id = "recent",
                                        title = "Peugeot 208 1.2 PureTech 2021",
                                        brand = "Peugeot",
                                        model = "208",
                                        year = 2021,
                                        askingPrice = 950.0,
                                        sourcePlatform = "Leboncoin",
                                        sourceDomain = "leboncoin.fr",
                                        listingUrl = "https://www.leboncoin.fr/ad/voitures/1.htm"
                                    ),
                                    com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                        id = "old",
                                        title = "Renault Clio 1.5 dCi 2014",
                                        brand = "Renault",
                                        model = "Clio",
                                        year = 2014,
                                        askingPrice = 5000.0,
                                        sourcePlatform = "Leboncoin",
                                        sourceDomain = "leboncoin.fr",
                                        listingUrl = "https://www.leboncoin.fr/ad/voitures/2.htm"
                                    )
                                ),
                                verifiedWebSources = listOf("leboncoin.fr"),
                                searchQueriesExecuted = emptyList()
                            )
                        )
                    }
                }
                val vm = com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel(
                    repository = fakeRepo,
                    aiService = fakeAi,
                    currentUserId = "local_filter_user"
                )
                fun shownIds() = (vm.liveListingsState.value as com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState.Success)
                    .data.listings.map { it.id }
                assertEquals(2, shownIds().size)
                val afterInit = fetchCount

                vm.updateLiveEuroFilter(com.sentinelledigital.autoflip.domain.marketplace.EuroFilter.EURO_6_PLUS)
                assertEquals(listOf("recent"), shownIds())
                assertEquals(afterInit, fetchCount)

                vm.updateLiveEuroFilter(com.sentinelledigital.autoflip.domain.marketplace.EuroFilter.TOUTES)
                assertEquals(2, shownIds().size)

                vm.updateLiveMaxBudget("1000")
                assertEquals(listOf("recent"), shownIds())
                assertEquals(afterInit, fetchCount)

                vm.updateLiveMaxBudget("")
                vm.updateLiveSort(com.sentinelledigital.autoflip.domain.marketplace.SourcingSort.PRIX_CROISSANT)
                assertEquals(listOf("recent", "old"), shownIds())
                assertEquals(afterInit, fetchCount)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `live marketplace fetcher parses Bing RSS XML DuckDuckGo Lite and JSON-LD across sites`() {
        val rssXml = """
            <?xml version="1.0" encoding="utf-8" ?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Volkswagen Golf 8 1.5 eTSI - 18 900 € - AutoScout24</title>
                  <link>https://www.autoscout24.be/fr/offres/vw-golf-8-etsi</link>
                  <description>2021 - 64 000 km - Essence - Automatique - Bruxelles - 18 900 €</description>
                  <enclosure url="https://prod.pictures.autoscout24.net/listing-images/golf8.jpg" type="image/jpeg" />
                </item>
                <item>
                  <title>Renault Trafic L2H1 Utilitaire 2020 - 16 400 €</title>
                  <link>https://www.leboncoin.fr/voitures/987654321.htm</link>
                  <description>Fourgon utilitaire 2020 112 000 km Diesel Lille</description>
                </item>
                <item>
                  <title>Porsche Macan S 2023 - 68 000 €</title>
                  <link>https://suchen.mobile.de/fahrzeuge/details.html?id=123</link>
                  <description>2023 18 000 km Essence 68 000 €</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val rssListings = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.parseBingRssXml(
            xml = rssXml,
            defaultCountry = "BE",
            budgetInt = 25_000
        )
        assertEquals(2, rssListings.size)
        assertEquals("AutoScout24.be", rssListings[0].sourcePlatform)
        assertEquals("BE", rssListings[0].originCountry)
        assertEquals(18_900.0, rssListings[0].askingPrice, 0.01)
        assertEquals(64_000, rssListings[0].mileageKm)
        assertEquals("https://prod.pictures.autoscout24.net/listing-images/golf8.jpg", rssListings[0].imageUrl)
        assertEquals("https://prod.pictures.autoscout24.net/listing-images/golf8.jpg", rssListings[0].toVehicle().imageUrl)
        assertEquals("Leboncoin", rssListings[1].sourcePlatform)
        assertEquals("FR", rssListings[1].originCountry)
        assertTrue(rssListings[1].isCommercialOrUtility)

        val ddgHtml = """
            <table>
              <tr>
                <td><a rel="nofollow" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.2ememain.be%2Fv%2Fautos%2Fbmw-320d&amp;rut=abc" class='result-link'>BMW 320d Touring 2020 - 19 500 €</a></td>
              </tr>
              <tr>
                <td class='result-snippet'>Diesel Automatique 89 000 km Car-Pass OK Liège</td>
              </tr>
            </table>
        """.trimIndent()

        val ddgListings = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.parseDuckDuckGoLiteHtml(ddgHtml, 25_000)
        assertEquals(1, ddgListings.size)
        assertEquals("https://www.2ememain.be/v/autos/bmw-320d", ddgListings[0].listingUrl)
        assertEquals("2ememain.be", ddgListings[0].sourcePlatform)
        assertEquals("BE", ddgListings[0].originCountry)
        assertEquals(19_500.0, ddgListings[0].askingPrice, 0.01)

        val jsonLd = """
            {
              "@context": "https://schema.org",
              "@type": "ItemList",
              "itemListElement": [
                {
                  "@type": "ListItem",
                  "position": 1,
                  "item": {
                    "@type": "Car",
                    "name": "Audi A4 Avant 35 TDI",
                    "url": "/fr/offres/audi-a4-avant",
                    "image": ["https://cdn.example.be/cars/audi-a4-main.webp"],
                    "vehicleModelDate": "2021",
                    "fuelType": "Diesel",
                    "mileageFromOdometer": { "@type": "QuantitativeValue", "value": 78000 },
                    "offers": { "@type": "Offer", "price": 23400, "priceCurrency": "EUR" }
                  }
                }
              ]
            }
        """.trimIndent()

        val ldListings = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.extractListingsFromJsonLd(
            rawJson = jsonLd,
            baseUrl = "https://www.autoscout24.be/fr/lst",
            sourceName = "AutoScout24.be",
            domain = "autoscout24.be",
            country = "BE"
        )
        assertEquals(1, ldListings.size)
        assertEquals("https://www.autoscout24.be/fr/offres/audi-a4-avant", ldListings[0].listingUrl)
        assertEquals("https://cdn.example.be/cars/audi-a4-main.webp", ldListings[0].imageUrl)
        assertEquals(23_400.0, ldListings[0].askingPrice, 0.01)
        assertEquals(78_000, ldListings[0].mileageKm)

        val ogHtml = """
            <html><head>
              <meta content="https://img.2ememain.be/car-photo-real.jpg" property="og:image" />
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://img.2ememain.be/car-photo-real.jpg",
            com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.extractOpenGraphImage(ogHtml, "https://www.2ememain.be/v/autos/123")
        )
        assertFalse(
            com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.isLikelyListingPhotoUrl("https://site.be/static/logo.png")
        )
    }

    @Test
    fun `deal strategy engine computes reverse negotiation ceiling psychological resale and discreet copy`() {
        val strategy = ProfitabilityEngine.suggestDealStrategy(
            askingPrice = 15_000.0,
            targetMarginPercent = 15.0,
            originCountry = "BE"
        )
        assertTrue(strategy.recommendedNegotiatedBuy < 15_000.0)
        assertTrue(strategy.maxBuyCeiling <= 15_000.0)
        assertTrue(strategy.targetResaleClient > 15_000.0)
        assertTrue(strategy.estimatedCommissionEur >= 1_500.0)

        val ending = strategy.targetResaleClient.toInt() % 1000
        assertTrue("Expected organic retail ending (490 or 900), got ${strategy.targetResaleClient}", ending == 490 || ending == 900)

        val maxBuy = ProfitabilityEngine.computeMaxNegotiationForTarget(
            targetResaleClient = 18_900.0,
            totalFeesAndSelling = 650.0,
            desiredCommissionEur = 2_500.0
        )
        assertEquals(15_750.0, maxBuy, 0.01)

        val psychLow = ProfitabilityEngine.roundPsychologicalRetailPrice(2_620.0)
        assertEquals(2_590.0, psychLow, 0.01)

        val sellerMsg = ProfitabilityEngine.buildDiscreetSellerArguments("VW Golf 7", 13_950.0, "BE")
        assertTrue(sellerMsg.contains("13 950"))
        assertFalse(sellerMsg.lowercase().contains("commission"))
        assertFalse(sellerMsg.lowercase().contains("marge"))
        assertFalse(sellerMsg.lowercase().contains("bénéfice"))
        assertFalse(sellerMsg.lowercase().contains("revente"))

        val clientPitch = ProfitabilityEngine.buildDiscreetClientPitch(
            Vehicle(brand = "VW", model = "Golf 7", year = 2020, mileageKm = 74_000, fuel = "Essence", gearbox = "Automatique"),
            16_900.0
        )
        assertTrue(clientPitch.contains("16 900"))
        assertFalse(clientPitch.lowercase().contains("commission"))
        assertFalse(clientPitch.lowercase().contains("marge"))
        assertFalse(clientPitch.lowercase().contains("bénéfice"))
        assertFalse(clientPitch.lowercase().contains("achat"))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewModel toggles discreet client mode and prefills deal strategy on follow`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val fakeRepo = FakeAutoFlipDataSource()
                val fakeAi = object : com.sentinelledigital.autoflip.data.ai.AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult) -> Unit)?
                    ) = Result.success(
                        com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                            queryUsed = query,
                            listings = listOf(
                                com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                    id = "live-2",
                                    title = "Audi A3 Sportback",
                                    brand = "Audi",
                                    model = "A3",
                                    askingPrice = 16_000.0,
                                    sourcePlatform = "AutoScout24.be",
                                    listingUrl = "https://www.autoscout24.be/fr/offres/audi-a3"
                                )
                            ),
                            verifiedWebSources = listOf("autoscout24.be"),
                            searchQueriesExecuted = emptyList()
                        )
                    )
                }

                val vm = com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel(
                    repository = fakeRepo,
                    aiService = fakeAi,
                    currentUserId = "local_open_user"
                )

                assertFalse(vm.isDiscreetClientMode.value)
                vm.toggleDiscreetClientMode()
                assertTrue(vm.isDiscreetClientMode.value)
                vm.toggleDiscreetClientMode()
                assertFalse(vm.isDiscreetClientMode.value)

                val listing = (vm.liveListingsState.value as com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState.Success).data.listings.first()
                val vehicle = listing.toVehicle(15.0)
                assertTrue(vehicle.negotiatedPrice in 14_000.0..15_500.0)
                assertTrue(vehicle.resaleRealistic > vehicle.askingPrice)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `live marketplace fetcher extracts seller phones cleanly and ignores km or prices`() {
        val bePhone = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.extractSellerPhone(
            "BMW 320d 2020 - 125 000 km - 18 500 € - Contact Garage Auto +32 475 12 34 56 Bruxelles"
        )
        assertEquals("+32475123456", bePhone)

        val frPhone = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.extractSellerPhone(
            "Annonce Renault Trafic 2021 15 900 EUR Appel direct 06 12 34 56 78 Lille"
        )
        assertEquals("0612345678", frPhone)

        val jsonLdPhone = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.extractSellerPhone(
            """{"telephone": "tel:+49 171 2345678", "mileage": "95000 km"}"""
        )
        assertEquals("+491712345678", jsonLdPhone)

        val noPhone = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.extractSellerPhone(
            "VW Golf 2020 145000 km 14900 euros sans telephone"
        )
        assertEquals("", noPhone)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewModel detects new listings on refresh and triggers popup callback`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val fakeRepo = FakeAutoFlipDataSource()
                val fakeAi = object : com.sentinelledigital.autoflip.data.ai.AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult) -> Unit)?
                    ) = Result.success(
                        com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                            queryUsed = query,
                            listings = listOf(
                                com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                    id = "base-1",
                                    title = "VW Golf 7",
                                    brand = "Volkswagen",
                                    model = "Golf",
                                    askingPrice = 14_500.0,
                                    sourcePlatform = "AutoScout24.be",
                                    listingUrl = "https://www.autoscout24.be/fr/offres/golf-7"
                                )
                            ),
                            verifiedWebSources = listOf("autoscout24.be"),
                            searchQueriesExecuted = emptyList()
                        )
                    )
                }

                val poppedBatches = mutableListOf<List<com.sentinelledigital.autoflip.domain.model.LiveWebListing>>()
                val vm = com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel(
                    repository = fakeRepo,
                    aiService = fakeAi,
                    currentUserId = "local_open_user",
                    onNewListingsPopup = { poppedBatches.add(it) }
                )

                // Initial baseline load must NOT trigger pop-up
                assertEquals(0, poppedBatches.size)
                assertEquals(0, vm.newDealsCount.value)

                // Subsequent poll with an unseen URL triggers pop-up and marks isFreshDrop
                vm.applyLiveSearchSuccess(
                    com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                        queryUsed = "test",
                        listings = listOf(
                            com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                id = "new-1",
                                title = "Audi A4 Avant 2021",
                                brand = "Audi",
                                model = "A4",
                                askingPrice = 19_900.0,
                                sourcePlatform = "2ememain.be",
                                listingUrl = "https://www.2ememain.be/v/autos/audi-a4-avant",
                                sellerPhone = "+32470112233"
                            ),
                            com.sentinelledigital.autoflip.domain.model.LiveWebListing(
                                id = "base-1",
                                title = "VW Golf 7",
                                brand = "Volkswagen",
                                model = "Golf",
                                askingPrice = 14_500.0,
                                sourcePlatform = "AutoScout24.be",
                                listingUrl = "https://www.autoscout24.be/fr/offres/golf-7"
                            )
                        ),
                        verifiedWebSources = listOf("2ememain.be", "autoscout24.be"),
                        searchQueriesExecuted = emptyList()
                    )
                )

                assertEquals(1, poppedBatches.size)
                assertEquals(1, poppedBatches.first().size)
                assertEquals("Audi A4 Avant 2021", poppedBatches.first().first().title)
                assertEquals(1, vm.newDealsCount.value)

                val currentListings = (vm.liveListingsState.value as com.sentinelledigital.autoflip.ui.viewmodel.AiTaskState.Success).data.listings
                assertTrue(currentListings.first { it.id == "new-1" }.isFreshDrop)
                assertFalse(currentListings.first { it.id == "base-1" }.isFreshDrop)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `live watch auto saves fresh listings to stock when enabled`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val fakeRepo = FakeAutoFlipDataSource()
                val fakeAi = object : com.sentinelledigital.autoflip.data.ai.AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult) -> Unit)?
                    ) = Result.failure<com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult>(IllegalStateException("offline"))
                }
                val vm = com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel(
                    repository = fakeRepo,
                    aiService = fakeAi,
                    currentUserId = "local_open_user",
                    initialAutoWatchSave = true
                )
                // Baseline scan is never auto-saved, only later fresh drops.
                vm.applyLiveSearchSuccess(
                    com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                        queryUsed = "test",
                        listings = listOf(testListing("base-1", "VW Golf 7", "Volkswagen", "Golf", 14_500.0, "https://www.autoscout24.be/fr/offres/golf-7")),
                        verifiedWebSources = listOf("autoscout24.be"),
                        searchQueriesExecuted = emptyList()
                    )
                )
                assertTrue(fakeRepo.observeVehicles("local_open_user").value.isEmpty())

                vm.applyLiveSearchSuccess(
                    com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult(
                        queryUsed = "test",
                        listings = listOf(
                            testListing("new-1", "Audi A4 Avant 2021", "Audi", "A4", 19_900.0, "https://www.2ememain.be/v/autos/audi-a4-avant"),
                            testListing("base-1", "VW Golf 7", "Volkswagen", "Golf", 14_500.0, "https://www.autoscout24.be/fr/offres/golf-7")
                        ),
                        verifiedWebSources = listOf("2ememain.be", "autoscout24.be"),
                        searchQueriesExecuted = emptyList()
                    )
                )
                val saved = fakeRepo.observeVehicles("local_open_user").value
                assertEquals(1, saved.size)
                assertEquals("Audi", saved.first().brand)
                assertEquals("https://www.2ememain.be/v/autos/audi-a4-avant", saved.first().listingUrl)
                assertEquals(listOf("AUTO_WATCH"), fakeRepo.savedModes)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `shared group ads import into stock and duplicates are skipped`() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            runTest(dispatcher) {
                val fakeRepo = FakeAutoFlipDataSource()
                val fakeAi = object : com.sentinelledigital.autoflip.data.ai.AutoFlipAiService() {
                    override suspend fun searchLiveWebListings(
                        query: String,
                        countryFilter: String,
                        maxBudget: String,
                        includeCommercial: Boolean,
                        category: com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory,
                        onPartialResult: (suspend (com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult) -> Unit)?
                    ) = Result.failure<com.sentinelledigital.autoflip.domain.model.LiveWebSearchResult>(IllegalStateException("offline"))
                }
                val vm = com.sentinelledigital.autoflip.ui.viewmodel.AutoFlipViewModel(
                    repository = fakeRepo,
                    aiService = fakeAi,
                    currentUserId = "local_open_user"
                )
                val imported = mutableListOf<Pair<String, String>>()
                val batch = listOf(
                    "Peugeot 208 2019 90000 km 8500 €\nContact 06 12 34 56 78",
                    "Camping-car Adria Matrix 2021 60000 km 38000 €\nDiesel, 5 places"
                )
                vm.importSharedAds(batch) { listingId, vehicleId -> imported += listingId to vehicleId }
                val saved = fakeRepo.observeVehicles("local_open_user").value
                assertEquals(2, saved.size)
                assertEquals(2, imported.size)
                assertTrue(saved.any { it.brand == "Peugeot" })
                assertTrue(saved.any { it.brand == "Adria" || it.displayTitle.contains("Adria") })
                assertEquals(listOf("GROUP_WATCH", "GROUP_WATCH"), fakeRepo.savedModes)

                // Sharing or pasting the same ads again does not create duplicates.
                vm.importSharedAds(batch)
                assertEquals(2, fakeRepo.observeVehicles("local_open_user").value.size)
                assertEquals(2, imported.size)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun testListing(
        id: String,
        title: String,
        brand: String,
        model: String,
        price: Double,
        url: String
    ) = com.sentinelledigital.autoflip.domain.model.LiveWebListing(
        id = id,
        title = title,
        brand = brand,
        model = model,
        askingPrice = price,
        sourcePlatform = "Test",
        listingUrl = url
    )

    @Test
    fun `live marketplace fetcher rejects automotive news articles and keeps real vehicle ads`() {
        val mixedRss = """
            <?xml version="1.0" encoding="utf-8" ?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>Actu auto : Top 10 des voitures d'occasion en 2026</title>
                  <link>https://www.gocar.be/fr/actu-auto/top-10-voitures-occasion</link>
                  <description>Guide d'achat et comparatif complet du marché automobile belge.</description>
                </item>
                <item>
                  <title>Essai : nouvelle BMW Série 3 Touring</title>
                  <link>https://www.moniteurautomobile.be/essais-auto/essai-detaille/bmw-serie-3.html</link>
                  <description>Notre essai complet et avis de la rédaction.</description>
                </item>
                <item>
                  <title>Informer : comment immatriculer une voiture allemande</title>
                  <link>https://www.autoscout24.be/fr/informer/conseils/import-allemagne/</link>
                  <description>Conseils administratifs.</description>
                </item>
                <item>
                  <title>Volkswagen Golf 7 1.5 TSI DSG - 14 900 €</title>
                  <link>https://www.autoscout24.be/fr/offres/volkswagen-golf-1-5-tsi</link>
                  <description>2020 - 82 000 km - Essence - Bruxelles - 14 900 € - +32 475 99 88 77</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher.parseBingRssXml(mixedRss, "BE")
        assertEquals(1, parsed.size)
        assertEquals("https://www.autoscout24.be/fr/offres/volkswagen-golf-1-5-tsi", parsed.first().listingUrl)
        assertEquals("+32475998877", parsed.first().sellerPhone)
    }
}

internal class FakeAutoFlipDataSource : com.sentinelledigital.autoflip.data.repository.AutoFlipDataSource {
    private val profile = kotlinx.coroutines.flow.MutableStateFlow<com.sentinelledigital.autoflip.domain.model.UserProfile?>(
        com.sentinelledigital.autoflip.domain.model.UserProfile(id = "local_open_user", userId = "local_open_user")
    )
    private val vehicles = kotlinx.coroutines.flow.MutableStateFlow<List<Vehicle>>(emptyList())
    val savedModes = mutableListOf<String>()

    override fun observeUserProfile(userId: String) = profile
    override fun observeVehicles(userId: String) = vehicles
    override fun observeListings(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<com.sentinelledigital.autoflip.domain.model.Listing>())
    override fun observeComparables(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<MarketComparable>())
    override fun observeRiskAssessments(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<com.sentinelledigital.autoflip.domain.model.RiskAssessment>())
    override fun observeVehicleChecks(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<VehicleCheck>())
    override fun observeExpenses(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<Expense>())
    override fun observeTransactions(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<com.sentinelledigital.autoflip.domain.model.Transaction>())
    override fun observeDocuments(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<com.sentinelledigital.autoflip.domain.model.DocumentItem>())
    override fun observeNotes(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<com.sentinelledigital.autoflip.domain.model.Note>())
    override fun observeNotifications(userId: String) = kotlinx.coroutines.flow.flowOf(emptyList<com.sentinelledigital.autoflip.domain.model.NotificationItem>())

    override suspend fun updateUserSettings(displayName: String, defaultMarket: String, targetMarginPercent: Double) = Result.success(Unit)
    override suspend fun saveAnalyzedVehicleBundle(
        vehicle: Vehicle,
        rawListingText: String?,
        sourceFormat: com.sentinelledigital.autoflip.domain.model.ListingSourceFormat,
        extractionMode: String,
        initialFlags: Set<String>
    ): Result<String> {
        val saved = vehicle.copy(id = "veh-1")
        savedModes += extractionMode
        vehicles.value = vehicles.value + saved
        return Result.success("veh-1")
    }
    override suspend fun updateVehicleFields(vehicleId: String, updates: Map<String, Any>) = Result.success(Unit)
    override suspend fun deleteVehicle(vehicleId: String) = Result.success(Unit)
    override suspend fun addComparable(comparable: MarketComparable) = Result.success(Unit)
    override suspend fun importComparables(comparables: List<MarketComparable>) = Result.success(comparables.size)
    override suspend fun deleteComparable(comparableId: String) = Result.success(Unit)
    override suspend fun saveRiskEvaluation(vehicleId: String, evaluation: com.sentinelledigital.autoflip.domain.engine.VigilanceEvaluation) = Result.success(Unit)
    override suspend fun toggleVehicleCheck(vehicleId: String, checkKey: String, label: String, newCompleted: Boolean) = Result.success(Unit)
    override suspend fun addExpense(vehicleId: String, category: String, label: String, amount: Double, country: String) = Result.success(Unit)
    override suspend fun addTransaction(vehicleId: String, txType: com.sentinelledigital.autoflip.domain.model.TransactionType, amount: Double, counterparty: String, reference: String) = Result.success(Unit)
    override suspend fun addDocument(vehicleId: String, docType: com.sentinelledigital.autoflip.domain.model.DocumentType, title: String, uriString: String, mimeType: String) = Result.success(Unit)
    override suspend fun addNote(vehicleId: String, noteType: com.sentinelledigital.autoflip.domain.model.NoteType, content: String) = Result.success(Unit)
    override suspend fun markNotificationRead(notificationId: String) = Result.success(Unit)
    override suspend fun updateCrmStatus(vehicle: Vehicle, newStatus: com.sentinelledigital.autoflip.domain.model.CrmStatus) = Result.success(Unit)
    override fun buildBackupJson(
        profile: com.sentinelledigital.autoflip.domain.model.UserProfile?,
        vehicles: List<Vehicle>,
        listings: List<com.sentinelledigital.autoflip.domain.model.Listing>,
        comparables: List<MarketComparable>,
        riskAssessments: List<com.sentinelledigital.autoflip.domain.model.RiskAssessment>,
        vehicleChecks: List<com.sentinelledigital.autoflip.domain.model.VehicleCheck>,
        expenses: List<Expense>,
        transactions: List<com.sentinelledigital.autoflip.domain.model.Transaction>,
        documents: List<com.sentinelledigital.autoflip.domain.model.DocumentItem>,
        notes: List<com.sentinelledigital.autoflip.domain.model.Note>,
        notifications: List<com.sentinelledigital.autoflip.domain.model.NotificationItem>
    ) = "{}"
}
