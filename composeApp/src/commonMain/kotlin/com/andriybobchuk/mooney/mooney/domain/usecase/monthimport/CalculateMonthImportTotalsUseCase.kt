package com.andriybobchuk.mooney.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRow
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportTotals

/**
 * Sums the rows the user currently has selected. Pure, so the preview can
 * recompute on every toggle without touching the DB.
 */
class CalculateMonthImportTotalsUseCase {

    operator fun invoke(rows: List<MonthImportRow>, selected: Set<Int>): MonthImportTotals {
        var expenses = 0.0
        var income = 0.0
        var transfers = 0.0
        var count = 0
        rows.forEach { row ->
            val tx = row.transaction ?: return@forEach
            if (row.index !in selected || !row.isSelectable) return@forEach
            count++
            when (tx.subcategory.type) {
                CategoryType.EXPENSE -> expenses += tx.amount
                CategoryType.INCOME -> income += tx.amount
                CategoryType.TRANSFER -> transfers += tx.amount
            }
        }
        return MonthImportTotals(expenses = expenses, income = income, transfers = transfers, count = count)
    }
}
