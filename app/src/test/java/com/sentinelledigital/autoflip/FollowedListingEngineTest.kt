package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.FollowedEventType
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEngine
import com.sentinelledigital.autoflip.domain.engine.FollowedListingState
import com.sentinelledigital.autoflip.domain.engine.ListingPageCheck
import com.sentinelledigital.autoflip.domain.engine.ListingPageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowedListingEngineTest {
    private val url = "https://www.autoscout24.de/angebote/abc"

    @Test
    fun `404 and 410 mean the advert is removed`() {
        assertEquals(ListingPageState.REMOVED, FollowedListingEngine.analyze(404, null).state)
        assertEquals(ListingPageState.REMOVED, FollowedListingEngine.analyze(410, "<html></html>").state)
    }

    @Test
    fun `blocked or failed requests are unknown`() {
        assertEquals(ListingPageState.UNKNOWN, FollowedListingEngine.analyze(403, "<html>Access denied</html>").state)
        assertEquals(ListingPageState.UNKNOWN, FollowedListingEngine.analyze(0, null).state)
        assertEquals(ListingPageState.UNKNOWN, FollowedListingEngine.analyze(200, "<html><body>Hello</body></html>").state)
    }

    @Test
    fun `removal marker counts only without a price`() {
        val removed = FollowedListingEngine.analyze(200, "<html><h1>Dieses Inserat ist nicht mehr verfügbar</h1></html>")
        assertEquals(ListingPageState.REMOVED, removed.state)

        val withPrice = FollowedListingEngine.analyze(
            200,
            """<html><meta property="product:price:amount" content="18990"><p>Ähnliche Anzeige nicht mehr verfügbar</p></html>"""
        )
        assertEquals(ListingPageState.ONLINE, withPrice.state)
        assertEquals(18990.0, withPrice.price!!, 0.01)
    }

    @Test
    fun `price is read from ld json first`() {
        val html = """
            <script type="application/ld+json">{"@type":"Car","offers":{"@type":"Offer","price":"24500","priceCurrency":"EUR"}}</script>
            <meta property="og:price:amount" content="99999">
        """.trimIndent()
        val check = FollowedListingEngine.analyze(200, html)
        assertEquals(ListingPageState.ONLINE, check.state)
        assertEquals(24500.0, check.price!!, 0.01)
    }

    @Test
    fun `parsePrice handles european formats`() {
        assertEquals(12500.0, FollowedListingEngine.parsePrice("12.500")!!, 0.01)
        assertEquals(12500.0, FollowedListingEngine.parsePrice("12 500 €")!!, 0.01)
        assertEquals(12500.0, FollowedListingEngine.parsePrice("12500.00")!!, 0.01)
        assertEquals(12500.0, FollowedListingEngine.parsePrice("12,500")!!, 0.01)
        assertEquals(12500.0, FollowedListingEngine.parsePrice("12\u202F500")!!, 0.01)
        assertNull(FollowedListingEngine.parsePrice("0"))
        assertNull(FollowedListingEngine.parsePrice("12.50"))
        assertNull(FollowedListingEngine.parsePrice(""))
    }

    @Test
    fun `first check without change gives no event and stores the price`() {
        val (state, event) = FollowedListingEngine.evaluate("v1", "Audi", url, 20000.0, null, ListingPageCheck(ListingPageState.ONLINE, 20000.0), 1000L)
        assertNull(event)
        assertEquals(20000.0, state.lastPrice, 0.01)
        assertEquals(1000L, state.lastCheckedAtMs)
    }

    @Test
    fun `price drop and price up are detected`() {
        val previous = FollowedListingState(url, lastCheckedAtMs = 0L, lastPrice = 20000.0)
        val (dropState, drop) = FollowedListingEngine.evaluate("v1", "Audi", url, 20000.0, previous, ListingPageCheck(ListingPageState.ONLINE, 18500.0), 10L)
        assertEquals(FollowedEventType.PRICE_DROP, drop!!.type)
        assertEquals(20000.0, drop.oldPrice, 0.01)
        assertEquals(18500.0, drop.newPrice, 0.01)
        assertEquals(18500.0, dropState.lastPrice, 0.01)
        assertTrue(drop.message("23/12").contains("1 500"))

        val (_, up) = FollowedListingEngine.evaluate("v1", "Audi", url, 18500.0, dropState, ListingPageCheck(ListingPageState.ONLINE, 19500.0), 20L)
        assertEquals(FollowedEventType.PRICE_UP, up!!.type)
    }

    @Test
    fun `removed is reported once then back online`() {
        val previous = FollowedListingState(url, lastPrice = 20000.0)
        val (removedState, removed) = FollowedListingEngine.evaluate("v1", "Audi", url, 20000.0, previous, ListingPageCheck(ListingPageState.REMOVED), 100L)
        assertEquals(FollowedEventType.REMOVED, removed!!.type)
        assertEquals(100L, removedState.removedAtMs)

        val (stillRemoved, again) = FollowedListingEngine.evaluate("v1", "Audi", url, 20000.0, removedState, ListingPageCheck(ListingPageState.REMOVED), 200L)
        assertNull(again)
        assertEquals(100L, stillRemoved.removedAtMs)

        val (backState, back) = FollowedListingEngine.evaluate("v1", "Audi", url, 20000.0, stillRemoved, ListingPageCheck(ListingPageState.ONLINE, 19000.0), 300L)
        assertEquals(FollowedEventType.BACK_ONLINE, back!!.type)
        assertEquals(0L, backState.removedAtMs)
    }

    @Test
    fun `unknown check counts a failure and keeps the price`() {
        val previous = FollowedListingState(url, lastPrice = 20000.0, failedChecks = 1)
        val (state, event) = FollowedListingEngine.evaluate("v1", "Audi", url, 20000.0, previous, ListingPageCheck(ListingPageState.UNKNOWN), 50L)
        assertNull(event)
        assertEquals(2, state.failedChecks)
        assertEquals(20000.0, state.lastPrice, 0.01)
    }

    @Test
    fun `isDue respects the interval`() {
        assertTrue(FollowedListingEngine.isDue(null, 0L))
        val state = FollowedListingState(url, lastCheckedAtMs = 1_000L)
        assertFalse(FollowedListingEngine.isDue(state, 1_000L + FollowedListingEngine.CHECK_INTERVAL_MS - 1))
        assertTrue(FollowedListingEngine.isDue(state, 1_000L + FollowedListingEngine.CHECK_INTERVAL_MS))
    }
}
