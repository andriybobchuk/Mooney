package com.andriybobchuk.mooney.mooney.presentation.monthimport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andriybobchuk.mooney.core.platform.FileError
import com.andriybobchuk.mooney.core.platform.FileHandler
import com.andriybobchuk.mooney.core.presentation.designsystem.MooneyDesignSystem
import com.andriybobchuk.mooney.core.presentation.designsystem.components.ButtonSize
import com.andriybobchuk.mooney.core.presentation.designsystem.components.ButtonVariant
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneyButton
import com.andriybobchuk.mooney.core.presentation.i18n.localizedMonthName
import com.andriybobchuk.mooney.mooney.domain.formatWithCommas
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportPlan
import com.andriybobchuk.mooney.mooney.domain.monthimport.RowStatus
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import mooney.composeapp.generated.resources.Res
import mooney.composeapp.generated.resources.cancel
import mooney.composeapp.generated.resources.month_import_choose_another
import mooney.composeapp.generated.resources.month_import_choose_file
import mooney.composeapp.generated.resources.month_import_confirm_body
import mooney.composeapp.generated.resources.month_import_confirm_removals
import mooney.composeapp.generated.resources.month_import_confirm_title
import mooney.composeapp.generated.resources.month_import_cta
import mooney.composeapp.generated.resources.month_import_cta_removals
import mooney.composeapp.generated.resources.month_import_done_body
import mooney.composeapp.generated.resources.month_import_done_button
import mooney.composeapp.generated.resources.month_import_done_title
import mooney.composeapp.generated.resources.month_import_excluded
import mooney.composeapp.generated.resources.month_import_excluded_hint
import mooney.composeapp.generated.resources.month_import_existing_hint
import mooney.composeapp.generated.resources.month_import_existing_not_in_file
import mooney.composeapp.generated.resources.month_import_import_action
import mooney.composeapp.generated.resources.month_import_intro
import mooney.composeapp.generated.resources.month_import_select_all
import mooney.composeapp.generated.resources.month_import_select_none
import mooney.composeapp.generated.resources.month_import_title
import org.koin.compose.koinInject
import org.jetbrains.compose.resources.stringResource

/**
 * Settings → Data → "Import transactions for a month".
 *
 * Idle: the user picks a `mooney-month-import` JSON file (read here, same as
 * the other Settings imports, and handed to the VM as text).
 * Preview: every row the file produced, resolved and classified. READY rows
 * are pre-selected; possible duplicates are highlighted and off by default;
 * invalid rows sit in an Excluded section and can never be inserted; existing
 * month transactions that the file does not account for can be ticked for
 * removal. Nothing is written until the confirm dialog is accepted.
 */
@Composable
fun MonthImportScreen(
    viewModel: MonthImportViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val fileHandler = koinInject<FileHandler>()
    val scope = rememberCoroutineScope()

    val pickFile: () -> Unit = {
        scope.launch {
            fileHandler.pickAndReadTextFile()
                .onSuccess { content ->
                    viewModel.onAction(
                        if (content != null) MonthImportAction.FileLoaded(content) else MonthImportAction.FileReadFailed
                    )
                }
                .onFailure { error ->
                    if (error !is FileError.NoFileSelected) viewModel.onAction(MonthImportAction.FileReadFailed)
                }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { MonthImportTopBar(state = state, onClose = onBackClick) }
    ) { padding ->
        when (val phase = state.phase) {
            MonthImportPhase.Idle -> IdleContent(
                padding = padding,
                error = state.error,
                onPickFile = pickFile
            )
            MonthImportPhase.Loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            MonthImportPhase.Preview, MonthImportPhase.Committing -> PreviewContent(
                state = state,
                padding = padding,
                onAction = viewModel::onAction
            )
            is MonthImportPhase.Done -> DoneContent(
                padding = padding,
                inserted = phase.inserted,
                removed = phase.removed,
                onDone = onBackClick
            )
        }
    }

    if (state.showConfirm) {
        state.plan?.let { plan ->
            ConfirmDialog(
                plan = plan,
                state = state,
                onConfirm = { viewModel.onAction(MonthImportAction.ConfirmCommit) },
                onDismiss = { viewModel.onAction(MonthImportAction.DismissConfirm) }
            )
        }
    }
}

@Composable
private fun MonthImportTopBar(state: MonthImportState, onClose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = null)
        }
        Spacer(Modifier.size(4.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.month_import_title),
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp
            )
            if (state.rows.isNotEmpty()) {
                Text(
                    text = "${state.selectedCount} / ${state.selectableRows.size}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun IdleContent(
    padding: PaddingValues,
    error: MonthImportError?,
    onPickFile: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(Res.string.month_import_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (error != null) {
            Spacer(Modifier.height(16.dp))
            ErrorCard(error = error)
        }
        Spacer(Modifier.height(24.dp))
        MooneyButton(
            text = stringResource(
                if (error != null) Res.string.month_import_choose_another else Res.string.month_import_choose_file
            ),
            onClick = onPickFile,
            size = ButtonSize.LARGE,
            fullWidth = true
        )
    }
}

@Composable
private fun PreviewContent(
    state: MonthImportState,
    padding: PaddingValues,
    onAction: (MonthImportAction) -> Unit
) {
    val plan = state.plan ?: return
    val currency = plan.defaultAccount?.currency
        ?: plan.rows.firstNotNullOfOrNull { it.transaction?.account?.currency }
    val valid = plan.rows
        .filter { it.isSelectable }
        .sortedWith(compareBy({ it.transaction?.date }, { it.index }))
    val byDay = valid.groupBy { it.transaction?.date }
    val excluded = plan.rows.filter { it.status is RowStatus.Invalid }
    val allReadySelected = plan.rows.filter { it.status is RowStatus.Ready }.all { it.index in state.selected }

    Column(Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "header") {
                SummaryHeader(plan = plan, state = state, currency = currency)
                Spacer(Modifier.height(8.dp))
                if (state.error is MonthImportError.CommitFailed) {
                    ErrorCard(error = state.error)
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { onAction(MonthImportAction.SelectAllReady(select = !allReadySelected)) }) {
                        Text(
                            text = stringResource(
                                if (allReadySelected) Res.string.month_import_select_none
                                else Res.string.month_import_select_all
                            ),
                            fontSize = 13.sp
                        )
                    }
                }
            }
            byDay.forEach { (date, rows) ->
                item(key = "day-${date}") { DayHeader(date = date) }
                items(items = rows, key = { "row-${it.index}" }) { row ->
                    ImportRowItem(
                        row = row,
                        selected = row.index in state.selected,
                        onToggle = { onAction(MonthImportAction.ToggleRow(row.index)) }
                    )
                }
            }
            if (excluded.isNotEmpty()) {
                item(key = "excluded-header") {
                    SectionHeader(
                        title = stringResource(Res.string.month_import_excluded, excluded.size),
                        hint = stringResource(Res.string.month_import_excluded_hint)
                    )
                }
                items(items = excluded, key = { "excluded-${it.index}" }) { row ->
                    ExcludedRowItem(row = row, month = plan.month)
                }
            }
            if (plan.existingUnmatched.isNotEmpty()) {
                item(key = "existing-header") {
                    SectionHeader(
                        title = stringResource(Res.string.month_import_existing_not_in_file, plan.existingUnmatched.size),
                        hint = stringResource(Res.string.month_import_existing_hint),
                        tint = MooneyDesignSystem.Colors.Error
                    )
                }
                items(items = plan.existingUnmatched, key = { "existing-${it.id}" }) { tx ->
                    RemovalRowItem(
                        transaction = tx,
                        ticked = tx.id in state.removals,
                        onToggle = { onAction(MonthImportAction.ToggleRemoval(tx.id)) }
                    )
                }
            }
        }
        CommitBar(state = state, onCommit = { onAction(MonthImportAction.RequestCommit) })
    }
}

@Composable
private fun CommitBar(state: MonthImportState, onCommit: () -> Unit) {
    val label = if (state.removalCount > 0) {
        stringResource(Res.string.month_import_cta_removals, state.selectedCount, state.removalCount)
    } else {
        stringResource(Res.string.month_import_cta, state.selectedCount)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        MooneyButton(
            text = label,
            onClick = onCommit,
            enabled = state.canCommit,
            loading = state.isCommitting,
            size = ButtonSize.LARGE,
            variant = if (state.removalCount > 0) ButtonVariant.DESTRUCTIVE else ButtonVariant.PRIMARY,
            fullWidth = true
        )
    }
}

@Composable
private fun ConfirmDialog(
    plan: MonthImportPlan,
    state: MonthImportState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val monthLabel = monthLabel(plan.month.year, plan.month.month)
    val accountLabel = plan.defaultAccount?.title
        ?: plan.rows.firstNotNullOfOrNull { it.transaction?.account?.title } ?: ""
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.month_import_confirm_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.month_import_confirm_body, state.selectedCount, accountLabel, monthLabel))
                if (state.removalCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(Res.string.month_import_confirm_removals, state.removalCount),
                        color = MooneyDesignSystem.Colors.Error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.month_import_import_action)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        }
    )
}

@Composable
private fun DoneContent(padding: PaddingValues, inserted: Int, removed: Int, onDone: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(Res.string.month_import_done_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.month_import_done_body, inserted, removed),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        MooneyButton(
            text = stringResource(Res.string.month_import_done_button),
            onClick = onDone,
            size = ButtonSize.LARGE,
            fullWidth = true
        )
    }
}

@Composable
internal fun monthLabel(year: Int, month: Int): String = "${localizedMonthName(month)} $year"

@Composable
internal fun dayLabel(date: LocalDate): String =
    "${date.dayOfMonth} ${localizedMonthName(date.monthNumber, short = true)}"

internal fun amountLabel(amount: Double, symbol: String): String = "${amount.formatWithCommas()} $symbol"
