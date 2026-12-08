package com.andriybobchuk.mooney.presentation.monthimport

import com.andriybobchuk.mooney.mooney.domain.CoreRepository
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import com.andriybobchuk.mooney.mooney.domain.usecase.AddTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.DeleteTransactionUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.BuildMonthImportPlanUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.CalculateMonthImportTotalsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.CommitMonthImportUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.MonthImportParseError
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.ParseMonthImportFileUseCase
import com.andriybobchuk.mooney.mooney.presentation.monthimport.MonthImportAction
import com.andriybobchuk.mooney.mooney.presentation.monthimport.MonthImportError
import com.andriybobchuk.mooney.mooney.presentation.monthimport.MonthImportPhase
import com.andriybobchuk.mooney.mooney.presentation.monthimport.MonthImportViewModel
import com.andriybobchuk.mooney.testutil.FakeCoreRepository
import com.andriybobchuk.mooney.testutil.TestFixtures
import com.andriybobchuk.mooney.testutil.ViewModelTestBase
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class MonthImportViewModelTest : ViewModelTestBase() {

    private lateinit var repository: FakeCoreRepository
    private val account = TestFixtures.account(id = 1, title = "VeloBank", amount = 1000.0)

    @BeforeTest
    fun setup() = runTest {
        repository = FakeCoreRepository()
        repository.upsertAccount(account)
    }

    private fun createViewModel(repo: CoreRepository = repository) = MonthImportViewModel(
        parseFile = ParseMonthImportFileUseCase(),
        buildPlan = BuildMonthImportPlanUseCase(repo),
        calculateTotals = CalculateMonthImportTotalsUseCase(),
        commitImport = CommitMonthImportUseCase(AddTransactionUseCase(repo), DeleteTransactionUseCase(repo))
    )

    /** Fails the Nth insert so a commit stops partway, like a DB error would. */
    private class FailingRepository(
        private val delegate: FakeCoreRepository,
        private val failOnInsert: Int
    ) : CoreRepository by delegate {
        private var inserts = 0

        override suspend fun upsertTransaction(transaction: Transaction) {
            if (transaction.id == 0 && ++inserts == failOnInsert) error("disk full")
            delegate.upsertTransaction(transaction)
        }
    }

    @Test
    fun `initial state is idle with nothing selected`() {
        val vm = createViewModel()
        assertEquals(MonthImportPhase.Idle, vm.state.value.phase)
        assertNull(vm.state.value.plan)
        assertFalse(vm.state.value.canCommit)
    }

    @Test
    fun `loading a file builds the preview with ready rows selected and duplicates off`() = runTest(testDispatcher) {
        repository.upsertTransaction(
            TestFixtures.transaction(id = 10, amount = 42.5, account = account, date = LocalDate(2026, 11, 6))
        )
        val vm = createViewModel()

        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(MonthImportPhase.Preview, state.phase)
        assertEquals(3, state.rows.size)
        assertEquals(RowStatus.Ready, state.rows[0].status)
        assertIs<RowStatus.PossibleDuplicate>(state.rows[1].status)
        assertIs<RowStatus.Invalid>(state.rows[2].status)
        assertEquals(setOf(0), state.selected)
        assertEquals(100.0, state.totals.expenses, 0.001)
        assertEquals(1, state.totals.count)
        assertTrue(state.canCommit)
    }

    @Test
    fun `toggling a duplicate row adds it to the totals and toggling again removes it`() = runTest(testDispatcher) {
        repository.upsertTransaction(
            TestFixtures.transaction(id = 10, amount = 42.5, account = account, date = LocalDate(2026, 11, 6))
        )
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()

        vm.onAction(MonthImportAction.ToggleRow(1))
        assertEquals(setOf(0, 1), vm.state.value.selected)
        assertEquals(142.5, vm.state.value.totals.expenses, 0.001)

        vm.onAction(MonthImportAction.ToggleRow(1))
        assertEquals(setOf(0), vm.state.value.selected)
        assertEquals(100.0, vm.state.value.totals.expenses, 0.001)
    }

    @Test
    fun `invalid rows cannot be selected`() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()

        vm.onAction(MonthImportAction.ToggleRow(2))
        assertEquals(setOf(0, 1), vm.state.value.selected)
    }

    @Test
    fun `select all ready and clear selection`() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()

        vm.onAction(MonthImportAction.SelectAllReady(select = false))
        assertTrue(vm.state.value.selected.isEmpty())
        assertFalse(vm.state.value.canCommit)

        vm.onAction(MonthImportAction.SelectAllReady(select = true))
        assertEquals(setOf(0, 1), vm.state.value.selected)
    }

    @Test
    fun `confirming commit inserts selected rows removes ticked rows and reaches done`() = runTest(testDispatcher) {
        val stale = TestFixtures.transaction(id = 0, amount = 86.58, account = account, date = LocalDate(2026, 11, 20))
        AddTransactionUseCase(repository)(stale)
        val staleId = repository.getAllTransactions().first().filterNotNull().single().id
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()
        assertEquals(listOf(staleId), vm.state.value.plan!!.existingUnmatched.map { it.id })

        vm.onAction(MonthImportAction.ToggleRemoval(staleId))
        vm.onAction(MonthImportAction.RequestCommit)
        assertTrue(vm.state.value.showConfirm)
        vm.onAction(MonthImportAction.ConfirmCommit)
        advanceUntilIdle()

        assertEquals(MonthImportPhase.Done(inserted = 2, removed = 1), vm.state.value.phase)
        val stored = repository.getAllTransactions().first().filterNotNull()
        assertEquals(listOf(100.0, 42.5), stored.map { it.amount }.sortedDescending())
        assertEquals(857.5, repository.getAccountById(1)!!.amount, 0.001)
    }

    @Test
    fun `failed commit rebuilds the preview so saved rows show as duplicates`() = runTest(testDispatcher) {
        val vm = createViewModel(FailingRepository(repository, failOnInsert = 2))
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()
        assertEquals(setOf(0, 1), vm.state.value.selected)

        vm.onAction(MonthImportAction.RequestCommit)
        vm.onAction(MonthImportAction.ConfirmCommit)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(MonthImportPhase.Preview, state.phase)
        assertEquals(MonthImportError.CommitFailed, state.error)
        assertIs<RowStatus.PossibleDuplicate>(state.rows[0].status)
        assertEquals(RowStatus.Ready, state.rows[1].status)
        assertEquals(setOf(1), state.selected)
        assertEquals(42.5, state.totals.expenses, 0.001)
        assertEquals(listOf(100.0), repository.getAllTransactions().first().filterNotNull().map { it.amount })
    }

    @Test
    fun `request commit does nothing when nothing is selected`() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()
        vm.onAction(MonthImportAction.SelectAllReady(select = false))

        vm.onAction(MonthImportAction.RequestCommit)
        assertFalse(vm.state.value.showConfirm)
    }

    @Test
    fun `bad file surfaces a parse error and returns to idle`() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded("""{"exportVersion":8}"""))
        advanceUntilIdle()

        assertEquals(MonthImportPhase.Idle, vm.state.value.phase)
        assertEquals(MonthImportError.Parse(MonthImportParseError.WRONG_FORMAT), vm.state.value.error)

        vm.onAction(MonthImportAction.DismissError)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `file read failure is reported without leaving idle`() {
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileReadFailed)
        assertEquals(MonthImportError.ReadFailed, vm.state.value.error)
        assertEquals(MonthImportPhase.Idle, vm.state.value.phase)
    }

    @Test
    fun `pick another file resets everything`() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onAction(MonthImportAction.FileLoaded(FILE))
        advanceUntilIdle()

        vm.onAction(MonthImportAction.PickAnotherFile)
        assertEquals(MonthImportPhase.Idle, vm.state.value.phase)
        assertNull(vm.state.value.plan)
        assertTrue(vm.state.value.selected.isEmpty())
    }

    private companion object {
        val FILE = """
            {"format":"mooney-month-import","formatVersion":1,"month":"2026-11","account":"VeloBank",
             "transactions":[
               {"date":"2026-11-03","type":"expense","amount":100.0,"category":"groceries","description":"Kaufland"},
               {"date":"2026-11-05","type":"expense","amount":42.5,"category":"groceries","description":"Lewiatan"},
               {"date":"2026-12-01","type":"expense","amount":9.0,"category":"groceries","description":"December"}
             ]}
        """.trimIndent()
    }
}
