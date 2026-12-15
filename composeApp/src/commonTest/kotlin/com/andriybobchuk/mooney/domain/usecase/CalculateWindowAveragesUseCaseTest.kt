package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateWindowAveragesUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CalculateWindowAveragesUseCaseTest {

    private val sut = CalculateWindowAveragesUseCase()
    private val selected = MonthKey(2026, 12)

    @Test
    fun `no active months returns nothing`() {
        val result = sut(selected, mapOf(MonthKey(2026, 11) to 100.0), activeMonths = emptySet())

        assertTrue(result.isEmpty())
    }

    @Test
    fun `averages over active months not over months with spend`() {
        // Spent in 2 of the last 6 active months → total / 6, not / 2.
        val active = (6..11).map { MonthKey(2026, it) }.toSet()
        val amounts = mapOf(MonthKey(2026, 11) to 600.0, MonthKey(2026, 9) to 600.0)

        val result = sut(selected, amounts, active, windows = listOf(6))

        assertEquals(1, result.size)
        assertEquals(200.0, result.single().amount, DELTA)
        assertEquals(6, result.single().monthsWithData)
    }

    @Test
    fun `selected month itself is never part of the window`() {
        val active = setOf(selected, MonthKey(2026, 11))
        val amounts = mapOf(selected to 9999.0, MonthKey(2026, 11) to 100.0)

        val result = sut(selected, amounts, active, windows = listOf(6))

        assertEquals(100.0, result.single().amount, DELTA)
        assertEquals(1, result.single().monthsWithData)
    }

    @Test
    fun `months older than the window are excluded`() {
        val active = setOf(MonthKey(2026, 11), MonthKey(2025, 11))
        val amounts = mapOf(MonthKey(2026, 11) to 100.0, MonthKey(2025, 11) to 5000.0)

        val result = sut(selected, amounts, active, windows = listOf(6))

        assertEquals(100.0, result.single().amount, DELTA)
    }

    @Test
    fun `twelve month window reaches back across a year boundary`() {
        val active = setOf(MonthKey(2025, 12), MonthKey(2026, 11))
        val amounts = mapOf(MonthKey(2025, 12) to 300.0, MonthKey(2026, 11) to 100.0)

        val result = sut(selected, amounts, active, windows = listOf(12))

        assertEquals(200.0, result.single().amount, DELTA)
        assertEquals(2, result.single().monthsWithData)
    }

    @Test
    fun `default windows give six and twelve month averages`() {
        val active = (1..11).map { MonthKey(2026, it) }.toSet()
        val amounts = active.associateWith { 100.0 }

        val result = sut(selected, amounts, active)

        assertEquals(listOf(6, 12), result.map { it.windowMonths })
        assertEquals(listOf(6, 11), result.map { it.monthsWithData })
        result.forEach { assertEquals(100.0, it.amount, DELTA) }
    }

    @Test
    fun `longer window is dropped when it adds no new months`() {
        // Only three active months: 6M and 12M would print the same figure.
        val active = (9..11).map { MonthKey(2026, it) }.toSet()
        val amounts = active.associateWith { 50.0 }

        val result = sut(selected, amounts, active)

        assertEquals(1, result.size)
        assertEquals(6, result.single().windowMonths)
        assertEquals(3, result.single().monthsWithData)
    }

    private companion object {
        const val DELTA = 0.0001
    }
}
