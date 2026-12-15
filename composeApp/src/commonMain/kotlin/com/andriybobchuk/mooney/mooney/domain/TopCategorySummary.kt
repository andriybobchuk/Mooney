package com.andriybobchuk.mooney.mooney.domain

data class TopCategorySummary(
    val category: Category,
    val amount: Double,
    val formatted: String,
    val percentOfRevenue: String,
    val trendPercentage: Double = 0.0,
    /**
     * How many transactions back this row's amount. Defaults to 0 (= hide
     * the stats line in [CategoryItem]). Only [CalculateSubcategoriesUseCase]
     * populates it today — the top-level breakdown use case leaves it at 0
     * so the main breakdown list stays clean. CategoryItem renders a
     * "N transactions · ~X avg" subtitle only when this is >= 5 so the
     * number is a credible signal rather than noise from a one-off tx.
     */
    val transactionCount: Int = 0,
    /**
     * This category's per-month averages over the trailing 6 and 12 months
     * before the selected month, shortest window first (see
     * [CalculateWindowAveragesUseCase] for the dedup rule). Empty when the
     * caller has no history to offer, so the row just omits the line.
     */
    val trailingAverages: List<WindowAverage> = emptyList()
)
