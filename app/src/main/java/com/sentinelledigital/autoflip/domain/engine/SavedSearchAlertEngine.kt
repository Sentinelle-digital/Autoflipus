package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

/** How often a saved search is checked in background. Android WorkManager minimum is 15 min. */
@Serializable
enum class AlertFrequency(val label: String, val intervalMinutes: Int) {
    RAPIDE("15 min", 15),
    HORAIRE("1 h", 60),
    SIX_HEURES("6 h", 360),
    QUOTIDIEN("24 h", 1440),
    DESACTIVEE("Désactivé", 0)
}

@Serializable
enum class AlertType(val label: String, val shortLabel: String) {
    NEW_LISTING("Nouvelle annonce", "NOUVEAU"),
    PRICE_DROP("Baisse de prix", "BAISSE"),
    BELOW_MARKET("Sous le prix du marché", "SOUS MARCHÉ"),
    BUDGET_MATCH("Dans le budget cible", "BUDGET")
}

/**
 * Saved sourcing search with its alert rules. Stored locally (SharedPreferences JSON)
 * so the background worker can run it without a signed-in account.
 */
@Serializable
data class SavedSearch(
    val id: String,
    val name: String,
    val query: String,
    val countryFilter: String = "Tous",
    val maxBudget: String = "",
    val includeCommercial: Boolean = true,
    val enabled: Boolean = true,
    val frequency: AlertFrequency = AlertFrequency.HORAIRE,
    val alertOnNewListing: Boolean = true,
    val alertOnPriceDrop: Boolean = true,
    val priceDropMinPercent: Double = 3.0,
    val alertOnBelowMarket: Boolean = true,
    val belowMarketMinPercent: Double = 10.0,
    val alertOnBudget: Boolean = true,
    val targetBudgetEur: Double? = null,
    val targetMarginPercent: Double = 15.0,
    val createdAtMs: Long = 0L,
    /** Only notify "vraies bonnes affaires": at least 10 % under 3+ real comparables, no scam alert. */
    val onlyRealDeals: Boolean = false,
    /** Year, mileage, fuel… kept with the search; empty for searches saved before they existed. */
    val vehicleFilters: VehicleFilters = VehicleFilters()
) {
    fun normalized(): SavedSearch = copy(
        name = name.trim().ifBlank { query.trim().ifBlank { "Recherche sauvegardée" } }.take(60),
        query = query.trim(),
        countryFilter = countryFilter.trim().ifBlank { "Tous" },
        maxBudget = maxBudget.filter(Char::isDigit),
        vehicleFilters = vehicleFilters.normalized(maxBudget),
        frequency = if (frequency == AlertFrequency.DESACTIVEE) AlertFrequency.DESACTIVEE else frequency,
        priceDropMinPercent = priceDropMinPercent.coerceIn(1.0, 50.0),
        belowMarketMinPercent = belowMarketMinPercent.coerceIn(1.0, 50.0),
        targetBudgetEur = targetBudgetEur?.takeIf { it > 0.0 },
        targetMarginPercent = targetMarginPercent.coerceIn(5.0, 50.0)
    )

    val isActive: Boolean get() = enabled && frequency != AlertFrequency.DESACTIVEE
}

/** Last known state of one listing inside a saved search. */
@Serializable
data class TrackedListing(
    val key: String,
    val price: Double = 0.0,
    val title: String = "",
    val url: String = "",
    val sourcePlatform: String = "",
    val originCountry: String = "",
    val firstSeenAtMs: Long = 0L,
    val lastSeenAtMs: Long = 0L,
    /** Dedup fingerprints already notified for this listing (type + url + price). */
    val alertedKeys: List<String> = emptyList()
)

@Serializable
data class SearchAlertState(
    val searchId: String,
    val baselineDone: Boolean = false,
    val listings: Map<String, TrackedListing> = emptyMap(),
    val lastRunAtMs: Long = 0L,
    val lastSuccessAtMs: Long = 0L,
    val lastStatusMessage: String = "",
    val lastError: String = ""
)

@Serializable
data class AlertEvent(
    val id: String,
    val searchId: String,
    val searchName: String,
    val types: List<AlertType>,
    val listingKey: String,
    val listingTitle: String,
    val listingUrl: String,
    val sourcePlatform: String,
    val originCountry: String = "",
    val oldPrice: Double = 0.0,
    val newPrice: Double = 0.0,
    val estimatedMarketPrice: Double? = null,
    val differenceVsMarketPercent: Double? = null,
    val priceDropPercent: Double? = null,
    val message: String,
    val createdAtMs: Long,
    val read: Boolean = false
)

data class SavedSearchFilters(
    val query: String,
    val countryFilter: String,
    val maxBudget: String,
    val includeCommercial: Boolean,
    val vehicleFilters: VehicleFilters = VehicleFilters()
)

data class AlertEvaluation(
    val events: List<AlertEvent>,
    val updatedState: SearchAlertState,
    val newListingsCount: Int,
    val priceDropsCount: Int
)

/**
 * Rules-based alert engine for saved searches.
 * It reuses the Lot 1 listing dedup/freshness and opportunity radar.
 * No alert is invented: every event comes from a canonical listing and a price.
 */
/**
 * Évalue les recherches sauvegardées sur les nouvelles annonces : nouvelle annonce, baisse de
 * prix, opportunité sous le marché et budget cible. Les règles serveur FCM reprennent le même
 * filtre via [com.sentinelledigital.autoflip.data.alerts.ServerAlertSync].
 */
object SavedSearchAlertEngine {

    const val MAX_TRACKED_PER_SEARCH = 600
    private const val OLD_LISTING_RETENTION_MS = 45L * 24L * 3600L * 1000L
    private const val MIN_CREDIBLE_BUDGET_PRICE = 300.0

    fun isDue(search: SavedSearch, state: SearchAlertState, nowMs: Long): Boolean {
        if (!search.isActive) return false
        if (state.lastSuccessAtMs <= 0L) return true
        val intervalMs = search.frequency.intervalMinutes * 60_000L
        return nowMs - state.lastSuccessAtMs >= intervalMs
    }

    /**
     * Picks the due searches for one worker pass, oldest attempt first.
     * Sorting by last attempt (success or failure) makes the selection fair: a search that
     * keeps failing goes to the back of the queue and cannot starve the other searches.
     */
    fun selectDueSearches(
        searches: List<SavedSearch>,
        states: Map<String, SearchAlertState>,
        nowMs: Long,
        maxCount: Int
    ): List<SavedSearch> {
        if (maxCount <= 0) return emptyList()
        return searches
            .map { search -> search to (states[search.id] ?: SearchAlertState(search.id)) }
            .filter { (search, state) -> isDue(search, state, nowMs) }
            .sortedWith(
                compareBy<Pair<SavedSearch, SearchAlertState>> {
                    maxOf(it.second.lastRunAtMs, it.second.lastSuccessAtMs)
                }.thenBy { it.first.createdAtMs }.thenBy { it.first.id }
            )
            .take(maxCount)
            .map { it.first }
    }

    /** Keeps the last success date untouched and records the failed attempt. */
    fun recordFailure(state: SearchAlertState, nowMs: Long, message: String): SearchAlertState =
        state.copy(
            lastRunAtMs = nowMs,
            lastError = message.ifBlank { "Erreur inattendue pendant la vérification." }
        )

    /**
     * Filters used when saving a search. Editing an existing search keeps its own stored
     * filters; only a new search takes the filters currently shown on the screen.
     */
    fun filtersForSave(
        existing: SavedSearch?,
        screenQuery: String,
        screenCountryFilter: String,
        screenMaxBudget: String,
        screenIncludeCommercial: Boolean,
        screenVehicleFilters: VehicleFilters = VehicleFilters()
    ): SavedSearchFilters = if (existing != null) {
        SavedSearchFilters(
            query = existing.query,
            countryFilter = existing.countryFilter,
            maxBudget = existing.maxBudget,
            includeCommercial = existing.includeCommercial,
            vehicleFilters = existing.vehicleFilters
        )
    } else {
        SavedSearchFilters(
            query = screenQuery.trim(),
            countryFilter = screenCountryFilter.trim().ifBlank { "Tous" },
            maxBudget = screenMaxBudget.filter(Char::isDigit),
            includeCommercial = screenIncludeCommercial,
            vehicleFilters = screenVehicleFilters.normalized(screenMaxBudget)
        )
    }

    fun evaluate(
        search: SavedSearch,
        listings: List<LiveWebListing>,
        previousState: SearchAlertState,
        nowMs: Long
    ): AlertEvaluation {
        val rules = search.normalized()
        val previous = previousState.listings
        val baselineMode = !previousState.baselineDone
        val updated = LinkedHashMap(previous)
        val events = mutableListOf<AlertEvent>()
        var newCount = 0
        var dropCount = 0
        val seenNow = mutableSetOf<String>()

        // Deduplicate the input by canonical URL / stable id (first one wins).
        // Only wanted adverts are followed, but the price comparison below keeps every peer.
        rules.vehicleFilters.apply(listings).forEach { listing ->
            val key = listingKey(listing)
            if (key.isBlank() || !seenNow.add(key)) return@forEach
            val price = listing.askingPrice
            val old = previous[key]
            val isNew = old == null && previousState.baselineDone

            val types = mutableListOf<AlertType>()
            // Below-market alerts use REAL peer listings from the same scan (same brand/model,
            // year ±2, mileage within 30 %). At least 3 peers are required, otherwise no claim is made.
            // "Vraies bonnes affaires" use the same rule as the rest of the app (comparables
            // from the resale country, import costs, positive margin): listings must be scored
            // by CommercialOpportunityEngine first. Otherwise the in-scan peer check is used.
            val realDeal = rules.onlyRealDeals && !baselineMode && RealDealEngine.isRealDeal(
                listing, maxOf(rules.belowMarketMinPercent, RealDealEngine.MIN_GAP_PERCENT)
            )
            val checkMarket = rules.alertOnBelowMarket && !rules.onlyRealDeals
            val marketThreshold = rules.belowMarketMinPercent
            val assessment = if (!baselineMode && checkMarket && price > 0.0) {
                findBelowMarketAssessment(listing, key, listings, rules)
            } else null

            var dropPercent: Double? = null
            var oldPrice = old?.price ?: 0.0
            val priceChanged = old != null && price > 0.0 && price != old.price
            val priceDropped = old != null && old.price > 0.0 && price > 0.0 && price < old.price

            if (!baselineMode) {
                if (isNew && rules.alertOnNewListing) types += AlertType.NEW_LISTING
                if (priceDropped && rules.alertOnPriceDrop) {
                    val pct = ((old!!.price - price) / old.price) * 100.0
                    if (pct >= rules.priceDropMinPercent) {
                        dropPercent = pct
                        types += AlertType.PRICE_DROP
                    }
                }
                // Budget and below-market alerts fire on new listings or when the price changes.
                val evaluateValueAlert = isNew || priceChanged
                if (evaluateValueAlert && price > 0.0) {
                    val target = rules.targetBudgetEur
                    if (rules.alertOnBudget && target != null && price >= MIN_CREDIBLE_BUDGET_PRICE && price <= target) {
                        types += AlertType.BUDGET_MATCH
                    }
                    if (realDeal) types += AlertType.BELOW_MARKET
                    if (checkMarket && assessment != null) {
                        val diff = assessment.differenceVsMarketPercent ?: 0.0
                        val risky = assessment.grade == OpportunityGrade.RISQUE_ELEVE || listing.scamRiskLevel == "HIGH"
                        if (!risky && diff >= marketThreshold) {
                            types += AlertType.BELOW_MARKET
                        }
                    }
                }
            }

            // "Vraies bonnes affaires" only: a new advert or a price drop alone is not enough.
            if (rules.onlyRealDeals && AlertType.BELOW_MARKET !in types) types.clear()

            // Dedup: drop types already notified for this listing at the same price.
            val baseAlerted = old?.alertedKeys.orEmpty().filter {
                it.startsWith("NEW_LISTING|") || it.endsWith("|${price.toLong()}")
            }
            val alerted = baseAlerted.toMutableSet()
            val effectiveTypes = types.filter { type ->
                val fingerprint = fingerprint(type, key, price)
                if (fingerprint in alerted) false else {
                    alerted += fingerprint
                    true
                }
            }

            if (effectiveTypes.isNotEmpty()) {
                if (AlertType.NEW_LISTING in effectiveTypes) newCount += 1
                if (AlertType.PRICE_DROP in effectiveTypes) dropCount += 1
                events += buildEvent(
                    search = rules,
                    listing = listing,
                    key = key,
                    types = effectiveTypes,
                    oldPrice = oldPrice,
                    newPrice = price,
                    dropPercent = dropPercent,
                    assessment = assessment,
                    nowMs = nowMs,
                    realDeal = realDeal
                )
            }

            updated[key] = TrackedListing(
                key = key,
                price = if (price > 0.0) price else (old?.price ?: 0.0),
                title = listing.title.take(140),
                url = listing.listingUrl,
                sourcePlatform = listing.sourcePlatform,
                originCountry = listing.originCountry,
                firstSeenAtMs = old?.firstSeenAtMs ?: nowMs,
                lastSeenAtMs = nowMs,
                alertedKeys = alerted.toList().takeLast(24)
            )
        }

        pruneTracked(updated, nowMs)

        val sortedEvents = events.sortedWith(
            compareByDescending<AlertEvent> { eventPriority(it) }
                .thenByDescending { it.priceDropPercent ?: it.differenceVsMarketPercent ?: 0.0 }
                .thenByDescending { it.createdAtMs }
        ).take(25)

        val status = when {
            baselineMode -> "${seenNow.size} annonce(s) enregistrée(s) comme base. Les prochaines alertes détecteront les nouveautés et baisses."
            sortedEvents.isEmpty() -> "${seenNow.size} annonce(s) vérifiée(s), aucune nouvelle alerte."
            else -> "${sortedEvents.size} alerte(s) : $newCount nouvelle(s), $dropCount baisse(s) de prix."
        }

        return AlertEvaluation(
            events = sortedEvents,
            updatedState = previousState.copy(
                searchId = rules.id,
                baselineDone = true,
                listings = updated,
                lastRunAtMs = nowMs,
                lastSuccessAtMs = nowMs,
                lastStatusMessage = status,
                lastError = ""
            ),
            newListingsCount = newCount,
            priceDropsCount = dropCount
        )
    }

    /**
     * Finds comparable listings in the same scan and asks the Lot 1 opportunity radar for an
     * assessment based on their median price. Returns null when fewer than 3 peers exist.
     */
    private fun findBelowMarketAssessment(
        listing: LiveWebListing,
        key: String,
        allListings: List<LiveWebListing>,
        rules: SavedSearch
    ): OpportunityAssessment? {
        val brand = listing.brand.trim()
        val model = listing.model.trim()
        if (brand.isBlank() || model.isBlank()) return null
        if (listing.year !in 1950..2035 || listing.mileageKm <= 0) return null
        val mileageTolerance = maxOf(20_000, (listing.mileageKm * 0.30).toInt())
        val peerPrices = allListings.mapNotNull { other ->
            if (listingKey(other) == key) return@mapNotNull null
            if (other.askingPrice <= 0.0) return@mapNotNull null
            if (!other.brand.trim().equals(brand, ignoreCase = true)) return@mapNotNull null
            if (!other.model.trim().equals(model, ignoreCase = true)) return@mapNotNull null
            if (other.year !in 1950..2035 || kotlin.math.abs(other.year - listing.year) > 2) return@mapNotNull null
            if (other.mileageKm <= 0) return@mapNotNull null
            if (kotlin.math.abs(other.mileageKm - listing.mileageKm) > mileageTolerance) return@mapNotNull null
            other.askingPrice
        }.sorted()
        if (peerPrices.size < 3) return null
        val median = if (peerPrices.size % 2 == 1) {
            peerPrices[peerPrices.size / 2]
        } else {
            (peerPrices[peerPrices.size / 2 - 1] + peerPrices[peerPrices.size / 2]) / 2.0
        }
        val assessment = OpportunityRadarEngine.evaluate(
            askingPrice = listing.askingPrice,
            marketMedianPrice = median,
            comparablesCount = peerPrices.size,
            year = listing.year,
            mileageKm = listing.mileageKm,
            originCountry = listing.originCountry,
            targetMarginPercent = rules.targetMarginPercent
        )
        return assessment.takeIf { it.marketEstimateBasis == "COMPARABLES" }
    }

    fun listingKey(listing: LiveWebListing): String {
        val canonical = ListingDedupEngine.canonicalUrl(listing.listingUrl)
        return canonical.ifBlank {
            if (listing.id.isNotBlank()) "id:${listing.id}" else ""
        }
    }

    private fun fingerprint(type: AlertType, key: String, price: Double): String =
        if (type == AlertType.NEW_LISTING) "NEW_LISTING|$key"
        else "${type.name}|$key|${price.toLong()}"

    private fun eventPriority(event: AlertEvent): Int = when {
        AlertType.PRICE_DROP in event.types -> 4
        AlertType.BELOW_MARKET in event.types -> 3
        AlertType.BUDGET_MATCH in event.types -> 2
        else -> 1
    }

    private fun pruneTracked(tracked: LinkedHashMap<String, TrackedListing>, nowMs: Long) {
        val iterator = tracked.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value.lastSeenAtMs > OLD_LISTING_RETENTION_MS) {
                iterator.remove()
            }
        }
        if (tracked.size > MAX_TRACKED_PER_SEARCH) {
            val toRemove = tracked.size - MAX_TRACKED_PER_SEARCH
            val oldest = tracked.values.sortedBy { it.lastSeenAtMs }.take(toRemove).map { it.key }.toSet()
            oldest.forEach { tracked.remove(it) }
        }
    }

    private fun buildEvent(
        search: SavedSearch,
        listing: LiveWebListing,
        key: String,
        types: List<AlertType>,
        oldPrice: Double,
        newPrice: Double,
        dropPercent: Double?,
        assessment: OpportunityAssessment?,
        nowMs: Long,
        realDeal: Boolean = false
    ): AlertEvent {
        val parts = mutableListOf<String>()
        if (AlertType.PRICE_DROP in types) {
            val pct = dropPercent ?: 0.0
            parts += "Baisse de prix : ${euro(oldPrice)} → ${euro(newPrice)} (${signedPercent(-pct, decimals = 1)})."
        }
        val landedGap = if (realDeal) RealDealEngine.landedGapPercent(listing) else null
        if (AlertType.BELOW_MARKET in types && realDeal && landedGap != null) {
            val importPart = if (listing.importCostEstimate > 0) ", frais d'import (~${euro(listing.importCostEstimate)}) compris" else ""
            parts += "Vraie bonne affaire : ${signedPercent(landedGap)} vs le prix courant de ${listing.comparableCount} annonces similaires à ${euro(listing.marketMedianPrice ?: 0.0)}$importPart."
        } else if (AlertType.BELOW_MARKET in types && assessment?.estimatedMarketPrice != null) {
            val diff = assessment.differenceVsMarketPercent ?: 0.0
            parts += "Sous le prix du marché : ${signedPercent(diff)} vs médiane de ${assessment.comparablesCount} annonce(s) similaire(s) à ${euro(assessment.estimatedMarketPrice)} (à vérifier : état, options, historique)."
        }
        if (AlertType.BUDGET_MATCH in types) {
            val target = search.targetBudgetEur ?: 0.0
            parts += "Prix ${euro(newPrice)} dans votre budget cible ${euro(target)}."
        }
        if (AlertType.NEW_LISTING in types) {
            parts += "Nouvelle annonce détectée."
        }
        if (parts.isEmpty()) parts += "Mise à jour détectée."
        if (newPrice > 0.0) parts += "Prix actuel : ${euro(newPrice)}."
        else parts += "Prix non extrait : à vérifier sur l'annonce."

        val title = listing.title.trim().ifBlank { "Annonce ${listing.sourcePlatform.ifBlank { "auto" }}" }
        val id = "${search.id}|$key|${types.joinToString(",") { it.name }}|${newPrice.toLong()}|$nowMs"

        return AlertEvent(
            id = id,
            searchId = search.id,
            searchName = search.name,
            types = types,
            listingKey = key,
            listingTitle = title.take(140),
            listingUrl = listing.listingUrl,
            sourcePlatform = listing.sourcePlatform,
            originCountry = listing.originCountry,
            oldPrice = oldPrice,
            newPrice = newPrice,
            estimatedMarketPrice = if (realDeal) listing.marketMedianPrice else assessment?.estimatedMarketPrice,
            differenceVsMarketPercent = landedGap ?: assessment?.differenceVsMarketPercent,
            priceDropPercent = dropPercent,
            message = parts.joinToString(" "),
            createdAtMs = nowMs
        )
    }

    private fun euro(value: Double): String =
        "${ProfitabilityEngine.formatEuroInt(value)} €"

    fun signedPercent(value: Double, decimals: Int = 0): String {
        val rounded = if (decimals == 0) value.roundToInt().toString()
        else String.format(Locale.FRANCE, "%.${decimals}f", value)
        return if (value >= 0) "+$rounded %" else "$rounded %"
    }
}
