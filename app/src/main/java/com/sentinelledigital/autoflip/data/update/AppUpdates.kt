package com.sentinelledigital.autoflip.data.update

import android.content.Context
import com.sentinelledigital.autoflip.BuildConfig
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

data class AppUpdate(val versionCode: Int, val versionName: String, val url: String)

/**
 * Avis de nouvelle version pour l'APK téléchargé hors du Play Store. GitHub publie `version.json`
 * à côté de chaque APK (voir build-apk.yml), donc l'avis suit toujours le fichier disponible.
 */
object AppUpdates {
    internal const val FEED_URL =
        "https://github.com/Sentinelle-digital/Autoflipus/releases/download/latest-apk/version.json"

    /** Seules pages que l'avis peut ouvrir, quoi que dise le fichier reçu. */
    private val ALLOWED_PAGES = setOf(
        "https://flipus.be/telecharger",
        "https://github.com/Sentinelle-digital/Autoflipus/releases/download/latest-apk/Flipus.apk"
    )
    private const val PREFS_NAME = "autoflip_updates"
    private const val KEY_SNOOZED_UNTIL = "snoozed_until_ms"
    private const val SNOOZE_MS = 24L * 60 * 60 * 1000

    /** Le Play Store fait ses propres mises à jour et interdit d'en proposer d'autres. */
    val isEnabled: Boolean get() = BuildConfig.DIRECT_DOWNLOAD && !BuildConfig.DEBUG

    /** Version plus récente que celle installée, ou null (à jour, hors ligne, réponse illisible). */
    suspend fun findNewer(
        installed: Int = BuildConfig.VERSION_CODE,
        client: OkHttpClient = ServerAlertSync.defaultClient()
    ): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            client.newCall(Request.Builder().url(FEED_URL).build()).execute().use { response ->
                if (response.isSuccessful) parse(response.body?.string().orEmpty(), installed) else null
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
    }

    internal fun parse(body: String, installed: Int): AppUpdate? = runCatching {
        val fields = Json.parseToJsonElement(body).jsonObject
        val code = fields["versionCode"]?.jsonPrimitive?.intOrNull ?: return null
        val url = fields["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (code <= installed || url !in ALLOWED_PAGES) return null
        AppUpdate(code, fields["versionName"]?.jsonPrimitive?.contentOrNull.orEmpty(), url)
    }.getOrNull()

    fun isSnoozed(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < prefs(context).getLong(KEY_SNOOZED_UNTIL, 0L)

    /** « Plus tard » : l'avis ne revient pas avant demain. Il reste visible dans « Compte ». */
    fun snooze(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_SNOOZED_UNTIL, nowMs + SNOOZE_MS).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
