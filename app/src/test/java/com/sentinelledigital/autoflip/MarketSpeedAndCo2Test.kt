package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.ImportCostEstimator
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEngine
import com.sentinelledigital.autoflip.domain.engine.ListingHistoryEntry
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketSpeedAndCo2Test {
    private val day = 24L * 60 * 60 * 1000

    private fun entry(first: Long, last: Long, model: String = "volkswagen golf") =
        ListingHistoryEntry(firstSeenAtMs = first * day, lastSeenAtMs = last * day, modelKey = model)

    @Test
    fun `model speed is the median time online of gone adverts`() {
        val history = mapOf(
            "a" to entry(0, 6),
            "b" to entry(0, 10),
            "c" to entry(2, 30),
            "still" to entry(0, 40),      // latest sighting, still online
            "recent" to entry(39, 39),     // seen once, ignored
            "other" to entry(0, 5, "bmw x1")
        )
        val speeds = ListingHistoryEngine.modelSpeeds(history)
        val golf = speeds["volkswagen golf"]!!
        assertEquals(3, golf.removedCount)
        assertEquals(10, golf.medianDays)
        assertNull(speeds["bmw x1"])
    }

    @Test
    fun `not enough gone adverts gives no speed`() {
        val history = mapOf("a" to entry(0, 6), "b" to entry(0, 10), "c" to entry(0, 20))
        assertTrue(ListingHistoryEngine.modelSpeeds(history).isEmpty())
    }

    @Test
    fun `observe stores the model and fills the speed`() {
        val golf = LiveWebListing(id = "x", title = "Volkswagen Golf 1.5 TSI", brand = "Volkswagen", model = "Golf", askingPrice = 15000.0, listingUrl = "https://example.com/golf-x")
        val history = mapOf(
            "a" to entry(0, 6), "b" to entry(0, 8), "c" to entry(1, 13)
        )
        val (updated, enriched) = ListingHistoryEngine.observe(history, listOf(golf), 20 * day)
        assertEquals("volkswagen golf", updated.values.first { it.firstSeenAtMs == 20 * day }.modelKey)
        assertEquals(3, enriched.single().modelRemovedCount)
        assertEquals(8, enriched.single().modelDaysOnMarketMedian)
        val text = ListingHistoryEngine.marketSpeedText(enriched.single())
        assertNotNull(text)
        assertTrue(text!!.contains("se vend vite"))
        assertTrue(text.contains("disparue"))
    }

    @Test
    fun `co2 is read from advert text`() {
        assertEquals(128, ImportCostEstimator.extractCo2("Golf 1.5 TSI, CO2-Emissionen kombiniert: 128 g/km, Euro 6d"))
        assertEquals(119, ImportCostEstimator.extractCo2("Émissions CO₂ : 119 g/km"))
        assertEquals(142, ImportCostEstimator.extractCo2("Verbruik 6,1 l/100km, 142 g/km CO2"))
        assertEquals(99, ImportCostEstimator.extractCo2("CO2 uitstoot 99,5 g/km"))
        assertNull(ImportCostEstimator.extractCo2("Golf 1.5 TSI 150 ch 85 000 km"))
        assertNull(ImportCostEstimator.extractCo2("CO2 0 g/km"))
    }
}
