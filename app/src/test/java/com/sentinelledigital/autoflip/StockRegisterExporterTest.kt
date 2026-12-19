package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.StockRegisterExporter
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.TimeZone

class StockRegisterExporterTest {
    @Test
    fun `csv has one row per vehicle with costs and realized margin`() {
        val utc = TimeZone.getTimeZone("UTC")
        val csv = StockRegisterExporter.toCsv(
            vehicles = listOf(
                Vehicle(
                    id = "b", brand = "Renault", model = "Kangoo", crmStatus = "SOLD", year = 2020, mileageKm = 75_000,
                    finalPurchasePrice = 10_000.0, transportCost = 300.0, salePrice = 12_500.0, sellingFees = 200.0,
                    createdAt = Timestamp(Date(1_766_000_000_000L))
                ),
                Vehicle(
                    id = "a", brand = "Skoda", model = "Octavia", version = "Combi; 2.0 TDI", crmStatus = "NEGOTIATING",
                    askingPrice = 13_900.0, sellerName = "=HYPERLINK(\"x\")", createdAt = Timestamp(Date(1_765_000_000_000L))
                )
            ),
            expenses = listOf(Expense(vehicleId = "b", amount = 150.0)),
            timeZone = utc
        )
        assertTrue(csv.startsWith("\uFEFFDate d'ajout;Statut;"))
        val lines = csv.trimEnd().split("\r\n")
        assertEquals(3, lines.size)
        // Oldest first.
        assertTrue(lines[1].startsWith("2025-12-06;En négociation;Skoda;Octavia;\"Combi; 2.0 TDI\""))
        assertTrue("formula must be neutralised", lines[1].contains(";\"'=HYPERLINK(\"\"x\"\")\";"))
        val kangoo = lines[2].split(";")
        assertEquals("Vendu", kangoo[1])
        assertEquals("10000,00", kangoo[13])
        assertEquals("450,00", kangoo[14])
        assertEquals("10450,00", kangoo[15])
        assertEquals("12500,00", kangoo[16])
        assertEquals("1850,00", kangoo[17])
    }

    @Test
    fun `losses stay numeric, zero sale has no margin and tab formulas are neutralised`() {
        val csv = StockRegisterExporter.toCsv(
            vehicles = listOf(
                Vehicle(id = "loss", brand = "Opel", model = "Corsa", crmStatus = "SOLD", finalPurchasePrice = 10_000.0, salePrice = 9_500.0),
                Vehicle(id = "zero", brand = "Fiat", model = "Panda", crmStatus = "SOLD", finalPurchasePrice = 5_000.0, salePrice = 0.0,
                    sellerName = "\t=cmd", sellerPhone = "0470 12 34 56", originCountry = "BE")
            ),
            expenses = emptyList()
        )
        val rows = csv.trimEnd().split("\r\n").drop(1).map { it.split(";") }
        val loss = rows.first { it[2] == "Opel" }
        assertEquals("-500,00", loss[17])
        val zero = rows.first { it[2] == "Fiat" }
        assertEquals("", zero[17])
        assertEquals("'\t=cmd", zero[9])
        assertEquals("+32470123456", zero[10])
    }
}
