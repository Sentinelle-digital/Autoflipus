package com.sentinelledigital.autoflip.data.alerts

import android.content.Context
import com.sentinelledigital.autoflip.data.marketplace.FollowedListingTracker
import com.sentinelledigital.autoflip.domain.engine.FollowedEventType
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEvent
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.sentinelledigital.autoflip.i18n.Translations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Sends the adverts followed in the stock to the server, which opens them several times a day and
 * notifies a price drop or a removal (Pro). The daily check of the phone goes on: it updates the
 * stock, and covers the sites the server does not read.
 */
object FollowedAdvertSync {
    private const val PREFS_NAME = "autoflip_followed_server"
    private const val KEY_LIST = "sent_list"
    private const val KEY_SENT_AT = "sent_at_ms"
    private const val KEY_WATCHED = "watched_urls"
    private const val PATH = "/v1/account/followed"
    private const val MAX_ADVERTS = 30
    private const val STOP_TIMEOUT_MS = 4_000L

    /** The answer says which pages the server manages to read: ask again now and then. */
    private const val RESEND_AFTER_MS = 6L * 60 * 60 * 1000

    /** Without news from the server for this long, the phone notifies by itself again. */
    private const val WATCHED_TTL_MS = 48L * 60 * 60 * 1000

    /** The adverts the server may watch, oldest vehicles first so the list stays stable. */
    fun adverts(vehicles: List<Vehicle>): List<Vehicle> =
        FollowedListingTracker.trackable(vehicles)
            .filter { it.listingUrl.length <= 500 }
            .distinctBy { it.listingUrl }
            .take(MAX_ADVERTS)

    /**
     * Sends the list when it changed or is old. Returns the adverts the server saw at a lower price
     * than the stock: the phone should check these now.
     */
    suspend fun sync(
        context: Context,
        vehicles: List<Vehicle>,
        allowed: Boolean,
        config: ServerAlertConfig = ServerAlertSync.config(),
        client: OkHttpClient = ServerAlertSync.defaultClient(),
        nowMs: Long = System.currentTimeMillis(),
        idTokenProvider: suspend () -> String = ServerAlertSync::resolveIdToken
    ): Set<String> {
        if (!config.isConfigured) return emptySet()
        return ServerAlertSync.whileSignedIn<Set<String>> {
            val prefs = prefs(context)
            val token = if (allowed) ServerAlertSync.resolveToken(context) else ""
            val watch = allowed && token.isNotBlank() && FollowedListingTracker.isEnabled(context)
            val adverts = if (watch) adverts(vehicles) else emptyList()
            val sent = prefs.getString(KEY_LIST, null)
            if (adverts.isEmpty() && sent == null) return@whileSignedIn emptySet()

            val body = payload(adverts, token)
            val fresh = nowMs - prefs.getLong(KEY_SENT_AT, 0L) in 0 until RESEND_AFTER_MS
            if (body == sent && fresh) return@whileSignedIn emptySet()
            val idToken = idTokenProvider()
            if (idToken.isBlank()) return@whileSignedIn emptySet()

            val response = withContext(Dispatchers.IO) {
                runCatching { ServerAlertSync.execute(client, config, "PUT", PATH, body, idToken) }.getOrNull()
            }
            when {
                response == null -> emptySet()
                response.code == 403 || (response.code == 200 && adverts.isEmpty()) -> {
                    prefs.edit().clear().apply()
                    emptySet()
                }
                response.code == 200 -> {
                    val answers = parse(response.body)
                    prefs.edit()
                        .putString(KEY_LIST, body)
                        .putLong(KEY_SENT_AT, nowMs)
                        .putStringSet(KEY_WATCHED, answers.filter { it.watched }.map { it.url }.toSet())
                        .apply()
                    val stockPrices = adverts.associate { it.listingUrl to it.askingPrice }
                    answers.filter { it.watched && it.price > 0 && it.price < (stockPrices[it.url] ?: 0.0) - 1 }
                        .map { it.url }.toSet()
                }
                else -> emptySet()
            }
        } ?: emptySet()
    }

    /** From the background check, where the plan is not known: goes on only if the server accepted before. */
    suspend fun refresh(context: Context, vehicles: List<Vehicle>): Set<String> =
        if (prefs(context).contains(KEY_LIST)) sync(context, vehicles, allowed = true) else emptySet()

    /** Call before signing out: the server forgets the list of this account. */
    suspend fun stop(
        context: Context,
        config: ServerAlertConfig = ServerAlertSync.config(),
        client: OkHttpClient = ServerAlertSync.defaultClient(),
        idTokenProvider: suspend () -> String = ServerAlertSync::resolveIdToken
    ) {
        val prefs = prefs(context)
        if (!config.isConfigured || !prefs.contains(KEY_LIST)) return
        val idToken = idTokenProvider()
        val quick = client.newBuilder().callTimeout(STOP_TIMEOUT_MS, TimeUnit.MILLISECONDS).build()
        withContext(Dispatchers.IO) {
            runCatching { ServerAlertSync.execute(quick, config, "PUT", PATH, payload(emptyList(), ""), idToken) }
        }
        prefs.edit().clear().apply()
    }

    /** What the phone still has to notify: the server already did it for the adverts it watches. */
    fun notToldByServer(
        context: Context,
        events: List<FollowedListingEvent>,
        nowMs: Long = System.currentTimeMillis()
    ): List<FollowedListingEvent> {
        val prefs = prefs(context)
        if (nowMs - prefs.getLong(KEY_SENT_AT, 0L) > WATCHED_TTL_MS) return events
        val watched = prefs.getStringSet(KEY_WATCHED, null).orEmpty()
        return events.filterNot {
            it.url in watched && (it.type == FollowedEventType.PRICE_DROP || it.type == FollowedEventType.REMOVED)
        }
    }

    private fun payload(adverts: List<Vehicle>, token: String): String = buildJsonObject {
        put("fcm_token", token)
        put("language", Translations.languageCode)
        putJsonArray("adverts") {
            adverts.forEach {
                addJsonObject {
                    put("url", it.listingUrl)
                    put("title", it.displayTitle.take(300))
                    put("price", it.askingPrice.coerceIn(0.0, 10_000_000.0))
                }
            }
        }
    }.toString()

    private class Answer(val url: String, val price: Double, val watched: Boolean)

    private fun parse(body: String): List<Answer> = runCatching {
        Json.parseToJsonElement(body).jsonObject.getValue("adverts").jsonArray.map { item ->
            val fields = item.jsonObject
            Answer(
                url = fields["url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                price = fields["price"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                watched = fields["watched"]?.jsonPrimitive?.booleanOrNull == true
            )
        }
    }.getOrDefault(emptyList())

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
