package com.andriybobchuk.mooney.mooney.domain

data class AnalyticsMetric(
    val title: String,
    val value: String,
    val color: Long,
    /**
     * Percent difference between this month and the trailing average
     * ([averageValueFormatted]). 0.0 when there is no baseline yet.
     */
    val trendPercentage: Double = 0.0,
    val isClickable: Boolean = false,
    /**
     * Pre-formatted per-month trailing average (base currency symbol
     * included) for the "vs 12M avg · 12,345 zł" subtitle. Null when the
     * user has no earlier month with data to average, so the card shows
     * neither subtitle nor pill.
     */
    val averageValueFormatted: String? = null,
    /** Months that went into the average — the N in "vs NM avg". */
    val averageMonthCount: Int = 0,
    /**
     * Whether a positive [trendPercentage] is good news. Revenue and net
     * income up = green; expenses and taxes up = red. Drives the pill tint.
     */
    val higherIsBetter: Boolean = true
)
