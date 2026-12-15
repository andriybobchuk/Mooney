package com.andriybobchuk.mooney.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.CategorySheetType
import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.CoreRepository
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.ExchangeRates
import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.TopCategorySummary
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.formatWithCommas

class LoadCategoriesForSheetTypeUseCase(
    private val repository: CoreRepository,
    private val calculateWindowAveragesUseCase: CalculateWindowAveragesUseCase
) {

    /**
     * @param trailingTransactions the ledger for the months BEFORE
     *   [selectedMonth] (any span; only the last 12 months are used) — feeds
     *   each row's 6M / 12M averages. Pass an empty list to skip them.
     */
    @Suppress("LongParameterList")
    operator fun invoke(
        sheetType: CategorySheetType,
        currentTransactions: List<Transaction>,
        previousMonthTransactions: List<Transaction>,
        baseCurrency: Currency,
        exchangeRates: ExchangeRates,
        selectedMonth: MonthKey? = null,
        trailingTransactions: List<Transaction> = emptyList()
    ): List<TopCategorySummary> {
        val allCategories = repository.getAllCategories()
        val activeTrailingMonths = trailingTransactions.map { it.monthKey() }.toSet()
        val relevantCategories = when (sheetType) {
            CategorySheetType.REVENUE -> allCategories.filter { category ->
                category.type == CategoryType.INCOME &&
                    category.parent?.parent == null &&
                    category.parent != null
            }
            CategorySheetType.TAXES -> repository.getSubcategories("tax")
            CategorySheetType.OPERATING_COSTS -> {
                allCategories.filter { category ->
                    category.type == CategoryType.EXPENSE &&
                        category.parent?.parent == null &&
                        category.parent != null &&
                        category.id != "tax"
                }
            }
        }

        return relevantCategories.mapNotNull { category ->
            val categoryTransactions = currentTransactions.filter { transaction ->
                transaction.subcategory == category || transaction.subcategory.parent == category
            }

            val currentAmount = categoryTransactions.sumOf {
                exchangeRates.convert(it.amount, it.account.currency, baseCurrency)
            }

            val previousCategoryTransactions = previousMonthTransactions.filter { transaction ->
                transaction.subcategory == category || transaction.subcategory.parent == category
            }

            val previousAmount = previousCategoryTransactions.sumOf {
                exchangeRates.convert(it.amount, it.account.currency, baseCurrency)
            }

            val trendPercentage = if (previousAmount != 0.0) {
                ((currentAmount - previousAmount) / previousAmount) * 100
            } else if (currentAmount > 0) {
                100.0
            } else {
                0.0
            }

            if (currentAmount > 0) {
                TopCategorySummary(
                    category = category,
                    amount = currentAmount,
                    formatted = "${currentAmount.formatWithCommas()} ${baseCurrency.symbol}",
                    percentOfRevenue = "",
                    trendPercentage = trendPercentage,
                    trailingAverages = if (selectedMonth == null) {
                        emptyList()
                    } else {
                        calculateWindowAveragesUseCase(
                            selectedMonth = selectedMonth,
                            monthlyAmounts = trailingTransactions
                                .filter { it.subcategory == category || it.subcategory.parent == category }
                                .groupBy { it.monthKey() }
                                .mapValues { (_, txs) ->
                                    txs.sumOf { exchangeRates.convert(it.amount, it.account.currency, baseCurrency) }
                                },
                            activeMonths = activeTrailingMonths
                        )
                    }
                )
            } else {
                null
            }
        }.sortedByDescending { it.amount }
    }

    private fun Transaction.monthKey() = MonthKey(date.year, date.monthNumber)
}
