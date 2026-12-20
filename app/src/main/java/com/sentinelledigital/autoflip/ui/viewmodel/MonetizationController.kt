package com.sentinelledigital.autoflip.ui.viewmodel

import com.sentinelledigital.autoflip.data.monetization.MonetizationRepository
import com.sentinelledigital.autoflip.domain.monetization.EntitlementsEngine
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

    private suspend fun refreshState(): Pair<UserEntitlement, UsageCounters>? {
        val repo = repository ?: return null
        val entitlement = repo.currentEntitlement()
        val usage = EntitlementsEngine.usageToday(repo.todayUsage(), nowMs())
        _entitlementState.value = entitlement
        _usageTodayState.value = usage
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

    /** Incrémente le compteur après un appel IA réussi (analyse ou brouillon de négociation). */
    suspend fun recordAiAnalysis(negotiationDraft: Boolean) {
        val repo = repository ?: return
        runCatching {
            _usageTodayState.value =
                EntitlementsEngine.usageToday(repo.recordAiAnalysis(negotiationDraft), nowMs())
        }
    }
}
