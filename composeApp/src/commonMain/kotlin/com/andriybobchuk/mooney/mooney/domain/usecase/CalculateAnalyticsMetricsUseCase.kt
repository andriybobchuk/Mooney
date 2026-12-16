package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.AnalyticsMetric
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.ExchangeRates
import com.andriybobchuk.mooney.mooney.domain.MetricComparison
import com.andriybobchuk.mooney.mooney.domain.TrailingAverage
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.formatToShortString
import com.andriybobchuk.mooney.mooney.domain.formatWithCommas

/**
 * Builds the four headline cards (Revenue, Taxes, Expenses, Net Income)
 * for the selected month. Each is compared against the trailing per-month
 * averages in [baselines] (shortest window first) rather than against the
 * previous month alone — a single odd month (bonus, car repair) no longer
 * swings every pill.
 */
class CalculateAnalyticsMetricsUseCase(
    private val calculateTaxesUseCase: CalculateTaxesUseCase
) {
    operator fun invoke(
        currentRevenue: Double,
        currentExpenses: Double,
        currentTransactions: List<Transaction>,
        baselines: List<TrailingAverage>,
        baseCurrency: Currency,
        exchangeRates: ExchangeRates
    ): List<AnalyticsMetric> {
        val currentTaxes = calculateTaxesUseCase(currentTransactions, baseCurrency, exchangeRates)
        val currentNetIncome = currentRevenue - currentTaxes - currentExpenses

        return listOf(
            buildMetric(
                title = "Revenue", // allow-hardcoded (internal key, UI maps to Res.string.revenue_title)
                current = currentRevenue,
                averages = baselines.map { it.monthCount to it.revenue },
                baseCurrency = baseCurrency,
                color = 0xFF4CAF50,
                higherIsBetter = true,
                windows = baselines.map { it.windowMonths }
            ),
            buildMetric(
                title = "Taxes",
                current = currentTaxes,
                averages = baselines.map { it.monthCount to it.taxes },
                baseCurrency = baseCurrency,
                color = 0xFFFF9800,
                higherIsBetter = false,
                windows = baselines.map { it.windowMonths }
            ),
            buildMetric(
                title = "Expenses", // allow-hardcoded (internal key)
                current = currentExpenses,
                averages = baselines.map { it.monthCount to it.expenses },
                baseCurrency = baseCurrency,
                color = 0xFFF44336,
                higherIsBetter = false,
                windows = baselines.map { it.windowMonths }
            ),
            buildMetric(
                title = "Net Income", // allow-hardcoded (internal key)
                current = currentNetIncome,
                averages = baselines.map { it.monthCount to it.netIncome },
                baseCurrency = baseCurrency,
                color = 0xFF2196F3,
                higherIsBetter = true,
                windows = baselines.map { it.windowMonths }
            )
        )
    }

    /**
     * One comparison per baseline, in order, except: a zero average is not
     * a usable baseline (first ever month of taxes, say) and is skipped
     * rather than printed as "+∞%"; and a window with the same number of
     * data months as the previous (shorter) one would repeat the same
     * figure, so it is skipped too.
     */
    @Suppress("LongParameterList")
    private fun buildMetric(
        title: String,
        current: Double,
        averages: List<Pair<Int, Double>>,
        windows: List<Int>,
        baseCurrency: Currency,
        color: Long,
        higherIsBetter: Boolean
    ): AnalyticsMetric {
        val comparisons = mutableListOf<MetricComparison>()
        averages.forEachIndexed { index, (monthCount, average) ->
            if (average == 0.0) return@forEachIndexed
            if (comparisons.lastOrNull()?.monthsWithData == monthCount) return@forEachIndexed
            comparisons += MetricComparison(
                windowMonths = windows[index],
                monthsWithData = monthCount,
                averageAmount = average,
                averageFormatted = "${average.formatToShortString()} ${baseCurrency.symbol}",
                deltaPercent = ((current - average) / kotlin.math.abs(average)) * 100
            )
        }
        return AnalyticsMetric(
            title = title,
            value = "${current.formatWithCommas()} ${baseCurrency.symbol}",
            currentAmount = current,
            color = color,
            isClickable = true,
            comparisons = comparisons,
            higherIsBetter = higherIsBetter
        )
    }
}
