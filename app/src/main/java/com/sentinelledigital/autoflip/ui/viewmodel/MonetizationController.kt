package com.sentinelledigital.autoflip.ui.viewmodel

import com.sentinelledigital.autoflip.data.monetization.MonetizationRepository
import com.sentinelledigital.autoflip.domain.monetization.EntitlementsEngine
import com.sentinelledigital.autoflip.domain.monetization.Feature
import com.sentinelledigital.autoflip.domain.monetization.PaywallPrompt
import com.sentinelledigital.autoflip.domain.monetization.PlanCatalog
import com.sentinelledigital.autoflip.domain.monetization.PlanTier
import com.sentinelledigital.autoflip.domain.monetization.UsageCounters
import com.sentinelledigital.autoflip.domain.monetization.UserEntitlement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * État de monétisation du ViewModel : plan effectif, compteurs du jour, quota IA.
 * Extrait d'[AutoFlipViewModel] pour isoler la logique de quota des actions métier.
 * Un [repository] nul désactive les quotas (tests et anciens appels).
 */
internal class MonetizationController(
    private val repository: MonetizationRepository?,
    private val nowMs: () -> Long = System::currentTimeMillis
) {
    private val _entitlementState = MutableStateFlow(UserEntitlement())
    val entitlementState: StateFlow<UserEntitlement> = _entitlementState.asStateFlow()

    private val _usageTodayState = MutableStateFlow(EntitlementsEngine.usageToday(UsageCounters()))
    val usageTodayState: StateFlow<UsageCounters> = _usageTodayState.asStateFlow()

    private val _loadedState = MutableStateFlow(repository == null)
    /** Vrai quand le premier chargement du plan et de l'usage est terminé (ou sans dépôt). */
    val loadedState: StateFlow<Boolean> = _loadedState.asStateFlow()

    private val _liveSearchesToday = MutableStateFlow(0)
    val liveSearchesToday: StateFlow<Int> = _liveSearchesToday.asStateFlow()

    /** Plan effectif ; sans dépôt (tests, anciens appels) aucune limite ne s'applique. */
    fun currentTier(): PlanTier =
        if (repository == null) PlanTier.BUSINESS else _entitlementState.value.effectiveTier(nowMs())

    fun canUse(feature: Feature): Boolean = PlanCatalog.canUse(currentTier(), feature)

    /** Invitation à changer de forfait si la fonction n'est pas incluse, sinon null. */
    fun featureBlock(feature: Feature): PaywallPrompt? =
        if (canUse(feature)) null else PaywallPrompt.forFeature(feature)

    /** Nombre de résultats visibles par recherche (0 = illimité). */
    fun resultsLimit(): Int = PlanCatalog.limitsFor(currentTier()).maxResultsPerSearch

    fun stockBlock(stockCount: Int): PaywallPrompt? {
        if (repository == null) return null
        val decision = EntitlementsEngine.checkStock(_entitlementState.value, stockCount, nowMs())
        return if (decision.allowed) null else PaywallPrompt.forLimit(decision.message.orEmpty())
    }

    /** Vérifie puis compte une recherche manuelle ; renvoie l'invitation Pro si la limite est atteinte. */
    suspend fun consumeLiveSearch(): PaywallPrompt? {
        val repo = repository ?: return null
        return runCatching {
            val used = repo.liveSearchesToday()
            val decision = EntitlementsEngine.checkLiveSearch(_entitlementState.value, used, nowMs())
            if (!decision.allowed) {
                _liveSearchesToday.value = used
                PaywallPrompt.forLimit(decision.message.orEmpty())
            } else {
                _liveSearchesToday.value = repo.recordLiveSearch()
                null
            }
        }.getOrNull()
    }

    private suspend fun refreshState(): Pair<UserEntitlement, UsageCounters>? {
        val repo = repository ?: return null
        val entitlement = repo.currentEntitlement()
        val usage = EntitlementsEngine.usageToday(repo.todayUsage(), nowMs())
        _entitlementState.value = entitlement
        _usageTodayState.value = usage
        _liveSearchesToday.value = runCatching { repo.liveSearchesToday() }.getOrDefault(0)
        return entitlement to usage
    }

    /** Charge le plan et l'usage du jour ; une erreur laisse l'état par défaut (Gratuit). */
    suspend fun load() {
        runCatching { refreshState() }
        _loadedState.value = true
    }

    /** Message de refus si le quota IA du jour est atteint, sinon null. */
    suspend fun checkAiQuotaMessage(): String? {
        if (repository == null) return null
        return runCatching {
            val (entitlement, usage) = refreshState() ?: return@runCatching null
            EntitlementsEngine.checkAiAnalysis(entitlement, usage, nowMs())
                .takeIf { !it.allowed }
                ?.message
        }.getOrNull()
    }

    /**
     * Compte un appel IA réussi (analyse ou brouillon de négociation) : sur le quota du jour, ou
     * sur les crédits achetés quand ce quota est épuisé.
     */
    suspend fun recordAiAnalysis(negotiationDraft: Boolean) {
        val repo = repository ?: return
        if (EntitlementsEngine.paysWithCredit(_entitlementState.value, _usageTodayState.value, nowMs())) {
            val remaining = runCatching { repo.consumeAiCredit() }.getOrNull() ?: return
            _entitlementState.value = _entitlementState.value.copy(aiCredits = remaining)
            return
        }
        runCatching {
            _usageTodayState.value =
                EntitlementsEngine.usageToday(repo.recordAiAnalysis(negotiationDraft), nowMs())
        }
    }
}
