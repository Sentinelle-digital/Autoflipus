package com.sentinelledigital.autoflip.data.security

import android.content.Context
import android.util.Log
import androidx.work.WorkManager
import com.sentinelledigital.autoflip.data.location.NearMeStore

/**
 * Efface à la déconnexion les données locales liées au compte (recherches sauvegardées, posts de
 * groupes avec numéros de vendeurs, cache de résultats, historique, veille) : le compte suivant
 * sur le même téléphone ne voit rien et ne ré-envoie rien au serveur sous son nom.
 * Le cache de plan par compte (`autoflip_monetization_cache_<uid>`) est déjà isolé par uid.
 */
object UserDataWiper {
    val ACCOUNT_PREFS = listOf(
        "autoflip_saved_searches",
        "autoflip_group_watch",
        "autoflip_community_groups",
        "autoflip_live_watch",
        "autoflip_live_search_cache",
        "autoflip_listing_history",
        "autoflip_followed_listings",
        "autoflip_server_alerts",
        "autoflip_followed_server",
        NearMeStore.PREF_NAME
    )

    private val BACKGROUND_WORK = listOf("autoflip_background_live_watch", "autoflip_followed_listings_check")

    fun wipe(context: Context) {
        val app = context.applicationContext
        ACCOUNT_PREFS.forEach { name ->
            runCatching { app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        }
        NearMeStore.forget()
        runCatching {
            val work = WorkManager.getInstance(app)
            BACKGROUND_WORK.forEach(work::cancelUniqueWork)
        }.onFailure { runCatching { Log.w("UserDataWiper", "Work cancel failed: ${it.javaClass.simpleName}") } }
    }
}
