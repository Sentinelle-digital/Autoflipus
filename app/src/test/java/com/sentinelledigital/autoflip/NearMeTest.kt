package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.NearMe
import com.sentinelledigital.autoflip.domain.engine.Towns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearMeTest {
    private val namur = NearMe("Namur", 50.467, 4.867)

    @Test
    fun `distance is the straight line between the two towns`() {
        assertEquals(0, namur.distanceKm("Namur", "BE"))
        assertTrue(namur.distanceKm("Liège", "BE") in 50..56)
        assertTrue(namur.distanceKm("Amsterdam", "NL") in 205..220)
    }

    @Test
    fun `a town is found however the advert writes it`() {
        listOf("5000 Namur", "NAMUR", "Namen", "Namur, Belgique", "Namur (Centre)").forEach {
            assertEquals(it, 0, namur.distanceKm(it, "BE"))
        }
        assertEquals(Towns.find("Sint-Niklaas", "BE"), Towns.find("St. Niklaas", "be"))
        assertEquals(Towns.find("Antwerpen", "BE"), Towns.find("Anvers", "BE"))
        assertEquals("Den Haag", Towns.find("'s-Gravenhage", "NL")?.name)
        assertEquals("München", Towns.find("D-80331 Munich", "DE")?.name)
        assertEquals("Amsterdam", Towns.find("1012 AB Amsterdam", "NL")?.name)
    }

    @Test
    fun `an unknown or missing town has no distance instead of a wrong one`() {
        assertNull(namur.distanceKm("", "BE"))
        assertNull(namur.distanceKm("Belgique", "BE"))
        assertNull(namur.distanceKm("Namur", "FR"))
    }

    @Test
    fun `suggestions start with the largest town`() {
        assertEquals("Liège", Towns.suggest("lièg").first().name)
        assertEquals("Liège", Towns.suggest("LUIK").first().name)
        assertTrue(Towns.suggest("b").isEmpty())
        assertEquals(6, Towns.suggest("sa").size)
    }
}
