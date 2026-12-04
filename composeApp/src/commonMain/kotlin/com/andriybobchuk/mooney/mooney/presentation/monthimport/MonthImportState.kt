package com.andriybobchuk.mooney.mooney.presentation.monthimport

import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportPlan
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRow
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportTotals
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.MonthImportParseError

sealed interface MonthImportPhase {
    /** No file chosen yet. */
    data object Idle : MonthImportPhase
    /** Parsing the file and resolving rows against the DB. */
    data object Loading : MonthImportPhase
    /** Plan ready; the user is reviewing the list. */
    data object Preview : MonthImportPhase
    /** Writing the confirmed selection. */
    data object Committing : MonthImportPhase
    data class Done(val inserted: Int, val removed: Int) : MonthImportPhase
}

sealed interface MonthImportError {
    data class Parse(val error: MonthImportParseError) : MonthImportError
    data object ReadFailed : MonthImportError
    data object LoadFailed : MonthImportError
    data object CommitFailed : MonthImportError
}

data class MonthImportState(
    val phase: MonthImportPhase = MonthImportPhase.Idle,
    val plan: MonthImportPlan? = null,
    /** Indices (MonthImportRow.index) of file rows that will be inserted. */
    val selected: Set<Int> = emptySet(),
    /** Ids of existing transactions the user ticked for removal. */
    val removals: Set<Int> = emptySet(),
    val totals: MonthImportTotals = MonthImportTotals.EMPTY,
    val showConfirm: Boolean = false,
    val error: MonthImportError? = null
) {
    val rows: List<MonthImportRow> get() = plan?.rows ?: emptyList()
    val selectableRows: List<MonthImportRow> get() = rows.filter { it.isSelectable }
    val readyCount: Int get() = rows.count { it.status is RowStatus.Ready }
    val duplicateCount: Int get() = rows.count { it.status is RowStatus.PossibleDuplicate }
    val excludedCount: Int get() = rows.count { it.status is RowStatus.Invalid }
    val selectedCount: Int get() = selected.size
    val removalCount: Int get() = removals.size
    val isCommitting: Boolean get() = phase is MonthImportPhase.Committing
    val canCommit: Boolean
        get() = phase is MonthImportPhase.Preview && (selected.isNotEmpty() || removals.isNotEmpty())
}
