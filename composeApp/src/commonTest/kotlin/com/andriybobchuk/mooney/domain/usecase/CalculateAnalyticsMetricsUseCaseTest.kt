package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.TrailingAverage
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateAnalyticsMetricsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateTaxesUseCase
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalculateAnalyticsMetricsUseCaseTest {

    private val calculateTaxesUseCase = CalculateTaxesUseCase()
    private val sut = CalculateAnalyticsMetricsUseCase(calculateTaxesUseCase)

    private val baseline = TrailingAverage(
        revenue = 4000.0,
        taxes = 400.0,
        expenses = 800.0,
        netIncome = 2800.0,
        monthCount = 12
    )

    private fun run(
        revenue: Double = 5000.0,
        expenses: Double = 1000.0,
        transactions: List<Transaction> = emptyList(),
        baseline: TrailingAverage? = this.baseline
    ) = sut(
        currentRevenue = revenue,
        currentExpenses = expenses,
        currentTransactions = transactions,
        baseline = baseline,
        baseCurrency = Currency.PLN,
        exchangeRates = TestFixtures.testRates
    )

    @Test
    fun `returns exactly 4 metrics`() {
        assertEquals(4, run().size)
    }

    @Test
    fun `metrics are in correct order - Revenue Taxes Expenses Net Income`() {
        val result = run()

        assertEquals("Revenue", result[0].title)
        assertEquals("Taxes", result[1].title)
        assertEquals("Expenses", result[2].title)
        assertEquals("Net Income", result[3].title)
    }

    @Test
    fun `revenue metric value contains current revenue`() {
        val result = run()

        assertTrue(result[0].value.contains("5,000.00"))
        assertTrue(result[0].value.contains("zł"))
    }

    @Test
    fun `taxes metric is computed from ZUS and PIT transactions`() {
        val transactions = listOf(
            TestFixtures.transaction(subcategory = TestFixtures.zus, amount = 200.0),
            TestFixtures.transaction(subcategory = TestFixtures.pit, amount = 300.0)
        )

        val result = run(transactions = transactions)

        assertTrue(result[1].value.contains("500.00"))
    }

    @Test
    fun `taxes metric is 0 when no tax transactions`() {
        val transactions = listOf(
            TestFixtures.transaction(subcategory = TestFixtures.groceries, amount = 200.0)
        )

        val result = run(transactions = transactions)

        assertTrue(result[1].value.contains("0.00"))
    }

    @Test
    fun `expenses metric uses expenses parameter`() {
        val result = run(expenses = 1500.0)

        assertTrue(result[2].value.contains("1,500.00"))
    }

    @Test
    fun `net income equals revenue minus taxes minus expenses`() {
        // Revenue = 5000, Taxes = 200 + 300 = 500, Expenses = 1000 → 3500
        val transactions = listOf(
            TestFixtures.transaction(subcategory = TestFixtures.zus, amount = 200.0),
            TestFixtures.transaction(subcategory = TestFixtures.pit, amount = 300.0)
        )

        val result = run(transactions = transactions)

        assertTrue(result[3].value.contains("3,500.00"))
    }

    @Test
    fun `trend is percent above the trailing average`() {
        // Revenue 5000 vs 4000 avg → +25%
        assertEquals(25.0, run()[0].trendPercentage, 0.001)
    }

    @Test
    fun `trend is negative when below the trailing average`() {
        assertEquals(-25.0, run(revenue = 3000.0)[0].trendPercentage, 0.001)
    }

    @Test
    fun `expenses trend uses the expenses average`() {
        // 1200 vs 800 avg → +50%
        assertEquals(50.0, run(expenses = 1200.0)[2].trendPercentage, 0.001)
    }

    @Test
    fun `average value and month count are carried onto every metric`() {
        val result = run()

        assertTrue(result[0].averageValueFormatted!!.contains("4,000.00"))
        assertTrue(result[2].averageValueFormatted!!.contains("800.00"))
        result.forEach { assertEquals(12, it.averageMonthCount, "month count on '${it.title}'") }
    }

    @Test
    fun `no baseline hides the comparison on every metric`() {
        val result = run(baseline = null)

        result.forEach { metric ->
            assertEquals(0.0, metric.trendPercentage, 0.001, "trend on '${metric.title}'")
            assertNull(metric.averageValueFormatted, "average on '${metric.title}'")
            assertEquals(0, metric.averageMonthCount)
        }
    }

    @Test
    fun `zero average for one metric hides only that metric's comparison`() {
        val noTaxHistory = baseline.copy(taxes = 0.0)

        val result = run(baseline = noTaxHistory)

        assertNull(result[1].averageValueFormatted)
        assertEquals(0.0, result[1].trendPercentage, 0.001)
        assertTrue(result[0].averageValueFormatted != null)
    }

    @Test
    fun `revenue and net income are higher-is-better, taxes and expenses are not`() {
        val result = run()

        assertTrue(result[0].higherIsBetter)
        assertFalse(result[1].higherIsBetter)
        assertFalse(result[2].higherIsBetter)
        assertTrue(result[3].higherIsBetter)
    }

    @Test
    fun `all 4 metrics are clickable`() {
        run().forEach { metric ->
            assertTrue(metric.isClickable, "Expected metric '${metric.title}' to be clickable")
        }
    }

    @Test
    fun `all metrics are zero when all inputs are zero and there is no baseline`() {
        val result = run(revenue = 0.0, expenses = 0.0, baseline = null)

        assertEquals(4, result.size)
        result.forEach { metric ->
            assertEquals(0.0, metric.trendPercentage, 0.001, "trend on '${metric.title}'")
        }
    }
}
