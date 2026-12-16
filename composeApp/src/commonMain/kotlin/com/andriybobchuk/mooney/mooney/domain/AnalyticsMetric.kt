package com.andriybobchuk.mooney.mooney.domain

data class AnalyticsMetric(
    val title: String,
    val value: String,
    /** The unformatted amount behind [value], for the card's comparison bars. */
    val currentAmount: Double = 0.0,
    val color: Long,
    val isClickable: Boolean = false,
    /**
     * This month against its trailing averages, shortest window first
     * ("6M avg" then "12M avg"). Empty while the user has no earlier month
     * with data, in which case the card shows the value alone.
     */
    val comparisons: List<MetricComparison> = emptyList(),
    /**
     * Whether a positive delta is good news. Revenue and net income up =
     * green; expenses and taxes up = red. Drives the pill tint.
     */
    val higherIsBetter: Boolean = true
)

/**
 * One "vs NM avg" line on a metric card: the window it covers, how many
 * months in it had data, the per-month average pre-formatted for display,
 * and this month's percent delta against it.
 */
data class MetricComparison(
    val windowMonths: Int,
    val monthsWithData: Int,
    val averageAmount: Double,
    val averageFormatted: String,
    val deltaPercent: Double
)
