package com.sentinelledigital.autoflip

import com.sentinelledigital.autoflip.domain.engine.StockPortfolioEngine
import com.sentinelledigital.autoflip.domain.engine.StockStage
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.Expense
import com.sentinelledigital.autoflip.domain.model.Vehicle
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date
import java.util.concurrent.TimeUnit

class StockPortfolioEngineTest {

    private val now = 1_800_000_000_000L
    private fun daysAgo(days: Long) = Timestamp(Date(now - TimeUnit.DAYS.toMillis(days)))

    @Test
    fun `portfolio separates capital engaged, latent and realized margin`() {
        val vehicles = listOf(
            Vehicle(id = "lead", crmStatus = "NEGOTIATING", askingPrice = 9_000.0, resaleRealistic = 11_000.0),
            Vehicle(id = "stock", crmStatus = "IN_PREP", finalPurchasePrice = 10_000.0, transportCost = 400.0,
                resaleRealistic = 12_900.0, createdAt = daysAgo(60)),
            Vehicle(id = "forsale", crmStatus = "FOR_SALE", finalPurchasePrice = 8_000.0, resaleRealistic = 9_500.0,
                createdAt = daysAgo(10)),
            Vehicle(id = "sold", crmStatus = "SOLD", finalPurchasePrice = 7_000.0, salePrice = 8_600.0, sellingFees = 100.0),
            Vehicle(id = "soldNoPrice", crmStatus = "SOLD", finalPurchasePrice = 7_000.0),
            Vehicle(id = "dropped", crmStatus = "ABANDONED", askingPrice = 5_000.0)
        )
        val expenses = listOf(Expense(vehicleId = "stock", amount = 600.0))

        val p = StockPortfolioEngine.summarize(vehicles, expenses, now)

        assertEquals(1, p.countByStage[StockStage.LEADS])
        assertEquals(2, p.countByStage[StockStage.IN_STOCK])
        assertEquals(2, p.countByStage[StockStage.SOLD])
        assertEquals(1, p.countByStage[StockStage.DROPPED])
        // 10 000 + 400 + 600 logged, plus 8 000.
        assertEquals(19_000.0, p.capitalEngaged, 0.01)
        // (12 900 - 11 000) + (9 500 - 8 000)
        assertEquals(3_400.0, p.latentMargin, 0.01)
        assertEquals(1_500.0, p.realizedMargin, 0.01)
        assertEquals(1, p.soldWithPriceCount)
        assertEquals(35, p.averageDaysInStock)
        assertEquals(listOf("stock"), p.staleVehicleIds)
    }

    @Test
    fun `next action follows the purchase pipeline and stops at the end`() {
        assertEquals(CrmStatus.VISIT_PLANNED, StockPortfolioEngine.nextStatus(CrmStatus.TO_CONTACT))
        assertEquals(CrmStatus.SOLD, StockPortfolioEngine.nextStatus(CrmStatus.FOR_SALE))
        assertNull(StockPortfolioEngine.nextStatus(CrmStatus.SOLD))
        assertNull(StockPortfolioEngine.nextStatus(CrmStatus.ABANDONED))
        assertEquals("Marquer comme acheté", StockPortfolioEngine.nextActionLabel(CrmStatus.NEGOTIATING))
        assertNull(StockPortfolioEngine.averageOrNullForEmpty())
    }

    private fun StockPortfolioEngine.averageOrNullForEmpty(): Int? = summarize(emptyList(), emptyList(), now).averageDaysInStock
}
