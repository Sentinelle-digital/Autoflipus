package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.ai.AiCallMetric
import com.sentinelledigital.autoflip.data.ai.AiTelemetry
import com.sentinelledigital.autoflip.data.ai.LiveSearchParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiTelemetryAndParserTest {

    @Test
    fun `telemetry aggregates calls and classifies errors`() {
        AiTelemetry.reset()
        AiTelemetry.record(AiCallMetric("listing_extraction", true, 1200, usedFallback = false))
        AiTelemetry.record(AiCallMetric("listing_extraction", true, 1800, usedFallback = true))
        AiTelemetry.record(AiCallMetric("negotiation", false, 500, usedFallback = false, errorKind = "timeout"))
        AiTelemetry.record(AiCallMetric("live_search", false, 900, usedFallback = false, errorKind = "quota"))

        val snapshot = AiTelemetry.snapshot()
        assertEquals(4, snapshot.totalCalls)
        assertEquals(2, snapshot.successCalls)
        assertEquals(1, snapshot.fallbackCalls)
        assertEquals(2, snapshot.failureCalls)
        assertEquals(50, snapshot.failureRatePercent)
        assertEquals((1200L + 1800L + 500L + 900L) / 4, snapshot.averageDurationMs)
        assertEquals(mapOf("timeout" to 1, "quota" to 1), snapshot.failuresByKind)

        assertEquals("timeout", AiTelemetry.errorKind(IllegalStateException("Request timed out")))
        assertEquals("quota", AiTelemetry.errorKind(IllegalStateException("Quota IA Google Search atteint")))
        assertEquals("auth", AiTelemetry.errorKind(IllegalStateException("App Check token failed")))
        assertEquals("auth", AiTelemetry.errorKind(IllegalStateException("API key expired")))
        assertEquals("timeout", AiTelemetry.errorKind(IllegalStateException("L'analyse IA a expiré.")))
        assertEquals("invalid_response", AiTelemetry.errorKind(org.json.JSONException("bad json")))
        assertEquals("Google a refusé l'accès (App Check)", AiTelemetry.userReason(IllegalStateException("App Check token failed")))
        assertEquals("service injoignable", AiTelemetry.userReason(IllegalStateException("boom")))

        AiTelemetry.reset()
        assertEquals(0, AiTelemetry.snapshot().totalCalls)
    }

    @Test
    fun `grounded JSON listings and markdown links are parsed into listings`() {
        val raw = """
            {"listings":[
              {"title":"VW Golf 7 1.5 TSI","brand":"Volkswagen","model":"Golf","year":2020,
               "mileageKm":72000,"askingPrice":14900,"originCountry":"BE",
               "sourcePlatform":"AutoScout24.be",
               "listingUrl":"https://www.autoscout24.be/fr/offres/golf"}
            ]}
        """.trimIndent()
        val parsed = LiveSearchParser.parseListingsJsonFromGroundedText(raw, emptyList())
        assertEquals(1, parsed.size)
        assertEquals("VW Golf 7 1.5 TSI", parsed.first().title)
        assertEquals("Volkswagen", parsed.first().brand)
        assertEquals(14900.0, parsed.first().askingPrice, 0.0)
        assertEquals("autoscout24.be", parsed.first().sourceDomain)
        assertEquals("AI_SEARCH", parsed.first().extractionMethod)
        assertTrue(LiveSearchParser.parseListingsJsonFromGroundedText("pas de json", emptyList()).isEmpty())

        val markdown = LiveSearchParser.extractMarkdownLinksFallback(
            "[Audi A3 2018 90000 km 12000 €](https://www.2dehands.be/v/auto/a3)"
        )
        assertEquals(1, markdown.size)
        assertEquals("https://www.2dehands.be/v/auto/a3", markdown.first().listingUrl)
        assertEquals("BE", markdown.first().originCountry)
        assertEquals("2ememain.be", markdown.first().sourcePlatform)
        assertEquals("SEARCH_SNIPPET", markdown.first().extractionMethod)
    }

    @Test
    fun `parser helpers map domains to countries and platform labels`() {
        assertEquals("mobile.de", LiveSearchParser.extractDomain("https://www.mobile.de/fr/x?a=1"))
        assertEquals("FR", LiveSearchParser.inferCountryFromDomain("www.autoscout24.fr"))
        assertEquals("NL", LiveSearchParser.inferCountryFromDomain("marktplaats.nl"))
        assertEquals("AutoScout24.be", LiveSearchParser.prettyPlatformName("www.autoscout24.be"))
        assertEquals("Leboncoin", LiveSearchParser.prettyPlatformName("leboncoin.fr"))
        assertEquals("{\"a\":1}", LiveSearchParser.extractJsonBlock("voici {\"a\":1} merci"))
        assertEquals("[1]", LiveSearchParser.extractJsonBlock("liste [1]"))
    }
}
