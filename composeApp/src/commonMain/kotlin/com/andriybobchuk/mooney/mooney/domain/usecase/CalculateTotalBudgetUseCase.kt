package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.Category
import com.andriybobchuk.mooney.mooney.domain.CategoryType

/**
 * Sums the monthly budgets of every expense category shown on the Expenses
 * breakdown — the "best case" total the user has planned for a month.
 *
 * Mirrors the row filter of [LoadCategoriesForSheetTypeUseCase] for
 * [com.andriybobchuk.mooney.mooney.domain.CategorySheetType.OPERATING_COSTS]:
 * general expense categories only (one level under the Expense root),
 * minus the tax group. Unlike that use case it does NOT require spend in
 * the month — a budgeted category with zero transactions still counts,
 * otherwise the total would shrink as the month starts.
 *
 * [excludedCategoryIds] are the rows the user long-pressed out of the
 * breakdown, so the budget total tracks the hero spent total.
 */
class CalculateTotalBudgetUseCase {
    operator fun invoke(
        categories: List<Category>,
        excludedCategoryIds: Set<String> = emptySet()
    ): Double = categories
        .asSequence()
        .filter { it.type == CategoryType.EXPENSE }
        .filter { it.isGeneralCategory() }
        .filter { it.id != TAX_CATEGORY_ID }
        .filter { it.id !in excludedCategoryIds }
        .mapNotNull { it.monthlyLimit }
        .filter { it > 0.0 }
        .sum()

    private companion object {
        const val TAX_CATEGORY_ID = "tax"
    }
}
