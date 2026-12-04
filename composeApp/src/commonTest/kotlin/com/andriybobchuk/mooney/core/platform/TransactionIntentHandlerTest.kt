package com.andriybobchuk.mooney.core.platform

import com.andriybobchuk.mooney.core.data.database.MerchantCategoryHistoryEntity
import com.andriybobchuk.mooney.mooney.domain.usecase.AddTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateMonthlyAnalyticsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateNetWorthUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.GetCategoriesUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.GetSmartCategoryForMerchantUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.GetTransactionsUseCase
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import com.andriybobchuk.mooney.testutil.FakeMerchantCategoryHistoryDao
import com.andriybobchuk.mooney.testutil.FakePreferencesRepository
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransactionIntentHandlerTest {

    private lateinit var repository: FakeCoreRepository
    private lateinit var merchantHistory: FakeMerchantCategoryHistoryDao
    private lateinit var sut: TransactionIntentHandler

    @BeforeTest
    fun setup() = runTest {
        repository = FakeCoreRepository()
        merchantHistory = FakeMerchantCategoryHistoryDao()
        repository.upsertAccount(TestFixtures.account(id = 1, title = "Bank", amount = 1000.0, isPrimary = true))
        repository.upsertAccount(TestFixtures.account(id = 2, title = "Cash", amount = 200.0))
        val currencyManager = TestFixtures.currencyManager()
        sut = TransactionIntentHandler(
            addTransactionUseCase = AddTransactionUseCase(repository),
            repository = repository,
            preferencesRepository = FakePreferencesRepository(),
            calculateMonthlyAnalyticsUseCase = CalculateMonthlyAnalyticsUseCase(
                GetTransactionsUseCase(repository),
                currencyManager
            ),
            calculateNetWorthUseCase = CalculateNetWorthUseCase(currencyManager),
            currencyManagerUseCase = currencyManager,
            getSmartCategoryForMerchantUseCase = GetSmartCategoryForMerchantUseCase(
                merchantHistory,
                GetCategoriesUseCase(repository)
            )
        )
    }

    @Test
    fun `missing amount stores a zero placeholder flagged auto-added`() = runTest {
        val result = sut.addMissingAmountTransaction(
            merchant = "biedronka",
            accountTitle = null,
            isoDate = "2026-11-22"
        )

        assertTrue(result.isSuccess)
        val stored = repository.getAllTransactions().first().filterNotNull().single()
        assertEquals(0.0, stored.amount, 0.0)
        assertTrue(stored.addedByAutomation)
        assertTrue(stored.isAmountMissing)
        assertEquals("Biedronka", stored.description)
        assertEquals(LocalDate(2026, 11, 22), stored.date)
        assertEquals(1, stored.account.id)
    }

    @Test
    fun `missing amount placeholder leaves the account balance unchanged`() = runTest {
        sut.addMissingAmountTransaction(merchant = "Lidl", accountTitle = "Cash", isoDate = null)

        assertEquals(200.0, repository.getAccountById(2)!!.amount, 0.0)
        assertEquals(1000.0, repository.getAccountById(1)!!.amount, 0.0)
    }

    @Test
    fun `missing amount with no merchant still stores a placeholder`() = runTest {
        val result = sut.addMissingAmountTransaction(merchant = "  ", accountTitle = null, isoDate = null)

        assertTrue(result.isSuccess)
        val stored = repository.getAllTransactions().first().filterNotNull().single()
        assertNull(stored.description)
        assertTrue(stored.isAmountMissing)
        assertEquals(TestFixtures.groceries.id, stored.subcategory.id)
    }

    @Test
    fun `missing amount placeholder uses the learned merchant category`() = runTest {
        merchantHistory.upsert(MerchantCategoryHistoryEntity("lidl", TestFixtures.rent.id, "2026-01-01"))

        sut.addMissingAmountTransaction(merchant = "Lidl", accountTitle = null, isoDate = null)

        val stored = repository.getAllTransactions().first().filterNotNull().single()
        assertEquals(TestFixtures.rent.id, stored.subcategory.id)
    }

    @Test
    fun `missing amount with an unparseable date falls back to today`() = runTest {
        val result = sut.addMissingAmountTransaction(merchant = "Lidl", accountTitle = null, isoDate = "garbage")

        assertTrue(result.isSuccess)
        assertEquals(1, repository.getAllTransactions().first().size)
    }

    @Test
    fun `missing amount fails cleanly when there are no accounts`() = runTest {
        val empty = FakeCoreRepository()
        val handler = TransactionIntentHandler(
            addTransactionUseCase = AddTransactionUseCase(empty),
            repository = empty,
            preferencesRepository = FakePreferencesRepository(),
            calculateMonthlyAnalyticsUseCase = CalculateMonthlyAnalyticsUseCase(
                GetTransactionsUseCase(empty),
                TestFixtures.currencyManager()
            ),
            calculateNetWorthUseCase = CalculateNetWorthUseCase(TestFixtures.currencyManager()),
            currencyManagerUseCase = TestFixtures.currencyManager(),
            getSmartCategoryForMerchantUseCase = GetSmartCategoryForMerchantUseCase(
                FakeMerchantCategoryHistoryDao(),
                GetCategoriesUseCase(empty)
            )
        )

        val result = handler.addMissingAmountTransaction(merchant = "Lidl", accountTitle = null, isoDate = null)

        assertFalse(result.isSuccess)
        assertTrue(empty.getAllTransactions().first().isEmpty())
    }

    @Test
    fun `regular add still debits the account and is never a placeholder`() = runTest {
        val result = sut.addTransaction(
            amount = 64.14,
            typeRaw = "expense",
            categoryId = null,
            accountTitle = null,
            description = "Biedronka",
            isoDate = null
        )

        assertTrue(result.isSuccess)
        val stored = repository.getAllTransactions().first().filterNotNull().single()
        assertFalse(stored.isAmountMissing)
        assertEquals(1000.0 - 64.14, repository.getAccountById(1)!!.amount, 0.001)
    }

    @Test
    fun `regular add rejects a zero amount`() = runTest {
        val result = sut.addTransaction(
            amount = 0.0,
            typeRaw = "expense",
            categoryId = null,
            accountTitle = null,
            description = null,
            isoDate = null
        )

        assertFalse(result.isSuccess)
        assertTrue(repository.getAllTransactions().first().isEmpty())
    }
}
