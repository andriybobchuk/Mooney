package com.andriybobchuk.mooney.domain.usecase

import com.andriybobchuk.mooney.mooney.domain.Category
import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.usecase.CalculateTotalBudgetUseCase
import com.andriybobchuk.mooney.testutil.TestFixtures
import kotlin.test.Test
import kotlin.test.assertEquals

class CalculateTotalBudgetUseCaseTest {

    private val sut = CalculateTotalBudgetUseCase()

    @Test
    fun `empty list returns zero`() {
        assertEquals(0.0, sut(emptyList()), DELTA)
    }

    @Test
    fun `categories without a budget contribute nothing`() {
        assertEquals(0.0, sut(TestFixtures.allCategories), DELTA)
    }

    @Test
    fun `sums budgets of general expense categories`() {
        val categories = listOf(
            budgeted(TestFixtures.groceries, 2000.0),
            budgeted(TestFixtures.housing, 1000.0),
            expenseCategory("barber", 300.0)
        )

        assertEquals(3300.0, sut(categories), DELTA)
    }

    @Test
    fun `budgeted category with no spend still counts`() {
        // The use case never sees transactions, so a category is counted
        // purely on its limit — this pins that contract.
        val categories = listOf(expenseCategory("gym", 150.0))

        assertEquals(150.0, sut(categories), DELTA)
    }

    @Test
    fun `tax group is excluded`() {
        val categories = listOf(
            budgeted(TestFixtures.tax, 5000.0),
            budgeted(TestFixtures.groceries, 100.0)
        )

        assertEquals(100.0, sut(categories), DELTA)
    }

    @Test
    fun `income and transfer categories are excluded`() {
        val categories = listOf(
            budgeted(TestFixtures.salary, 9000.0),
            budgeted(TestFixtures.internalTransfer, 400.0),
            budgeted(TestFixtures.groceries, 250.0)
        )

        assertEquals(250.0, sut(categories), DELTA)
    }

    @Test
    fun `root and subcategories are excluded so budgets are not double counted`() {
        val categories = listOf(
            budgeted(TestFixtures.expense, 99999.0),
            budgeted(TestFixtures.rent, 1200.0),
            budgeted(TestFixtures.housing, 1500.0)
        )

        assertEquals(1500.0, sut(categories), DELTA)
    }

    @Test
    fun `zero and negative limits are ignored`() {
        val categories = listOf(
            budgeted(TestFixtures.groceries, 0.0),
            budgeted(TestFixtures.housing, -50.0),
            expenseCategory("barber", 300.0)
        )

        assertEquals(300.0, sut(categories), DELTA)
    }

    @Test
    fun `excluded ids are left out of the total`() {
        val categories = listOf(
            budgeted(TestFixtures.groceries, 2000.0),
            budgeted(TestFixtures.housing, 1000.0)
        )

        assertEquals(1000.0, sut(categories, excludedCategoryIds = setOf("groceries")), DELTA)
    }

    private fun budgeted(category: Category, limit: Double) = category.copy(monthlyLimit = limit)

    private fun expenseCategory(id: String, limit: Double) = Category(
        id = id,
        title = id,
        type = CategoryType.EXPENSE,
        parent = TestFixtures.expense,
        monthlyLimit = limit
    )

    private companion object {
        const val DELTA = 0.0001
    }
}
