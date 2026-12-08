package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.CoreRepository
import com.andriybobchuk.mooney.mooney.domain.CategoryType

class DeleteTransactionUseCase(
    private val repository: CoreRepository
) {
    private val transferHandler = TransferHandler(repository)

    /** @return true when a transaction with [id] existed and was removed. */
    suspend operator fun invoke(id: Int): Boolean {
        val transaction = repository.getTransactionById(id) ?: return false

        val categoryType = transferHandler.getCategoryType(transaction)

        if (categoryType == CategoryType.TRANSFER) {
            transferHandler.reverseTransferEffect(transaction)
        } else if (categoryType != null) {
            transferHandler.reverseRegularTransactionEffect(transaction, categoryType)
        }

        repository.deleteTransaction(id)
        return true
    }
} 