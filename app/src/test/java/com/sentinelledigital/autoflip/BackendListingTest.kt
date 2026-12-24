package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.data.marketplace.FirestoreListingReader
import com.sentinelledigital.autoflip.domain.engine.BackendListingMerger
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.VehicleFilters
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendListingTest {

    @Test
    fun `firestore listing fields map to LiveWebListing`() {
        val fields = mapOf<String, Any?>(
            "id" to "2dehands:m2478674161",
            "source" to "2dehands",
            "sourceId" to "m2478674161",
            "title" to "VW Golf 7 1.5 TSI",
            "brand" to "Volkswagen",
            "model" to "Golf",
            "version" to "1.5 TSI",
            "year" to 2020L,
            "mileageKm" to 72000L,
            "price" to 14900.0,
            "fuel" to "Essence",
            "gearbox" to "Manuelle",
            "powerHp" to 150L,
            "location" to "Gent",
            "country" to "BE",
            "sellerType" to "DEALER",
            "url" to "https://www.2dehands.be/a/m2478674161",
            "images" to listOf("https://img.example/1.jpg", "https://img.example/2.jpg"),
            "description" to "Occasion propre, carnet complet",
            "firstSeen" to "2026-12-19T10:00:00+00:00",
            "lastSeen" to "2026-12-20T12:30:00+00:00",
            "isActive" to true
        )

        val listing = FirestoreListingReader.listingFromFields(fields)!!

        assertEquals("2dehands:m2478674161", listing.id)
        assertEquals("VW Golf 7 1.5 TSI", listing.title)
        assertEquals("Volkswagen", listing.brand)
        assertEquals(2020, listing.year)
        assertEquals(72000, listing.mileageKm)
        assertEquals(14900.0, listing.askingPrice, 0.0)
        assertEquals("BE", listing.originCountry)
        assertEquals("DEALER", listing.sellerType)
        assertEquals("2dehands.be", listing.sourceDomain)
        assertEquals("https://img.example/1.jpg", listing.imageUrl)
        assertEquals("BACKEND_FIRESTORE", listing.extractionMethod)
        assertEquals(85, listing.confidenceScore)
        assertTrue(listing.retrievedAtMs > 0L)

        assertNull(
            FirestoreListingReader.listingFromFields(fields + ("isActive" to false))
        )
        assertNull(
            FirestoreListingReader.listingFromFields(
                mapOf("title" to "Sans URL", "isActive" to true)
            )
        )
        assertNull(FirestoreListingReader.listingFromFields(emptyMap()))
    }

    @Test
    fun `backend listings are merged without duplicates and filtered by query`() {
        val web = LiveWebListing(
            id = "web-1",
            title = "VW Golf 7",
            brand = "Volkswagen",
            model = "Golf",
            askingPrice = 15000.0,
            listingUrl = "https://www.2dehands.be/a/m1?utm_source=newsletter"
        )
        val backendDuplicate = LiveWebListing(
            id = "2dehands:m1",
            title = "VW Golf 7 backend",
            brand = "Volkswagen",
            model = "Golf",
            askingPrice = 14000.0,
            listingUrl = "https://www.2dehands.be/a/m1"
        )
        val backendNew = LiveWebListing(
            id = "2dehands:m2",
            title = "Peugeot 208 1.2 PureTech",
            brand = "Peugeot",
            model = "208",
            askingPrice = 9000.0,
            listingUrl = "https://www.2dehands.be/a/m2"
        )
        val electric = LiveWebListing(
            id = "2dehands:m3",
            title = "Renault Zoe",
            brand = "Renault",
            model = "Zoe",
            fuel = "Électrique",
            askingPrice = 12000.0,
            listingUrl = "https://www.2dehands.be/a/m3"
        )

        val merged = BackendListingMerger.merge(
            primary = listOf(web),
            secondary = listOf(backendDuplicate, backendNew, electric)
        )

        assertEquals(listOf("web-1", "2dehands:m2", "2dehands:m3"), merged.map { it.id })
        assertEquals(15000.0, merged.first().askingPrice, 0.0)

        assertTrue(BackendListingMerger.matchesQuery(backendNew, "peugeot 208"))
        assertFalse(BackendListingMerger.matchesQuery(backendNew, "golf"))
        assertTrue(BackendListingMerger.matchesQuery(backendNew, "voitures occasion bonnes affaires"))
        assertTrue(BackendListingMerger.matchesQuery(electric, "voiture électrique"))
    }

    @Test
    fun `alert payload maps search filters and backend ids`() {
        assertEquals(emptyList<String>(), ServerAlertSync.alertCountries("Tous"))
        assertEquals(listOf("BE", "NL", "LU"), ServerAlertSync.alertCountries("BENELUX"))
        assertEquals(listOf("BE"), ServerAlertSync.alertCountries("Belgique"))
        assertEquals(listOf("FR", "DE"), ServerAlertSync.alertCountries("FR, DE"))

        val search = SavedSearch(
            id = "srch_1",
            name = "Ford BE",
            query = "ford",
            countryFilter = "BE",
            maxBudget = "15000",
            vehicleFilters = VehicleFilters("2000", "2020", "2016", "120 000", "Diesel", "Toutes")
        ).normalized()
        val payload = ServerAlertSync.alertPayloadJson(search, "fcm-token-1")

        assertEquals("Ford BE", payload["name"]!!.jsonPrimitive.content)
        assertEquals("ford", payload["query"]!!.jsonPrimitive.content)
        assertEquals("fcm-token-1", payload["fcm_token"]!!.jsonPrimitive.content)
        assertEquals(15000.0, payload["max_price"]!!.jsonPrimitive.double, 0.0)
        assertEquals(
            listOf("2000", "2016", "2020", "120000", "Diesel", ""),
            listOf("min_price", "min_year", "max_year", "max_mileage_km", "fuel", "gearbox")
                .map { payload[it]!!.jsonPrimitive.content }
        )
        assertTrue(payload["enabled"]!!.jsonPrimitive.boolean)
        val withoutBudget = SavedSearch(
            id = "srch_2",
            name = "Sans plafond",
            query = "audi",
            countryFilter = "Tous"
        ).normalized()
        assertEquals(JsonNull, ServerAlertSync.alertPayloadJson(withoutBudget, "")["max_price"])
        listOf("min_price", "min_year", "max_year", "max_mileage_km").forEach {
            assertEquals(it, JsonNull, ServerAlertSync.alertPayloadJson(withoutBudget, "")[it])
        }
        assertFalse("fcm_token" in ServerAlertSync.alertPayloadJson(withoutBudget, ""))
        assertEquals(7, ServerAlertSync.parseAlertId("""{"id":7,"name":"Ford BE"}"""))
        assertNull(ServerAlertSync.parseAlertId("not json"))
    }
}
