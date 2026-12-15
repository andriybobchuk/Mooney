package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.AnalyticsMetric
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.ExchangeRates
import com.andriybobchuk.mooney.mooney.domain.TrailingAverage
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.formatWithCommas

/**
 * Builds the four headline cards (Revenue, Taxes, Expenses, Net Income)
 * for the selected month. Each is compared against the trailing per-month
 * average in [baseline] rather than against the previous month alone — a
 * single odd month (bonus, car repair) no longer swings every pill.
 */
class CalculateAnalyticsMetricsUseCase(
    private val calculateTaxesUseCase: CalculateTaxesUseCase
) {
    operator fun invoke(
        currentRevenue: Double,
        currentExpenses: Double,
        currentTransactions: List<Transaction>,
        baseline: TrailingAverage?,
        baseCurrency: Currency,
        exchangeRates: ExchangeRates
    ): List<AnalyticsMetric> {
        val currentTaxes = calculateTaxesUseCase(currentTransactions, baseCurrency, exchangeRates)
        val currentNetIncome = currentRevenue - currentTaxes - currentExpenses

        return listOf(
            buildMetric(
                title = "Revenue", // allow-hardcoded (internal key, UI maps to Res.string.revenue_title)
                current = currentRevenue,
                average = baseline?.revenue,
                monthCount = baseline?.monthCount ?: 0,
                baseCurrency = baseCurrency,
                color = 0xFF4CAF50,
                higherIsBetter = true
            ),
            buildMetric(
                title = "Taxes",
                current = currentTaxes,
                average = baseline?.taxes,
                monthCount = baseline?.monthCount ?: 0,
                baseCurrency = baseCurrency,
                color = 0xFFFF9800,
                higherIsBetter = false
            ),
            buildMetric(
                title = "Expenses", // allow-hardcoded (internal key)
                current = currentExpenses,
                average = baseline?.expenses,
                monthCount = baseline?.monthCount ?: 0,
                baseCurrency = baseCurrency,
                color = 0xFFF44336,
                higherIsBetter = false
            ),
            buildMetric(
                title = "Net Income", // allow-hardcoded (internal key)
                current = currentNetIncome,
                average = baseline?.netIncome,
                monthCount = baseline?.monthCount ?: 0,
                baseCurrency = baseCurrency,
                color = 0xFF2196F3,
                higherIsBetter = true
            )
        )
    }

    @Suppress("LongParameterList")
    private fun buildMetric(
        title: String,
        current: Double,
        average: Double?,
        monthCount: Int,
        baseCurrency: Currency,
        color: Long,
        higherIsBetter: Boolean
    ): AnalyticsMetric {
        // A zero average is not a usable baseline (first ever month of
        // taxes, say) — hide the comparison rather than print "+∞%".
        val hasBaseline = average != null && average != 0.0
        val trendPercentage = if (hasBaseline) ((current - average) / kotlin.math.abs(average)) * 100 else 0.0
        return AnalyticsMetric(
            title = title,
            value = "${current.formatWithCommas()} ${baseCurrency.symbol}",
            color = color,
            trendPercentage = trendPercentage,
            isClickable = true,
            averageValueFormatted = if (hasBaseline) "${average.formatWithCommas()} ${baseCurrency.symbol}" else null,
            averageMonthCount = if (hasBaseline) monthCount else 0,
            higherIsBetter = higherIsBetter
        )
    }
}
