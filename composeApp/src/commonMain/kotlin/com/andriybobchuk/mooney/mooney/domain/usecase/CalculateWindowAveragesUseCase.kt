package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.WindowAverage

/**
 * Trailing per-month averages of one series (a category's spend, say) over
 * several windows ending right before [selectedMonth].
 *
 * @param monthlyAmounts base-currency total per month for the series; months
 *   with nothing spent may simply be absent.
 * @param activeMonths months in which the ledger had ANY transaction — the
 *   denominator. A month the user tracked but spent nothing on this
 *   category still counts; a month before they started using the app does
 *   not.
 * @param windows window lengths in months, shortest first.
 *
 * A window whose active-month count equals the previous (shorter) window's
 * is dropped: with only four months of history "6M avg" and "12M avg" would
 * print the same number twice.
 */
class CalculateWindowAveragesUseCase {
    operator fun invoke(
        selectedMonth: MonthKey,
        monthlyAmounts: Map<MonthKey, Double>,
        activeMonths: Set<MonthKey>,
        windows: List<Int> = DEFAULT_WINDOWS
    ): List<WindowAverage> {
        val selectedOrdinal = selectedMonth.ordinal()
        val result = mutableListOf<WindowAverage>()
        for (window in windows) {
            val inWindow: (MonthKey) -> Boolean = { m -> (selectedOrdinal - m.ordinal()) in 1..window }
            val monthsWithData = activeMonths.count(inWindow)
            val addsNothing = monthsWithData == 0 || result.lastOrNull()?.monthsWithData == monthsWithData
            if (!addsNothing) {
                val total = monthlyAmounts.filterKeys(inWindow).values.sum()
                result += WindowAverage(
                    windowMonths = window,
                    monthsWithData = monthsWithData,
                    amount = total / monthsWithData
                )
            }
        }
        return result
    }

    private fun MonthKey.ordinal(): Int = year * MONTHS_PER_YEAR + month

    companion object {
        val DEFAULT_WINDOWS = listOf(6, 12)
        private const val MONTHS_PER_YEAR = 12
    }
}
