package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchAlertEngine
import com.sentinelledigital.autoflip.domain.engine.SearchAlertState
import com.sentinelledigital.autoflip.domain.engine.VehicleFilters
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleFiltersTest {
    private fun golf(id: String, year: Int, km: Int, fuel: String) = LiveWebListing(
        id = id, title = "Volkswagen Golf", brand = "Volkswagen", model = "Golf", year = year, mileageKm = km,
        fuel = fuel, askingPrice = 9_000.0, listingUrl = "https://example.com/g/$id"
    )

    @Test
    fun `values the server would refuse are dropped`() {
        assertTrue(VehicleFilters("", "20", "", "0", "Tous", "Toutes").normalized().isEmpty)
        assertEquals("", VehicleFilters(minBudget = "9000").normalized("5000").minBudget)
        val swapped = VehicleFilters(minYear = "2020", maxYear = "2015").normalized()
        assertEquals("2015" to "2020", swapped.minYear to swapped.maxYear)
    }

    @Test
    fun `the phone only alerts on the adverts asked for`() {
        val search = SavedSearch(
            id = "s", name = "Golf", query = "golf",
            vehicleFilters = VehicleFilters(minYear = "2018", maxMileageKm = "100000", fuel = "Diesel")
        )
        val evaluation = SavedSearchAlertEngine.evaluate(
            search = search,
            listings = listOf(
                golf("ok", 2019, 80_000, "Diesel"),
                golf("old", 2015, 80_000, "Diesel"),
                golf("worn", 2019, 180_000, "Diesel"),
                golf("petrol", 2019, 80_000, "Essence")
            ),
            previousState = SearchAlertState("s", baselineDone = true),
            nowMs = 1_800_000_000_000L
        )
        assertEquals(listOf("https://example.com/g/ok"), evaluation.events.map { it.listingUrl })
    }

    @Test
    fun `searches saved by an older version still open`() {
        val old = Json.decodeFromString<SavedSearch>("""{"id":"s","name":"Golf","query":"golf"}""")
        assertTrue(old.vehicleFilters.isEmpty)
    }
}
