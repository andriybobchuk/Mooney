package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.MonthlyMetricSnapshot
import com.andriybobchuk.mooney.mooney.domain.Transaction

/**
 * Per-month revenue / taxes / expenses / net income for a window of months,
 * computed from a ledger the caller already holds. The list is bucketed by
 * month once, so a 60-month lifetime window costs one pass over the
 * transactions plus 60 small reductions — not 60 database round trips.
 */
class LoadHistoricalAnalyticsUseCase(
    private val calculateMonthlyAnalyticsUseCase: CalculateMonthlyAnalyticsUseCase,
    private val calculateTaxesUseCase: CalculateTaxesUseCase,
    private val currencyManagerUseCase: CurrencyManagerUseCase
) {
    /**
     * @param anchorMonth the newest month in the returned window. Today for
     *   the standard past-only views; the furthest month with transactions
     *   when the user has planned ahead, so a mix of past and future months.
     *   Result is sorted oldest-first and always has exactly [monthCount]
     *   entries — months without transactions are zero rows.
     */
    operator fun invoke(
        transactions: List<Transaction>,
        anchorMonth: MonthKey,
        monthCount: Int = DEFAULT_MONTHS,
        baseCurrency: Currency
    ): List<MonthlyMetricSnapshot> {
        val exchangeRates = currencyManagerUseCase.getCurrentExchangeRates()
        val byMonth = transactions.groupBy { MonthKey(it.date.year, it.date.monthNumber) }

        return List(monthCount) { offset ->
            val month = anchorMonth.monthsAgo(monthCount - 1 - offset)
            val monthTransactions = byMonth[month].orEmpty()
            val analytics = calculateMonthlyAnalyticsUseCase(
                monthTransactions,
                month.firstDay(),
                month.firstDayOfNextMonth(),
                baseCurrency
            )
            val taxes = calculateTaxesUseCase(analytics.transactions, baseCurrency, exchangeRates)
            MonthlyMetricSnapshot(
                month = month,
                revenue = analytics.totalRevenue,
                taxes = taxes,
                operatingCosts = analytics.totalExpenses,
                netIncome = analytics.totalRevenue - taxes - analytics.totalExpenses,
                transactionCount = analytics.transactions.size
            )
        }
    }

    private companion object {
        const val DEFAULT_MONTHS = 12
    }
}
