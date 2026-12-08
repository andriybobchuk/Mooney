package com.andriybobchuk.mooney.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.Account
import com.andriybobchuk.mooney.mooney.domain.Category
import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.CoreRepository
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.monthimport.ImportMonth
import com.andriybobchuk.mooney.mooney.domain.monthimport.InvalidReason
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportFile
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportPlan
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRow
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRowDto
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRowType
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate

/**
 * Resolves every row of a parsed [MonthImportFile] against the live accounts
 * and categories, enforces the one-month rule, flags probable duplicates
 * against what is already in the DB, and lists existing month transactions
 * that nothing in the file accounts for.
 *
 * Duplicate rule: same account, same type, same amount to the cent, dates at
 * most [DUPLICATE_WINDOW_DAYS] apart. Each existing transaction can be claimed by
 * one file row only, so two legitimate identical purchases in the file do not
 * both collapse onto a single existing row.
 */
class BuildMonthImportPlanUseCase(
    private val repository: CoreRepository
) {

    suspend operator fun invoke(file: MonthImportFile): MonthImportPlan {
        val month = requireNotNull(ImportMonth.parse(file.month)) { "month must be validated by the parser" }
        val accounts = repository.getAllAccounts().first().filterNotNull()
        val defaultAccount = file.account?.let { resolveAccount(accounts, it) }

        val resolved = file.transactions.mapIndexed { index, dto ->
            resolveRow(index, dto, month, accounts, defaultAccount)
        }

        val involvedAccountIds = resolved.mapNotNull { it.transaction?.account?.id }.toSet() +
            setOfNotNull(defaultAccount?.id)
        val existing = repository.getAllTransactions().first()
            .filterNotNull()
            .filter { month.contains(it.date) && it.account.id in involvedAccountIds }
            .sortedBy { it.date }

        val claimed = mutableSetOf<Int>()
        val rows = resolved.map { row ->
            val tx = row.transaction
            if (tx == null || row.status is RowStatus.Invalid) return@map row
            val match = findDuplicate(tx, existing, claimed) ?: return@map row
            claimed += match.id
            row.copy(status = RowStatus.PossibleDuplicate(match))
        }
        // Removal candidates belong to the account the file describes, never to
        // a transfer counterparty the file merely references.
        val removalAccountIds = setOfNotNull(defaultAccount?.id)
            .ifEmpty { resolved.mapNotNull { it.transaction?.account?.id }.toSet() }
        val unmatched = existing.filter { it.id !in claimed && it.account.id in removalAccountIds }

        return MonthImportPlan(
            month = month,
            defaultAccount = defaultAccount,
            rows = rows,
            existingUnmatched = unmatched
        )
    }

    private fun resolveRow(
        index: Int,
        dto: MonthImportRowDto,
        month: ImportMonth,
        accounts: List<Account>,
        defaultAccount: Account?
    ): MonthImportRow {
        val date = parseDate(dto.date)
        val type = parseType(dto.type)
        val account = dto.account?.let { resolveAccount(accounts, it) } ?: defaultAccount
        val badAmount = !dto.amount.isPositiveAmount()
        return when {
            date == null -> invalidRow(index, dto, InvalidReason.BAD_DATE)
            !month.contains(date) -> invalidRow(index, dto, InvalidReason.OUTSIDE_MONTH)
            badAmount -> invalidRow(index, dto, InvalidReason.BAD_AMOUNT)
            type == null -> invalidRow(index, dto, InvalidReason.UNKNOWN_TYPE)
            account == null -> invalidRow(index, dto, InvalidReason.UNKNOWN_ACCOUNT)
            else -> resolveWithCategory(index, dto, date, type, account, accounts)
        }
    }

    private fun resolveWithCategory(
        index: Int,
        dto: MonthImportRowDto,
        date: LocalDate,
        type: MonthImportRowType,
        account: Account,
        accounts: List<Account>
    ): MonthImportRow {
        val resolution = resolveCategory(type, dto, account, accounts)
        val category = resolution.category
            ?: return invalidRow(index, dto, resolution.reason ?: InvalidReason.UNKNOWN_CATEGORY)
        val transaction = Transaction(
            id = 0,
            subcategory = category,
            amount = dto.amount,
            account = account,
            date = date,
            destinationAmount = if (type == MonthImportRowType.TRANSFER) dto.destinationAmount else null,
            description = dto.description?.trim()?.takeIf { it.isNotEmpty() },
            addedByAutomation = false
        )
        return MonthImportRow(index, dto, transaction, RowStatus.Ready)
    }

    private fun invalidRow(index: Int, dto: MonthImportRowDto, reason: InvalidReason) =
        MonthImportRow(index, dto, transaction = null, status = RowStatus.Invalid(reason))

    private data class CategoryResolution(val category: Category?, val reason: InvalidReason?)

    private fun resolveCategory(
        type: MonthImportRowType,
        dto: MonthImportRowDto,
        account: Account,
        accounts: List<Account>
    ): CategoryResolution = when (type) {
        MonthImportRowType.TRANSFER -> resolveTransfer(dto, account, accounts)
        MonthImportRowType.EXPENSE, MonthImportRowType.INCOME -> {
            val found = dto.category?.let { repository.getCategoryById(it.trim()) }
            val expected = if (type == MonthImportRowType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
            when {
                found == null -> CategoryResolution(null, InvalidReason.UNKNOWN_CATEGORY)
                found.type != expected -> CategoryResolution(null, InvalidReason.CATEGORY_TYPE_MISMATCH)
                else -> CategoryResolution(found, null)
            }
        }
    }

    private fun resolveTransfer(dto: MonthImportRowDto, source: Account, accounts: List<Account>): CategoryResolution {
        val destination = dto.toAccount?.let { resolveAccount(accounts, it) }
        val destinationAmount = dto.destinationAmount
        val crossCurrency = destination != null && destination.currency != source.currency
        return when {
            destination == null -> CategoryResolution(null, InvalidReason.UNKNOWN_DEST_ACCOUNT)
            destinationAmount != null && !destinationAmount.isPositiveAmount() ->
                CategoryResolution(null, InvalidReason.BAD_AMOUNT)
            crossCurrency && destinationAmount == null ->
                CategoryResolution(null, InvalidReason.MISSING_DESTINATION_AMOUNT)
            else -> CategoryResolution(transferCategory(destination), null)
        }
    }

    private fun transferCategory(destination: Account): Category {
        val base = repository.getCategoryById(INTERNAL_TRANSFER_ID)
            ?: Category(INTERNAL_TRANSFER_ID, "Internal Transfer", CategoryType.TRANSFER, emoji = "↔️")
        return base.copy(
            id = "$TRANSFER_PREFIX${destination.id}",
            title = "Transfer to ${destination.title}",
            parent = base
        )
    }

    private fun findDuplicate(
        tx: Transaction,
        existing: List<Transaction>,
        claimed: Set<Int>
    ): Transaction? {
        val cents = tx.amount.cents()
        return existing.asSequence()
            .filter { it.id !in claimed && it.account.id == tx.account.id && it.amount.cents() == cents }
            .filter { it.subcategory.type == tx.subcategory.type }
            .filter { abs(it.date.toEpochDays() - tx.date.toEpochDays()) <= DUPLICATE_WINDOW_DAYS }
            .minByOrNull { abs(it.date.toEpochDays() - tx.date.toEpochDays()) }
    }

    private fun resolveAccount(accounts: List<Account>, title: String): Account? {
        val needle = title.trim()
        if (needle.isEmpty()) return null
        return accounts.firstOrNull { it.title.equals(needle, ignoreCase = true) }
            ?: accounts.firstOrNull { it.title.contains(needle, ignoreCase = true) }
    }

    private fun parseDate(value: String): LocalDate? =
        runCatching { LocalDate.parse(value.trim()) }.getOrNull()

    private fun parseType(value: String): MonthImportRowType? = when (value.trim().lowercase()) {
        "expense" -> MonthImportRowType.EXPENSE
        "income" -> MonthImportRowType.INCOME
        "transfer" -> MonthImportRowType.TRANSFER
        else -> null
    }

    private fun Double.cents(): Long = (this * CENTS).roundToLong()

    private fun Double.isPositiveAmount(): Boolean = isFinite() && this > 0.0

    companion object {
        const val DUPLICATE_WINDOW_DAYS = 3
        private const val CENTS = 100
        private const val INTERNAL_TRANSFER_ID = "internal_transfer"
        private const val TRANSFER_PREFIX = "transfer_to_"
    }
}
