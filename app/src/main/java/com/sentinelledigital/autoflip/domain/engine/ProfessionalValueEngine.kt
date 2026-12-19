package com.sentinelledigital.autoflip.domain.engine

import kotlin.math.ceil

data class ProfessionalValueEstimate(
    val valuePerDeal: Double,
    val monthlyTimeValue: Double,
    val monthlySubscriptionFee: Double,
    val estimatedNetValue: Double,
    val dealsToBreakEven: Int
)

/** Break-even calculator driven only by the merchant's own price and time assumptions. */
object ProfessionalValueEngine {
    fun estimate(
        monthlySubscriptionFee: Double,
        dealsPerMonth: Int,
        hoursSavedPerDeal: Double,
        loadedHourlyCost: Double
    ): ProfessionalValueEstimate? {
        if (monthlySubscriptionFee < 0.0 || dealsPerMonth <= 0 || hoursSavedPerDeal <= 0.0 || loadedHourlyCost <= 0.0) return null
        val perDeal = hoursSavedPerDeal * loadedHourlyCost
        val monthlyValue = perDeal * dealsPerMonth
        val breakEven = if (monthlySubscriptionFee == 0.0) 0 else ceil(monthlySubscriptionFee / perDeal).toInt()
        return ProfessionalValueEstimate(
            valuePerDeal = perDeal,
            monthlyTimeValue = monthlyValue,
            monthlySubscriptionFee = monthlySubscriptionFee,
            estimatedNetValue = monthlyValue - monthlySubscriptionFee,
            dealsToBreakEven = breakEven
        )
    }
}
