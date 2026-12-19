package com.sentinelledigital.autoflip.domain.engine

import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Vehicle
import java.util.concurrent.TimeUnit

/** Four business stages that group the eight CRM statuses for a quick read of the stock. */
enum class StockStage(val label: String, val statuses: Set<CrmStatus>) {
    LEADS("Pistes", setOf(CrmStatus.TO_CONTACT, CrmStatus.VISIT_PLANNED, CrmStatus.NEGOTIATING)),
    IN_STOCK("En stock", setOf(CrmStatus.PURCHASED, CrmStatus.IN_PREP, CrmStatus.FOR_SALE)),
    SOLD("Vendus", setOf(CrmStatus.SOLD)),
    DROPPED("Abandonnés", setOf(CrmStatus.ABANDONED));

    companion object {
        fun of(status: CrmStatus): StockStage = when (status) {
            CrmStatus.TO_CONTACT, CrmStatus.VISIT_PLANNED, CrmStatus.NEGOTIATING -> LEADS
            CrmStatus.PURCHASED, CrmStatus.IN_PREP, CrmStatus.FOR_SALE -> IN_STOCK
            CrmStatus.SOLD -> SOLD
            CrmStatus.ABANDONED -> DROPPED
        }
    }
}

data class StockPortfolio(
    val countByStage: Map<StockStage, Int>,
    /** Purchase price plus logged costs for vehicles bought but not yet sold. */
    val capitalEngaged: Double,
    /** Realistic net margin still to be earned on vehicles in stock that have a resale estimate. */
    val latentMargin: Double,
    /** Net margin on sold vehicles that have a recorded sale price. */
    val realizedMargin: Double,
    val soldWithPriceCount: Int,
    /** Average days since the vehicle was added, for vehicles in stock with a creation date. */
    val averageDaysInStock: Int?,
    /** Vehicles in stock for more than [StockPortfolioEngine.STALE_DAYS] days. */
    val staleVehicleIds: List<String>
)

object StockPortfolioEngine {
    const val STALE_DAYS = 45

    private val pipeline = listOf(
        CrmStatus.TO_CONTACT, CrmStatus.VISIT_PLANNED, CrmStatus.NEGOTIATING,
        CrmStatus.PURCHASED, CrmStatus.IN_PREP, CrmStatus.FOR_SALE, CrmStatus.SOLD
    )

    fun nextStatus(status: CrmStatus): CrmStatus? {
        val index = pipeline.indexOf(status)
        return if (index < 0 || index == pipeline.lastIndex) null else pipeline[index + 1]
    }

    fun nextActionLabel(status: CrmStatus): String? = when (nextStatus(status)) {
        CrmStatus.VISIT_PLANNED -> "Planifier la visite"
        CrmStatus.NEGOTIATING -> "Passer en négociation"
        CrmStatus.PURCHASED -> "Marquer comme acheté"
        CrmStatus.IN_PREP -> "Lancer la préparation"
        CrmStatus.FOR_SALE -> "Mettre en vente"
        CrmStatus.SOLD -> "Marquer comme vendu"
        else -> null
    }

    fun summarize(
        vehicles: List<Vehicle>,
        expenses: List<Expense>,
        nowMs: Long = System.currentTimeMillis()
    ): StockPortfolio {
        val expensesByVehicle = expenses.groupBy { it.vehicleId }
        var capital = 0.0
        var latent = 0.0
        var realized = 0.0
        var soldWithPrice = 0
        val ages = mutableListOf<Long>()
        val stale = mutableListOf<String>()

        vehicles.forEach { v ->
            val report = ProfitabilityEngine.calculate(v, expensesByVehicle[v.id].orEmpty())
            when (StockStage.of(v.statusEnum)) {
                StockStage.IN_STOCK -> {
                    capital += report.totalCost
                    // Without the merchant's own resale estimate the margin is a heuristic: keep it out of the total.
                    if (v.resaleRealistic > 0.0) latent += report.realistic.netMargin
                    v.createdAt?.toDate()?.time?.let { created ->
                        val days = TimeUnit.MILLISECONDS.toDays((nowMs - created).coerceAtLeast(0L))
                        ages += days
                        if (days > STALE_DAYS) stale += v.id
                    }
                }
                StockStage.SOLD -> v.salePrice?.takeIf { it > 0.0 }?.let { sale ->
                    realized += sale - report.totalCost - report.sellingFees
                    soldWithPrice++
                }
                else -> Unit
            }
        }

        return StockPortfolio(
            countByStage = StockStage.entries.associateWith { stage -> vehicles.count { StockStage.of(it.statusEnum) == stage } },
            capitalEngaged = capital,
            latentMargin = latent,
            realizedMargin = realized,
            soldWithPriceCount = soldWithPrice,
            averageDaysInStock = if (ages.isEmpty()) null else ages.average().toInt(),
            staleVehicleIds = stale
        )
    }
}
