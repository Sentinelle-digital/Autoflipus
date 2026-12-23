package com.sentinelledigital.autoflip.data.alerts

import com.sentinelledigital.autoflip.domain.engine.CommercialOpportunityEngine
import com.sentinelledigital.autoflip.worker.LiveWatchPrefs
import android.content.Context
import com.sentinelledigital.autoflip.data.marketplace.LiveMarketplaceFetcher
import com.sentinelledigital.autoflip.domain.engine.AlertEvent
import com.sentinelledigital.autoflip.domain.engine.SavedSearch
import com.sentinelledigital.autoflip.domain.engine.SavedSearchAlertEngine
import com.sentinelledigital.autoflip.domain.engine.SearchAlertState
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import kotlinx.coroutines.CancellationException

data class SavedSearchRunOutcome(
    val searchId: String,
    val searchName: String,
    val success: Boolean,
    val events: List<AlertEvent>,
    val listingsFound: Int,
    val statusMessage: String,
    val error: String,
    val retryable: Boolean,
    val baselineJustCreated: Boolean
)

data class SavedSearchRunSummary(
    val outcomes: List<SavedSearchRunOutcome>,
    val alertsPosted: Int
) {
    val hasRetryableFailure: Boolean get() = outcomes.any { it.retryable }
}

/**
 * Executes saved searches with the Lot 1 sourcing engine and turns the result into
 * deduplicated alerts, persisted history and Android notifications.
 * Shared by the background worker and the manual "Lancer maintenant" button.
 */
object SavedSearchAlertRunner {

    /**
     * Runs saved searches that are due at [nowMs]. At most [maxSearchesPerRun] searches
     * are executed per worker pass to stay inside Android background limits.
     */
    suspend fun runDue(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        maxSearchesPerRun: Int = 3
    ): SavedSearchRunSummary {
        val searches = SavedSearchStore.loadSearches(context)
        val states = searches.associate { it.id to SavedSearchStore.loadState(context, it.id) }
        val due = SavedSearchAlertEngine.selectDueSearches(
            searches = searches,
            states = states,
            nowMs = nowMs,
            maxCount = maxSearchesPerRun
        )

        val outcomes = mutableListOf<SavedSearchRunOutcome>()
        var posted = 0
        due.forEach { search ->
            // One search must never stop the others: failures and unexpected errors are
            // caught per search, then the loop continues with the next due search.
            val outcome = try {
                execute(context, search, nowMs)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                val message = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Erreur inattendue pendant la vérification."
                val previous = states[search.id] ?: SearchAlertState(search.id)
                runCatching {
                    SavedSearchStore.saveState(
                        context,
                        SavedSearchAlertEngine.recordFailure(previous, nowMs, message)
                    )
                }
                SavedSearchRunOutcome(
                    searchId = search.id,
                    searchName = search.name,
                    success = false,
                    events = emptyList(),
                    listingsFound = 0,
                    statusMessage = "Échec de la vérification : $message",
                    error = message,
                    retryable = true,
                    baselineJustCreated = false
                )
            }
            outcomes += outcome
            if (outcome.events.isNotEmpty() && outcome.success) {
                posted += runCatching {
                    OfferNotificationManager.showSavedSearchAlerts(context, outcome.events)
                }.getOrDefault(0)
            }
        }
        return SavedSearchRunSummary(outcomes, posted)
    }

    /** Manual run from the UI. Ignores the frequency timer and saves history. */
    suspend fun runNow(
        context: Context,
        searchId: String,
        nowMs: Long = System.currentTimeMillis()
    ): SavedSearchRunOutcome? {
        val search = SavedSearchStore.loadSearches(context).firstOrNull { it.id == searchId } ?: return null
        val outcome = execute(context, search, nowMs)
        if (outcome.success && outcome.events.isNotEmpty()) {
            OfferNotificationManager.showSavedSearchAlerts(context, outcome.events)
        }
        return outcome
    }

    private suspend fun execute(
        context: Context,
        search: SavedSearch,
        nowMs: Long
    ): SavedSearchRunOutcome {
        val rules = search.normalized()
        val previousState = SavedSearchStore.loadState(context, rules.id)
        val result = runCatching {
            LiveMarketplaceFetcher.fetchMultiSiteListings(
                query = rules.query,
                countryFilter = rules.countryFilter,
                maxBudget = rules.maxBudget,
                includeCommercial = rules.includeCommercial
            ).getOrThrow()
        }

        return result.fold(
            onSuccess = { searchResult ->
                // Same scoring as the Sourcing screen: comparables, import costs, region.
                val scored = CommercialOpportunityEngine.annotateAll(
                    searchResult.listings,
                    nowMs = nowMs,
                    targetMarket = LiveWatchPrefs.readTargetMarket(context),
                    region = LiveWatchPrefs.readRegion(context)
                )
                val evaluation = SavedSearchAlertEngine.evaluate(
                    search = rules,
                    listings = scored,
                    previousState = previousState,
                    nowMs = nowMs
                )
                SavedSearchStore.saveState(context, evaluation.updatedState)
                if (evaluation.events.isNotEmpty()) {
                    SavedSearchStore.appendHistory(context, evaluation.events)
                }
                val failedSources = searchResult.sourceReports.count { it.status.name !in listOf("OK", "EMPTY") }
                val suffix = if (failedSources > 0) " ($failedSources source(s) en échec)" else ""
                SavedSearchRunOutcome(
                    searchId = rules.id,
                    searchName = rules.name,
                    success = true,
                    events = evaluation.events,
                    listingsFound = searchResult.listings.size,
                    statusMessage = evaluation.updatedState.lastStatusMessage + suffix,
                    error = "",
                    retryable = false,
                    baselineJustCreated = !previousState.baselineDone
                )
            },
            onFailure = { error ->
                val message = error.localizedMessage
                    ?.takeIf { it.isNotBlank() }
                    ?: "Recherche indisponible (réseau ou sources)."
                val failed = SavedSearchAlertEngine.recordFailure(previousState, nowMs, message)
                SavedSearchStore.saveState(context, failed)
                SavedSearchRunOutcome(
                    searchId = rules.id,
                    searchName = rules.name,
                    success = false,
                    events = emptyList(),
                    listingsFound = 0,
                    statusMessage = "Échec de la vérification : $message",
                    error = message,
                    retryable = true,
                    baselineJustCreated = false
                )
            }
        )
    }
}
