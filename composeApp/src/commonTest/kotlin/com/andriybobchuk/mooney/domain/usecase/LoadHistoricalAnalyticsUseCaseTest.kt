package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateMonthlyAnalyticsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateTaxesUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.GetTransactionsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.LoadHistoricalAnalyticsUseCase
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LoadHistoricalAnalyticsUseCaseTest {

    private val currencyManager = TestFixtures.currencyManager()
    private val sut = LoadHistoricalAnalyticsUseCase(
        calculateMonthlyAnalyticsUseCase = CalculateMonthlyAnalyticsUseCase(
            GetTransactionsUseCase(FakeCoreRepository()),
            currencyManager
        ),
        calculateTaxesUseCase = CalculateTaxesUseCase(),
        currencyManagerUseCase = currencyManager
    )

    @BeforeTest
    fun setup() = runTest { currencyManager.refreshExchangeRates() }

    @Test
    fun `returns exactly monthCount rows oldest first ending at the anchor`() {
        val result = sut(emptyList(), anchorMonth = MonthKey(2026, 3), monthCount = 4, baseCurrency = Currency.PLN)

        assertEquals(
            listOf(MonthKey(2025, 12), MonthKey(2026, 1), MonthKey(2026, 2), MonthKey(2026, 3)),
            result.map { it.month }
        )
    }

    @Test
    fun `months without transactions are zero rows not gaps`() {
        val transactions = listOf(
            TestFixtures.transaction(id = 1, subcategory = TestFixtures.salary, amount = 1000.0, date = LocalDate(2026, 3, 5))
        )

        val result = sut(transactions, anchorMonth = MonthKey(2026, 3), monthCount = 3, baseCurrency = Currency.PLN)

        assertEquals(listOf(0, 0, 1), result.map { it.transactionCount })
        assertEquals(listOf(0.0, 0.0, 1000.0), result.map { it.revenue })
    }

    @Test
    fun `each month sums only its own transactions`() {
        val transactions = listOf(
            TestFixtures.transaction(id = 1, subcategory = TestFixtures.salary, amount = 1000.0, date = LocalDate(2026, 2, 5)),
            TestFixtures.transaction(id = 2, subcategory = TestFixtures.groceries, amount = 300.0, date = LocalDate(2026, 2, 20)),
            TestFixtures.transaction(id = 3, subcategory = TestFixtures.groceries, amount = 50.0, date = LocalDate(2026, 3, 1))
        )

        val result = sut(transactions, anchorMonth = MonthKey(2026, 3), monthCount = 2, baseCurrency = Currency.PLN)

        val february = result[0]
        assertEquals(1000.0, february.revenue, DELTA)
        assertEquals(300.0, february.operatingCosts, DELTA)
        assertEquals(700.0, february.netIncome, DELTA)
        val march = result[1]
        assertEquals(50.0, march.operatingCosts, DELTA)
        assertEquals(-50.0, march.netIncome, DELTA)
    }

    @Test
    fun `transactions outside the window are ignored`() {
        val transactions = listOf(
            TestFixtures.transaction(id = 1, subcategory = TestFixtures.salary, amount = 9999.0, date = LocalDate(2025, 1, 5)),
            TestFixtures.transaction(id = 2, subcategory = TestFixtures.salary, amount = 9999.0, date = LocalDate(2026, 4, 5))
        )

        val result = sut(transactions, anchorMonth = MonthKey(2026, 3), monthCount = 2, baseCurrency = Currency.PLN)

        assertEquals(0.0, result.sumOf { it.revenue }, DELTA)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
