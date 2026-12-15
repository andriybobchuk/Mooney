package com.andriybobchuk.mooney.mooney.domain

/**
 * Per-month averages over the trailing window that precedes the selected
 * month. [monthCount] is how many months actually had data — it is what
 * the UI prints in "vs 12M avg", so a newer user sees "vs 4M avg".
 */
data class TrailingAverage(
    val revenue: Double,
    val taxes: Double,
    val expenses: Double,
    val netIncome: Double,
    val monthCount: Int
)
