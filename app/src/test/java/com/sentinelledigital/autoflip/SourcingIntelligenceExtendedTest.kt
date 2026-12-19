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

class SourcingIntelligenceExtendedTest {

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

    @Test
    fun `leboncoin embedded json ads are extracted with price location and link`() {
        val next = """{"props":{"pageProps":{"initialData":{"data":[
          {"list_id":123456,"subject":"Renault Clio IV 1.5 dCi 90ch","body":"Bon état, 2018, 98000 km, diesel, boîte manuelle, Lille","price":[9900],"images":["https://img.leboncoin.fr/api/v1/lbcpb1/images/abc.jpg"],"url":"/ad/voitures/123456.htm","location":{"city":"Lille","zipcode":"59000"},"attributes":[{"key":"make","value":"Renault"}]}
        ]}}}}"""
        val html = """<html><body><script id="__NEXT_DATA__" type="application/json">$next</script></body></html>"""
        val listings = LiveMarketplaceFetcher.parsePortalHtml(
            html = html,
            baseUrl = "https://www.leboncoin.fr/recherche?category=2",
            sourceName = "Leboncoin",
            domain = "leboncoin.fr",
            country = "FR"
        )
        assertEquals(1, listings.size)
        val listing = listings.first()
        assertEquals(9900.0, listing.askingPrice, 0.01)
        assertEquals("https://www.leboncoin.fr/ad/voitures/123456.htm", listing.listingUrl)
        assertEquals("Lille", listing.location)
        assertEquals("FR", listing.originCountry)
        assertEquals("https://img.leboncoin.fr/api/v1/lbcpb1/images/abc.jpg", listing.imageUrl)
    }

    @Test
    fun `wallapop api json is parsed with slug price location and image`() {
        val json = """{"search_objects":[
          {"id":"wp1","title":"Seat Leon 2.0 TDI FR","description":"Diesel 2019 120000 km particular","price":9500,"currency":"EUR","web_slug":"seat-leon-2-0-tdi-fr-abc123","images":[{"urls":{"medium":"https://cdn.wallapop.com/images/medium/seat.jpg"}}],"location":{"city":"Madrid","country_code":"ES"},"category_id":100}
        ]}"""
        val listings = LiveMarketplaceFetcher.parseWallapopApiJson(json)
        assertEquals(1, listings.size)
        val listing = listings.first()
        assertEquals("STRUCTURED_API", listing.extractionMethod)
        assertEquals("Wallapop", listing.sourcePlatform)
        assertEquals("https://es.wallapop.com/item/seat-leon-2-0-tdi-fr-abc123", listing.listingUrl)
        assertEquals(9500.0, listing.askingPrice, 0.01)
        assertEquals("Madrid", listing.location)
        assertEquals("https://cdn.wallapop.com/images/medium/seat.jpg", listing.imageUrl)
        assertEquals("ES", listing.originCountry)
    }

    @Test
    fun `coches com next data classified list is parsed`() {
        val next = """{"props":{"pageProps":{"popularClassified":{"classifiedList":[
          {"id":"bc7e","make":{"name":"BMW"},"model":{"name":"Serie 2"},"version":{"name":"220iA Gran Coupé"},"fuel":{"name":"Micro Híbrido Gasolina"},"mileage":{"amount":10377,"unit":"km"},"price":{"amount":35990,"currency":"EUR"},"currentProvince":{"name":"Madrid"},"image":"https://images.coches.com/1.jpg","registration":{"year":"2025"},"transmission":{"name":"Automática"},"engine":{"powerCv":150},"visibleId":"Ox7tGSvM2AT6","dealer":{"name":"Dealer ES"},"phone":"871240332"}
        ]}}}}"""
        val html = """<html><body><a href="/coches-segunda-mano/ocasion-bmw-serie-2-220ia-gran-coupe.htm?id=Ox7tGSvM2AT6">BMW</a><script id="__NEXT_DATA__" type="application/json">$next</script></body></html>"""
        val listings = LiveMarketplaceFetcher.parsePortalHtml(
            html = html,
            baseUrl = "https://www.coches.com/coches-segunda-mano/",
            sourceName = "Coches.com",
            domain = "coches.com",
            country = "ES"
        )
        assertEquals(1, listings.size)
        val listing = listings.first()
        assertEquals("BMW Serie 2 220iA Gran Coupé", listing.title)
        assertEquals(35_990.0, listing.askingPrice, 0.01)
        assertEquals(2025, listing.year)
        assertEquals(10_377, listing.mileageKm)
        assertEquals("Hybride", listing.fuel)
        assertEquals("Automatique", listing.gearbox)
        assertEquals("Madrid", listing.location)
        assertEquals("https://www.coches.com/coches-segunda-mano/ocasion-bmw-serie-2-220ia-gran-coupe.htm?id=Ox7tGSvM2AT6", listing.listingUrl)
        assertEquals("DEALER", listing.sellerType)
    }

    @Test
    fun `autosphere and luxauto cards skip rental price and icon links`() {
        val autosphere = """<html><body><article><a href="/_assets/icons/brands/autosphere/heart-empty.svg#heart-empty"><svg></svg></a><h2>Renault Clio</h2><h3>1.0 TCe 90ch Evolution</h3><div>À partir de 120 €/mois ou 14 199 €</div><div>2024 15 169 km Essence Manuelle</div><a href="/fiche/auto-occasion-renault-clio-1-0-tce-90ch-evolution-25-57400-buhl-lorraine-009884"></a></article></body></html>"""
        val a = LiveMarketplaceFetcher.parsePortalHtml(
            html = autosphere,
            baseUrl = "https://www.autosphere.fr/recherche",
            sourceName = "Autosphere",
            domain = "autosphere.fr",
            country = "FR"
        )
        assertEquals(1, a.size)
        assertEquals(14_199.0, a.first().askingPrice, 0.01)
        assertEquals("https://www.autosphere.fr/fiche/auto-occasion-renault-clio-1-0-tce-90ch-evolution-25-57400-buhl-lorraine-009884", a.first().listingUrl)
        assertEquals("Renault Clio", a.first().title)
        assertEquals(2024, a.first().year)
        assertEquals(15_169, a.first().mileageKm)

        val luxauto = """<html><body><div data-testid="SRPCard.SRPCardPrivilege"><a href="/fr/voiture/audi-a4-avant-2021-1234"><img alt="Audi A4 Avant (2021) - Photo 1"></a><h2><a href="/fr/voiture/audi-a4-avant-2021-1234">Audi A4 Avant</a></h2><span>2.0 TDI 163ch</span><div class="price"><a href="/fr/voiture/audi-a4-avant-2021-1234">28 500€</a></div></div><div data-testid="SRPCard.SRPCardPrivilege"><a href="/fr/voiture/bmw-320d-2020-5678">BMW 320d</a><h2>BMW 320d</h2><div>18 900€</div></div></body></html>"""
        val l = LiveMarketplaceFetcher.parsePortalHtml(
            html = luxauto,
            baseUrl = "https://www.luxauto.lu/fr/recherche",
            sourceName = "Luxauto.lu",
            domain = "luxauto.lu",
            country = "LU"
        )
        assertEquals(2, l.size)
        val audi = l.first { it.askingPrice == 28_500.0 }
        assertEquals("Audi A4 Avant", audi.title)
        assertEquals("https://www.luxauto.lu/fr/voiture/audi-a4-avant-2021-1234", audi.listingUrl)
        assertTrue(l.any { it.askingPrice == 18_900.0 })
    }

    @Test
    fun `scam guard flags deposit pressure low price and keeps clean listing low risk`() {
        fun peer(id: String, price: Double) = LiveWebListing(
            id = id,
            title = "Peugeot 208 1.2 PureTech 2021",
            brand = "Peugeot",
            model = "208",
            year = 2021,
            mileageKm = 60_000,
            askingPrice = price,
            sourcePlatform = "Leboncoin",
            originCountry = "FR",
            sourceDomain = "leboncoin.fr",
            listingUrl = "https://www.leboncoin.fr/ad/voitures/$id.htm",
            imageUrl = "https://img.example/$id.jpg",
            sellerPhone = "+33612345678"
        )
        val scam = peer("scam", 4_500.0).copy(
            summary = "Vendeur urgent, acompte western union avant livraison par transporteur, whatsapp uniquement"
        )
        val annotated = ListingScamGuard.annotateAll(
            listOf(peer("p1", 15_000.0), peer("p2", 16_000.0), peer("p3", 14_500.0), scam)
        )
        val assessedScam = annotated.first { it.id == "scam" }
        assertEquals("HIGH", assessedScam.scamRiskLevel)
        assertTrue(assessedScam.scamScore < 55)
        assertTrue(assessedScam.scamFlags.any { "Acompte" in it })
        assertTrue(assessedScam.scamFlags.any { "Prix anormalement bas" in it })
        assertTrue(assessedScam.scamFlags.any { "Livraison" in it })

        val clean = annotated.first { it.id == "p1" }
        assertEquals("LOW", clean.scamRiskLevel)
        assertEquals(100, clean.scamScore)
        assertTrue(clean.scamFlags.isEmpty())
    }

    @Test
    fun `telegram public channel preview parses vehicle posts and drops chatter`() {
        val html = """
            <html><body>
            <div class="tgme_widget_message_wrap js-widget_message_wrap"><div class="tgme_widget_message" data-post="voiture_france/128">
              <div class="tgme_widget_message_text js-message_text" dir="auto">Peugeot 208 1.6 hdi 75cv BVM5<br>Prix 800€<br>2020 98 000 km<br>Essence Manuelle</div>
              <a class="tgme_widget_message_photo_wrap" style="background-image:url('https://cdn4.telesco.pe/file/abc.jpg')"></a>
              <time datetime="2024-02-15T10:32:18+00:00">10:32</time>
            </div></div>
            <div class="tgme_widget_message_wrap js-widget_message_wrap"><div class="tgme_widget_message" data-post="voiture_france/132">
              <div class="tgme_widget_message_text js-message_text" dir="auto">Sur Bordeaux sud</div>
            </div></div>
            <div class="tgme_widget_message_wrap js-widget_message_wrap"><div class="tgme_widget_message" data-post="voiture_france/138">
              <div class="tgme_widget_message_text js-message_text" dir="auto">KADJAR 2021<br>Essence Boite auto<br>Prix: 1200€<br>Contact: @Lorenzo0247</div>
            </div></div>
            </body></html>
        """.trimIndent()
        val channel = LiveMarketplaceFetcher.TelegramPublicChannel("voiture_france", "Voiture France", "FR")
        val listings = LiveMarketplaceFetcher.parseTelegramChannelHtml(html, channel)
        assertEquals(2, listings.size)

        val p208 = listings.first { it.id == "tg_voiture_france_128" }
        assertEquals("Peugeot", p208.brand)
        assertEquals(800.0, p208.askingPrice, 0.01)
        assertEquals(2020, p208.year)
        assertEquals(98_000, p208.mileageKm)
        assertEquals("FR", p208.originCountry)
        assertEquals("https://t.me/voiture_france/128", p208.listingUrl)
        assertEquals("https://cdn4.telesco.pe/file/abc.jpg", p208.imageUrl)
        assertEquals("TELEGRAM", p208.sourceKind)
        assertEquals("Voiture France", p208.groupName)
        assertEquals("Telegram @voiture_france", p208.sourcePlatform)
        assertEquals("t.me", p208.sourceDomain)
        assertTrue(p208.publishedAtMs > 1_700_000_000_000L)
        assertEquals(com.sentinelledigital.autoflip.domain.marketplace.SourceKind.TELEGRAM, com.sentinelledigital.autoflip.domain.marketplace.SourceKind.fromListing(p208))
        assertEquals("voiture_france", com.sentinelledigital.autoflip.domain.marketplace.SourceKind.groupNameFromUrl("https://t.me/s/voiture_france/128"))

        val kadjar = listings.first { it.id == "tg_voiture_france_138" }
        assertEquals(1200.0, kadjar.askingPrice, 0.01)
        assertEquals(2021, kadjar.year)

        // Budget filter drops listings above the budget
        val under900 = LiveMarketplaceFetcher.parseTelegramChannelHtml(html, channel, budgetInt = 900)
        assertEquals(1, under900.size)
        assertEquals(800.0, under900.first().askingPrice, 0.01)
        assertTrue(listings.none { it.title.contains("Bordeaux") })
    }

    @Test
    fun `shared whatsapp ad under 1000 euros raises gem alert and scam score`() {
        val scamShare = SharedListingAnalyzer.assess(
            "Peugeot 208 essence 2019 120000 km. Prix: 950 €. Urgent aujourd'hui, acompte western union avant livraison par transporteur, whatsapp uniquement +33612345678"
        )
        assertTrue(scamShare.isSub1000Gem)
        assertEquals(950.0, scamShare.displayPrice, 0.01)
        assertTrue(scamShare.alertTitle.contains("pépite", ignoreCase = true))
        assertEquals("HIGH", scamShare.scam.riskLevel.name)
        assertTrue(scamShare.scam.score < 55)
        assertTrue(scamShare.scam.flags.any { "Acompte" in it })
        assertEquals("WHATSAPP", scamShare.listing.sourceKind)
        assertEquals("+33612345678", scamShare.listing.sellerPhone)

        val cleanShare = SharedListingAnalyzer.assess(
            "Renault Clio 2021 85000 km diesel. Prix 1 200 €. Contact 06 12 34 56 78"
        )
        assertFalse(cleanShare.isSub1000Gem)
        assertEquals(1200.0, cleanShare.listing.askingPrice, 0.01)
        assertEquals("LOW", cleanShare.scam.riskLevel.name)
        assertTrue(cleanShare.scam.flags.isEmpty())
        assertEquals("06 12 34 56 78", cleanShare.listing.sellerPhone)

        // "1500e" style price is read too
        val euroE = SharedListingAnalyzer.assess("Citroen C3 2018 90000 km Prix: 900e")
        assertTrue(euroE.isSub1000Gem)
        assertEquals(900.0, euroE.displayPrice, 0.01)
    }

    @Test
    fun `german phone with trunk zero after country code is normalized`() {
        assertEquals("+4915123456789", LiveMarketplaceFetcher.normalizeSellerPhone("+49 (0) 151 23456789"))
        assertEquals("+4915123456789", LiveMarketplaceFetcher.normalizeSellerPhone("+49 0151 23456789"))
        assertEquals("015123456789", LiveMarketplaceFetcher.normalizeSellerPhone("0151 23456789"))
        assertEquals("+4915123456789", LiveMarketplaceFetcher.normalizeSellerPhone("0049 151 23456789"))
        assertEquals("+33612345678", LiveMarketplaceFetcher.normalizeSellerPhone("+33 (0)6 12 34 56 78"))
        assertEquals("+4915123456789", LiveMarketplaceFetcher.normalizeSellerPhone("0049 (0) 151 23456789"))
        assertEquals("", LiveMarketplaceFetcher.normalizeSellerPhone("111111111"))
    }

    @Test
    fun `gem badge only applies under 1000 euros and skips high scam risk`() {
        val clean = LiveWebListing(
            id = "g1",
            title = "Peugeot 208 2019",
            brand = "Peugeot",
            model = "208",
            askingPrice = 950.0,
            sourceDomain = "leboncoin.fr",
            listingUrl = "https://www.leboncoin.fr/ad/voitures/g1.htm",
            imageUrl = "https://img.example/g1.jpg",
            sellerPhone = "+33612345678",
            scamRiskLevel = "LOW"
        )
        assertTrue(ListingScamGuard.isUnder1000Gem(clean))
        assertFalse(ListingScamGuard.isUnder1000Gem(clean.copy(askingPrice = 1000.0)))
        assertFalse(ListingScamGuard.isUnder1000Gem(clean.copy(askingPrice = 5000.0)))
        assertFalse(ListingScamGuard.isUnder1000Gem(clean.copy(scamRiskLevel = "HIGH")))
        assertFalse(ListingScamGuard.isUnder1000Gem(clean.copy(askingPrice = 0.0)))
        // A scam-looking cheap listing is scored HIGH by the guard and then loses the gem badge.
        val scam = clean.copy(summary = "acompte western union avant livraison par transporteur, urgent")
        val assessed = ListingScamGuard.annotateAll(listOf(scam)).first()
        assertEquals("HIGH", assessed.scamRiskLevel)
        assertFalse(ListingScamGuard.isUnder1000Gem(assessed))
    }

    @Test
    fun `ai configuration errors are reported as optional unavailable not as source failure`() {
        assertTrue(AutoFlipAiService.isAiConfigurationError(IllegalStateException("FirebaseApp is not initialized in this process")))
        assertTrue(AutoFlipAiService.isAiConfigurationError(IllegalStateException("App Check token failed: 403")))
        assertTrue(AutoFlipAiService.isAiConfigurationError(IllegalStateException("Request had invalid authentication credentials")))
        assertFalse(AutoFlipAiService.isAiConfigurationError(IllegalStateException("Quota IA Google Search atteint")))
        assertFalse(AutoFlipAiService.isAiConfigurationError(IllegalStateException("Délai dépassé")))
    }
}
