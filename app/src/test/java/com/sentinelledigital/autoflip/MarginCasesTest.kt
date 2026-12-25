package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.ImportCostEstimator
import com.sentinelledigital.autoflip.domain.engine.ProfitabilityEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/** The web app checks the same file (web/src/test/margin-cases.test.ts): both must give the same figures. */
class MarginCasesTest {
    @Test
    fun `the phone and the web app count the same margin`() {
        val file = Json.parseToJsonElement(
            checkNotNull(javaClass.getResourceAsStream("/margin-cases.json")).bufferedReader().use { it.readText() }
        ).jsonObject
        fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.contentOrNull
        fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.double
        fun JsonObject.whole(key: String) = getValue(key).jsonPrimitive.int

        file.getValue("cases").jsonArray.map { it.jsonObject }.forEach { case ->
            val origin = checkNotNull(case.text("from"))
            val price = case.number("price")
            val deal = ProfitabilityEngine.suggestDealStrategy(price, case.number("marginPercent"), originCountry = origin)
            val import = ImportCostEstimator.estimate(
                origin, checkNotNull(case.text("to")), price, case.whole("year"), case.whole("mileageKm"),
                currentYear = file.whole("currentYear")
            )
            val expected = case.getValue("expected").jsonObject
            mapOf(
                "offer" to deal.recommendedNegotiatedBuy,
                "fees" to deal.estimatedFeesReserve,
                "resale" to deal.targetResaleClient,
                "ceiling" to deal.maxBuyCeiling,
                "import" to import.total
            ).forEach { (name, value) -> assertEquals("$name of $case", expected.number(name), value, 0.01) }
            assertEquals("tax of $case", listOfNotNull(expected.text("tax")), import.unknowns)
        }
    }
}
