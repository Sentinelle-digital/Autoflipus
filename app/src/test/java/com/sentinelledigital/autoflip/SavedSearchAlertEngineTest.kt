package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.AlertFrequency
import com.sentinelledigital.autoflip.domain.engine.AlertType
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchAlertEngine
import com.sentinelledigital.autoflip.domain.engine.SearchAlertState
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedSearchAlertEngineTest {

    private val t0 = 1_700_000_000_000L

    private fun listing(
        id: String,
        url: String,
        price: Double,
        title: String = "Volkswagen Golf 7 1.6 TDI",
        brand: String = "Volkswagen",
        model: String = "Golf",
        year: Int = 2016,
        km: Int = 120_000,
        platform: String = "AutoScout24"
    ) = LiveWebListing(
        id = id,
        title = title,
        brand = brand,
        model = model,
        year = year,
        mileageKm = km,
        askingPrice = price,
        sourcePlatform = platform,
        listingUrl = url,
        originCountry = "BE"
    )

    private fun baseSearch(
        targetBudget: Double? = null,
        newListing: Boolean = true,
        priceDrop: Boolean = true,
        belowMarket: Boolean = true,
        budget: Boolean = false
    ) = SavedSearch(
        id = "s1",
        name = "Golf",
        query = "golf",
        frequency = AlertFrequency.HORAIRE,
        alertOnNewListing = newListing,
        alertOnPriceDrop = priceDrop,
        alertOnBelowMarket = belowMarket,
        alertOnBudget = budget,
        targetBudgetEur = targetBudget,
        priceDropMinPercent = 3.0,
        belowMarketMinPercent = 10.0
    )

    @Test
    fun firstRunCreatesBaselineWithoutFloodingAlerts() {
        val search = baseSearch(belowMarket = false)
        val first = listing("a", "https://www.autoscout24.be/fr/offres/a", 15_000.0)
        val second = listing("b", "https://www.autoscout24.be/fr/offres/b", 12_000.0)

        val eval = SavedSearchAlertEngine.evaluate(
            search = search,
            listings = listOf(first, second),
            previousState = SearchAlertState(search.id),
            nowMs = t0
        )

        assertTrue(eval.events.isEmpty())
        assertTrue(eval.updatedState.baselineDone)
        assertEquals(2, eval.updatedState.listings.size)
        assertEquals(t0, eval.updatedState.lastSuccessAtMs)
        assertTrue(eval.updatedState.lastStatusMessage.contains("base"))
    }

    @Test
    fun newListingAlertsOnceAndIsDeduplicated() {
        val search = baseSearch(belowMarket = false)
        val existing = listing("a", "https://www.autoscout24.be/fr/offres/a", 15_000.0)
        val baseline = SavedSearchAlertEngine.evaluate(
            search, listOf(existing), SearchAlertState(search.id), t0
        )

        val fresh = listing("b", "https://www.autoscout24.be/fr/offres/b", 13_000.0)
        val second = SavedSearchAlertEngine.evaluate(
            search, listOf(existing, fresh), baseline.updatedState, t0 + 3_600_000
        )
        assertEquals(1, second.events.size)
        assertEquals(listOf(AlertType.NEW_LISTING), second.events[0].types)
        assertEquals(1, second.newListingsCount)
        assertTrue(second.events[0].message.contains("Nouvelle annonce"))

        val third = SavedSearchAlertEngine.evaluate(
            search, listOf(existing, fresh), second.updatedState, t0 + 7_200_000
        )
        assertTrue(third.events.isEmpty())
    }

    @Test
    fun sameListingFromTwoSourcesWithTrackingParamsAlertsOnce() {
        val search = baseSearch(belowMarket = false)
        val baseline = SavedSearchAlertEngine.evaluate(
            search, emptyList(), SearchAlertState(search.id), t0
        )

        val urlA = "https://www.autoscout24.be/fr/offres/golf?utm_source=bing"
        val urlB = "https://www.autoscout24.be/fr/offres/golf?utm_source=facebook"
        val eval = SavedSearchAlertEngine.evaluate(
            search,
            listOf(
                listing("1", urlA, 13_000.0, platform = "AutoScout24"),
                listing("2", urlB, 13_000.0, platform = "Bing RSS")
            ),
            baseline.updatedState,
            t0 + 3_600_000
        )

        assertEquals(1, eval.events.size)
        assertEquals(1, eval.updatedState.listings.size)
    }

    @Test
    fun priceDropAboveThresholdAlertsWithOldAndNewPrice() {
        val search = baseSearch(newListing = false, belowMarket = false)
        val before = listing("a", "https://www.autoscout24.be/fr/offres/a", 15_000.0)
        val baseline = SavedSearchAlertEngine.evaluate(
            search, listOf(before), SearchAlertState(search.id), t0
        )

        val after = before.copy(askingPrice = 14_000.0)
        val drop = SavedSearchAlertEngine.evaluate(
            search, listOf(after), baseline.updatedState, t0 + 3_600_000
        )
        assertEquals(1, drop.events.size)
        assertEquals(listOf(AlertType.PRICE_DROP), drop.events[0].types)
        assertEquals(15_000.0, drop.events[0].oldPrice, 0.01)
        assertEquals(14_000.0, drop.events[0].newPrice, 0.01)
        assertNotNull(drop.events[0].priceDropPercent)
        assertTrue(drop.events[0].priceDropPercent!! > 6.6)
        assertTrue(drop.events[0].message.contains("Baisse de prix"))
        assertEquals(1, drop.priceDropsCount)
        assertEquals(14_000.0, drop.updatedState.listings.values.first().price, 0.01)
    }

    @Test
    fun samePriceDropIsNotRepeatedButAFurtherDropFiresAgain() {
        val search = baseSearch(newListing = false, belowMarket = false)
        val before = listing("a", "https://www.autoscout24.be/fr/offres/a", 15_000.0)
        val s1 = SavedSearchAlertEngine.evaluate(search, listOf(before), SearchAlertState(search.id), t0).updatedState
        val drop1 = SavedSearchAlertEngine.evaluate(
            search, listOf(before.copy(askingPrice = 14_000.0)), s1, t0 + 3_600_000
        )
        assertEquals(1, drop1.events.size)

        val repeat = SavedSearchAlertEngine.evaluate(
            search, listOf(before.copy(askingPrice = 14_000.0)), drop1.updatedState, t0 + 7_200_000
        )
        assertTrue(repeat.events.isEmpty())

        val drop2 = SavedSearchAlertEngine.evaluate(
            search, listOf(before.copy(askingPrice = 13_000.0)), repeat.updatedState, t0 + 10_800_000
        )
        assertEquals(1, drop2.events.size)
        assertEquals(14_000.0, drop2.events[0].oldPrice, 0.01)
        assertEquals(13_000.0, drop2.events[0].newPrice, 0.01)
    }

    @Test
    fun smallPriceDropBelowThresholdDoesNotAlert() {
        val search = baseSearch(newListing = false, belowMarket = false)
        val before = listing("a", "https://www.autoscout24.be/fr/offres/a", 15_000.0)
        val baseline = SavedSearchAlertEngine.evaluate(
            search, listOf(before), SearchAlertState(search.id), t0
        )
        val tiny = SavedSearchAlertEngine.evaluate(
            search,
            listOf(before.copy(askingPrice = 14_800.0)),
            baseline.updatedState,
            t0 + 3_600_000
        )
        assertTrue(tiny.events.isEmpty())
        assertEquals(14_800.0, tiny.updatedState.listings.values.first().price, 0.01)

        // Next drop is measured from the last known price (14 800).
        val next = SavedSearchAlertEngine.evaluate(
            search,
            listOf(before.copy(askingPrice = 14_000.0)),
            tiny.updatedState,
            t0 + 7_200_000
        )
        assertEquals(1, next.events.size)
        assertEquals(14_800.0, next.events[0].oldPrice, 0.01)
    }

    @Test
    fun budgetAlertFiresForNewListingInTargetBudgetOnly() {
        val search = baseSearch(newListing = false, priceDrop = false, belowMarket = false, budget = true, targetBudget = 12_000.0)
        val baseline = SavedSearchAlertEngine.evaluate(
            search, emptyList(), SearchAlertState(search.id), t0
        )
        val cheap = listing("a", "https://www.autoscout24.be/fr/offres/a", 11_500.0)
        val expensive = listing("b", "https://www.autoscout24.be/fr/offres/b", 12_500.0)
        val eval = SavedSearchAlertEngine.evaluate(
            search, listOf(cheap, expensive), baseline.updatedState, t0 + 3_600_000
        )
        assertEquals(1, eval.events.size)
        assertEquals(listOf(AlertType.BUDGET_MATCH), eval.events[0].types)
        assertEquals(cheap.listingUrl, eval.events[0].listingUrl)
        assertTrue(eval.events[0].message.contains("budget cible"))

        val repeat = SavedSearchAlertEngine.evaluate(
            search, listOf(cheap, expensive), eval.updatedState, t0 + 7_200_000
        )
        assertTrue(repeat.events.isEmpty())
    }

    @Test
    fun budgetAlertFiresWhenPriceDropEntersBudget() {
        val search = baseSearch(newListing = false, belowMarket = false, budget = true, targetBudget = 12_000.0)
        val before = listing("a", "https://www.autoscout24.be/fr/offres/a", 13_000.0)
        val baseline = SavedSearchAlertEngine.evaluate(
            search, listOf(before), SearchAlertState(search.id), t0
        )
        val eval = SavedSearchAlertEngine.evaluate(
            search, listOf(before.copy(askingPrice = 11_800.0)), baseline.updatedState, t0 + 3_600_000
        )
        assertEquals(1, eval.events.size)
        assertTrue(AlertType.PRICE_DROP in eval.events[0].types)
        assertTrue(AlertType.BUDGET_MATCH in eval.events[0].types)
    }

    @Test
    fun belowMarketAlertUsesRealPeerComparablesFromTheSameScan() {
        val search = baseSearch(newListing = false, priceDrop = false, belowMarket = true)
        val peers = listOf(
            listing("p1", "https://www.autoscout24.be/fr/offres/p1", 15_800.0, km = 118_000),
            listing("p2", "https://www.autoscout24.be/fr/offres/p2", 16_000.0, km = 121_000),
            listing("p3", "https://www.autoscout24.be/fr/offres/p3", 16_200.0, km = 124_000),
            listing("p4", "https://www.autoscout24.be/fr/offres/p4", 16_400.0, km = 119_000)
        )
        val baseline = SavedSearchAlertEngine.evaluate(
            search, peers, SearchAlertState(search.id), t0
        )
        assertTrue(baseline.events.isEmpty())

        val goodDeal = listing("target", "https://www.autoscout24.be/fr/offres/target", 12_000.0, km = 120_000)
        val eval = SavedSearchAlertEngine.evaluate(
            search, peers + goodDeal, baseline.updatedState, t0 + 3_600_000
        )
        assertEquals(1, eval.events.size)
        assertEquals(listOf(AlertType.BELOW_MARKET), eval.events[0].types)
        assertEquals(16_100.0, eval.events[0].estimatedMarketPrice ?: 0.0, 0.01)
        assertTrue((eval.events[0].differenceVsMarketPercent ?: 0.0) > 25.0)
        assertTrue(eval.events[0].message.contains("médiane de 4 annonce"))
    }

    @Test
    fun belowMarketAlertIsSkippedWithoutThreeComparablesOrWhenPriceIsAboveMarket() {
        val search = baseSearch(newListing = false, priceDrop = false, belowMarket = true)
        val twoPeers = listOf(
            listing("p1", "https://www.autoscout24.be/fr/offres/p1", 15_800.0),
            listing("p2", "https://www.autoscout24.be/fr/offres/p2", 16_000.0)
        )
        val baseline = SavedSearchAlertEngine.evaluate(
            search, twoPeers, SearchAlertState(search.id), t0
        )
        val cheap = listing("target", "https://www.autoscout24.be/fr/offres/target", 12_000.0)
        val noPeersEval = SavedSearchAlertEngine.evaluate(
            search, twoPeers + cheap, baseline.updatedState, t0 + 3_600_000
        )
        assertTrue(noPeersEval.events.isEmpty())

        // With enough peers, an asking price above the median must not trigger the alert.
        val peers = twoPeers + listOf(
            listing("p3", "https://www.autoscout24.be/fr/offres/p3", 16_200.0),
            listing("p4", "https://www.autoscout24.be/fr/offres/p4", 16_400.0)
        )
        val baseline2 = SavedSearchAlertEngine.evaluate(
            search, peers, SearchAlertState(search.id), t0
        )
        val expensive = listing("target2", "https://www.autoscout24.be/fr/offres/target2", 17_500.0)
        val expensiveEval = SavedSearchAlertEngine.evaluate(
            search, peers + expensive, baseline2.updatedState, t0 + 3_600_000
        )
        assertTrue(expensiveEval.events.isEmpty())
    }

    @Test
    fun frequencyControlsWhenSearchIsDue() {
        val hourly = baseSearch(belowMarket = false)
        val fresh = SearchAlertState("s1")
        assertTrue(SavedSearchAlertEngine.isDue(hourly, fresh, t0))

        val latest = SearchAlertState("s1", baselineDone = true, lastSuccessAtMs = t0)
        assertFalse(SavedSearchAlertEngine.isDue(hourly, latest, t0 + 59 * 60_000L))
        assertTrue(SavedSearchAlertEngine.isDue(hourly, latest, t0 + 61 * 60_000L))

        assertFalse(SavedSearchAlertEngine.isDue(hourly.copy(frequency = AlertFrequency.DESACTIVEE), fresh, t0))
        assertFalse(SavedSearchAlertEngine.isDue(hourly.copy(enabled = false), fresh, t0))

        val daily = hourly.copy(frequency = AlertFrequency.QUOTIDIEN)
        assertFalse(SavedSearchAlertEngine.isDue(daily, latest, t0 + 23 * 3_600_000L))
        assertTrue(SavedSearchAlertEngine.isDue(daily, latest, t0 + 25 * 3_600_000L))
    }

    @Test
    fun editingSearchKeepsStoredFiltersInsteadOfScreenFields() {
        val existing = SavedSearch(
            id = "s1",
            name = "Golf BE",
            query = "golf",
            countryFilter = "BE",
            maxBudget = "12000",
            includeCommercial = false,
            frequency = AlertFrequency.HORAIRE,
            createdAtMs = 10L
        )
        // The screen now shows another search (BMW in France, 30 000 EUR, commercial included).
        val filters = SavedSearchAlertEngine.filtersForSave(
            existing = existing,
            screenQuery = "bmw",
            screenCountryFilter = "FR",
            screenMaxBudget = "30000",
            screenIncludeCommercial = true
        )
        assertEquals("golf", filters.query)
        assertEquals("BE", filters.countryFilter)
        assertEquals("12000", filters.maxBudget)
        assertFalse(filters.includeCommercial)

        val edited = existing.copy(
            name = "Golf BE renforcée",
            frequency = AlertFrequency.RAPIDE,
            query = filters.query,
            countryFilter = filters.countryFilter,
            maxBudget = filters.maxBudget,
            includeCommercial = filters.includeCommercial
        ).normalized()
        assertEquals("Golf BE renforcée", edited.name)
        assertEquals(AlertFrequency.RAPIDE, edited.frequency)
        assertEquals("golf", edited.query)
        assertEquals("BE", edited.countryFilter)
        assertEquals("12000", edited.maxBudget)
        assertFalse(edited.includeCommercial)

        // A new search takes the filters currently shown on the screen.
        val fresh = SavedSearchAlertEngine.filtersForSave(
            existing = null,
            screenQuery = " bmw ",
            screenCountryFilter = "FR",
            screenMaxBudget = "30 000",
            screenIncludeCommercial = false
        )
        assertEquals("bmw", fresh.query)
        assertEquals("FR", fresh.countryFilter)
        assertEquals("30000", fresh.maxBudget)
        assertFalse(fresh.includeCommercial)
    }

    @Test
    fun failingSearchesDoNotBlockOtherDueSearchesInWorkerSelection() {
        val failedSearches = listOf("a", "b", "c").mapIndexed { index, id ->
            SavedSearch(id = id, name = "Recherche $id", query = "q$id", frequency = AlertFrequency.HORAIRE, createdAtMs = index.toLong())
        }
        val neverRun = SavedSearch(id = "d", name = "Recherche D", query = "qd", frequency = AlertFrequency.HORAIRE, createdAtMs = 99L)
        val attempt1 = t0
        val states = mapOf(
            "a" to SearchAlertState("a", lastRunAtMs = attempt1, lastError = "Timeout réseau"),
            "b" to SearchAlertState("b", lastRunAtMs = attempt1, lastError = "HTTP 503"),
            "c" to SearchAlertState("c", lastRunAtMs = attempt1, lastError = "Erreur source"),
            "d" to SearchAlertState("d")
        )

        // Before the fix, the 3 failing searches filled the 3 worker slots and D never ran.
        val selected = SavedSearchAlertEngine.selectDueSearches(
            searches = failedSearches + neverRun,
            states = states,
            nowMs = attempt1 + 15 * 60_000L,
            maxCount = 3
        )
        assertEquals(3, selected.size)
        assertTrue(selected.any { it.id == "d" })

        // A failure records the attempt and the error, but never the last success date.
        val previous = SearchAlertState("a", baselineDone = true, lastSuccessAtMs = t0, lastRunAtMs = t0)
        val failedState = SavedSearchAlertEngine.recordFailure(previous, attempt1, "Timeout réseau")
        assertEquals(t0, failedState.lastSuccessAtMs)
        assertEquals(attempt1, failedState.lastRunAtMs)
        assertEquals("Timeout réseau", failedState.lastError)
        assertFalse(SavedSearchAlertEngine.isDue(failedSearches.first(), failedState, attempt1 + 15 * 60_000L))
        assertTrue(SavedSearchAlertEngine.isDue(failedSearches.first(), failedState, attempt1 + 61 * 60_000L))

        // Once D succeeded, the failed searches get their turn again on the next pass.
        val statesAfterD = states + ("d" to SearchAlertState("d", baselineDone = true, lastSuccessAtMs = attempt1 + 15 * 60_000L, lastRunAtMs = attempt1 + 15 * 60_000L))
        val nextPass = SavedSearchAlertEngine.selectDueSearches(
            searches = failedSearches + neverRun,
            states = statesAfterD,
            nowMs = attempt1 + 30 * 60_000L,
            maxCount = 3
        )
        assertEquals(setOf("a", "b", "c"), nextPass.map { it.id }.toSet())
    }

    @Test
    fun fourAlertTypesAreOffered() {
        assertEquals(4, AlertType.entries.size)
        assertTrue(AlertFrequency.entries.any { it == AlertFrequency.RAPIDE && it.intervalMinutes == 15 })
        assertTrue(AlertFrequency.entries.any { it == AlertFrequency.DESACTIVEE && !it.isActiveFrequency() })
    }

    private fun AlertFrequency.isActiveFrequency(): Boolean = intervalMinutes > 0
}
