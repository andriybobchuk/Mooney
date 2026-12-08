package com.andriybobchuk.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.monthimport.InvalidReason
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRow
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRowDto
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportTotals
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.CalculateMonthImportTotalsUseCase
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlin.test.Test
import kotlin.test.assertEquals

class CalculateMonthImportTotalsUseCaseTest {

    private val sut = CalculateMonthImportTotalsUseCase()

    private val rows = listOf(
        row(0, TestFixtures.transaction(subcategory = TestFixtures.groceries, amount = 10.0)),
        row(1, TestFixtures.transaction(subcategory = TestFixtures.rent, amount = 2000.0)),
        row(2, TestFixtures.transaction(subcategory = TestFixtures.salary, amount = 500.0)),
        row(3, TestFixtures.transaction(subcategory = TestFixtures.internalTransfer, amount = 300.0)),
        row(4, TestFixtures.transaction(subcategory = TestFixtures.groceries, amount = 7.0), RowStatus.PossibleDuplicate(TestFixtures.transaction(id = 9))),
        MonthImportRow(5, MonthImportRowDto(), transaction = null, status = RowStatus.Invalid(InvalidReason.OUTSIDE_MONTH))
    )

    @Test
    fun `nothing selected gives empty totals`() {
        assertEquals(MonthImportTotals.EMPTY, sut(rows, emptySet()))
    }

    @Test
    fun `sums each type separately for selected rows`() {
        val totals = sut(rows, setOf(0, 1, 2, 3))
        assertEquals(2010.0, totals.expenses, 0.001)
        assertEquals(500.0, totals.income, 0.001)
        assertEquals(300.0, totals.transfers, 0.001)
        assertEquals(4, totals.count)
    }

    @Test
    fun `selected duplicate counts and invalid never counts`() {
        val totals = sut(rows, setOf(4, 5))
        assertEquals(7.0, totals.expenses, 0.001)
        assertEquals(1, totals.count)
    }

    @Test
    fun `selection indices not in rows are ignored`() {
        assertEquals(MonthImportTotals.EMPTY, sut(rows, setOf(42)))
    }

    private fun row(index: Int, tx: Transaction, status: RowStatus = RowStatus.Ready) =
        MonthImportRow(index, MonthImportRowDto(), tx, status)
}
