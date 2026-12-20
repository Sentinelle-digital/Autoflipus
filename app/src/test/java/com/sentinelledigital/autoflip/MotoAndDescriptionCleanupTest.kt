package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceSourcePlanner
import com.sentinelledigital.autoflip.domain.marketplace.VehicleCategory
import com.sentinelledigital.autoflip.ui.components.cleanDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotoAndDescriptionCleanupTest {

    @Test
    fun `resolveQueryCategory prefers explicit Moto category over query text`() {
        val resolved = LiveMarketplaceSourcePlanner.resolveQueryCategory("BMW 320d", VehicleCategory.MOTO)
        assertEquals(VehicleCategory.MOTO, resolved)
    }

    @Test
    fun `resolveQueryCategory detects Moto from query when no category given`() {
        val resolved = LiveMarketplaceSourcePlanner.resolveQueryCategory("Yamaha MT-07", VehicleCategory.TOUTES)
        assertEquals(VehicleCategory.MOTO, resolved)
    }

    @Test
    fun `resolveQueryCategory keeps TOUTES for generic car query`() {
        val resolved = LiveMarketplaceSourcePlanner.resolveQueryCategory("voiture occasion", VehicleCategory.TOUTES)
        assertEquals(VehicleCategory.TOUTES, resolved)
    }

    @Test
    fun `cleanDescription strips leaked JSON and html`() {
        val raw = """{"title":"Yamaha"} <b>MT-07</b> 2020 12000 km"""
        val cleaned = cleanDescription(raw)
        assertTrue("no braces", !cleaned.contains("{"))
        assertTrue("no tags", !cleaned.contains("<"))
        assertTrue("keeps text", cleaned.contains("MT-07"))
    }

    @Test
    fun `cleanDescription returns empty for blank input`() {
        assertEquals("", cleanDescription("   "))
    }
}