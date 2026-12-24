package com.sentinelledigital.autoflip.data.monetization

import android.content.Context
import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.sentinelledigital.autoflip.domain.monetization.EntitlementsEngine
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Source du plan utilisateur et des compteurs d'usage.
 *
 * Le paiement passe par [BillingApi] et n'écrit jamais le plan depuis le client : le backend de
 * facturation met à jour `users/{userId}/entitlements/current`, que l'application lit seulement.
 */
interface MonetizationRepository {
    suspend fun currentEntitlement(): UserEntitlement
    suspend fun todayUsage(): UsageCounters
    suspend fun recordAiAnalysis(negotiationDraft: Boolean = false): UsageCounters

    /** Retire un crédit IA côté serveur et renvoie le solde, ou null si ce n'est pas possible. */
    suspend fun consumeAiCredit(): Int? = null

    /** Recherches manuelles du jour (compteur local à l'appareil et au compte). */
    suspend fun liveSearchesToday(): Int = 0

    /** Compte une recherche manuelle et renvoie le total du jour. */
    suspend fun recordLiveSearch(): Int = 0
}

/** Compteur quotidien (jour UTC) dans un fichier de préférences. */
internal class DailyPrefsCounter(
    private val prefs: android.content.SharedPreferences,
    private val name: String,
    private val nowMs: () -> Long
) {
    fun read(): Int = synchronized(prefs) {
        if (prefs.getString("${name}_day", null) != EntitlementsEngine.todayKey(nowMs())) 0
        else prefs.getInt("${name}_count", 0)
    }

    fun increment(): Int = synchronized(prefs) {
        val next = read() + 1
        prefs.edit()
            .putString("${name}_day", EntitlementsEngine.todayKey(nowMs()))
            .putInt("${name}_count", next)
            .apply()
        next
    }
}

/**
 * Mode sans compte : plan Gratuit par défaut et compteurs du jour dans SharedPreferences.
 * Ce stockage est réservé au mode local ; le plan d'un compte cloud n'est jamais écrit ici,
 * donc une déconnexion ne laisse jamais un plan Pro derrière elle.
 */
class LocalMonetizationRepository(
    context: Context,
    private val nowMs: () -> Long = System::currentTimeMillis
) : MonetizationRepository {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val liveSearches = DailyPrefsCounter(prefs, "live_searches", nowMs)

    override suspend fun currentEntitlement(): UserEntitlement = UserEntitlement()

    override suspend fun liveSearchesToday(): Int = liveSearches.read()

    override suspend fun recordLiveSearch(): Int = liveSearches.increment()

    override suspend fun todayUsage(): UsageCounters = synchronized(prefs) { readUsage() }

    override suspend fun recordAiAnalysis(negotiationDraft: Boolean): UsageCounters =
        synchronized(prefs) {
            val updated = EntitlementsEngine.recordAiAnalysis(readUsage(), negotiationDraft, nowMs())
            writeUsage(updated)
            updated
        }

    private fun readUsage(): UsageCounters {
        val day = EntitlementsEngine.todayKey(nowMs())
        if (prefs.getString(KEY_USAGE_DAY, null) != day) return UsageCounters(dayKey = day)
        return UsageCounters(
            dayKey = day,
            aiAnalyses = prefs.getInt(KEY_AI_COUNT, 0),
            negotiationDrafts = prefs.getInt(KEY_NEGOTIATION_COUNT, 0),
            alertChecks = prefs.getInt(KEY_ALERT_COUNT, 0)
        )
    }

    private fun writeUsage(usage: UsageCounters) {
        prefs.edit()
            .putString(KEY_USAGE_DAY, usage.dayKey)
            .putInt(KEY_AI_COUNT, usage.aiAnalyses)
            .putInt(KEY_NEGOTIATION_COUNT, usage.negotiationDrafts)
            .putInt(KEY_ALERT_COUNT, usage.alertChecks)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "autoflip_monetization"
        const val KEY_USAGE_DAY = "usage_day"
        const val KEY_AI_COUNT = "usage_ai_count"
        const val KEY_NEGOTIATION_COUNT = "usage_negotiation_count"
        const val KEY_ALERT_COUNT = "usage_alert_count"
    }
}

/**
 * Cache hors ligne du plan et de l'usage d'un compte cloud, isolé par identifiant utilisateur
 * (fichier de préférences dédié). Le plan en cache expire après [ENTITLEMENT_TTL_MS] pour ne pas
 * garder un Pro obsolète indéfiniment sans réseau.
 */
internal class MonetizationCache(
    context: Context,
    userId: String,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "autoflip_monetization_cache_${userId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)}",
        Context.MODE_PRIVATE
    )

    val liveSearches = DailyPrefsCounter(prefs, "live_searches", nowMs)

    fun readEntitlement(): UserEntitlement? {
        synchronized(prefs) {
            val cachedAt = prefs.getLong(KEY_CACHED_AT, 0L)
            if (cachedAt <= 0L || nowMs() - cachedAt > ENTITLEMENT_TTL_MS) return null
            return UserEntitlement(
                tier = PlanTier.fromRaw(prefs.getString(KEY_PLAN, null)),
                trialEndsAtMs = prefs.getLong(KEY_TRIAL_ENDS_AT, 0L),
                updatedAtMs = prefs.getLong(KEY_ENTITLEMENT_UPDATED_AT, 0L),
                aiCredits = prefs.getInt(KEY_AI_CREDITS, 0),
                trialOpenEnded = prefs.getBoolean(KEY_TRIAL_OPEN_ENDED, false)
            )
        }
    }

    fun storeEntitlement(entitlement: UserEntitlement) {
        synchronized(prefs) {
            prefs.edit()
                .putString(KEY_PLAN, entitlement.tier.name)
                .putLong(KEY_TRIAL_ENDS_AT, entitlement.trialEndsAtMs)
                .putBoolean(KEY_TRIAL_OPEN_ENDED, entitlement.trialOpenEnded)
                .putLong(KEY_ENTITLEMENT_UPDATED_AT, entitlement.updatedAtMs)
                .putInt(KEY_AI_CREDITS, entitlement.aiCredits)
                .putLong(KEY_CACHED_AT, nowMs())
                .apply()
        }
    }

    /** Un document de plan supprimé côté serveur ne doit pas laisser un ancien Pro en cache. */
    fun clearEntitlement() {
        synchronized(prefs) {
            prefs.edit()
                .remove(KEY_PLAN)
                .remove(KEY_TRIAL_ENDS_AT)
                .remove(KEY_TRIAL_OPEN_ENDED)
                .remove(KEY_ENTITLEMENT_UPDATED_AT)
                .remove(KEY_AI_CREDITS)
                .remove(KEY_CACHED_AT)
                .apply()
        }
    }

    fun readUsage(dayKey: String): UsageCounters {
        synchronized(prefs) {
            if (prefs.getString(KEY_USAGE_DAY, null) != dayKey) return UsageCounters(dayKey = dayKey)
            return UsageCounters(
                dayKey = dayKey,
                aiAnalyses = prefs.getInt(KEY_AI_COUNT, 0),
                negotiationDrafts = prefs.getInt(KEY_NEGOTIATION_COUNT, 0),
                alertChecks = prefs.getInt(KEY_ALERT_COUNT, 0)
            )
        }
    }

    fun storeUsage(usage: UsageCounters) {
        synchronized(prefs) {
            prefs.edit()
                .putString(KEY_USAGE_DAY, usage.dayKey)
                .putInt(KEY_AI_COUNT, usage.aiAnalyses)
                .putInt(KEY_NEGOTIATION_COUNT, usage.negotiationDrafts)
                .putInt(KEY_ALERT_COUNT, usage.alertChecks)
                .apply()
        }
    }

    private companion object {
        const val ENTITLEMENT_TTL_MS = 7L * 24 * 60 * 60 * 1000
        const val KEY_PLAN = "plan_tier"
        const val KEY_TRIAL_ENDS_AT = "trial_ends_at_ms"
        const val KEY_TRIAL_OPEN_ENDED = "trial_open_ended"
        const val KEY_ENTITLEMENT_UPDATED_AT = "entitlement_updated_at_ms"
        const val KEY_AI_CREDITS = "entitlement_ai_credits"
        const val KEY_CACHED_AT = "entitlement_cached_at_ms"
        const val KEY_USAGE_DAY = "usage_day"
        const val KEY_AI_COUNT = "usage_ai_count"
        const val KEY_NEGOTIATION_COUNT = "usage_negotiation_count"
        const val KEY_ALERT_COUNT = "usage_alert_count"
    }
}

/**
 * Stockage Firestore quand un compte Google est connecté.
 * - `users/{userId}/entitlements/current` : plan et essai, lecture seule pour le client.
 * - `users/{userId}/usage/{yyyy-MM-dd}` : compteurs du jour, incrémentés par transaction.
 * En cas d'erreur réseau, [MonetizationCache] (propre à ce compte) prend le relais. Un document
 * de plan absent efface le cache ; le serveur ([TrialApi]) donne alors l'essai Pro du nouveau compte.
 */
class FirestoreMonetizationRepository(
    private val db: FirebaseFirestore,
    private val userId: String,
    context: Context,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val billing: BillingApi = BillingApi(),
    private val trial: TrialApi = TrialApi()
) : MonetizationRepository {
    private val cache = MonetizationCache(context, userId, nowMs)

    override suspend fun liveSearchesToday(): Int = cache.liveSearches.read()

    override suspend fun recordLiveSearch(): Int = cache.liveSearches.increment()

    override suspend fun consumeAiCredit(): Int? = billing.consumeCredit()

    override suspend fun currentEntitlement(): UserEntitlement {
        return try {
            val doc = db.collection("users").document(userId)
                .collection("entitlements").document(ENTITLEMENT_DOC)
                .get().await()
            // No document means a new account (or a removed plan): the old cached plan is worth nothing.
            if (!doc.exists()) cache.clearEntitlement()
            val stored = UserEntitlement(
                tier = PlanTier.fromRaw(doc.getString("plan")),
                trialEndsAtMs = doc.getTimestamp("trialEndsAt")?.toDate()?.time ?: 0L,
                updatedAtMs = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                aiCredits = (doc.getLong("aiCredits") ?: 0L).toInt().coerceAtLeast(0),
                paidWithStripe = doc.getString("billingProvider") == "stripe",
                firstChargeAtMs = doc.getTimestamp("firstChargeAt")?.toDate()?.time ?: 0L,
                subscriptionEndsAtMs = doc.getTimestamp("subscriptionEndsAt")?.toDate()?.time ?: 0L
            )
            // The server starts the trial of a new account, and knows whether it goes on.
            val entitlement = if (stored.tier == PlanTier.FREE) {
                stored.withTrial(trial.startOrRead(), cache.readEntitlement())
            } else {
                stored
            }
            cache.storeEntitlement(entitlement)
            entitlement
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            Log.w(TAG, "Entitlement read failed: ${t.javaClass.simpleName}")
            cache.readEntitlement() ?: UserEntitlement()
        }
    }

    override suspend fun todayUsage(): UsageCounters {
        val dayKey = EntitlementsEngine.todayKey(nowMs())
        return try {
            val doc = db.collection("users").document(userId)
                .collection("usage").document(dayKey)
                .get().await()
            val counters = if (!doc.exists()) {
                UsageCounters(dayKey = dayKey)
            } else {
                UsageCounters(
                    dayKey = dayKey,
                    aiAnalyses = (doc.getLong("aiAnalyses") ?: 0L).toInt(),
                    negotiationDrafts = (doc.getLong("negotiationDrafts") ?: 0L).toInt(),
                    alertChecks = (doc.getLong("alertChecks") ?: 0L).toInt()
                )
            }
            cache.storeUsage(counters)
            counters
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            Log.w(TAG, "Usage read failed: ${t.javaClass.simpleName}")
            cache.readUsage(dayKey)
        }
    }

    override suspend fun recordAiAnalysis(negotiationDraft: Boolean): UsageCounters {
        val dayKey = EntitlementsEngine.todayKey(nowMs())
        return try {
            val usageRef = db.collection("users").document(userId)
                .collection("usage").document(dayKey)
            val counters = db.runTransaction { txn ->
                val snapshot = txn.get(usageRef)
                val now = Timestamp.now()
                val aiAnalyses = (snapshot.getLong("aiAnalyses") ?: 0L) + 1L
                val negotiationDrafts = (snapshot.getLong("negotiationDrafts") ?: 0L) +
                    (if (negotiationDraft) 1L else 0L)
                val alertChecks = snapshot.getLong("alertChecks") ?: 0L
                val createdAt = snapshot.getTimestamp("createdAt") ?: now
                txn.set(
                    usageRef,
                    mapOf(
                        "userId" to userId,
                        "dayKey" to dayKey,
                        "aiAnalyses" to aiAnalyses,
                        "negotiationDrafts" to negotiationDrafts,
                        "alertChecks" to alertChecks,
                        "createdAt" to createdAt,
                        "updatedAt" to now
                    )
                )
                UsageCounters(
                    dayKey = dayKey,
                    aiAnalyses = aiAnalyses.toInt(),
                    negotiationDrafts = negotiationDrafts.toInt(),
                    alertChecks = alertChecks.toInt()
                )
            }.await()
            cache.storeUsage(counters)
            counters
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            Log.w(TAG, "Usage write failed: ${t.javaClass.simpleName}")
            val updated = EntitlementsEngine.recordAiAnalysis(
                cache.readUsage(dayKey),
                negotiationDraft,
                nowMs()
            )
            cache.storeUsage(updated)
            updated
        }
    }

    private companion object {
        const val TAG = "Monetization"
        const val ENTITLEMENT_DOC = "current"
    }
}
