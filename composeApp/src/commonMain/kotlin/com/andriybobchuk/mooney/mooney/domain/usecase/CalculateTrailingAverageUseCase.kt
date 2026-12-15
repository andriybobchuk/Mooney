package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.MonthlyMetricSnapshot
import com.andriybobchuk.mooney.mooney.domain.TrailingAverage

/**
 * Per-month averages of the four headline metrics over a trailing window,
 * the baseline the Analytics cards compare the selected month against.
 *
 * Months with no transactions at all are left out of the denominator:
 * a user who started tracking four months ago has a 4-month average, not
 * a 12-month one diluted by eight empty months. The selected month itself
 * is not part of [snapshots] — callers pass the months BEFORE it.
 */
class CalculateTrailingAverageUseCase {
    operator fun invoke(snapshots: List<MonthlyMetricSnapshot>): TrailingAverage? {
        val active = snapshots.filter { it.transactionCount > 0 }
        if (active.isEmpty()) return null
        val n = active.size.toDouble()
        return TrailingAverage(
            revenue = active.sumOf { it.revenue } / n,
            taxes = active.sumOf { it.taxes } / n,
            expenses = active.sumOf { it.operatingCosts } / n,
            netIncome = active.sumOf { it.netIncome } / n,
            monthCount = active.size
        )
    }
}
