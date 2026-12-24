package com.sentinelledigital.autoflip.data.alerts

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.i18n.Translations
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ServerAlertConfig(
    val baseUrl: String,
    val apiKey: String
) {
    val isConfigured: Boolean
        get() = baseUrl.trim().startsWith("http") && apiKey.isNotBlank()
}

data class ServerAlertSyncResult(
    val created: Int = 0,
    val updated: Int = 0,
    val deleted: Int = 0,
    val failed: Int = 0,
    val skipped: Boolean = false,
    val planBlocked: Boolean = false,
    /** Last HTTP status of the server per saved search id. */
    val statusBySearch: Map<String, Int> = emptyMap()
)

/**
 * Mirrors the local saved searches to the AutoFlip backend alert rules so the backend can
 * send FCM notifications when its scrapers find new matching listings.
 *
 * Configuration comes from BuildConfig.AUTOFLIP_BACKEND_URL and BuildConfig.AUTOFLIP_API_KEY
 * (secrets Gradle plugin, see root .env.example). When unset, sync is a no-op.
 */
object ServerAlertSync {
    private const val TAG = "ServerAlertSync"
    private const val PREFS_NAME = "autoflip_server_alerts"
    private const val REMOTE_ID_PREFIX = "remote_alert_"
    private const val KEY_FCM_TOKEN = "fcm_token"
    private const val INVALID_RESPONSE = -1
    private const val SIGN_OUT_DELETE_TIMEOUT_MS = 5_000L
    private const val SIGN_OUT_TOTAL_BUDGET_MS = 8_000L
    private const val SIGN_OUT_MIN_REQUEST_MS = 250L

    // Serialises sync and sign-out cleanup so a late sync cannot recreate a rule after deletion.
    private val syncMutex = Mutex()
    @Volatile private var signOutInProgress = false

    /** Blocks new [sync] calls while the account signs out; must be paired with [endSignOut]. */
    fun beginSignOut() {
        signOutInProgress = true
    }

    fun endSignOut() {
        signOutInProgress = false
    }

    /** Runs [block] alone, or not at all while the account signs out (null). */
    internal suspend fun <T> whileSignedIn(block: suspend () -> T): T? =
        syncMutex.withLock { if (signOutInProgress) null else block() }

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val countryCodes = setOf("BE", "NL", "LU", "FR", "DE", "ES")
    private val countryNames = mapOf(
        "BELGIQUE" to "BE",
        "BELGIUM" to "BE",
        "PAYSBAS" to "NL",
        "PAYSBASP" to "NL",
        "NEDERLAND" to "NL",
        "LUXEMBOURG" to "LU",
        "FRANCE" to "FR",
        "ALLEMAGNE" to "DE",
        "DEUTSCHLAND" to "DE",
        "ESPAGNE" to "ES",
        "ESPANA" to "ES"
    )

    fun config(): ServerAlertConfig = ServerAlertConfig(
        baseUrl = BuildConfig.AUTOFLIP_BACKEND_URL.trim(),
        apiKey = BuildConfig.AUTOFLIP_API_KEY.trim()
    )

    fun isConfigured(): Boolean = config().isConfigured

    private val sharedClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    fun defaultClient(): OkHttpClient = sharedClient

    internal fun cacheToken(context: Context, token: String) {
        if (token.isNotBlank()) {
            prefs(context).edit().putString(KEY_FCM_TOKEN, token).apply()
        }
    }

    /** Called by FirebaseMessagingService when FCM rotates the device token. */
    fun onTokenRefreshed(context: Context, token: String) {
        val appContext = context.applicationContext
        cacheToken(appContext, token)
        if (!isConfigured()) return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
            if (uid.isBlank()) return@launch
            runCatching { sync(appContext, userId = uid) }.onFailure {
                Log.w(TAG, "FCM token sync failed: ${it.javaClass.simpleName}")
            }
        }
    }

    suspend fun sync(
        context: Context,
        config: ServerAlertConfig = config(),
        client: OkHttpClient = defaultClient(),
        userId: String = "",
        serverAlertsAllowed: Boolean = true,
        idTokenProvider: (suspend () -> String)? = null
    ): ServerAlertSyncResult {
        if (!config.isConfigured) return ServerAlertSyncResult(skipped = true)
        if (signOutInProgress) return ServerAlertSyncResult(skipped = true)
        return syncMutex.withLock {
            // Re-check inside the lock: a sync waiting behind deleteAllRemote must stay blocked
            // until FirebaseAuth.signOut() has completed.
            if (signOutInProgress) return@withLock ServerAlertSyncResult(skipped = true)
            performSync(context, config, client, userId, serverAlertsAllowed, idTokenProvider)
        }
    }

    private suspend fun performSync(
        context: Context,
        config: ServerAlertConfig,
        client: OkHttpClient,
        userId: String,
        serverAlertsAllowed: Boolean,
        idTokenProvider: (suspend () -> String)?
    ): ServerAlertSyncResult {
        val appContext = context.applicationContext
        // When the plan does not allow server alerts, only cleanup deletions are sent.
        val token = if (serverAlertsAllowed) resolveToken(appContext) else ""
        // DELETE also requires the owner's Firebase ID token, so cleanup deletions need it too.
        val idToken = runCatching { (idTokenProvider ?: { resolveIdToken() })() }.getOrDefault("")
        val searches = SavedSearchStore.loadSearches(appContext).map { it.normalized() }

        return withContext(Dispatchers.IO) {
            val prefs = prefs(appContext)
            val mappings = remoteMappings(prefs).toMutableMap()

            var result = ServerAlertSyncResult()
            val knownSearchIds = searches.map { it.id }.toSet()

            fun deleteRemote(searchId: String) {
                val remoteId = mappings[searchId] ?: return
                val response = execute(client, config, "DELETE", "/v1/alerts/$remoteId", null, idToken)
                if (response.code in 200..299 || response.code == 404) {
                    prefs.edit().remove(REMOTE_ID_PREFIX + searchId).apply()
                    mappings.remove(searchId)
                    if (response.code in 200..299) result = result.copy(deleted = result.deleted + 1)
                } else {
                    // 403: the rule belongs to another account, this device can never delete it.
                    if (response.code == 403) prefs.edit().remove(REMOTE_ID_PREFIX + searchId).apply()
                    result = result.copy(failed = result.failed + 1)
                }
            }

            // Server alerts are a Pro feature: after a downgrade, remove the remote rules
            // instead of sending requests the backend will refuse.
            if (!serverAlertsAllowed) {
                mappings.keys.toList().forEach(::deleteRemote)
                return@withContext result.copy(planBlocked = true)
            }

            mappings.keys.filterNot { it in knownSearchIds }.toList().forEach(::deleteRemote)

            searches.forEach { search ->
                val body = alertPayloadJson(search, token, userId).toString()
                val patchCode = mappings[search.id]?.let { remoteId ->
                    execute(client, config, "PATCH", "/v1/alerts/$remoteId", body, idToken).code
                }
                // 404: the rule was removed server-side, recreate it and store the new id.
                val creating = patchCode == null || patchCode == 404
                val code = if (creating) createRule(client, config, search.id, body, prefs, idToken) else patchCode
                result = when {
                    code !in 200..299 -> result.copy(failed = result.failed + 1)
                    creating -> result.copy(created = result.created + 1)
                    else -> result.copy(updated = result.updated + 1)
                }.copy(statusBySearch = result.statusBySearch + (search.id to code))
            }
            result
        }
    }

    /**
     * Deletes every remote alert rule mapped on this device with the current account's Firebase ID
     * token. Call BEFORE FirebaseAuth.signOut(): DELETE /v1/alerts/{id} now requires the owner's
     * token. Local mappings are always cleared so the next account never inherits them.
     */
    suspend fun deleteAllRemote(
        context: Context,
        config: ServerAlertConfig = config(),
        client: OkHttpClient = defaultClient(),
        idTokenProvider: (suspend () -> String)? = null
    ): ServerAlertSyncResult {
        val appContext = context.applicationContext
        val prefs = prefs(appContext)
        if (!config.isConfigured) {
            syncMutex.withLock { clearMappings(prefs) }
            return ServerAlertSyncResult(skipped = true)
        }
        val idToken = runCatching { (idTokenProvider ?: { resolveIdToken() })() }.getOrDefault("")
        return syncMutex.withLock {
            // Read the mappings inside the lock: an in-flight sync may have just added some.
            val mappings = remoteMappings(prefs)
            if (mappings.isEmpty()) return@withLock ServerAlertSyncResult()
            withContext(Dispatchers.IO) {
                var result = ServerAlertSyncResult()
                // Bound the whole cleanup, not just each request: an offline device must not
                // block sign-out for minutes when many rules are mapped.
                val deadline = System.currentTimeMillis() + SIGN_OUT_TOTAL_BUDGET_MS
                mappings.forEach { (searchId, remoteId) ->
                    val remaining = deadline - System.currentTimeMillis()
                    val response = if (remaining < SIGN_OUT_MIN_REQUEST_MS) {
                        null
                    } else {
                        runCatching {
                            val requestClient = client.newBuilder()
                                .callTimeout(minOf(SIGN_OUT_DELETE_TIMEOUT_MS, remaining), TimeUnit.MILLISECONDS)
                                .build()
                            execute(requestClient, config, "DELETE", "/v1/alerts/$remoteId", null, idToken)
                        }.getOrNull()
                    }
                    if (response != null && response.code in 200..299) {
                        result = result.copy(deleted = result.deleted + 1)
                    } else if (response == null || response.code != 404) {
                        result = result.copy(failed = result.failed + 1)
                        Log.w(TAG, "Sign-out alert delete failed for rule $remoteId (code=${response?.code ?: -1})")
                    }
                    // Always forget the local mapping at sign-out, even if the DELETE failed.
                    prefs.edit().remove(REMOTE_ID_PREFIX + searchId).apply()
                }
                result
            }
        }
    }

    private fun remoteMappings(prefs: android.content.SharedPreferences): Map<String, Int> =
        prefs.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(REMOTE_ID_PREFIX)) return@mapNotNull null
            val remoteId = (value as? Int) ?: return@mapNotNull null
            key.removePrefix(REMOTE_ID_PREFIX) to remoteId
        }.toMap()

    private fun clearMappings(prefs: android.content.SharedPreferences) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(REMOTE_ID_PREFIX) }.forEach(editor::remove)
        editor.apply()
    }

    /** Returns the HTTP status, or [INVALID_RESPONSE] when the server accepted but sent no rule id. */
    private fun createRule(
        client: OkHttpClient,
        config: ServerAlertConfig,
        searchId: String,
        body: String,
        prefs: android.content.SharedPreferences,
        idToken: String
    ): Int {
        val response = execute(client, config, "POST", "/v1/alerts", body, idToken)
        if (response.code !in 200..299) return response.code
        val remoteId = parseAlertId(response.body) ?: return INVALID_RESPONSE
        prefs.edit().putInt(REMOTE_ID_PREFIX + searchId, remoteId).apply()
        return response.code
    }

    /** Firebase ID token of the signed-in account; empty when signed out or unavailable. */
    internal suspend fun resolveIdToken(): String {
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return ""
        return runCatching { user.getIdToken(false).await().token.orEmpty() }.getOrDefault("")
    }

    @Suppress("DEPRECATION")
    internal suspend fun resolveToken(context: Context): String {
        val cached = prefs(context).getString(KEY_FCM_TOKEN, "").orEmpty()
        if (cached.isNotBlank()) return cached
        val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull().orEmpty()
        if (token.isNotBlank()) cacheToken(context, token)
        return token
    }

    internal fun alertPayloadJson(search: SavedSearch, fcmToken: String, userId: String = ""): JsonObject = buildJsonObject {
        put("name", search.name.ifBlank { search.query.ifBlank { "Recherche Flipus" } }.take(120))
        if (userId.isNotBlank()) put("userId", userId)
        put("query", search.query.take(300))
        put("language", Translations.languageCode)
        putJsonArray("countries") {
            alertCountries(search.countryFilter).forEach { add(it) }
        }
        // Always sent so a PATCH clears the server filter when the app no longer sets one.
        val filters = search.vehicleFilters
        put("max_price", JsonPrimitive(search.maxBudget.toDoubleOrNull()?.takeIf { it > 0.0 }))
        put("min_price", JsonPrimitive(filters.minBudget.toIntOrNull()))
        put("min_year", JsonPrimitive(filters.minYear.toIntOrNull()))
        put("max_year", JsonPrimitive(filters.maxYear.toIntOrNull()))
        put("max_mileage_km", JsonPrimitive(filters.maxMileageKm.toIntOrNull()))
        put("fuel", filters.fuel)
        put("gearbox", filters.gearbox)
        if (fcmToken.isNotBlank()) put("fcm_token", fcmToken)
        // Backend rules alert on every new listing: off when the user wants "vraies bonnes
        // affaires" only, which the app checks itself against real comparables.
        put("enabled", search.isActive && search.alertOnNewListing && !search.onlyRealDeals)
    }

    /** Maps the app country filter ("Tous", "BE", "BENELUX"...) to backend ISO codes. */
    internal fun alertCountries(raw: String): List<String> {
        val tokens = raw.uppercase(Locale.ROOT)
            .split(Regex("[^A-Z]+"))
            .filter { it.isNotBlank() }
        val result = linkedSetOf<String>()
        tokens.forEach { token ->
            when {
                token == "BENELUX" -> result.addAll(listOf("BE", "NL", "LU"))
                token in countryCodes -> result.add(token)
                token in countryNames -> result.add(countryNames.getValue(token))
            }
        }
        return result.toList()
    }

    internal fun parseAlertId(body: String): Int? = runCatching {
        json.parseToJsonElement(body).jsonObject["id"]?.jsonPrimitive?.intOrNull
    }.getOrNull()

    internal data class HttpResponse(val code: Int, val body: String)

    internal fun execute(
        client: OkHttpClient,
        config: ServerAlertConfig,
        method: String,
        path: String,
        body: String?,
        idToken: String
    ): HttpResponse {
        val builder = Request.Builder()
            .url(config.baseUrl.trim().trimEnd('/') + path)
            .header("X-API-Key", config.apiKey)
            .header("Accept", "application/json")
        if (idToken.isNotBlank()) builder.header("Authorization", "Bearer $idToken")
        if (body != null) builder.header("Content-Type", "application/json")
        val request = when (method) {
            "DELETE" -> builder.delete().build()
            "POST" -> builder.post(body.orEmpty().toRequestBody(jsonMediaType)).build()
            "PUT" -> builder.put(body.orEmpty().toRequestBody(jsonMediaType)).build()
            "PATCH" -> builder.patch(body.orEmpty().toRequestBody(jsonMediaType)).build()
            else -> builder.get().build()
        }
        client.newCall(request).execute().use { response ->
            return HttpResponse(response.code, response.body?.string().orEmpty())
        }
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
