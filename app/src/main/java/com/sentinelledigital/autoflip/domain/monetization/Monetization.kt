package com.sentinelledigital.autoflip.domain.monetization

import com.sentinelledigital.autoflip.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Plans commerciaux de Flipus. Les limites chiffrées vivent dans [PlanCatalog], pas dans
 * l'UI ni dans les moteurs, pour pouvoir changer la politique commerciale sans refonte.
 *
 * Le plan est écrit par le backend de facturation (Stripe, `backend/app/services/billing.py`) dans
 * Firestore `users/{userId}/entitlements/current`. Le client ne fait que lire ce document (règles
 * Firestore : écriture interdite côté client).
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
    LIVE_RADAR("Recherche multi-sites", PlanTier.FREE),
    AI_NEGOTIATION("Messages de négociation IA", PlanTier.PRO),
    LIVE_WATCH("Veille automatique en arrière-plan", PlanTier.PRO),
    REAL_DEAL_ALERTS("Alertes vraies bonnes affaires", PlanTier.PRO),
    AUTO_STOCK_SAVE("Ajout automatique au stock", PlanTier.PRO),
    GROUP_IMPORT("Import groupé d'annonces (groupes, fichiers)", PlanTier.PRO),
    BACKUP_EXPORT("Sauvegarde et export complets", PlanTier.PRO),
    SERVER_ALERTS("Alertes même app fermée", PlanTier.PRO),
    UNLIMITED_SAVED_SEARCHES("Recherches sauvegardées illimitées", PlanTier.PRO),
    FACEBOOK_SOURCES("Facebook Marketplace et groupes publics", PlanTier.BUSINESS),
    MULTI_ACCOUNT("Multi-comptes / équipe", PlanTier.BUSINESS)
}

/**
 * Limites chiffrées d'un plan. 0 signifie « illimité ». Modifier ces valeurs suffit pour changer
 * la politique commerciale sans toucher aux écrans ni aux moteurs.
 */
data class PlanLimits(
    val maxAiAnalysesPerDay: Int,
    val maxSavedSearches: Int,
    val maxLiveSearchesPerDay: Int = 0,
    val maxResultsPerSearch: Int = 0,
    val maxStockVehicles: Int = 0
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

    fun allowsLiveSearch(usedToday: Int): Boolean =
        maxLiveSearchesPerDay <= 0 || usedToday < maxLiveSearchesPerDay

    fun allowsStockVehicle(count: Int): Boolean =
        maxStockVehicles <= 0 || count < maxStockVehicles
}

/** Catalogue des plans. Point unique de réglage des quotas. */
object PlanCatalog {
    val FREE = PlanLimits(
        maxAiAnalysesPerDay = 2,
        maxSavedSearches = 1,
        maxLiveSearchesPerDay = 5,
        maxResultsPerSearch = 10,
        maxStockVehicles = 5
    )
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

/** Offre affichée dans l'espace compte. Le prix débité est celui du serveur (`OFFERS` dans billing.py). */
data class PlanOffer(
    val tier: PlanTier,
    val price: String,
    val perks: List<String>,
    /** Annoncé mais pas encore proposé : la carte affiche « Bientôt » et ne se choisit pas. */
    val comingSoon: Boolean = false,
    /** Identifiant envoyé au serveur pour payer, null si l'offre ne s'achète pas. */
    val productId: String? = null
) {
    /** Prix seul, pour une phrase : « 19,99 € ». */
    val amount: String get() = price.substringBefore(" /")
    val priceLabel: String get() = if (comingSoon) "Bientôt · $price" else price
}

/** Pack de crédits IA affiché dans l'espace compte. */
data class CreditPack(val credits: Int, val price: String) {
    val productId: String get() = "credits_$credits"
}

object OfferCatalog {
    val plans: List<PlanOffer> = listOf(
        PlanOffer(
            PlanTier.FREE, "0 €",
            listOfNotNull(
                "${PlanCatalog.FREE.maxLiveSearchesPerDay} recherches par jour, ${PlanCatalog.FREE.maxResultsPerSearch} résultats visibles",
                "${PlanCatalog.FREE.maxAiAnalysesPerDay} analyses IA par jour".takeIf { BuildConfig.AI_ENABLED },
                "${PlanCatalog.FREE.maxSavedSearches} recherche sauvegardée, ${PlanCatalog.FREE.maxStockVehicles} véhicules en stock",
                "Agent qualité anti-annonces hors sujet"
            )
        ),
        PlanOffer(
            PlanTier.PRO, "19,99 € / mois",
            listOfNotNull(
                "Recherches et résultats illimités",
                "Analyses IA et messages de négociation illimités".takeIf { BuildConfig.AI_ENABLED },
                "Veille auto, alertes même app fermée, vraies bonnes affaires",
                "Stock illimité, import groupé, export complet"
            ),
            productId = "pro_monthly"
        ),
        PlanOffer(
            PlanTier.BUSINESS, "49,99 € / mois",
            listOf(
                "Tout le forfait Pro",
                "Facebook Marketplace et groupes publics",
                "Jusqu'à 3 comptes, travail en équipe"
            ),
            comingSoon = true
        )
    )

    val creditPacks: List<CreditPack> = listOf(CreditPack(20, "4,99 €"), CreditPack(60, "11,99 €"))
}

/** Raison d'afficher l'écran d'offres : fonction réservée ou limite du plan atteinte. */
data class PaywallPrompt(
    val title: String,
    val message: String,
    val requiredTier: PlanTier
) {
    companion object {
        fun forFeature(feature: Feature): PaywallPrompt {
            val offer = OfferCatalog.plans.first { it.tier == feature.minimumPlan }
            val verb = if (offer.comingSoon) "arrivera bientôt avec" else "est inclus dans"
            return PaywallPrompt(
                title = "${feature.label} : forfait ${offer.tier.label}",
                message = "« ${feature.label} » $verb le forfait ${offer.tier.label} (${offer.price}).",
                requiredTier = offer.tier
            )
        }

        fun forLimit(message: String): PaywallPrompt =
            PaywallPrompt(title = "Limite du forfait Gratuit", message = message, requiredTier = PlanTier.PRO)
    }
}

/** Plan actif d'un utilisateur, lu depuis Firestore ou le cache local. */
data class UserEntitlement(
    val tier: PlanTier = PlanTier.FREE,
    /** Fin d'essai gratuit (epoch ms) ; 0 = aucun essai. Un essai actif donne le plan Pro. */
    val trialEndsAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    /** Crédits IA achetés (analyses en plus du quota du jour), ajoutés et décomptés par le serveur. */
    val aiCredits: Int = 0,
    /** Plan payé avec Stripe : le client peut le gérer et le résilier depuis l'application. */
    val paidWithStripe: Boolean = false,
    /** Pro n'est pas encore en vente : l'essai continue après [trialEndsAtMs]. */
    val trialOpenEnded: Boolean = false,
    /** L'essai attend que la personne confirme son adresse e-mail. */
    val trialNeedsEmail: Boolean = false,
    /** Abonnement pris avec des jours gratuits : date du premier paiement, 0 sinon. */
    val firstChargeAtMs: Long = 0L,
    /** Abonnement résilié : Pro s'arrête à cette date, 0 sinon. */
    val subscriptionEndsAtMs: Long = 0L
) {
    fun isTrialActive(nowMs: Long): Boolean =
        tier == PlanTier.FREE && trialEndsAtMs > 0L && (trialOpenEnded || trialEndsAtMs > nowMs)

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

    /** Vrai si la prochaine analyse dépasse le quota du jour et sera payée avec un crédit. */
    fun paysWithCredit(
        entitlement: UserEntitlement,
        usage: UsageCounters,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = entitlement.aiCredits > 0 &&
        !PlanCatalog.limitsFor(entitlement.effectiveTier(nowMs))
            .allowsAiAnalysis(usageToday(usage, nowMs).aiAnalyses)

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
        if (paysWithCredit(entitlement, usage, nowMs)) {
            return QuotaDecision(allowed = true, remaining = entitlement.aiCredits)
        }
        val remaining = limits.remainingAiAnalyses(usedToday)
        if (!limits.allowsAiAnalysis(usedToday)) {
            return QuotaDecision(
                allowed = false,
                message = "Limite du plan ${tier.label} atteinte : $usedToday analyses IA aujourd'hui. " +
                    "Passe à Pro, achète des crédits ou réessaie demain.",
                remaining = 0
            )
        }
        return QuotaDecision(allowed = true, remaining = remaining)
    }

    /** Contrôle la limite de recherches sauvegardées du plan (illimité en Pro). */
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

    /** Recherches manuelles du jour (les relances automatiques ne comptent pas). */
    fun checkLiveSearch(
        entitlement: UserEntitlement,
        searchesToday: Int,
        nowMs: Long = System.currentTimeMillis()
    ): QuotaDecision {
        val tier = entitlement.effectiveTier(nowMs)
        val limits = PlanCatalog.limitsFor(tier)
        if (!limits.allowsLiveSearch(searchesToday)) {
            return QuotaDecision(
                allowed = false,
                message = "Tu as fait tes ${limits.maxLiveSearchesPerDay} recherches gratuites du jour. " +
                    "Passe à Pro pour chercher sans limite, ou reviens demain.",
                remaining = 0
            )
        }
        val remaining = if (limits.maxLiveSearchesPerDay <= 0) null
        else (limits.maxLiveSearchesPerDay - searchesToday).coerceAtLeast(0)
        return QuotaDecision(allowed = true, remaining = remaining)
    }

    fun checkStock(
        entitlement: UserEntitlement,
        stockCount: Int,
        nowMs: Long = System.currentTimeMillis()
    ): QuotaDecision {
        val limits = PlanCatalog.limitsFor(entitlement.effectiveTier(nowMs))
        if (!limits.allowsStockVehicle(stockCount)) {
            return QuotaDecision(
                allowed = false,
                message = "Ton stock gratuit est plein (${limits.maxStockVehicles} véhicules). " +
                    "Supprime un véhicule ou passe à Pro pour un stock illimité.",
                remaining = 0
            )
        }
        return QuotaDecision(allowed = true)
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
