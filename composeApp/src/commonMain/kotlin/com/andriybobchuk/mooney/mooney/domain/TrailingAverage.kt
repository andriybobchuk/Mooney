package com.andriybobchuk.mooney.mooney.domain

/**
 * Per-month averages of the four headline metrics over the [windowMonths]
 * that precede the selected month. [monthCount] is how many of those months
 * actually had data — the N the UI prints in "NM avg", so a newer user sees
 * "4M avg" instead of a 12-month average diluted by empty months.
 */
data class TrailingAverage(
    val windowMonths: Int,
    val monthCount: Int,
    val revenue: Double,
    val taxes: Double,
    val expenses: Double,
    val netIncome: Double
)

/**
 * One category's per-month average over a trailing window. Same semantics
 * as [TrailingAverage]: [monthsWithData] counts months in the window where
 * the ledger had any transaction at all, not months where this category
 * was spent on, so a category skipped one month still averages correctly.
 */
data class WindowAverage(
    val windowMonths: Int,
    val monthsWithData: Int,
    val amount: Double
)
