package com.andriybobchuk.mooney.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportResult
import com.andriybobchuk.mooney.mooney.domain.usecase.AddTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.DeleteTransactionUseCase

/**
 * Applies a confirmed preview: removes the existing transactions the user
 * ticked, then inserts the selected rows. Both go through the regular use
 * cases so account balances move exactly as if the user had typed them.
 * Removals run first so a replaced row never double-counts in between.
 */
class CommitMonthImportUseCase(
    private val addTransaction: AddTransactionUseCase,
    private val deleteTransaction: DeleteTransactionUseCase
) {

    suspend operator fun invoke(toInsert: List<Transaction>, toRemoveIds: Collection<Int>): MonthImportResult {
        var removed = 0
        toRemoveIds.distinct().forEach { id ->
            if (deleteTransaction(id)) removed++
        }
        var inserted = 0
        toInsert.forEach { tx ->
            addTransaction(tx.copy(id = 0, addedByAutomation = false))
            inserted++
        }
        return MonthImportResult(inserted = inserted, removed = removed)
    }
}
