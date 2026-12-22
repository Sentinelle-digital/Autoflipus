package com.sentinelledigital.autoflip.domain.monetization

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Plans commerciaux d'AutoFlip Pro. Les limites chiffrées vivent dans [PlanCatalog], pas dans
 * l'UI ni dans les moteurs, pour pouvoir changer la politique commerciale sans refonte.
 *
 * TODO(billing): le plan réel sera écrit par le backend de facturation (Google Play Billing,
 * RevenueCat ou Stripe) dans Firestore `users/{userId}/entitlements/current`. Le client ne
 * fait que lire ce document (règles Firestore : écriture interdite côté client).
 */
enum class PlanTier(val label: String) {
    FREE("Gratuit"),
    PRO("Pro"),
    BUSINESS("Business");

    companion object {
        fun fromRaw(raw: String?): PlanTier =
            entries.firstOrNull { it.name == raw?.trim()?.uppercase(Locale.ROOT) } ?: FREE
    }
}

/** Fonctions monétisables. Ajouter une valeur ici, puis l'utiliser via [PlanCatalog.canUse]. */
enum class Feature(val label: String, val minimumPlan: PlanTier) {
    AI_LISTING_ANALYSIS("Analyse IA d'annonce", PlanTier.FREE),
    AI_NEGOTIATION("Messages de négociation IA", PlanTier.FREE),
    LIVE_RADAR("Veille live multi-sources", PlanTier.FREE),
    BACKUP_EXPORT("Sauvegarde JSON complète", PlanTier.FREE),
    SERVER_ALERTS("Alertes serveur FCM", PlanTier.PRO),
    UNLIMITED_SAVED_SEARCHES("Recherches sauvegardées illimitées", PlanTier.PRO),
    MULTI_ACCOUNT("Multi-comptes / équipe", PlanTier.BUSINESS)
}

/**
 * Limites chiffrées d'un plan. 0 signifie « illimité ». Modifier ces valeurs suffit pour changer
 * la politique commerciale sans toucher aux écrans ni aux moteurs.
 */
data class PlanLimits(
    val maxAiAnalysesPerDay: Int,
    val maxSavedSearches: Int
) {
    fun allowsAiAnalysis(usedToday: Int): Boolean =
        maxAiAnalysesPerDay <= 0 || usedToday < maxAiAnalysesPerDay

    /** Analyses restantes aujourd'hui, ou null si le plan est illimité. */
    fun remainingAiAnalyses(usedToday: Int): Int? =
        if (maxAiAnalysesPerDay <= 0) null else (maxAiAnalysesPerDay - usedToday).coerceAtLeast(0)

    fun allowsSavedSearch(count: Int): Boolean =
        maxSavedSearches <= 0 || count < maxSavedSearches

    /** Recherches sauvegardées encore disponibles, ou null si le plan est illimité. */
    fun remainingSavedSearches(count: Int): Int? =
        if (maxSavedSearches <= 0) null else (maxSavedSearches - count).coerceAtLeast(0)
}

/** Catalogue des plans. Point unique de réglage des quotas (ex. 5 analyses IA/jour en Gratuit). */
object PlanCatalog {
    val FREE = PlanLimits(maxAiAnalysesPerDay = 5, maxSavedSearches = 3)
    val PRO = PlanLimits(maxAiAnalysesPerDay = 0, maxSavedSearches = 0)
    val BUSINESS = PlanLimits(maxAiAnalysesPerDay = 0, maxSavedSearches = 0)

    fun limitsFor(tier: PlanTier): PlanLimits = when (tier) {
        PlanTier.FREE -> FREE
        PlanTier.PRO -> PRO
        PlanTier.BUSINESS -> BUSINESS
    }

    fun canUse(tier: PlanTier, feature: Feature): Boolean = when (feature.minimumPlan) {
        PlanTier.FREE -> true
        PlanTier.PRO -> tier != PlanTier.FREE
        PlanTier.BUSINESS -> tier == PlanTier.BUSINESS
    }
}

/** Offre affichée dans l'espace compte. Prix indicatifs (ECONOMIE.md), paiement pas encore branché. */
data class PlanOffer(val tier: PlanTier, val price: String, val perks: List<String>)

/** Pack de crédits IA affiché dans l'espace compte. */
data class CreditPack(val credits: Int, val price: String)

object OfferCatalog {
    val plans: List<PlanOffer> = listOf(
        PlanOffer(
            PlanTier.FREE, "0 €",
            listOf(
                "${PlanCatalog.FREE.maxAiAnalysesPerDay} analyses IA par jour",
                "${PlanCatalog.FREE.maxSavedSearches} recherches sauvegardées",
                "Recherche sur tous les sites"
            )
        ),
        PlanOffer(
            PlanTier.PRO, "14,99 € / mois",
            listOf("Analyses IA illimitées", "Recherches sauvegardées illimitées", "Alertes même app fermée")
        ),
        PlanOffer(
            PlanTier.BUSINESS, "49,99 € / mois",
            listOf("Tout le forfait Pro", "Jusqu'à 3 comptes", "Travail en équipe")
        )
    )

    val creditPacks: List<CreditPack> = listOf(CreditPack(20, "2,99 €"), CreditPack(60, "6,99 €"))
}

/** Plan actif d'un utilisateur, lu depuis Firestore ou le cache local. */
data class UserEntitlement(
    val tier: PlanTier = PlanTier.FREE,
    /** Fin d'essai gratuit (epoch ms) ; 0 = aucun essai. Un essai actif donne le plan Pro. */
    val trialEndsAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    /**
     * Crédits IA achetés (analyses en plus du quota du jour). Écrits uniquement par le backend
     * de facturation ; TODO(billing): décompte serveur à chaque analyse au-delà du quota.
     */
    val aiCredits: Int = 0
) {
    fun isTrialActive(nowMs: Long): Boolean = tier == PlanTier.FREE && trialEndsAtMs > nowMs

    fun effectiveTier(nowMs: Long): PlanTier = if (isTrialActive(nowMs)) PlanTier.PRO else tier
}

/** Compteurs d'usage d'une journée (clé UTC `yyyy-MM-dd`). */
data class UsageCounters(
    val dayKey: String = "",
    val aiAnalyses: Int = 0,
    val negotiationDrafts: Int = 0,
    val alertChecks: Int = 0
)

data class QuotaDecision(
    val allowed: Boolean,
    val message: String? = null,
    val remaining: Int? = null
)

/** Décisions d'accès et de quota, sans dépendance Android ni Firestore (testable en JUnit). */
object EntitlementsEngine {
    private fun dayFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun todayKey(nowMs: Long = System.currentTimeMillis()): String =
        dayFormat().format(Date(nowMs))

    /** Remet les compteurs à zéro quand la journée UTC a changé. */
    fun usageToday(usage: UsageCounters, nowMs: Long = System.currentTimeMillis()): UsageCounters {
        val key = todayKey(nowMs)
        return if (usage.dayKey == key) usage else UsageCounters(dayKey = key)
    }

    fun checkAiAnalysis(
        entitlement: UserEntitlement,
        usage: UsageCounters,
        nowMs: Long = System.currentTimeMillis()
    ): QuotaDecision {
        val tier = entitlement.effectiveTier(nowMs)
        if (!PlanCatalog.canUse(tier, Feature.AI_LISTING_ANALYSIS)) {
            return QuotaDecision(
                allowed = false,
                message = "L'analyse IA est réservée aux offres payantes."
            )
        }
        val limits = PlanCatalog.limitsFor(tier)
        val usedToday = usageToday(usage, nowMs).aiAnalyses
        val remaining = limits.remainingAiAnalyses(usedToday)
        if (!limits.allowsAiAnalysis(usedToday)) {
            return QuotaDecision(
                allowed = false,
                message = "Limite du plan ${tier.label} atteinte : $usedToday analyses IA aujourd'hui. " +
                    "Passe à Pro pour continuer ou réessaie demain.",
                remaining = 0
            )
        }
        return QuotaDecision(allowed = true, remaining = remaining)
    }

    /** Contrôle la limite de recherches sauvegardées du plan (3 en Gratuit, illimité en Pro). */
    fun checkSavedSearch(
        entitlement: UserEntitlement,
        savedSearchCount: Int,
        nowMs: Long = System.currentTimeMillis()
    ): QuotaDecision {
        val tier = entitlement.effectiveTier(nowMs)
        val limits = PlanCatalog.limitsFor(tier)
        val count = savedSearchCount.coerceAtLeast(0)
        if (!limits.allowsSavedSearch(count)) {
            return QuotaDecision(
                allowed = false,
                message = "Limite du plan ${tier.label} atteinte : ${limits.maxSavedSearches} recherches sauvegardées. " +
                    "Passe à Pro pour en ajouter plus.",
                remaining = 0
            )
        }
        return QuotaDecision(allowed = true, remaining = limits.remainingSavedSearches(count))
    }

    fun recordAiAnalysis(
        usage: UsageCounters,
        negotiationDraft: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): UsageCounters {
        val today = usageToday(usage, nowMs)
        return today.copy(
            aiAnalyses = today.aiAnalyses + 1,
            negotiationDrafts = today.negotiationDrafts + if (negotiationDraft) 1 else 0
        )
    }
}
