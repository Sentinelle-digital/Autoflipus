package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.plate.PlateAnswer
import com.sentinelledigital.autoflip.data.plate.RdwPlateApi
import com.sentinelledigital.autoflip.domain.engine.DutchPlateReport
import com.sentinelledigital.autoflip.domain.engine.PlateFindingLevel
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DutchPlateTest {
    private val requests = mutableListOf<String>()

    /** Values of a real register row, read on 24 December 2026. */
    private val peugeot = mapOf(
        "kenteken" to "G650KN", "merk" to "PEUGEOT", "handelsbenaming" to "2008",
        "datum_eerste_toelating" to "20190328", "datum_eerste_tenaamstelling_in_nederland" to "20191022",
        "vervaldatum_apk" to "20270330", "tellerstandoordeel" to "Geen oordeel",
        "jaar_laatste_registratie_tellerstand" to "2026", "openstaande_terugroepactie_indicator" to "Nee",
        "wam_verzekerd" to "Ja", "export_indicator" to "Nee", "taxi_indicator" to "Nee",
        "tenaamstellen_mogelijk" to "Ja", "catalogusprijs" to "28890"
    )

    private fun report(vararg changes: Pair<String, String>) =
        DutchPlateReport.from("G650KN", peugeot + changes, listOf("Benzine"), today = "20261224")

    private fun ask(plate: String, vehicles: Pair<Int, String>, fuels: Pair<Int, String> = 200 to "[]"): PlateAnswer {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request.url.toString()
            val (code, body) = if ("m9d7-ebf2" in request.url.encodedPath) vehicles else fuels
            if (code == 0) throw IOException("offline")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return runBlocking { RdwPlateApi(client).check(plate, nowMs = 1_798_100_000_000L) }
    }

    @Test
    fun `plates are cleaned and foreign ones refused`() {
        assertEquals("G650KN", DutchPlateReport.normalizePlate(" g-650-kn "))
        listOf("1-ABC-234", "ABCDEF", "123456", "", "AB'12;").forEach { assertNull(it, DutchPlateReport.normalizePlate(it)) }
    }

    @Test
    fun `a clean car raises no warning`() {
        val report = report()
        assertEquals("PEUGEOT 2008", report.title)
        assertTrue(report.details.startsWith("1re mise en circulation 28/03/2019 • Essence • prix neuf"))
        assertTrue(report.findings.none { it.level >= PlateFindingLevel.WARNING })
        assertTrue(report.findings.any { "30/03/2027" in it.text })
        assertFalse(report.findings.any { "importée" in it.text })
    }

    @Test
    fun `problems come first`() {
        val findings = report(
            "tellerstandoordeel" to "Onlogisch", "vervaldatum_apk" to "20261223",
            "openstaande_terugroepactie_indicator" to "Ja", "datum_eerste_tenaamstelling_in_nederland" to "20240110"
        ).findings
        assertEquals(PlateFindingLevel.DANGER, findings.first().level)
        assertTrue("illogique" in findings.first().text)
        assertEquals(2, findings.count { it.level == PlateFindingLevel.WARNING })
        assertTrue(findings.any { "importée" in it.text && "10/01/2024" in it.text })
    }

    @Test
    fun `the register is asked for that plate only`() {
        val row = """[{"kenteken":"G650KN","merk":"PEUGEOT","handelsbenaming":"2008","api_x":{"a":1}}]"""
        val answer = ask("g-650-kn", 200 to row, 200 to """[{"brandstof_omschrijving":"Diesel"}]""") as PlateAnswer.Found
        assertEquals("Diesel", answer.report.details)
        assertEquals("https://opendata.rdw.nl/resource/m9d7-ebf2.json?kenteken=G650KN", requests.first())
        assertTrue(ask("G650KN", 200 to row, 500 to "") is PlateAnswer.Found)
    }

    @Test
    fun `no result is never shown as a clean car`() {
        assertEquals(PlateAnswer.NotADutchPlate, ask("1-ABC-234", 200 to "[]"))
        assertTrue(requests.isEmpty())
        assertEquals(PlateAnswer.Unknown, ask("G650KN", 200 to "[]"))
        listOf(0 to "", 429 to "{}", 200 to "<html>").forEach {
            assertEquals(PlateAnswer.Unreachable, ask("G650KN", it))
        }
    }
}
