package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.marketplace.SourcingCatalogEngine
import com.sentinelledigital.autoflip.domain.marketplace.SourcingCriteria
import com.sentinelledigital.autoflip.domain.model.LiveWebListing
import kotlinx.serialization.Serializable

/** Search-screen filters a saved search keeps, all understood by the alert server. Blank = no filter. */
@Serializable
data class VehicleFilters(
    val minBudget: String = "",
    val minYear: String = "",
    val maxYear: String = "",
    val maxMileageKm: String = "",
    val fuel: String = "",
    val gearbox: String = ""
) {
    /** Drops half-typed or contradictory values, which the server would refuse. */
    fun normalized(maxBudget: String = ""): VehicleFilters {
        val ceiling = positive(maxBudget)
        val from = year(minYear)
        val to = year(maxYear)
        val reversed = from != null && to != null && from > to
        return VehicleFilters(
            minBudget = positive(minBudget)?.takeIf { ceiling == null || it <= ceiling }.asText(),
            minYear = (if (reversed) to else from).asText(),
            maxYear = (if (reversed) from else to).asText(),
            maxMileageKm = positive(maxMileageKm).asText(),
            fuel = fuel.trim().takeUnless { it == "Tous" }.orEmpty(),
            gearbox = gearbox.trim().takeUnless { it == "Toutes" }.orEmpty()
        )
    }

    val isEmpty: Boolean get() = this == VehicleFilters()

    /** Same rules as the search screen, so an alert never brings an advert the screen would hide. */
    fun apply(listings: List<LiveWebListing>): List<LiveWebListing> =
        if (isEmpty) {
            listings
        } else {
            SourcingCatalogEngine.filterAndSort(
                listings,
                SourcingCriteria(
                    minPrice = minBudget,
                    minYear = minYear,
                    maxYear = maxYear,
                    maxMileageKm = maxMileageKm,
                    fuel = fuel.ifBlank { "Tous" },
                    gearbox = gearbox.ifBlank { "Toutes" }
                )
            )
        }

    /** "dès 2018 • ≤ 120000 km • Diesel", or blank without filters. */
    fun label(): String = listOfNotNull(
        minBudget.ifBlank { null }?.let { "≥ $it €" },
        when {
            minYear.isNotBlank() && maxYear.isNotBlank() -> "$minYear à $maxYear"
            minYear.isNotBlank() -> "dès $minYear"
            maxYear.isNotBlank() -> "jusqu'à $maxYear"
            else -> null
        },
        maxMileageKm.ifBlank { null }?.let { "≤ $it km" },
        fuel.ifBlank { null },
        gearbox.ifBlank { null }
    ).joinToString(" • ")

    private fun positive(raw: String): Int? = raw.filter(Char::isDigit).toIntOrNull()?.takeIf { it > 0 }

    private fun year(raw: String): Int? = raw.trim().toIntOrNull()?.takeIf { it in 1950..2039 }

    private fun Int?.asText(): String = this?.toString().orEmpty()
}
