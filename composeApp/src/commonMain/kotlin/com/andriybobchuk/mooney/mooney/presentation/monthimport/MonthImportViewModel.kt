package com.andriybobchuk.mooney.mooney.presentation.monthimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportFile
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportPlan
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.BuildMonthImportPlanUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.CalculateMonthImportTotalsUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.CommitMonthImportUseCase
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.MonthImportParseOutcome
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.ParseMonthImportFileUseCase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Orchestrates the one-month import: file → plan → user review → commit.
 * All resolution and arithmetic live in the use cases; this class only
 * tracks the selection and the phase.
 */
class MonthImportViewModel(
    private val parseFile: ParseMonthImportFileUseCase,
    private val buildPlan: BuildMonthImportPlanUseCase,
    private val calculateTotals: CalculateMonthImportTotalsUseCase,
    private val commitImport: CommitMonthImportUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(MonthImportState())
    val state: StateFlow<MonthImportState> = _state.asStateFlow()

    /** Parsed file behind the current plan, kept so a failed commit can rebuild the preview. */
    private var loadedFile: MonthImportFile? = null

    fun onAction(action: MonthImportAction) {
        when (action) {
            is MonthImportAction.FileLoaded -> load(action.content)
            MonthImportAction.FileReadFailed -> _state.update { it.copy(error = MonthImportError.ReadFailed) }
            is MonthImportAction.ToggleRow -> toggleRow(action.index)
            is MonthImportAction.ToggleRemoval -> toggleRemoval(action.transactionId)
            is MonthImportAction.SelectAllReady -> selectAllReady(action.select)
            MonthImportAction.RequestCommit -> _state.update { if (it.canCommit) it.copy(showConfirm = true) else it }
            MonthImportAction.ConfirmCommit -> commit()
            MonthImportAction.DismissConfirm -> _state.update { it.copy(showConfirm = false) }
            MonthImportAction.PickAnotherFile -> reset()
            MonthImportAction.DismissError -> _state.update { it.copy(error = null) }
        }
    }

    private fun load(content: String) {
        if (_state.value.phase is MonthImportPhase.Loading) return
        _state.update { it.copy(phase = MonthImportPhase.Loading, error = null) }
        viewModelScope.launch {
            try {
                val file = when (val outcome = parseFile(content)) {
                    is MonthImportParseOutcome.Failure -> {
                        _state.update {
                            it.copy(phase = MonthImportPhase.Idle, error = MonthImportError.Parse(outcome.error))
                        }
                        return@launch
                    }
                    is MonthImportParseOutcome.Success -> outcome.file
                }
                loadedFile = file
                presentPlan(buildPlan(file), error = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(phase = MonthImportPhase.Idle, error = MonthImportError.LoadFailed) }
            }
        }
    }

    private fun presentPlan(plan: MonthImportPlan, error: MonthImportError?) {
        val selected = plan.rows.filter { it.status is RowStatus.Ready }.map { it.index }.toSet()
        _state.update {
            it.copy(
                phase = MonthImportPhase.Preview,
                plan = plan,
                selected = selected,
                removals = emptySet(),
                totals = calculateTotals(plan.rows, selected),
                showConfirm = false,
                error = error
            )
        }
    }

    private fun reset() {
        loadedFile = null
        _state.update { MonthImportState() }
    }

    private fun toggleRow(index: Int) {
        _state.update { s ->
            val plan = s.plan ?: return@update s
            val row = plan.rows.firstOrNull { it.index == index } ?: return@update s
            if (!row.isSelectable || s.phase !is MonthImportPhase.Preview) return@update s
            val selected = if (index in s.selected) s.selected - index else s.selected + index
            s.copy(selected = selected, totals = calculateTotals(plan.rows, selected))
        }
    }

    private fun toggleRemoval(transactionId: Int) {
        _state.update { s ->
            val plan = s.plan ?: return@update s
            if (s.phase !is MonthImportPhase.Preview) return@update s
            if (plan.existingUnmatched.none { it.id == transactionId }) return@update s
            val removals = if (transactionId in s.removals) s.removals - transactionId else s.removals + transactionId
            s.copy(removals = removals)
        }
    }

    private fun selectAllReady(select: Boolean) {
        _state.update { s ->
            val plan = s.plan ?: return@update s
            if (s.phase !is MonthImportPhase.Preview) return@update s
            val selected = if (select) {
                s.selected + plan.rows.filter { it.status is RowStatus.Ready }.map { it.index }
            } else {
                emptySet()
            }
            s.copy(selected = selected, totals = calculateTotals(plan.rows, selected))
        }
    }

    private fun commit() {
        val snapshot = _state.value
        val plan = snapshot.plan ?: return
        if (!snapshot.canCommit) return
        _state.update { it.copy(phase = MonthImportPhase.Committing, showConfirm = false) }
        viewModelScope.launch {
            try {
                val result = commitImport(
                    toInsert = selectedTransactions(plan, snapshot.selected),
                    toRemoveIds = snapshot.removals
                )
                _state.update {
                    it.copy(phase = MonthImportPhase.Done(inserted = result.inserted, removed = result.removed))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                recoverFromFailedCommit()
            }
        }
    }

    /**
     * A commit can stop partway (rows before the failure are already saved).
     * Rebuild the preview from the DB so saved rows now show as duplicates and
     * removed rows are gone, instead of offering the stale selection again.
     */
    private suspend fun recoverFromFailedCommit() {
        val file = loadedFile
        try {
            if (file == null) error("no file loaded")
            presentPlan(buildPlan(file), error = MonthImportError.CommitFailed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(phase = MonthImportPhase.Idle, error = MonthImportError.LoadFailed) }
        }
    }

    private fun selectedTransactions(plan: MonthImportPlan, selected: Set<Int>) =
        plan.rows.filter { it.index in selected && it.isSelectable }.mapNotNull { it.transaction }
}
