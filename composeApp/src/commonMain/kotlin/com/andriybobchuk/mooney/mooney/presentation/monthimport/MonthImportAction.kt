package com.andriybobchuk.mooney.mooney.presentation.monthimport

sealed interface MonthImportAction {
    /** The screen read a file; parse it and build the preview. */
    data class FileLoaded(val content: String) : MonthImportAction
    data object FileReadFailed : MonthImportAction
    data class ToggleRow(val index: Int) : MonthImportAction
    data class ToggleRemoval(val transactionId: Int) : MonthImportAction
    /** Select every READY row (duplicates stay as they are) or clear all. */
    data class SelectAllReady(val select: Boolean) : MonthImportAction
    data object RequestCommit : MonthImportAction
    data object ConfirmCommit : MonthImportAction
    data object DismissConfirm : MonthImportAction
    data object PickAnotherFile : MonthImportAction
    data object DismissError : MonthImportAction
}
