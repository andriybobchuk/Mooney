package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.MonthlyMetricSnapshot
import com.andriybobchuk.mooney.mooney.domain.TrailingAverage

/**
 * Per-month averages of the four headline metrics over the last
 * [windowMonths] of [snapshots] (oldest-first, the months BEFORE the
 * selected one — the selected month itself is never part of its own
 * baseline).
 *
 * Months with no transactions at all are left out of the denominator:
 * a user who started tracking four months ago has a 4-month average, not
 * a 12-month one diluted by eight empty months. Null when no month in the
 * window had data.
 */
class CalculateTrailingAverageUseCase {
    operator fun invoke(snapshots: List<MonthlyMetricSnapshot>, windowMonths: Int): TrailingAverage? {
        val active = snapshots.takeLast(windowMonths).filter { it.transactionCount > 0 }
        if (active.isEmpty()) return null
        val n = active.size.toDouble()
        return TrailingAverage(
            windowMonths = windowMonths,
            monthCount = active.size,
            revenue = active.sumOf { it.revenue } / n,
            taxes = active.sumOf { it.taxes } / n,
            expenses = active.sumOf { it.operatingCosts } / n,
            netIncome = active.sumOf { it.netIncome } / n
        )
    }
}
