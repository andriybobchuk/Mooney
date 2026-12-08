package com.andriybobchuk.mooney.mooney.domain

import com.andriybobchuk.mooney.core.data.database.AccountEntity
import com.andriybobchuk.mooney.core.data.database.TransactionEntity


fun Account.toEntity(): AccountEntity = AccountEntity(
    id = id,
    title = title,
    amount = amount,
    currency = currency.name,
    emoji = emoji,
    assetCategory = assetCategoryId,
    isPrimary = isPrimary,
    isLiability = isLiability,
    currentMarketValue = currentMarketValue,
    includeInNetWorth = includeInNetWorth,
    isPrimaryForExpenses = isPrimaryForExpenses,
    isPrimaryForIncome = isPrimaryForIncome,
    lastReconciledAt = lastReconciledAt?.toString(),
    imagePath = imagePath,
    plateCountry = licensePlate?.countryCode,
    plateText = licensePlate?.text
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    subcategoryId = subcategory.id,
    amount = amount,
    accountId = account.id,
    date = date.toString(),
    destinationAmount = destinationAmount,
    description = description,
    addedByAutomation = addedByAutomation
)
