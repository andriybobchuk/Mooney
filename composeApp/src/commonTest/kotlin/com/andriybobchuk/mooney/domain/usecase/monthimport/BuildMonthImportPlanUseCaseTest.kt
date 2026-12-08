package com.andriybobchuk.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.monthimport.InvalidReason
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportFile
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRowDto
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.BuildMonthImportPlanUseCase
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class BuildMonthImportPlanUseCaseTest {

    private lateinit var repository: FakeCoreRepository
    private lateinit var sut: BuildMonthImportPlanUseCase

    private val velo = TestFixtures.account(id = 1, title = "VeloBank", amount = 1000.0)
    private val savings = TestFixtures.account(id = 2, title = "VeloBank Savings", amount = 5000.0)
    private val cash = TestFixtures.account(id = 3, title = "Cash", amount = 200.0)
    private val usd = TestFixtures.account(id = 4, title = "Revolut USD", amount = 300.0, currency = Currency.USD)

    @BeforeTest
    fun setup() = runTest {
        repository = FakeCoreRepository()
        sut = BuildMonthImportPlanUseCase(repository)
        repository.upsertAccount(velo)
        repository.upsertAccount(savings)
        repository.upsertAccount(cash)
        repository.upsertAccount(usd)
    }

    @Test
    fun `ready row resolves default account category and date`() = runTest {
        val plan = sut(file(row(date = "2026-11-05", amount = 42.5, description = "  Lewiatan ")))

        val row = plan.rows.single()
        assertEquals(RowStatus.Ready, row.status)
        val tx = assertNotNull(row.transaction)
        assertEquals(velo, tx.account)
        assertEquals(TestFixtures.groceries, tx.subcategory)
        assertEquals(LocalDate(2026, 11, 5), tx.date)
        assertEquals("Lewiatan", tx.description)
        assertEquals(0, tx.id)
        assertEquals(false, tx.addedByAutomation)
    }

    @Test
    fun `account resolves by exact title then by contains and row overrides default`() = runTest {
        val plan = sut(
            file(
                row(account = "velobank"),
                row(account = "Savings"),
                row(account = "cash")
            )
        )
        assertEquals(velo, plan.rows[0].transaction?.account)
        assertEquals(savings, plan.rows[1].transaction?.account)
        assertEquals(cash, plan.rows[2].transaction?.account)
    }

    @Test
    fun `unknown account is invalid when no default resolves`() = runTest {
        val plan = sut(file(row(account = "N26"), account = "Nope"))
        assertEquals(RowStatus.Invalid(InvalidReason.UNKNOWN_ACCOUNT), plan.rows.single().status)
        assertNull(plan.defaultAccount)
    }

    @Test
    fun `row outside the month is invalid and never resolved`() = runTest {
        val plan = sut(file(row(date = "2026-10-31"), row(date = "2026-12-01")))
        plan.rows.forEach {
            assertEquals(RowStatus.Invalid(InvalidReason.OUTSIDE_MONTH), it.status)
            assertNull(it.transaction)
        }
    }

    @Test
    fun `bad date bad amount and unknown type are invalid`() = runTest {
        val plan = sut(
            file(
                row(date = "05.11.2026"),
                row(amount = 0.0),
                row(amount = -5.0),
                row(type = "refund")
            )
        )
        assertEquals(RowStatus.Invalid(InvalidReason.BAD_DATE), plan.rows[0].status)
        assertEquals(RowStatus.Invalid(InvalidReason.BAD_AMOUNT), plan.rows[1].status)
        assertEquals(RowStatus.Invalid(InvalidReason.BAD_AMOUNT), plan.rows[2].status)
        assertEquals(RowStatus.Invalid(InvalidReason.UNKNOWN_TYPE), plan.rows[3].status)
    }

    @Test
    fun `unknown category and type mismatch are invalid`() = runTest {
        val plan = sut(
            file(
                row(category = "not_a_category"),
                row(type = "income", category = "groceries"),
                row(type = "expense", category = "salary")
            )
        )
        assertEquals(RowStatus.Invalid(InvalidReason.UNKNOWN_CATEGORY), plan.rows[0].status)
        assertEquals(RowStatus.Invalid(InvalidReason.CATEGORY_TYPE_MISMATCH), plan.rows[1].status)
        assertEquals(RowStatus.Invalid(InvalidReason.CATEGORY_TYPE_MISMATCH), plan.rows[2].status)
    }

    @Test
    fun `income row resolves income category`() = runTest {
        val plan = sut(file(row(type = "income", category = "salary", amount = 500.0)))
        assertEquals(CategoryType.INCOME, plan.rows.single().transaction?.subcategory?.type)
    }

    @Test
    fun `transfer maps to transfer_to destination id and keeps destination amount`() = runTest {
        val plan = sut(
            file(
                row(type = "transfer", category = null, toAccount = "VeloBank Savings", amount = 1500.0, destinationAmount = 1499.0)
            )
        )
        val tx = assertNotNull(plan.rows.single().transaction)
        assertEquals("transfer_to_2", tx.subcategory.id)
        assertEquals(CategoryType.TRANSFER, tx.subcategory.type)
        assertEquals(TestFixtures.internalTransfer, tx.subcategory.parent)
        assertEquals(1499.0, tx.destinationAmount)
        assertEquals(velo, tx.account)
    }

    @Test
    fun `cross currency transfer without destination amount is invalid`() = runTest {
        val plan = sut(file(row(type = "transfer", category = null, toAccount = "Revolut USD", amount = 400.0)))
        assertEquals(RowStatus.Invalid(InvalidReason.MISSING_DESTINATION_AMOUNT), plan.rows.single().status)
    }

    @Test
    fun `cross currency transfer with destination amount is ready`() = runTest {
        val plan = sut(
            file(row(type = "transfer", category = null, toAccount = "Revolut USD", amount = 400.0, destinationAmount = 100.0))
        )
        assertEquals(RowStatus.Ready, plan.rows.single().status)
        assertEquals(100.0, plan.rows.single().transaction?.destinationAmount)
    }

    @Test
    fun `non positive destination amount is a bad amount`() = runTest {
        val plan = sut(
            file(row(type = "transfer", category = null, toAccount = "VeloBank Savings", amount = 400.0, destinationAmount = 0.0))
        )
        assertEquals(RowStatus.Invalid(InvalidReason.BAD_AMOUNT), plan.rows.single().status)
    }

    @Test
    fun `transfer to unknown account is invalid`() = runTest {
        val plan = sut(file(row(type = "transfer", category = null, toAccount = "Mattress")))
        assertEquals(RowStatus.Invalid(InvalidReason.UNKNOWN_DEST_ACCOUNT), plan.rows.single().status)
    }

    @Test
    fun `existing same account same cents within three days is a possible duplicate`() = runTest {
        val existing = existingTx(id = 10, amount = 42.5, date = LocalDate(2026, 11, 7))
        val plan = sut(file(row(date = "2026-11-05", amount = 42.5)))

        val status = assertIs<RowStatus.PossibleDuplicate>(plan.rows.single().status)
        assertEquals(existing.id, status.existing.id)
        assertTrue(plan.existingUnmatched.isEmpty())
    }

    @Test
    fun `existing four days apart or on another account or other cents is not a duplicate`() = runTest {
        existingTx(id = 10, amount = 42.5, date = LocalDate(2026, 11, 9))
        existingTx(id = 11, amount = 42.5, date = LocalDate(2026, 11, 5), account = cash)
        existingTx(id = 12, amount = 42.51, date = LocalDate(2026, 11, 5))
        val plan = sut(file(row(date = "2026-11-05", amount = 42.5)))

        assertEquals(RowStatus.Ready, plan.rows.single().status)
        assertEquals(setOf(10, 12), plan.existingUnmatched.map { it.id }.toSet())
    }

    @Test
    fun `existing income with the same amount is not a duplicate of an expense row`() = runTest {
        repository.upsertTransaction(
            TestFixtures.transaction(
                id = 10, subcategory = TestFixtures.salary, amount = 42.5, date = LocalDate(2026, 11, 5), account = velo
            )
        )
        val plan = sut(file(row(date = "2026-11-05", amount = 42.5)))

        assertEquals(RowStatus.Ready, plan.rows.single().status)
        assertEquals(listOf(10), plan.existingUnmatched.map { it.id })
    }

    @Test
    fun `transactions of a transfer counterparty are not offered for removal`() = runTest {
        existingTx(id = 20, amount = 99.0, date = LocalDate(2026, 11, 10), account = savings)
        val plan = sut(
            file(row(type = "transfer", category = null, account = "VeloBank Savings", toAccount = "VeloBank", amount = 15000.0))
        )

        assertEquals(RowStatus.Ready, plan.rows.single().status)
        assertTrue(plan.existingUnmatched.isEmpty())
    }

    @Test
    fun `each existing transaction is claimed by one file row only`() = runTest {
        existingTx(id = 10, amount = 15.0, date = LocalDate(2026, 11, 14))
        val plan = sut(file(row(date = "2026-11-14", amount = 15.0), row(date = "2026-11-16", amount = 15.0)))

        assertIs<RowStatus.PossibleDuplicate>(plan.rows[0].status)
        assertEquals(RowStatus.Ready, plan.rows[1].status)
    }

    @Test
    fun `closest existing row wins when several match`() = runTest {
        existingTx(id = 10, amount = 15.0, date = LocalDate(2026, 11, 12))
        existingTx(id = 11, amount = 15.0, date = LocalDate(2026, 11, 14))
        val plan = sut(file(row(date = "2026-11-15", amount = 15.0)))

        val status = assertIs<RowStatus.PossibleDuplicate>(plan.rows.single().status)
        assertEquals(11, status.existing.id)
        assertEquals(listOf(10), plan.existingUnmatched.map { it.id })
    }

    @Test
    fun `existing rows outside month or on uninvolved accounts are not removal candidates`() = runTest {
        existingTx(id = 10, amount = 1.0, date = LocalDate(2026, 10, 31))
        existingTx(id = 11, amount = 1.0, date = LocalDate(2026, 11, 2), account = cash)
        existingTx(id = 12, amount = 1.0, date = LocalDate(2026, 11, 20))
        val plan = sut(file(row(date = "2026-11-05", amount = 99.0)))

        assertEquals(listOf(12), plan.existingUnmatched.map { it.id })
    }

    private suspend fun existingTx(id: Int, amount: Double, date: LocalDate, account: com.andriybobchuk.mooney.mooney.domain.Account = velo) =
        TestFixtures.transaction(id = id, amount = amount, date = date, account = account).also {
            repository.upsertTransaction(it)
        }

    private fun file(vararg rows: MonthImportRowDto, account: String? = "VeloBank") = MonthImportFile(
        format = MonthImportFile.FORMAT,
        formatVersion = 1,
        month = "2026-11",
        account = account,
        transactions = rows.toList()
    )

    private fun row(
        date: String = "2026-11-05",
        type: String = "expense",
        amount: Double = 10.0,
        category: String? = "groceries",
        account: String? = null,
        toAccount: String? = null,
        destinationAmount: Double? = null,
        description: String? = null
    ) = MonthImportRowDto(date, type, amount, category, account, toAccount, destinationAmount, description)
}
