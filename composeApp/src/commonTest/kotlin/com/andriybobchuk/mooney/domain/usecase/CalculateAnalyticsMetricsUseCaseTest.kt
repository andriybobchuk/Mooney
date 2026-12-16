package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.AnalyticsMetric
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.TrailingAverage
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateAnalyticsMetricsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateTaxesUseCase
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CalculateAnalyticsMetricsUseCaseTest {

    private val calculateTaxesUseCase = CalculateTaxesUseCase()
    private val sut = CalculateAnalyticsMetricsUseCase(calculateTaxesUseCase)

    private val sixMonth = TrailingAverage(
        windowMonths = 6,
        monthCount = 6,
        revenue = 4500.0,
        taxes = 450.0,
        expenses = 900.0,
        netIncome = 3150.0
    )
    private val twelveMonth = TrailingAverage(
        windowMonths = 12,
        monthCount = 12,
        revenue = 4000.0,
        taxes = 400.0,
        expenses = 800.0,
        netIncome = 2800.0
    )
    private val baselines = listOf(sixMonth, twelveMonth)

    private fun run(
        revenue: Double = 5000.0,
        expenses: Double = 1000.0,
        transactions: List<Transaction> = emptyList(),
        baselines: List<TrailingAverage> = this.baselines
    ) = sut(
        currentRevenue = revenue,
        currentExpenses = expenses,
        currentTransactions = transactions,
        baselines = baselines,
        baseCurrency = Currency.PLN,
        exchangeRates = TestFixtures.testRates
    )

    private fun List<AnalyticsMetric>.revenueVs12M() = this[0].comparisons.single { it.windowMonths == 12 }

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
    fun `delta is percent above the trailing average`() {
        // Revenue 5000 vs 4000 twelve-month avg → +25%
        assertEquals(25.0, run().revenueVs12M().deltaPercent, 0.001)
    }

    @Test
    fun `delta is negative when below the trailing average`() {
        assertEquals(-25.0, run(revenue = 3000.0).revenueVs12M().deltaPercent, 0.001)
    }

    @Test
    fun `expenses delta uses the expenses average`() {
        // 1200 vs 800 twelve-month avg → +50%
        val expenses = run(expenses = 1200.0)[2].comparisons.single { it.windowMonths == 12 }

        assertEquals(50.0, expenses.deltaPercent, 0.001)
    }

    @Test
    fun `each metric gets one comparison per baseline, shortest window first`() {
        val result = run()

        result.forEach { metric ->
            assertEquals(listOf(6, 12), metric.comparisons.map { it.windowMonths }, "windows on '${metric.title}'")
            assertEquals(listOf(6, 12), metric.comparisons.map { it.monthsWithData }, "months on '${metric.title}'")
        }
        assertTrue(result[0].comparisons[0].averageFormatted.startsWith("4.5k"))
        assertTrue(result[2].comparisons[1].averageFormatted.startsWith("800"))
    }

    @Test
    fun `raw amounts are carried for the comparison bars`() {
        val revenue = run()[0]

        assertEquals(5000.0, revenue.currentAmount, 0.001)
        assertEquals(listOf(4500.0, 4000.0), revenue.comparisons.map { it.averageAmount })
    }

    @Test
    fun `no baselines hides the comparison on every metric`() {
        val result = run(baselines = emptyList())

        result.forEach { metric ->
            assertTrue(metric.comparisons.isEmpty(), "comparisons on '${metric.title}'")
        }
    }

    @Test
    fun `zero average for one metric hides only that metric's comparison`() {
        val noTaxHistory = listOf(sixMonth.copy(taxes = 0.0), twelveMonth.copy(taxes = 0.0))

        val result = run(baselines = noTaxHistory)

        assertTrue(result[1].comparisons.isEmpty())
        assertEquals(2, result[0].comparisons.size)
    }

    @Test
    fun `a window with the same data months as the shorter one is dropped`() {
        // Only four months of history: the 6M and 12M windows see the same
        // four months, so printing both would repeat one number.
        val fourMonths = TrailingAverage(6, 4, 4000.0, 400.0, 800.0, 2800.0)
        val sameFour = fourMonths.copy(windowMonths = 12)

        val result = run(baselines = listOf(fourMonths, sameFour))

        result.forEach { metric ->
            assertEquals(1, metric.comparisons.size, "comparisons on '${metric.title}'")
            assertEquals(4, metric.comparisons.single().monthsWithData)
        }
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
    fun `all metrics render with zero inputs and no baseline`() {
        val result = run(revenue = 0.0, expenses = 0.0, baselines = emptyList())

        assertEquals(4, result.size)
        result.forEach { metric ->
            assertTrue(metric.value.contains("0.00"), "value on '${metric.title}'")
            assertTrue(metric.comparisons.isEmpty(), "comparisons on '${metric.title}'")
        }
    }
}
