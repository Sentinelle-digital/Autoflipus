package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.alerts.SavedSearchStore
import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ServerAlertSyncTest {

    private data class CapturedRequest(
        val method: String,
        val path: String,
        val apiKey: String?,
        val body: String?,
        val authorization: String? = null
    )

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("autoflip_saved_searches", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("autoflip_server_alerts", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `sync creates then patches then deletes backend alert rules`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-1")
        val search = SavedSearch(
            id = "srch_1",
            name = "Ford BE",
            query = "ford",
            countryFilter = "BE",
            maxBudget = "15000"
        ).normalized()
        SavedSearchStore.upsertSearch(context, search)

        val requests = mutableListOf<CapturedRequest>()
        var nextId = 7
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val bodyText = request.body?.let { body ->
                val buffer = Buffer()
                body.writeTo(buffer)
                buffer.readUtf8()
            }
            requests += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                apiKey = request.header("X-API-Key"),
                body = bodyText,
                authorization = request.header("Authorization")
            )
            val (code, responseBody) = when (request.method) {
                "POST" -> 201 to """{"id":${nextId++},"name":"Ford BE"}"""
                "PATCH" -> 200 to "{}"
                "DELETE" -> 200 to ""
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig(baseUrl = "https://backend.test/", apiKey = "api-key-1")

        val first = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            userId = "user-1",
            idTokenProvider = { "firebase-id-token-1" }
        )
        assertEquals(1, first.created)
        assertEquals(0, first.failed)
        assertEquals(mapOf("srch_1" to 201), first.statusBySearch)
        val post = requests.last()
        assertEquals("POST", post.method)
        assertEquals("/v1/alerts", post.path)
        assertEquals("api-key-1", post.apiKey)
        assertEquals("Bearer firebase-id-token-1", post.authorization)
        val postBody = post.body.orEmpty()
        assertTrue(postBody.contains("\"userId\":\"user-1\""))
        assertTrue(postBody.contains("\"fcm_token\":\"fcm-token-1\""))
        assertTrue(postBody.contains("\"countries\":[\"BE\"]"))
        assertTrue(postBody.contains("\"max_price\":15000.0"))
        assertTrue(postBody.contains("\"enabled\":true"))

        SavedSearchStore.upsertSearch(context, search.copy(name = "Ford BE updated", maxBudget = ""))
        val second = ServerAlertSync.sync(context, config, client)
        assertEquals(1, second.updated)
        val patch = requests.last()
        assertEquals("PATCH", patch.method)
        assertEquals("/v1/alerts/7", patch.path)
        assertTrue(patch.body.orEmpty().contains("Ford BE updated"))
        // A removed budget must clear the server filter instead of being omitted.
        assertTrue(patch.body.orEmpty().contains("\"max_price\":null"))

        SavedSearchStore.deleteSearch(context, "srch_1")
        val third = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { "firebase-id-token-1" }
        )
        assertEquals(1, third.deleted)
        val delete = requests.last()
        assertEquals("DELETE", delete.method)
        assertEquals("/v1/alerts/7", delete.path)
        assertEquals("Bearer firebase-id-token-1", delete.authorization)
    }

    @Test
    fun `sync removes remote alerts and stops creating when the plan is not allowed`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-1")
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_1", name = "Ford BE", query = "ford", countryFilter = "BE").normalized()
        )
        val requests = mutableListOf<CapturedRequest>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                apiKey = request.header("X-API-Key"),
                body = null,
                authorization = request.header("Authorization")
            )
            val (code, responseBody) = when (request.method) {
                "POST" -> 201 to """{"id":9}"""
                "DELETE" -> 200 to ""
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig(baseUrl = "https://backend.test", apiKey = "api-key-1")

        assertEquals(1, ServerAlertSync.sync(context, config, client, userId = "user-1").created)
        var tokenCalls = 0
        val blocked = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            userId = "user-1",
            serverAlertsAllowed = false,
            idTokenProvider = { tokenCalls += 1; "cleanup-token" }
        )
        assertTrue(blocked.planBlocked)
        assertEquals(1, blocked.deleted)
        assertEquals(0, blocked.created)
        // Cleanup DELETEs now carry the Firebase ID token (the backend requires the owner).
        assertEquals(1, tokenCalls)
        assertEquals("DELETE", requests.last().method)
        assertEquals("/v1/alerts/9", requests.last().path)
        assertEquals("Bearer cleanup-token", requests.last().authorization)
    }

    @Test
    fun `sync omits the Authorization header when the id token provider fails or is blank`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-3")
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_3", name = "Clio", query = "clio", countryFilter = "FR").normalized()
        )
        val requests = mutableListOf<CapturedRequest>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                apiKey = request.header("X-API-Key"),
                body = null,
                authorization = request.header("Authorization")
            )
            val (code, responseBody) = when (request.method) {
                "POST" -> 201 to """{"id":21}"""
                "PATCH" -> 200 to "{}"
                "DELETE" -> 200 to ""
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig("https://backend.test", "api-key-1")

        val failedProvider = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { throw IllegalStateException("Firebase not signed in") }
        )
        assertEquals(1, failedProvider.created)
        assertEquals(0, failedProvider.failed)
        assertEquals(null, requests.last().authorization)

        ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { "   " }
        )
        assertEquals("PATCH", requests.last().method)
        assertEquals(null, requests.last().authorization)
    }

    @Test
    fun `sync resolves the id token once and reuses it for every request`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-4")
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_4a", name = "Audi", query = "audi", countryFilter = "BE").normalized()
        )
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_4b", name = "BMW", query = "bmw", countryFilter = "BE").normalized()
        )
        val requests = mutableListOf<CapturedRequest>()
        var nextId = 30
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                apiKey = request.header("X-API-Key"),
                body = null,
                authorization = request.header("Authorization")
            )
            val (code, responseBody) = when (request.method) {
                "POST" -> 201 to """{"id":${nextId++}}"""
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig("https://backend.test", "api-key-1")
        var tokenCalls = 0
        val result = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            userId = "user-1",
            idTokenProvider = { tokenCalls += 1; "firebase-id-token-$tokenCalls" }
        )
        assertEquals(2, result.created)
        assertEquals(1, tokenCalls)
        assertEquals(2, requests.size)
        assertTrue(requests.all { it.authorization == "Bearer firebase-id-token-1" })
    }

    @Test
    fun `sync is a no-op when backend url or api key is missing`() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor {
            throw AssertionError("network must not be called")
        }.build()
        val result = ServerAlertSync.sync(
            context = context,
            config = ServerAlertConfig(baseUrl = "", apiKey = ""),
            client = client
        )
        assertTrue(result.skipped)
        assertEquals(0, result.created + result.updated + result.deleted + result.failed)
    }

    @Test
    fun `sync recreates a rule removed server-side`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-2")
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_2", name = "Audi", query = "audi", countryFilter = "Tous").normalized()
        )
        val requests = mutableListOf<CapturedRequest>()
        var postCount = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += CapturedRequest(request.method, request.url.encodedPath, request.header("X-API-Key"), null)
            val (code, body) = when {
                request.method == "POST" -> {
                    postCount += 1
                    if (postCount == 1) 201 to """{"id":11}""" else 201 to """{"id":12}"""
                }
                request.method == "PATCH" && request.url.encodedPath.endsWith("/11") ->
                    404 to """{"detail":"alert not found"}"""
                request.method == "PATCH" -> 200 to "{}"
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig("https://backend.test", "api-key")
        val first = ServerAlertSync.sync(context, config, client)
        assertEquals(1, first.created)
        assertEquals(1, requests.size)

        val second = ServerAlertSync.sync(context, config, client)
        assertEquals(1, second.created)
        assertEquals(0, second.failed)
        assertEquals(listOf("PATCH", "POST"), requests.takeLast(2).map { it.method })
        assertEquals("/v1/alerts/11", requests[1].path)
        assertEquals("/v1/alerts", requests[2].path)

        val third = ServerAlertSync.sync(context, config, client)
        assertEquals(1, third.updated)
        assertEquals("/v1/alerts/12", requests.last().path)
    }

    @Test
    fun `deleteAllRemote deletes every mapped rule with the sign-out id token and clears mappings`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-5")
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_5a", name = "Audi", query = "audi", countryFilter = "BE").normalized()
        )
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_5b", name = "BMW", query = "bmw", countryFilter = "BE").normalized()
        )
        val requests = mutableListOf<CapturedRequest>()
        var nextId = 40
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                apiKey = request.header("X-API-Key"),
                body = null,
                authorization = request.header("Authorization")
            )
            val (code, responseBody) = when (request.method) {
                "POST" -> 201 to """{"id":${nextId++}}"""
                "DELETE" -> 204 to ""
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig("https://backend.test", "api-key-1")

        val created = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            userId = "user-1",
            idTokenProvider = { "sync-token" }
        )
        assertEquals(2, created.created)

        val cleanup = ServerAlertSync.deleteAllRemote(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { "signout-token" }
        )
        assertEquals(2, cleanup.deleted)
        assertEquals(0, cleanup.failed)
        val deletes = requests.filter { it.method == "DELETE" }
        assertEquals(2, deletes.size)
        assertTrue(deletes.all { it.authorization == "Bearer signout-token" })
        assertEquals(setOf("/v1/alerts/40", "/v1/alerts/41"), deletes.map { it.path }.toSet())

        // Mappings were cleared: a second cleanup or a blocked-plan sync sends no request.
        val before = requests.size
        val secondCleanup = ServerAlertSync.deleteAllRemote(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { "signout-token" }
        )
        assertEquals(0, secondCleanup.deleted + secondCleanup.failed)
        val blockedSync = ServerAlertSync.sync(
            context = context,
            config = config,
            client = client,
            userId = "user-1",
            serverAlertsAllowed = false,
            idTokenProvider = { "signout-token" }
        )
        assertTrue(blockedSync.planBlocked)
        assertEquals(0, blockedSync.deleted + blockedSync.failed)
        assertEquals(before, requests.size)
    }

    @Test
    fun `deleteAllRemote clears mappings even when the server refuses deletion`() = runBlocking {
        ServerAlertSync.cacheToken(context, "fcm-token-6")
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_6", name = "Clio", query = "clio", countryFilter = "FR").normalized()
        )
        val requests = mutableListOf<CapturedRequest>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                apiKey = request.header("X-API-Key"),
                body = null,
                authorization = request.header("Authorization")
            )
            val (code, responseBody) = when (request.method) {
                "POST" -> 201 to """{"id":50}"""
                "DELETE" -> 403 to """{"detail":"not_alert_owner"}"""
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val config = ServerAlertConfig("https://backend.test", "api-key-1")
        assertEquals(
            1,
            ServerAlertSync.sync(
                context = context,
                config = config,
                client = client,
                userId = "user-1",
                idTokenProvider = { "sync-token" }
            ).created
        )

        val cleanup = ServerAlertSync.deleteAllRemote(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { "signout-token" }
        )
        assertEquals(0, cleanup.deleted)
        assertEquals(1, cleanup.failed)
        assertEquals("DELETE", requests.last().method)
        assertEquals("Bearer signout-token", requests.last().authorization)

        // The mapping is forgotten even after a refused delete: no retry on the next call.
        val before = requests.size
        val retry = ServerAlertSync.deleteAllRemote(
            context = context,
            config = config,
            client = client,
            idTokenProvider = { "signout-token" }
        )
        assertEquals(0, retry.deleted + retry.failed)
        assertEquals(before, requests.size)
    }

    @Test
    fun `sync is skipped between beginSignOut and endSignOut`() = runBlocking {
        SavedSearchStore.upsertSearch(
            context,
            SavedSearch(id = "srch_7", name = "Audi", query = "audi", countryFilter = "BE").normalized()
        )
        val client = OkHttpClient.Builder().addInterceptor {
            throw AssertionError("network must not be called during sign-out")
        }.build()
        val config = ServerAlertConfig("https://backend.test", "api-key")
        ServerAlertSync.beginSignOut()
        try {
            val skipped = ServerAlertSync.sync(
                context = context,
                config = config,
                client = client,
                idTokenProvider = { "signout-token" }
            )
            assertTrue(skipped.skipped)
            assertEquals(0, skipped.created + skipped.updated + skipped.deleted + skipped.failed)
        } finally {
            ServerAlertSync.endSignOut()
        }
    }

    @Test
    fun `deleteAllRemote is a no-op when the backend is not configured`() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor {
            throw AssertionError("network must not be called")
        }.build()
        val cleanup = ServerAlertSync.deleteAllRemote(
            context = context,
            config = ServerAlertConfig(baseUrl = "", apiKey = ""),
            client = client
        )
        assertTrue(cleanup.skipped)
        assertEquals(0, cleanup.deleted + cleanup.failed)
    }
}
