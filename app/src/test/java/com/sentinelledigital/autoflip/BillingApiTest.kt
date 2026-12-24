package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.monetization.BillingApi
import com.sentinelledigital.autoflip.data.monetization.BillingPage
import com.sentinelledigital.autoflip.data.monetization.SalesStatus
import com.sentinelledigital.autoflip.domain.monetization.OfferCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BillingApiTest {
    private val requests = mutableListOf<String>()

    private fun api(code: Int, body: String, url: String = "https://server.example/"): BillingApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val sent = Buffer().also { request.body?.writeTo(it) }.readUtf8()
            requests += "${request.url.encodedPath} ${request.header("Authorization")} $sent"
            if (code == 0) throw IOException("offline")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return BillingApi(ServerAlertConfig(url, "key"), client) { "id-token" }
    }

    @Test
    fun `checkout sends the product and returns the Stripe page`() = runBlocking {
        val body = """{"url":"https://checkout.stripe.com/c/1","test_mode":true}"""
        assertEquals(
            BillingPage.Ready("https://checkout.stripe.com/c/1", testMode = true),
            api(200, body).checkout("pro_monthly")
        )
        assertEquals("""/v1/billing/checkout Bearer id-token {"product":"pro_monthly"}""", requests.single())
    }

    @Test
    fun `the date of the first charge comes from the server`() = runBlocking {
        val page = api(200, """{"url":"https://c.example/1","test_mode":false,"first_charge_at_ms":42}""").checkout("pro_monthly")
        assertEquals(BillingPage.Ready("https://c.example/1", testMode = false, firstChargeAtMs = 42L), page)
    }

    @Test
    fun `sales status and reservation`() = runBlocking {
        assertEquals(SalesStatus(open = false, reserved = true), api(200, """{"open":false,"reserved":true}""").salesStatus())
        assertEquals("/v1/billing/status Bearer id-token ", requests.single())
        assertEquals(null, api(502, "{}").salesStatus())
        assertTrue(api(200, """{"reserved":true}""").reservePro())
        listOf(0, 401, 502).forEach { assertFalse(api(it, "{}").reservePro()) }
        assertFalse(api(200, "{}", url = "").reservePro())
    }

    @Test
    fun `every failure is a clear message, never a page`() = runBlocking {
        val expected = mapOf(
            0 to "connexion", 401 to "Google", 403 to "adresse e-mail", 404 to "Aucun abonnement", 409 to "déjà",
            500 to "indisponible", 503 to "pas encore ouvert"
        )
        expected.forEach { (code, words) ->
            val page = api(code, "oops").checkout("pro_monthly")
            assertTrue("$code: $page", page is BillingPage.Unavailable && words in page.message)
        }
        assertTrue(api(200, """{"url":"intent://x"}""").manageSubscription() is BillingPage.Unavailable)
        requests.clear()
        assertTrue(api(200, "{}", url = "").checkout("pro_monthly") is BillingPage.Unavailable)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `credit balance comes from the server`() = runBlocking {
        assertEquals(19, api(200, """{"remaining":19}""").consumeCredit())
        assertEquals(0, api(409, """{"detail":"no_credits"}""").consumeCredit())
        assertEquals(null, api(0, "").consumeCredit())
    }

    @Test
    fun `products sold by the app are the ones the server knows`() {
        assertEquals("pro_monthly", OfferCatalog.plans.first { it.tier == PlanTier.PRO }.productId)
        assertEquals(listOf("credits_20", "credits_60"), OfferCatalog.creditPacks.map { it.productId })
        assertTrue(OfferCatalog.plans.filter { it.tier != PlanTier.PRO }.all { it.productId == null })
    }
}
