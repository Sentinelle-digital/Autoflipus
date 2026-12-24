package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.data.ai.AiServerApi
import com.sentinelledigital.autoflip.data.ai.AiServerException
import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiServerApiTest {
    private val requests = mutableListOf<String>()

    private fun api(code: Int, body: String = "", idToken: String = "id-token"): AiServerApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val sent = Buffer().also { request.body?.writeTo(it) }.readUtf8()
            requests += "${request.url.encodedPath} ${request.header("Authorization")} $sent"
            if (code == 0) throw IOException("offline")
            if (code == -1) throw SocketTimeoutException("slow")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return AiServerApi(ServerAlertConfig("https://server.example/", "key"), client) { idToken }
    }

    private fun failure(code: Int, body: String = "", idToken: String = "id-token"): AiServerException = runBlocking {
        runCatching { api(code, body, idToken).run("listing", JSONObject()) }.exceptionOrNull() as AiServerException
    }

    @Test
    fun `the analysis comes from the server with the account of the person`() = runBlocking {
        val result = api(200, """{"result":{"brand":"Audi"}}""").run("listing", JSONObject().put("text", "Audi A3"))
        assertEquals("Audi", result.optString("brand"))
        assertEquals("""/v1/ai/listing Bearer id-token {"text":"Audi A3"}""", requests.single())
    }

    @Test
    fun `every refusal is a clear message`() {
        assertEquals("auth", failure(401).kind)
        assertTrue("Pro" in failure(403, """{"detail":"plan_upgrade_required"}""").message.orEmpty())
        assertTrue("minute" in failure(429, """{"detail":"too_fast"}""").message.orEmpty())
        assertTrue("limite" in failure(429, """{"detail":"daily_limit"}""").message.orEmpty())
        assertEquals("other", failure(503, """{"detail":"ai_failed"}""").kind)
        assertEquals("other", failure(0).kind)
        assertEquals("timeout", failure(-1).kind)
        assertEquals("invalid_response", failure(200, "oops").kind)
    }

    @Test
    fun `nothing is sent without an account`() {
        assertEquals("auth", failure(200, "{}", idToken = "").kind)
        assertTrue(requests.isEmpty())
    }
}
