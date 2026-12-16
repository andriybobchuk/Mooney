package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.CoreRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The month's total expense budget (see [CalculateTotalBudgetUseCase]) as a
 * flow, so a surface outside the Analytics screen — the Transactions
 * widget's spending-vs-goal chart — follows budget edits live. Emits 0.0
 * while no category has a budget.
 */
class ObserveTotalBudgetUseCase(
    private val repository: CoreRepository,
    private val calculateTotalBudgetUseCase: CalculateTotalBudgetUseCase
) {
    operator fun invoke(): Flow<Double> =
        repository.observeAllCategories()
            .map { calculateTotalBudgetUseCase(it) }
            .distinctUntilChanged()
}
