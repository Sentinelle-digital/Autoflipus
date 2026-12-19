package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.repository.AutoFlipBackupImporter
import com.sentinelledigital.autoflip.data.repository.AutoFlipBackupReader
import com.sentinelledigital.autoflip.data.repository.LocalAutoFlipDataSource
import com.sentinelledigital.autoflip.domain.model.DocumentType
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.MarketComparable
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.TransactionType
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRoundTripTest {

    private lateinit var context: Context

    @Before
    fun clearLocalStore() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "autoflip_local_state.json").delete()
    }

    private suspend fun exportAll(source: LocalAutoFlipDataSource): String = source.buildBackupJson(
        profile = source.observeUserProfile("").first(),
        vehicles = source.observeVehicles("").first(),
        listings = source.observeListings("").first(),
        comparables = source.observeComparables("").first(),
        riskAssessments = source.observeRiskAssessments("").first(),
        vehicleChecks = source.observeVehicleChecks("").first(),
        expenses = source.observeExpenses("").first(),
        transactions = source.observeTransactions("").first(),
        documents = source.observeDocuments("").first(),
        notes = source.observeNotes("").first(),
        notifications = source.observeNotifications("").first()
    )

    @Test
    fun `full backup export can be imported into an empty store without losing business data`() = runTest {
        val origin = LocalAutoFlipDataSource(context)
        val vehicleId = origin.saveAnalyzedVehicleBundle(
            vehicle = Vehicle(
                brand = "Volkswagen", model = "Golf", version = "1.5 TSI", year = 2020, mileageKm = 61_000,
                fuel = "Essence", originCountry = "DE", askingPrice = 14_900.0, offeredPrice = 13_800.0,
                resaleRealistic = 17_500.0, transportCost = 450.0, crmStatus = "NEGOTIATING",
                vin = "WVWZZZAUZLP000001", listingUrl = "https://example.test/golf",
                equipment = listOf("GPS", "ACC")
            ),
            rawListingText = "VW Golf 2020 61 000 km 14 900 €",
            sourceFormat = ListingSourceFormat.TEXT,
            extractionMode = "LOCAL",
            initialFlags = setOf("abnormally_low_price")
        ).getOrThrow()
        origin.toggleVehicleCheck(vehicleId, "seen_physically", "Véhicule vu physiquement", true).getOrThrow()
        origin.addExpense(vehicleId, "TRANSPORT", "Plateau Cologne", 450.0, "DE").getOrThrow()
        origin.addTransaction(vehicleId, TransactionType.DEPOSIT, 1_000.0, "Autohaus Müller", "ACPT-1").getOrThrow()
        origin.addDocument(vehicleId, DocumentType.DOCUMENT, "COC", "content://doc/1", "application/pdf").getOrThrow()
        origin.addNote(vehicleId, NoteType.EXCHANGE, "Vendeur OK pour 13 900 €").getOrThrow()
        origin.importComparables(
            listOf(
                MarketComparable(vehicleId = vehicleId, market = "BE", title = "Golf 2020", year = 2020, mileageKm = 58_000, price = 17_900.0),
                MarketComparable(vehicleId = vehicleId, market = "BE", title = "Golf 2020 R-Line", year = 2020, mileageKm = 70_000, price = 17_200.0)
            )
        ).getOrThrow()

        val json = exportAll(origin)
        val root = JSONObject(json)
        assertEquals(2, root.getInt("schemaVersion"))
        assertEquals(1, root.getJSONArray("expenses").length())
        assertEquals(2, root.getJSONArray("comparables").length())

        val backup = AutoFlipBackupReader.parse(json)
        assertEquals(1, backup.vehicles.size)
        assertEquals(13_800.0, backup.vehicles.single().offeredPrice!!, 0.01)
        assertEquals(listOf("GPS", "ACC"), backup.vehicles.single().equipment)

        File(context.filesDir, "autoflip_local_state.json").delete()
        val target = LocalAutoFlipDataSource(context)
        assertTrue(target.observeVehicles("").first().isEmpty())

        val summary = AutoFlipBackupImporter.import(target, backup, existingVehicles = emptyList())
        assertEquals(1, summary.vehiclesImported)
        assertEquals(0, summary.failures)

        val restored = target.observeVehicles("").first().single()
        assertEquals("Golf", restored.model)
        assertEquals("NEGOTIATING", restored.crmStatus)
        assertEquals("WVWZZZAUZLP000001", restored.vin)
        assertEquals(17_500.0, restored.resaleRealistic, 0.01)
        assertEquals(13_800.0, restored.offeredPrice!!, 0.01)
        val newId = restored.id
        assertTrue(target.observeExpenses("").first().single { it.vehicleId == newId }.label == "Plateau Cologne")
        assertEquals("DEPOSIT", target.observeTransactions("").first().single { it.vehicleId == newId }.txType)
        assertEquals("COC", target.observeDocuments("").first().single { it.vehicleId == newId }.title)
        assertEquals("EXCHANGE", target.observeNotes("").first().single { it.vehicleId == newId }.noteType)
        assertEquals(2, target.observeComparables("").first().count { it.vehicleId == newId })
        assertTrue(target.observeVehicleChecks("").first().single { it.vehicleId == newId && it.checkKey == "seen_physically" }.completed)
        assertTrue(target.observeListings("").first().any { it.vehicleId == newId && it.rawContent.contains("Golf") })

        // A second import of the same file must not duplicate the stock.
        val again = AutoFlipBackupImporter.import(target, backup, target.observeVehicles("").first())
        assertEquals(0, again.vehiclesImported)
        assertEquals(1, again.vehiclesSkipped)
        assertEquals(1, target.observeVehicles("").first().size)
    }

    @Test
    fun `vehicles without link or VIN are not duplicated on a second import`() = runTest {
        val target = LocalAutoFlipDataSource(context)
        val backup = AutoFlipBackupReader.parse(
            """{"schemaVersion":2,"vehicles":[{"id":"x","brand":"Dacia","model":"Sandero","year":2019,"mileageKm":50000,"askingPrice":7000}]}"""
        )
        assertEquals(1, AutoFlipBackupImporter.import(target, backup, emptyList()).vehiclesImported)
        val again = AutoFlipBackupImporter.import(target, backup, target.observeVehicles("").first())
        assertEquals(1, again.vehiclesSkipped)
        assertEquals(1, target.observeVehicles("").first().size)
    }

    @Test
    fun `reader rejects files that are not AutoFlip backups or come from a newer schema`() {
        listOf("pas du json", "{\"app\":\"autre\"}", "{\"schemaVersion\":99,\"vehicles\":[]}").forEach { raw ->
            try {
                AutoFlipBackupReader.parse(raw)
                fail("Expected rejection for $raw")
            } catch (e: IllegalArgumentException) {
                assertFalse(e.message.isNullOrBlank())
            }
        }
    }

    @Test
    fun `reader accepts legacy schema 1 exports with vehicles only`() {
        val legacy = """{"app":"AutoFlip Pro BE/DE","displayName":"Ali","defaultMarket":"FR","vehicles":[{"id":"v1","brand":"Peugeot","model":"308","askingPrice":9000,"crmStatus":"BOGUS","salePrice":0,"vin":null}],"expensesCount":3}"""
        val backup = AutoFlipBackupReader.parse(legacy)
        assertEquals(1, backup.schemaVersion)
        assertEquals("FR", backup.defaultMarket)
        val v = backup.vehicles.single()
        assertEquals("TO_CONTACT", v.crmStatus)
        // Legacy exports wrote 0 for "no sale yet": it must not become a sale at 0 €.
        assertEquals(null, v.salePrice)
        assertEquals("", v.vin)
        assertTrue(backup.expenses.isEmpty())
    }
}
