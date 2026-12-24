package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.ai.AiCallMetric
import com.sentinelledigital.autoflip.data.ai.AiServerException
import com.sentinelledigital.autoflip.data.ai.AiTelemetry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiTelemetryTest {

    @Test
    fun `telemetry aggregates calls and classifies errors`() {
        AiTelemetry.reset()
        AiTelemetry.record(AiCallMetric("listing_extraction", true, 1200))
        AiTelemetry.record(AiCallMetric("listing_extraction", true, 1800))
        AiTelemetry.record(AiCallMetric("negotiation", false, 500, errorKind = "timeout"))
        AiTelemetry.record(AiCallMetric("live_search", false, 900, errorKind = "quota"))

        val snapshot = AiTelemetry.snapshot()
        assertEquals(4, snapshot.totalCalls)
        assertEquals(2, snapshot.successCalls)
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
        assertEquals("reconnecte-toi à ton compte", AiTelemetry.userReason(AiServerException("auth", "401")))
        assertEquals("service injoignable", AiTelemetry.userReason(IllegalStateException("boom")))

        AiTelemetry.reset()
        assertEquals(0, AiTelemetry.snapshot().totalCalls)
    }
}
