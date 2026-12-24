package com.sentinelledigital.autoflip

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sentinelledigital.autoflip.data.alerts.FollowedAdvertSync
import com.sentinelledigital.autoflip.data.alerts.ServerAlertConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import com.sentinelledigital.autoflip.data.marketplace.FollowedListingTracker
import com.sentinelledigital.autoflip.domain.engine.FollowedEventType
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEvent
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FollowedAdvertSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sent = mutableListOf<String>()
    private var code = 200
    private var answer = """{"adverts":[]}"""
    private val hour = 60L * 60 * 1000

    private val golf = Vehicle(id = "1", brand = "Volkswagen", model = "Golf", askingPrice = 9_500.0, listingUrl = "https://www.2ememain.be/v/golf")

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
        sent += "${request.method} ${request.url.encodedPath} $body"
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("test")
            .body(answer.toResponseBody("application/json".toMediaType())).build()
    }.build()

    private fun sync(vehicles: List<Vehicle>, allowed: Boolean = true, nowMs: Long = 100 * hour) = runBlocking {
        FollowedAdvertSync.sync(context, vehicles, allowed, ServerAlertConfig("https://server.example", "key"), client, nowMs) { "id" }
    }

    @Before
    fun setUp() {
        listOf("autoflip_followed_server", "autoflip_server_alerts", "autoflip_followed_listings").forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        ServerAlertSync.cacheToken(context, "phone")
    }

    @After
    fun endSignOut() = ServerAlertSync.endSignOut()

    @Test
    fun `the list is sent once, then when it changes or gets old`() {
        sync(listOf(golf))
        assertTrue(sent.single().startsWith("PUT /v1/account/followed {\"fcm_token\":\"phone\""))
        assertTrue("\"url\":\"https://www.2ememain.be/v/golf\"" in sent.single())
        sync(listOf(golf), nowMs = 101 * hour)
        assertEquals(1, sent.size)
        sync(listOf(golf.copy(askingPrice = 9_000.0)), nowMs = 101 * hour)
        assertEquals(2, sent.size)
        sync(listOf(golf.copy(askingPrice = 9_000.0)), nowMs = 108 * hour)
        assertEquals(3, sent.size)
    }

    @Test
    fun `nothing leaves the phone without Pro or without followed adverts`() {
        sync(listOf(golf), allowed = false)
        sync(emptyList())
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `losing Pro or turning the tracking off empties the list once`() {
        sync(listOf(golf))
        sync(listOf(golf), allowed = false)
        assertTrue(sent.last().endsWith("\"adverts\":[]}"))
        sync(listOf(golf), allowed = false)
        assertEquals(2, sent.size)

        sync(listOf(golf))
        FollowedListingTracker.setEnabled(context, false)
        sync(listOf(golf))
        assertTrue(sent.last().endsWith("\"adverts\":[]}"))
    }

    @Test
    fun `the phone stays silent only for what the server watches`() {
        answer = """{"adverts":[{"url":"${golf.listingUrl}","price":9000,"watched":true}]}"""
        assertEquals(setOf(golf.listingUrl), sync(listOf(golf)))

        val drop = FollowedListingEvent(FollowedEventType.PRICE_DROP, "1", "Golf", golf.listingUrl, 9_500.0, 9_000.0)
        val back = drop.copy(type = FollowedEventType.BACK_ONLINE)
        val other = drop.copy(url = "https://www.autoscout24.be/x")
        val events = listOf(drop, back, other)
        assertEquals(listOf(back, other), FollowedAdvertSync.notToldByServer(context, events, 101 * hour))
        assertEquals(events, FollowedAdvertSync.notToldByServer(context, events, 200 * hour))
    }

    @Test
    fun `a page the server cannot read stays with the phone`() {
        answer = """{"adverts":[{"url":"${golf.listingUrl}","price":9000,"watched":false}]}"""
        assertTrue(sync(listOf(golf)).isEmpty())
        val drop = FollowedListingEvent(FollowedEventType.PRICE_DROP, "1", "Golf", golf.listingUrl, 9_500.0, 9_000.0)
        assertEquals(listOf(drop), FollowedAdvertSync.notToldByServer(context, listOf(drop), 101 * hour))
    }

    @Test
    fun `signing out empties the list and nothing is sent afterwards`() = runBlocking {
        sync(listOf(golf))
        ServerAlertSync.beginSignOut()
        FollowedAdvertSync.stop(context, ServerAlertConfig("https://server.example", "key"), client) { "id" }
        assertTrue(sent.last().endsWith("\"adverts\":[]}"))
        sync(listOf(golf))
        assertEquals(2, sent.size)
    }
}
