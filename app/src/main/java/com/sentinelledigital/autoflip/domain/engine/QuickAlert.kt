package com.sentinelledigital.autoflip.domain.engine

/** What the "M'alerter" button tells the user once the search is saved. */
enum class QuickAlertOutcome(val message: String, val isServerActive: Boolean = false) {
    SERVER_ACTIVE(
        "Alerte activée, le serveur a bien reçu ta recherche. Laisse-lui environ 5 minutes pour démarrer.",
        isServerActive = true
    ),
    PHONE_ONLY_PLAN("Alerte activée sur ton téléphone seulement. Les alertes rapides du serveur sont réservées au forfait Pro."),
    PHONE_ONLY_SIGN_IN("Alerte activée sur ton téléphone seulement. Connecte-toi avec Google dans « Mon espace » pour les alertes rapides."),
    PHONE_ONLY_FULL("Alerte activée sur ton téléphone seulement : il n'y a plus de place pour une alerte rapide. Supprime une ancienne alerte ou réessaie plus tard."),
    PHONE_ONLY_NOT_CONFIGURED("Alerte activée sur ton téléphone seulement : cette version de l'appli n'est pas reliée au serveur."),
    PHONE_ONLY_UNREACHABLE("Alerte activée sur ton téléphone. Le serveur rapide n'a pas répondu, touche « M'alerter » pour réessayer.");

    companion object {
        /** @param status HTTP status for this search, null when the request got no answer. */
        fun from(skipped: Boolean, planBlocked: Boolean, status: Int?): QuickAlertOutcome = when {
            skipped -> PHONE_ONLY_NOT_CONFIGURED
            planBlocked || status == 403 -> PHONE_ONLY_PLAN
            status == 409 -> PHONE_ONLY_FULL
            status == 401 -> PHONE_ONLY_SIGN_IN
            status != null && status in 200..299 -> SERVER_ACTIVE
            else -> PHONE_ONLY_UNREACHABLE
        }
    }
}

/** One-tap version of the saved-search form: watches what is typed on the search screen. */
object QuickAlert {
    fun findExisting(searches: List<SavedSearch>, filters: SavedSearchFilters): SavedSearch? =
        searches.firstOrNull {
            it.query.trim().equals(filters.query, ignoreCase = true) &&
                it.countryFilter.equals(filters.countryFilter, ignoreCase = true) &&
                it.maxBudget == filters.maxBudget &&
                it.includeCommercial == filters.includeCommercial &&
                it.vehicleFilters == filters.vehicleFilters
        }

    /** True when [search] already alerts on every new advert, so the server accepts it. */
    fun alertsOnNewAdverts(search: SavedSearch): Boolean =
        search.isActive && search.alertOnNewListing && !search.onlyRealDeals

    /** Turns [existing] back on, or builds a new search with the same defaults as the full form. */
    fun build(existing: SavedSearch?, filters: SavedSearchFilters, newId: String, nowMs: Long): SavedSearch =
        (
            existing?.copy(
                enabled = true,
                frequency = existing.frequency.takeUnless { it == AlertFrequency.DESACTIVEE } ?: AlertFrequency.HORAIRE,
                alertOnNewListing = true,
                onlyRealDeals = false
            ) ?: SavedSearch(
                id = newId,
                name = listOf(filters.query, filters.vehicleFilters.label()).filter(String::isNotBlank).joinToString(" • "),
                query = filters.query,
                countryFilter = filters.countryFilter,
                maxBudget = filters.maxBudget,
                includeCommercial = filters.includeCommercial,
                vehicleFilters = filters.vehicleFilters,
                alertOnBudget = false,
                createdAtMs = nowMs
            )
            ).normalized()
}
