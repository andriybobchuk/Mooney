package com.andriybobchuk.mooney.mooney.presentation.monthimport

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andriybobchuk.mooney.core.presentation.designsystem.MooneyDesignSystem
import com.andriybobchuk.mooney.core.presentation.designsystem.components.CardVariant
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneyCard
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneySummaryCard
import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.formatWithCommas
import com.andriybobchuk.mooney.mooney.domain.monthimport.ImportMonth
import com.andriybobchuk.mooney.mooney.domain.monthimport.InvalidReason
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportPlan
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportRow
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.MonthImportParseError
import kotlinx.datetime.LocalDate
import mooney.composeapp.generated.resources.Res
import mooney.composeapp.generated.resources.month_import_account_label
import mooney.composeapp.generated.resources.month_import_error_bad_file
import mooney.composeapp.generated.resources.month_import_error_commit
import mooney.composeapp.generated.resources.month_import_error_empty
import mooney.composeapp.generated.resources.month_import_error_load
import mooney.composeapp.generated.resources.month_import_error_month
import mooney.composeapp.generated.resources.month_import_error_read
import mooney.composeapp.generated.resources.month_import_error_version
import mooney.composeapp.generated.resources.month_import_expenses
import mooney.composeapp.generated.resources.month_import_income
import mooney.composeapp.generated.resources.month_import_no_account
import mooney.composeapp.generated.resources.month_import_possible_duplicate_of
import mooney.composeapp.generated.resources.month_import_reason_bad_amount
import mooney.composeapp.generated.resources.month_import_reason_bad_date
import mooney.composeapp.generated.resources.month_import_reason_category_type_mismatch
import mooney.composeapp.generated.resources.month_import_reason_missing_destination_amount
import mooney.composeapp.generated.resources.month_import_reason_outside_month
import mooney.composeapp.generated.resources.month_import_reason_unknown_account
import mooney.composeapp.generated.resources.month_import_reason_unknown_category
import mooney.composeapp.generated.resources.month_import_reason_unknown_dest_account
import mooney.composeapp.generated.resources.month_import_reason_unknown_type
import mooney.composeapp.generated.resources.month_import_remove
import mooney.composeapp.generated.resources.month_import_rows_summary
import mooney.composeapp.generated.resources.month_import_transactions
import mooney.composeapp.generated.resources.month_import_transfers
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SummaryHeader(plan: MonthImportPlan, state: MonthImportState, currency: Currency?) {
    val symbol = currency?.symbol ?: ""
    MooneyCard(variant = CardVariant.FILLED, modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(
                text = monthLabel(plan.month.year, plan.month.month),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            val account = plan.defaultAccount
            Text(
                text = if (account != null) {
                    "${stringResource(Res.string.month_import_account_label)} · ${account.emoji} ${account.title}"
                } else {
                    stringResource(Res.string.month_import_no_account)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (account != null) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MooneyDesignSystem.Colors.Warning
                }
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MooneySummaryCard(
                    title = stringResource(Res.string.month_import_expenses),
                    value = amountLabel(state.totals.expenses, symbol),
                    modifier = Modifier.weight(1f),
                    containerColor = MooneyDesignSystem.Colors.Expense.copy(alpha = 0.12f),
                    contentColor = MooneyDesignSystem.Colors.Expense
                )
                MooneySummaryCard(
                    title = stringResource(Res.string.month_import_income),
                    value = amountLabel(state.totals.income, symbol),
                    modifier = Modifier.weight(1f),
                    containerColor = MooneyDesignSystem.Colors.Income.copy(alpha = 0.12f),
                    contentColor = MooneyDesignSystem.Colors.Income
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MooneySummaryCard(
                    title = stringResource(Res.string.month_import_transactions),
                    value = state.totals.count.toString(),
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
                MooneySummaryCard(
                    title = stringResource(Res.string.month_import_transfers),
                    value = amountLabel(state.totals.transfers, symbol),
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(
                    Res.string.month_import_rows_summary,
                    state.readyCount,
                    state.duplicateCount,
                    state.excludedCount
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun DayHeader(date: LocalDate?) {
    Text(
        text = date?.let { dayLabel(it) } ?: "",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp)
    )
}

@Composable
internal fun SectionHeader(title: String, hint: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Column(modifier = Modifier.padding(top = 20.dp, bottom = 6.dp, start = 4.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tint)
        Text(text = hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ImportRowItem(
    row: MonthImportRow,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val tx = row.transaction ?: return
    val duplicate = row.status as? RowStatus.PossibleDuplicate
    val container = if (duplicate != null) {
        MooneyDesignSystem.Colors.Warning.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
        Spacer(Modifier.size(4.dp))
        Text(text = tx.subcategory.resolveEmoji(), fontSize = 18.sp)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = tx.description ?: tx.subcategory.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tx.subcategory.title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (duplicate != null) {
                Text(
                    text = stringResource(
                        Res.string.month_import_possible_duplicate_of,
                        "${dayLabel(duplicate.existing.date)} · " +
                            amountLabel(duplicate.existing.amount, duplicate.existing.account.currency.symbol)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MooneyDesignSystem.Colors.Warning
                )
            }
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = amountLabel(tx.amount, tx.account.currency.symbol),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = amountColor(tx.subcategory.type)
        )
    }
}

@Composable
internal fun ExcludedRowItem(row: MonthImportRow, month: ImportMonth) {
    val reason = (row.status as? RowStatus.Invalid)?.reason ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = row.source.description ?: row.source.category ?: row.source.type,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${row.source.date} · ${reasonText(reason, month)}",
                style = MaterialTheme.typography.labelSmall,
                color = MooneyDesignSystem.Colors.Error
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = row.source.amount.formatWithCommas(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun RemovalRowItem(transaction: Transaction, ticked: Boolean, onToggle: () -> Unit) {
    val container = if (ticked) {
        MooneyDesignSystem.Colors.Error.copy(alpha = 0.16f)
    } else {
        MooneyDesignSystem.Colors.Error.copy(alpha = 0.06f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Checkbox(checked = ticked, onCheckedChange = { onToggle() })
        Spacer(Modifier.size(4.dp))
        Text(text = transaction.subcategory.resolveEmoji(), fontSize = 18.sp)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = transaction.description ?: transaction.subcategory.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${dayLabel(transaction.date)} · ${transaction.subcategory.title}" +
                    if (ticked) " · ${stringResource(Res.string.month_import_remove)}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (ticked) MooneyDesignSystem.Colors.Error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = amountLabel(transaction.amount, transaction.account.currency.symbol),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = amountColor(transaction.subcategory.type)
        )
    }
}

@Composable
internal fun ErrorCard(error: MonthImportError) {
    MooneyCard(
        variant = CardVariant.FILLED,
        containerColor = MooneyDesignSystem.Colors.Error.copy(alpha = 0.10f),
        contentColor = MooneyDesignSystem.Colors.Error,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = errorText(error), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun errorText(error: MonthImportError): String = when (error) {
    is MonthImportError.Parse -> when (error.error) {
        MonthImportParseError.NOT_JSON,
        MonthImportParseError.WRONG_FORMAT -> stringResource(Res.string.month_import_error_bad_file)
        MonthImportParseError.UNSUPPORTED_VERSION -> stringResource(Res.string.month_import_error_version)
        MonthImportParseError.BAD_MONTH -> stringResource(Res.string.month_import_error_month)
        MonthImportParseError.EMPTY -> stringResource(Res.string.month_import_error_empty)
    }
    MonthImportError.ReadFailed -> stringResource(Res.string.month_import_error_read)
    MonthImportError.LoadFailed -> stringResource(Res.string.month_import_error_load)
    MonthImportError.CommitFailed -> stringResource(Res.string.month_import_error_commit)
}

@Composable
private fun reasonText(reason: InvalidReason, month: ImportMonth): String = when (reason) {
    InvalidReason.BAD_DATE -> stringResource(Res.string.month_import_reason_bad_date)
    InvalidReason.OUTSIDE_MONTH ->
        stringResource(Res.string.month_import_reason_outside_month, monthLabel(month.year, month.month))
    InvalidReason.BAD_AMOUNT -> stringResource(Res.string.month_import_reason_bad_amount)
    InvalidReason.UNKNOWN_TYPE -> stringResource(Res.string.month_import_reason_unknown_type)
    InvalidReason.UNKNOWN_ACCOUNT -> stringResource(Res.string.month_import_reason_unknown_account)
    InvalidReason.UNKNOWN_CATEGORY -> stringResource(Res.string.month_import_reason_unknown_category)
    InvalidReason.CATEGORY_TYPE_MISMATCH -> stringResource(Res.string.month_import_reason_category_type_mismatch)
    InvalidReason.UNKNOWN_DEST_ACCOUNT -> stringResource(Res.string.month_import_reason_unknown_dest_account)
    InvalidReason.MISSING_DESTINATION_AMOUNT ->
        stringResource(Res.string.month_import_reason_missing_destination_amount)
}

@Composable
private fun amountColor(type: CategoryType): Color = when (type) {
    CategoryType.EXPENSE -> MooneyDesignSystem.Colors.Expense
    CategoryType.INCOME -> MooneyDesignSystem.Colors.Income
    CategoryType.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
}
