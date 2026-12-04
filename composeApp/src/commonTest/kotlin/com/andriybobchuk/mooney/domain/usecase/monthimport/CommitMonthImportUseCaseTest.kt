package com.andriybobchuk.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportResult
import com.andriybobchuk.mooney.mooney.domain.usecase.AddTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.DeleteTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.CommitMonthImportUseCase
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class CommitMonthImportUseCaseTest {

    private lateinit var repository: FakeCoreRepository
    private lateinit var sut: CommitMonthImportUseCase
    private val account = TestFixtures.account(id = 1, title = "VeloBank", amount = 1000.0)

    @BeforeTest
    fun setup() = runTest {
        repository = FakeCoreRepository()
        sut = CommitMonthImportUseCase(AddTransactionUseCase(repository), DeleteTransactionUseCase(repository))
        repository.upsertAccount(account)
    }

    @Test
    fun `inserts selected rows and moves the balance`() = runTest {
        val result = sut(
            toInsert = listOf(
                TestFixtures.transaction(subcategory = TestFixtures.groceries, amount = 100.0, account = account),
                TestFixtures.transaction(subcategory = TestFixtures.salary, amount = 50.0, account = account)
            ),
            toRemoveIds = emptyList()
        )

        assertEquals(MonthImportResult(inserted = 2, removed = 0), result)
        assertEquals(950.0, repository.getAccountById(1)!!.amount, 0.001)
        val stored = repository.getAllTransactions().first().filterNotNull()
        assertEquals(2, stored.size)
        assertTrue(stored.all { it.id != 0 })
        assertTrue(stored.none { it.addedByAutomation })
    }

    @Test
    fun `ids that no longer exist are not counted as removed`() = runTest {
        val result = sut(toInsert = emptyList(), toRemoveIds = listOf(999))

        assertEquals(MonthImportResult(inserted = 0, removed = 0), result)
        assertEquals(1000.0, repository.getAccountById(1)!!.amount, 0.001)
    }

    @Test
    fun `removes ticked existing rows reversing their effect before inserting`() = runTest {
        val wrong = TestFixtures.transaction(id = 0, subcategory = TestFixtures.groceries, amount = 86.58, account = account)
        AddTransactionUseCase(repository)(wrong)
        val wrongId = repository.getAllTransactions().first().filterNotNull().single().id
        assertEquals(913.42, repository.getAccountById(1)!!.amount, 0.001)

        val result = sut(
            toInsert = listOf(TestFixtures.transaction(subcategory = TestFixtures.groceries, amount = 101.0, account = account)),
            toRemoveIds = listOf(wrongId, wrongId)
        )

        assertEquals(MonthImportResult(inserted = 1, removed = 1), result)
        assertNull(repository.getTransactionById(wrongId))
        assertEquals(899.0, repository.getAccountById(1)!!.amount, 0.001)
    }

    @Test
    fun `incoming id and automation flag are reset on insert`() = runTest {
        sut(
            toInsert = listOf(
                TestFixtures.transaction(id = 77, amount = 1.0, account = account, date = LocalDate(2026, 11, 3))
                    .copy(addedByAutomation = true)
            ),
            toRemoveIds = emptyList()
        )
        val stored = repository.getAllTransactions().first().filterNotNull().single()
        assertFalse(stored.addedByAutomation)
        assertEquals(1, stored.id)
    }
}
