package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.usecase.AddTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.GetCategoriesUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.ReviewAutoAddedUseCase
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import com.andriybobchuk.mooney.testutil.FakeMerchantCategoryHistoryDao
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class ReviewAutoAddedUseCaseTest {

    private lateinit var repository: FakeCoreRepository
    private lateinit var merchantHistory: FakeMerchantCategoryHistoryDao
    private lateinit var sut: ReviewAutoAddedUseCase

    @BeforeTest
    fun setup() = runTest {
        repository = FakeCoreRepository()
        merchantHistory = FakeMerchantCategoryHistoryDao()
        repository.upsertAccount(TestFixtures.account(id = 1, amount = 1000.0))
        sut = ReviewAutoAddedUseCase(
            addTransactionUseCase = AddTransactionUseCase(repository),
            merchantHistoryDao = merchantHistory,
            getCategoriesUseCase = GetCategoriesUseCase(repository)
        )
    }

    private suspend fun seedAutoAdded(amount: Double, description: String? = "Biedronka") =
        TestFixtures.transaction(
            id = 7,
            subcategory = TestFixtures.groceries,
            amount = amount,
            account = repository.getAccountById(1)!!
        ).copy(description = description, addedByAutomation = true).also {
            // Seed directly: the use case under test owns the balance update.
            repository.upsertTransaction(it)
        }

    @Test
    fun `confirming a placeholder with an amount debits the account and clears the flag`() = runTest {
        val placeholder = seedAutoAdded(amount = 0.0)

        sut(placeholder, TestFixtures.groceries.id, newAmount = 42.5)

        val stored = repository.getTransactionById(7)
        assertNotNull(stored)
        assertEquals(42.5, stored.amount, 0.0)
        assertFalse(stored.addedByAutomation)
        assertFalse(stored.isAmountMissing)
        assertEquals(957.5, repository.getAccountById(1)!!.amount, 0.001)
    }

    @Test
    fun `confirming a placeholder without an amount is refused and changes nothing`() = runTest {
        val placeholder = seedAutoAdded(amount = 0.0)

        assertFailsWith<IllegalArgumentException> { sut(placeholder, TestFixtures.groceries.id) }
        assertFailsWith<IllegalArgumentException> { sut(placeholder, TestFixtures.groceries.id, newAmount = 0.0) }

        val stored = repository.getTransactionById(7)!!
        assertEquals(0.0, stored.amount, 0.0)
        assertEquals(true, stored.addedByAutomation)
        assertEquals(1000.0, repository.getAccountById(1)!!.amount, 0.0)
    }

    @Test
    fun `reviewing a priced row keeps its amount and balance`() = runTest {
        val tx = seedAutoAdded(amount = 30.0)

        sut(tx, TestFixtures.rent.id)

        val stored = repository.getTransactionById(7)!!
        assertEquals(30.0, stored.amount, 0.0)
        assertEquals(TestFixtures.rent.id, stored.subcategory.id)
        assertFalse(stored.addedByAutomation)
        // Seeded directly, so the balance never moved; reversing and
        // re-applying the same 30.0 must net to zero.
        assertEquals(1000.0, repository.getAccountById(1)!!.amount, 0.001)
    }

    @Test
    fun `review records the merchant to category mapping`() = runTest {
        val placeholder = seedAutoAdded(amount = 0.0, description = "Biedronka ")

        sut(placeholder, TestFixtures.rent.id, newAmount = 10.0)

        assertEquals(TestFixtures.rent.id, merchantHistory.getByMerchantKey("biedronka")?.categoryId)
        assertEquals(1, merchantHistory.getAll().first().size)
    }
}
