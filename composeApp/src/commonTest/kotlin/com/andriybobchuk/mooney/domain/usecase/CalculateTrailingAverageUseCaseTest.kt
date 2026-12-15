package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.MonthlyMetricSnapshot
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateTrailingAverageUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CalculateTrailingAverageUseCaseTest {

    private val sut = CalculateTrailingAverageUseCase()

    @Test
    fun `empty window returns null`() {
        assertNull(sut(emptyList()))
    }

    @Test
    fun `window with only empty months returns null`() {
        val snapshots = listOf(month(1, revenue = 0.0, count = 0), month(2, revenue = 0.0, count = 0))

        assertNull(sut(snapshots))
    }

    @Test
    fun `averages every metric over active months`() {
        val snapshots = listOf(
            month(1, revenue = 1000.0, taxes = 100.0, expenses = 400.0),
            month(2, revenue = 3000.0, taxes = 300.0, expenses = 800.0)
        )

        val result = assertNotNull(sut(snapshots))

        assertEquals(2000.0, result.revenue, DELTA)
        assertEquals(200.0, result.taxes, DELTA)
        assertEquals(600.0, result.expenses, DELTA)
        assertEquals(1200.0, result.netIncome, DELTA)
        assertEquals(2, result.monthCount)
    }

    @Test
    fun `months without transactions are excluded from the denominator`() {
        val snapshots = listOf(
            month(1, revenue = 0.0, count = 0),
            month(2, revenue = 0.0, count = 0),
            month(3, revenue = 900.0),
            month(4, revenue = 1100.0)
        )

        val result = assertNotNull(sut(snapshots))

        assertEquals(1000.0, result.revenue, DELTA)
        assertEquals(2, result.monthCount)
    }

    @Test
    fun `single active month averages to itself`() {
        val result = assertNotNull(sut(listOf(month(1, revenue = 750.0, expenses = 250.0))))

        assertEquals(750.0, result.revenue, DELTA)
        assertEquals(250.0, result.expenses, DELTA)
        assertEquals(1, result.monthCount)
    }

    @Test
    fun `negative net income months pull the average down`() {
        val snapshots = listOf(
            month(1, revenue = 1000.0, expenses = 1500.0),
            month(2, revenue = 1000.0, expenses = 500.0)
        )

        val result = assertNotNull(sut(snapshots))

        assertEquals(0.0, result.netIncome, DELTA)
    }

    private fun month(
        index: Int,
        revenue: Double,
        taxes: Double = 0.0,
        expenses: Double = 0.0,
        count: Int = 5
    ) = MonthlyMetricSnapshot(
        month = MonthKey(2026, index),
        revenue = revenue,
        taxes = taxes,
        operatingCosts = expenses,
        netIncome = revenue - taxes - expenses,
        transactionCount = count
    )

    private companion object {
        const val DELTA = 0.0001
    }
}
