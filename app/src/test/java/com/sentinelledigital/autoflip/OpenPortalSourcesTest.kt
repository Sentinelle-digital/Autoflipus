package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.groups.CommunityGroup
import com.sentinelledigital.autoflip.data.groups.CommunityNetwork
import com.sentinelledigital.autoflip.data.groups.SuggestedGroups
import com.sentinelledigital.autoflip.data.groups.publicTelegramHandle
import com.sentinelledigital.autoflip.data.groups.telegramSourcesOf
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceSourcePlanner
import com.sentinelledigital.autoflip.data.marketplace.OpenPortalSources
import com.sentinelledigital.autoflip.domain.engine.ListingAuditPlan
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenPortalSourcesTest {

    private fun portal(id: String) = OpenPortalSources.portals.first { it.id == id }
    private fun fixture(name: String) = javaClass.getResource("/portals/$name")!!.readText()
    private fun urls(query: String, country: String, moto: Boolean = false, thorough: Boolean = true) =
        OpenPortalSources.plan(query, setOf(country), moto, thorough).map { it.url }

    @Test
    fun `a brand and model search opens the model pages`() {
        val be = urls("volkswagen golf", "BE")
        assertTrue("https://beautos.be/fr/voitures/volkswagen/golf" in be)
        assertTrue("https://www.dex.be/fr/voitures/merk/VOLKSWAGEN" in be)
        assertTrue("https://www.viabovag.nl/auto/merk-volkswagen/model-golf" in urls("golf 7 tdi", "NL"))
        assertTrue("https://www.capcar.fr/voiture-occasion/modele/volkswagen-golf" in urls("golf", "FR"))
        assertTrue("https://www.autohero.com/de/auto/volkswagen-golf/" in urls("golf", "DE"))
        assertTrue("https://www.ocasionplus.com/coches-segunda-mano/volkswagen/golf" in urls("golf", "ES"))
        assertTrue("https://www.annonces-automobile.com/l-bm/volkswagen/golf" in urls("golf", "FR"))
        assertTrue("https://www.annonces-automobile.com/l-b/volkswagen" in urls("volkswagen", "FR"))
        assertTrue(urls("", "FR").none { "annonces-automobile" in it })
    }

    @Test
    fun `browsing, motos and the background watch keep to the pages they need`() {
        assertTrue("https://beautos.be/fr/voitures" in urls("", "BE"))
        assertEquals(listOf("https://www.viabovag.nl/motoren/occasion"), urls("tmax", "NL", moto = true))
        val watch = OpenPortalSources.plan("volkswagen golf", setOf("BE"), isMoto = false, thorough = false)
        assertEquals(watch.size, watch.map { it.portal.id }.distinct().size)
    }

    @Test
    fun `sites that write brands their own way get their own address`() {
        assertTrue("https://www.autogids.be/model--volkswagen--golf/auto-kopen/tweedehands.html" in urls("golf", "BE"))
        assertTrue("https://gebrauchtwagen.autobild.de/a-z/vw/vw-golf/" in urls("golf", "DE"))
        assertTrue("https://www.dasweltauto.at/s/vw/vw-golf" in urls("golf", "AT"))
        assertTrue("https://www.automobile.it/vw-golf" in urls("golf", "IT"))
        assertTrue("https://www.standvirtual.com/carros/vw/golf" in urls("golf", "PT"))
        assertTrue("https://www.quattroruote.it/auto-usate/annunci/marca-volkswagen/modello-golf" in urls("golf", "IT"))
    }

    @Test
    fun `an ad without its model gets the one of the page`() {
        val html = """<main><div><a href="/detail-id--11737441--volkswagen-1-5-tsi-act-life/tweedehands.html"><h3>Volkswagen 1.5 TSI ACT Life</h3></a>
            <span>17.299 €</span><span>09/2022</span><span>114.173 km</span></div></main>"""
        val page = OpenPortalSources.plan("volkswagen golf", setOf("BE"), isMoto = false, thorough = true).first { it.portal.id == "autogids_be" }
        assertEquals("Golf", page.model)
        val ad = OpenPortalSources.parse(html, page.url, page.portal).map { OpenPortalSources.withModel(it, page.model) }.single()
        assertEquals("Volkswagen Golf 1.5 TSI ACT Life", ad.title)
        assertEquals("Golf", ad.model)
        assertEquals(2022, ad.year)
        assertEquals(17_299.0, ad.askingPrice, 0.01)
    }

    @Test
    fun `suggested groups disappear once followed`() {
        val first = SuggestedGroups.all.first()
        assertEquals(SuggestedGroups.all, SuggestedGroups.notYetIn(emptyList()))
        assertTrue(SuggestedGroups.notYetIn(listOf(first.copy(id = "mine", url = first.url.trimEnd('/')))).none { it.id == first.id })
    }

    @Test
    fun `closed query parameters are never requested`() {
        val closed = Regex("""[?&](?:sort|price|year|mileage|marca|modelo|km_)""")
        listOf("", "golf", "volkswagen", "bmw serie 3 2018 max 15000 €").forEach { query ->
            val all = OpenPortalSources.plan(query, setOf("BE", "NL", "LU", "FR", "DE", "ES", "IT", "AT", "PT"), isMoto = false, thorough = true)
            assertTrue(all.none { closed.containsMatchIn(it.url) })
            // dex.be and autotrack.nl close every query string.
            assertTrue(all.filter { it.portal.domain in setOf("dex.be", "autotrack.nl") }.none { '?' in it.url })
        }
    }

    @Test
    fun `viabovag page saved from the real site`() {
        val ads = OpenPortalSources.parse(fixture("viabovag.html"), "https://www.viabovag.nl/auto/occasion", portal("viabovag_nl"))
        assertTrue(ads.isNotEmpty())
        val polo = ads.first()
        assertTrue(polo.title.startsWith("Volkswagen Polo"))
        assertEquals("Volkswagen", polo.brand)
        assertEquals(73_126, polo.mileageKm)
        assertTrue(polo.listingUrl.startsWith("https://www.viabovag.nl/auto/aanbod/volkswagen-polo"))
        assertTrue(ads.all { it.askingPrice >= 1_000.0 && it.year in 1990..2027 && it.imageUrl.startsWith("https://") })
    }

    @Test
    fun `autotrack structured list`() {
        val ads = OpenPortalSources.parse(fixture("autotrack.html"), "https://www.autotrack.nl/aanbod", portal("autotrack_nl"))
        assertEquals(2, ads.size)
        assertEquals("Mitsubishi Outlander Hybride benzine", ads[0].title)
        assertEquals(18_999.0, ads[0].askingPrice, 0.01)
        assertEquals(122_901, ads[0].mileageKm)
        assertEquals(2020, ads[0].year)
    }

    @Test
    fun `vroom prices printed before the link stay with their own car`() {
        val ads = OpenPortalSources.parse(fixture("vroom.html"), "https://www.vroom.be/fr/offres/voitures-occasion", portal("vroom_be"))
        assertEquals(listOf("Audi Q2", "Peugeot 5008"), ads.map { it.title })
        assertEquals(listOf(19_950.0, 32_995.0), ads.map { it.askingPrice })
        assertEquals(listOf(33_949, 2_500), ads.map { it.mileageKm })
        assertEquals(listOf(2020, 2025), ads.map { it.year })
    }

    @Test
    fun `cards without article tags are split by their ad link`() {
        val html = """
            <main><div class="grid">
              <div class="c"><div><span>13.490 €</span><span>199 €/mes</span></div>
                <a href="/es/peugeot-2008/id/74e22c84-63ab-409f-8b03-67fba617082c/"><img src="https://img.example/a.jpg" alt=""><h3>Peugeot 2008</h3></a>
                <ul><li>2021</li><li>71.274 km</li><li>Gasolina</li><li>Manual</li></ul></div>
              <div class="c"><div><span>29.363 €</span><span>450 €/mes</span></div>
                <a href="/es/tesla-model-3/id/84e22c84-63ab-409f-8b03-67fba617082c/"><h3>Model 3</h3></a>
                <ul><li>2022</li><li>40.000 km</li></ul></div>
              <div class="c"><b>Vendido</b><span>9.000 €</span>
                <a href="/es/seat-ibiza/id/94e22c84-63ab-409f-8b03-67fba617082c/"><h3>Seat Ibiza</h3></a></div>
            </div></main>
        """.trimIndent()
        val ads = OpenPortalSources.parse(html, "https://www.autohero.com/es/search/", portal("autohero_es"))
        assertEquals(listOf("Peugeot 2008", "Tesla Model 3"), ads.map { it.title })
        assertEquals(listOf(13_490.0, 29_363.0), ads.map { it.askingPrice })
        assertEquals(listOf(2021, 2022), ads.map { it.year })
        assertEquals(listOf(71_274, 40_000), ads.map { it.mileageKm })
        assertEquals("ES", ads[0].originCountry)
    }

    @Test
    fun `only the cash price is kept`() {
        assertEquals(10_790.0, OpenPortalSources.priceOf("Al contado 10.790 € Financiado 9.790 € 145 €/mes")!!, 0.01)
        assertEquals(19_950.0, OpenPortalSources.priceOf("19 950 €, était 21 500 €")!!, 0.01)
        assertEquals(20_350.0, OpenPortalSources.priceOf("€22.750 €20.350 vanaf €450 per maand")!!, 0.01)
        assertEquals(18_950.0, OpenPortalSources.priceOf("73.126 km € 18.950,-")!!, 0.01)
        assertNull(OpenPortalSources.priceOf("Prix sur demande, 450 € / mois"))
    }

    @Test
    fun `public telegram links become search sources`() {
        assertEquals("carsbelgium", publicTelegramHandle("https://t.me/carsbelgium"))
        assertEquals("carsbelgium", publicTelegramHandle("t.me/s/carsbelgium?before=12"))
        assertEquals("carsbelgium", publicTelegramHandle("@carsbelgium"))
        listOf("https://t.me/+00m_4Vv", "https://t.me/joinchat/AAAA", "https://t.me/c/123/4", "https://facebook.com/groups/x")
            .forEach { assertNull(it, publicTelegramHandle(it)) }

        fun group(url: String, network: CommunityNetwork, enabled: Boolean = true) =
            CommunityGroup(id = url, name = "Autos", network = network, url = url, country = "FR", enabled = enabled)
        val sources = telegramSourcesOf(
            listOf(
                group("https://t.me/autos_fr", CommunityNetwork.TELEGRAM_GROUP),
                group("https://t.me/Autos_FR", CommunityNetwork.TELEGRAM_GROUP),
                group("https://t.me/off_channel", CommunityNetwork.TELEGRAM_GROUP, enabled = false),
                group("https://www.facebook.com/groups/1", CommunityNetwork.FACEBOOK_GROUP)
            )
        )
        assertEquals(listOf("autos_fr"), sources.map { it.handle })
        assertEquals("FR", sources.single().country)
    }

    @Test
    fun `telegram ads are never sent to the AI audit`() {
        val telegram = LiveWebListing(id = "tg", title = "Golf", brand = "Volkswagen", model = "Golf", sourceKind = "TELEGRAM", listingUrl = "https://t.me/a/1")
        val portal = LiveWebListing(id = "p", title = "Golf", brand = "Volkswagen", model = "Golf", listingUrl = "https://beautos.be/fr/offre/golf-1")
        assertEquals(listOf("p"), ListingAuditPlan.pick(listOf(telegram, portal), listOf(telegram)).map { it.id })
    }

    @Test
    fun `the first page of every source is read before any second page`() {
        assertEquals(
            listOf(0, 3, 5, 1, 4, 2),
            LiveMarketplaceSourcePlanner.firstPagesFirst(listOf("a", "a", "a", "b", "b", "c"))
        )
    }
}
