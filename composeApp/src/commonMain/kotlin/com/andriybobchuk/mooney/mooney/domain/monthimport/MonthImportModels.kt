package com.andriybobchuk.mooney.mooney.domain.monthimport

import com.andriybobchuk.mooney.mooney.domain.Account
import com.andriybobchuk.mooney.mooney.domain.Transaction
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * On-disk shape of a "mooney-month-import" file. Deliberately NOT the backup
 * format: accounts are referenced by title (users don't know Room ids),
 * every row carries an explicit type, and the whole file is scoped to one
 * calendar month so nothing outside it can ever be inserted.
 */
@Serializable
data class MonthImportFile(
    val format: String = "",
    val formatVersion: Int = 1,
    /** "YYYY-MM" — the single month this file is allowed to touch. */
    val month: String = "",
    /** Default account title; a row may override with its own `account`. */
    val account: String? = null,
    val transactions: List<MonthImportRowDto> = emptyList()
) {
    companion object {
        const val FORMAT = "mooney-month-import"
        const val SUPPORTED_VERSION = 1
    }
}

@Serializable
data class MonthImportRowDto(
    /** ISO date "YYYY-MM-DD". */
    val date: String = "",
    /** "expense", "income" or "transfer" (case-insensitive). */
    val type: String = "",
    /** Positive, in the source account's currency. */
    val amount: Double = 0.0,
    /** Category id for expense/income rows; ignored for transfers. */
    val category: String? = null,
    val account: String? = null,
    /** Destination account title, transfers only. */
    val toAccount: String? = null,
    /** Cross-currency transfers only: amount credited to the destination. */
    val destinationAmount: Double? = null,
    val description: String? = null
)

enum class MonthImportRowType { EXPENSE, INCOME, TRANSFER }

/** Calendar month the import is locked to. */
data class ImportMonth(val year: Int, val month: Int) {
    fun contains(date: LocalDate): Boolean = date.year == year && date.monthNumber == month

    companion object {
        private val PATTERN = Regex("^(\\d{4})-(\\d{2})$")

        fun parse(value: String): ImportMonth? {
            val match = PATTERN.matchEntire(value.trim()) ?: return null
            val year = match.groupValues[1].toInt()
            val month = match.groupValues[2].toInt()
            if (month !in 1..12) return null
            return ImportMonth(year, month)
        }
    }
}

enum class InvalidReason {
    BAD_DATE,
    OUTSIDE_MONTH,
    BAD_AMOUNT,
    UNKNOWN_TYPE,
    UNKNOWN_ACCOUNT,
    UNKNOWN_CATEGORY,
    CATEGORY_TYPE_MISMATCH,
    UNKNOWN_DEST_ACCOUNT,
    /** Transfer between accounts of different currencies without a destination amount. */
    MISSING_DESTINATION_AMOUNT
}

sealed interface RowStatus {
    data object Ready : RowStatus

    /** An existing transaction on the same account with the same amount
     *  within a few days of this row. Selectable, but off by default. */
    data class PossibleDuplicate(val existing: Transaction) : RowStatus

    /** Never inserted. Shown in the Excluded section with the reason. */
    data class Invalid(val reason: InvalidReason) : RowStatus
}

/**
 * One row of the preview. [transaction] is fully resolved (account, category,
 * date) and ready for [com.andriybobchuk.mooney.mooney.domain.usecase.AddTransactionUseCase];
 * it is null when the row is [RowStatus.Invalid]. [source] is kept so invalid
 * rows can still show what the file said.
 */
data class MonthImportRow(
    val index: Int,
    val source: MonthImportRowDto,
    val transaction: Transaction?,
    val status: RowStatus
) {
    val isSelectable: Boolean get() = transaction != null && status !is RowStatus.Invalid
}

data class MonthImportPlan(
    val month: ImportMonth,
    val defaultAccount: Account?,
    val rows: List<MonthImportRow>,
    /** Transactions already in the app for [month] on the involved accounts
     *  that no file row matched. Candidates for opt-in removal. */
    val existingUnmatched: List<Transaction>
)

data class MonthImportTotals(
    val expenses: Double = 0.0,
    val income: Double = 0.0,
    val transfers: Double = 0.0,
    val count: Int = 0
) {
    companion object {
        val EMPTY = MonthImportTotals()
    }
}

data class MonthImportResult(val inserted: Int, val removed: Int)
