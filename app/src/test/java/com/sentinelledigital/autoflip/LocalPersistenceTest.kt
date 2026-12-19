package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.repository.LocalAutoFlipDataSource
import com.sentinelledigital.autoflip.domain.model.ListingSourceFormat
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalPersistenceTest {
    private lateinit var context: Context

    @Before
    fun clear() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "autoflip_local_state.json").delete()
    }

    @Test
    fun `dates, raw listings and notifications survive an app restart`() = runTest {
        val first = LocalAutoFlipDataSource(context)
        val id = first.saveAnalyzedVehicleBundle(
            Vehicle(brand = "Toyota", model = "Yaris", askingPrice = 8_000.0),
            rawListingText = "Toyota Yaris 2017 hybride",
            sourceFormat = ListingSourceFormat.TEXT,
            extractionMode = "LOCAL",
            initialFlags = emptySet()
        ).getOrThrow()
        first.addNote(id, NoteType.NOTE, "Rappeler lundi").getOrThrow()
        val created = first.observeVehicles("").first().single().createdAt
        assertNotNull(created)

        val reloaded = LocalAutoFlipDataSource(context)
        val vehicle = reloaded.observeVehicles("").first().single()
        assertEquals(created!!.toDate().time, vehicle.createdAt!!.toDate().time)
        assertNotNull(reloaded.observeNotes("").first().single().createdAt)
        assertTrue(reloaded.observeListings("").first().single().rawContent.contains("Yaris"))
        assertTrue(reloaded.observeNotifications("").first().any { it.vehicleId == id })
    }
}
