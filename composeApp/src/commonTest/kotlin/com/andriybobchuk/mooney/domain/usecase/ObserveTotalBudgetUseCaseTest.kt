package com.andriybobchuk.mooney.domain.usecase

import app.cash.turbine.test
import com.andriybobchuk.mooney.mooney.domain.Category
import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.CoreRepository
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateTotalBudgetUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.ObserveTotalBudgetUseCase
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ObserveTotalBudgetUseCaseTest {

    private val categories = MutableStateFlow<List<Category>>(emptyList())
    private val repository = object : CoreRepository by FakeCoreRepository() {
        override fun observeAllCategories(): Flow<List<Category>> = categories
    }
    private val sut = ObserveTotalBudgetUseCase(repository, CalculateTotalBudgetUseCase())

    @Test
    fun `emits zero while no category has a budget`() = runTest {
        categories.value = listOf(expense("food", limit = null))

        sut().test {
            assertEquals(0.0, awaitItem(), DELTA)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `re-emits the new total when a budget changes`() = runTest {
        categories.value = listOf(expense("food", 1000.0), expense("home", 2000.0))

        sut().test {
            assertEquals(3000.0, awaitItem(), DELTA)
            categories.value = listOf(expense("food", 1500.0), expense("home", 2000.0))
            assertEquals(3500.0, awaitItem(), DELTA)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an unrelated category edit does not re-emit the same total`() = runTest {
        categories.value = listOf(expense("food", 1000.0))

        sut().test {
            assertEquals(1000.0, awaitItem(), DELTA)
            categories.value = listOf(expense("food", 1000.0), expense("fun", limit = null))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    private val expenseRoot = Category(id = "expense", title = "Expenses", type = CategoryType.EXPENSE)

    private fun expense(id: String, limit: Double?) = Category(
        id = id,
        title = id,
        type = CategoryType.EXPENSE,
        emoji = "x",
        parent = expenseRoot,
        monthlyLimit = limit
    )

    private companion object {
        const val DELTA = 0.0001
    }
}
