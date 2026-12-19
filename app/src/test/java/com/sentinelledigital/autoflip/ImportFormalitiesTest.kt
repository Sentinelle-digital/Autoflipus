package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.LezAndImportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportFormalitiesTest {
    @Test
    fun `each resale market has its own checklist instead of the German fallback`() {
        val nl = LezAndImportEngine.evaluateImportFormalities("DE", "NL")
        assertTrue(nl.formalities.any { "BPM" in it })
        assertTrue(nl.officialSourceUrl.contains("rdw.nl"))

        val lu = LezAndImportEngine.evaluateImportFormalities("BE", "LU")
        assertTrue(lu.formalities.any { "705" in it })

        val es = LezAndImportEngine.evaluateImportFormalities("FR", "ES")
        assertTrue(es.formalities.any { "576" in it })
        assertTrue(es.officialSourceUrl.contains("dgt.gob.es"))
    }

    @Test
    fun `new checklists are flagged as not yet verified`() {
        listOf("NL", "LU", "ES").forEach { target ->
            assertEquals(LezAndImportEngine.UNVERIFIED, LezAndImportEngine.evaluateImportFormalities("DE", target).verificationDate)
        }
        assertEquals(LezAndImportEngine.VERIFICATION_DATE, LezAndImportEngine.evaluateImportFormalities("DE", "BE").verificationDate)
    }

    @Test
    fun `non EU origins add customs clearance, unknown origins get a conditional reminder`() {
        val swiss = LezAndImportEngine.evaluateImportFormalities("CH", "BE")
        assertTrue(swiss.formalities.first().contains("dédouanement"))
        assertTrue(swiss.estimatedFeesRange.startsWith("Hors UE"))
        val other = LezAndImportEngine.evaluateImportFormalities("OTHER", "NL")
        assertTrue(other.formalities.first().startsWith("0. Si le véhicule vient d'un pays hors UE"))
        val german = LezAndImportEngine.evaluateImportFormalities("DE", "BE")
        assertTrue(german.formalities.none { "dédouanement" in it })
    }
}
