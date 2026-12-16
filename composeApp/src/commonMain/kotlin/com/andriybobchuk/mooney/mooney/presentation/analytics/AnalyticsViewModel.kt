package com.andriybobchuk.mooney.mooney.presentation.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andriybobchuk.mooney.core.analytics.AnalyticsTracker
import com.andriybobchuk.mooney.mooney.data.GlobalConfig
import com.andriybobchuk.mooney.mooney.domain.AnalyticsMetric
import com.andriybobchuk.mooney.mooney.domain.Category
import com.andriybobchuk.mooney.mooney.domain.CategorySheetType
import com.andriybobchuk.mooney.mooney.domain.CategoryType
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.ExchangeRates
import com.andriybobchuk.mooney.mooney.domain.MonthKey
import com.andriybobchuk.mooney.mooney.domain.MonthlyMetricSnapshot
import com.andriybobchuk.mooney.mooney.domain.TopCategorySummary
import com.andriybobchuk.mooney.mooney.domain.Transaction
import com.andriybobchuk.mooney.mooney.domain.usecase.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

data class AnalyticsState(
    val selectedMonth: MonthKey = MonthKey.current(),
    val totalRevenuePlnForMonth: Double = 0.0,
    val transactionsForMonth: List<Transaction?> = emptyList(),
    val metrics: List<AnalyticsMetric> = emptyList(),
    /** The last 12 months up to the chart anchor — the default 6mo / 1y chart window. */
    val historicalMetrics: List<MonthlyMetricSnapshot> = emptyList(),
    val topCategories: List<TopCategorySummary> = emptyList(),
    val subcategories: List<TopCategorySummary> = emptyList(),
    val selectedCategory: Category? = null,
    val isSubcategorySheetOpen: Boolean = false,
    val isCategorySheetOpen: Boolean = false,
    val categorySheetType: CategorySheetType? = null,
    /**
     * The [CategorySheetType] whose rows are in [sheetCategories] — set by
     * both the inline sheet path and the full-screen breakdown route, and
     * kept after the sheet closes so ledger and budget changes keep the
     * last breakdown fresh.
     */
    val lastLoadedSheetType: CategorySheetType? = null,
    val isNetIncomeSheetOpen: Boolean = false,
    /** A recomputation is in flight (month switch, ledger edit). */
    val isLoading: Boolean = false,
    /**
     * True until the first full computation lands — metrics, chart data and
     * lifetime together — so the cold-start shimmer never gives way to a
     * half-filled layout.
     */
    val isInitialLoading: Boolean = true,
    val sheetCategories: List<TopCategorySummary> = emptyList(),
    /** A breakdown was requested whose rows are not computed yet. */
    val isSheetLoading: Boolean = false,
    val isTransactionsSheetOpen: Boolean = false,
    val transactionsSheetCategory: Category? = null,
    val transactionsForCategory: List<Transaction> = emptyList(),
    /** Snapshot of current rates so UI can convert transaction amounts to base currency. */
    val exchangeRates: ExchangeRates = ExchangeRates(emptyMap()),
    /** Every month up to the chart anchor (60), oldest first. Computed with everything else. */
    val lifetimeMetrics: List<MonthlyMetricSnapshot> = emptyList(),
    val isLifetimeLoading: Boolean = true,
    /**
     * Sum of all account balances (assets minus liabilities) converted to
     * base currency. Updated whenever accounts emit.
     */
    val currentNetWorth: Double = 0.0,
    /**
     * Per-month transaction count across the entire ledger — INCLUDING future
     * months if the user has planned any. Drives the month-picker's caption
     * (dots under each cell) and, load-bearing, the future-month unlock: any
     * future month with count > 0 becomes selectable in the picker.
     */
    val monthlyTransactionCounts: Map<MonthKey, Int> = emptyMap(),
    /**
     * User-deselected category ids on the breakdown screen — long-press a row
     * to toggle. Lets the user ask "what would my spending look like without
     * Food?" Rows in this set render muted + strikethrough; the hero total
     * and the selected month's bar subtract their contribution. Sticky across
     * month changes; cleared when switching sheet type.
     */
    val deselectedCategoryIds: Set<String> = emptySet(),
    /**
     * Base-currency sum of the selected month's transactions whose category
     * (or parent) is in [deselectedCategoryIds], keyed by that month. The
     * breakdown chart subtracts it from the bar.
     */
    val monthlyDeductions: Map<MonthKey, Double> = emptyMap(),
    /**
     * Sum of every general expense category's monthly budget, minus the rows
     * in [deselectedCategoryIds]. 0 when no budgets are set or the loaded
     * sheet isn't Expenses.
     */
    val expenseBudgetTotal: Double = 0.0
)

/**
 * Everything one analytics computation depends on. Built from the cache
 * snapshot and the user's selections; a change in any field re-runs the
 * pipeline, an identical set does not.
 */
private data class AnalyticsInputs(
    val transactions: List<Transaction>,
    val categories: List<Category>,
    val selectedMonth: MonthKey,
    val sheetType: CategorySheetType?,
    val deselectedCategoryIds: Set<String>,
    val baseCurrency: Currency,
    val refreshTick: Int
)

/** The result of one pipeline run, applied to the state in a single update. */
private data class AnalyticsComputation(
    val monthlyCounts: Map<MonthKey, Int>,
    val transactionsForMonth: List<Transaction>,
    val totalRevenue: Double,
    val topCategories: List<TopCategorySummary>,
    val metrics: List<AnalyticsMetric>,
    val lifetimeMetrics: List<MonthlyMetricSnapshot>,
    val exchangeRates: ExchangeRates,
    val sheetCategories: List<TopCategorySummary>,
    val expenseBudgetTotal: Double,
    val monthlyDeductions: Map<MonthKey, Double>
)

/**
 * Every number on the Analytics surfaces comes out of one pipeline: the
 * cached ledger is read once per change and bucketed by month, and the
 * selected month's metrics, the 6M/12M baselines, the chart, the lifetime
 * series and the open breakdown are all derived from that on the default
 * dispatcher. A newer input cancels a computation still in flight, so
 * results never land out of order.
 */
@Suppress("LongParameterList")
class AnalyticsViewModel(
    private val calculateMonthlyAnalyticsUseCase: CalculateMonthlyAnalyticsUseCase,
    private val currencyManagerUseCase: CurrencyManagerUseCase,
    private val calculateAnalyticsMetricsUseCase: CalculateAnalyticsMetricsUseCase,
    private val calculateTrailingAverageUseCase: CalculateTrailingAverageUseCase,
    private val loadHistoricalAnalyticsUseCase: LoadHistoricalAnalyticsUseCase,
    private val loadCategoriesForSheetTypeUseCase: LoadCategoriesForSheetTypeUseCase,
    private val calculateTotalBudgetUseCase: CalculateTotalBudgetUseCase,
    private val analyticsTracker: AnalyticsTracker,
    private val getAccountsUseCase: GetAccountsUseCase,
    private val calculateNetWorthUseCase: CalculateNetWorthUseCase,
    // Direct DAO access so the "Set a limit" button in the category-detail
    // sheet can persist without a round-trip through a dedicated use case.
    private val categoryDao: com.andriybobchuk.mooney.core.data.database.CategoryDao,
    private val coreRepository: com.andriybobchuk.mooney.mooney.domain.CoreRepository,
    private val appDataCache: com.andriybobchuk.mooney.mooney.domain.cache.AppDataCache
) : ViewModel() {

    private val _state = MutableStateFlow(AnalyticsState())
    val state: StateFlow<AnalyticsState> = _state

    private val baseCurrency = MutableStateFlow(GlobalConfig.baseCurrency)
    private val requestedSheetType = MutableStateFlow<CategorySheetType?>(null)
    private val refreshTick = MutableStateFlow(0)

    init {
        observePipeline()
        observeBaseCurrency()
        observeNetWorth()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observePipeline() {
        val selections = _state
            .map { it.selectedMonth to it.deselectedCategoryIds }
            .distinctUntilChanged()
        combine(
            appDataCache.snapshot.filter { it.isReady },
            selections,
            requestedSheetType,
            baseCurrency,
            refreshTick
        ) { snapshot, (month, deselected), sheetType, currency, tick ->
            AnalyticsInputs(
                transactions = snapshot.transactions,
                categories = snapshot.categories,
                selectedMonth = month,
                sheetType = sheetType,
                deselectedCategoryIds = deselected,
                baseCurrency = currency,
                refreshTick = tick
            )
        }
            .distinctUntilChanged()
            .onEach { _state.update { it.copy(isLoading = true) } }
            .mapLatest { inputs -> runCatchingCompute(inputs) }
            .onEach { (inputs, result) -> result?.let { apply(inputs, it) } }
            .launchIn(viewModelScope)
    }

    private suspend fun runCatchingCompute(inputs: AnalyticsInputs): Pair<AnalyticsInputs, AnalyticsComputation?> =
        try {
            inputs to withContext(Dispatchers.Default) { compute(inputs) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, isSheetLoading = false) }
            analyticsTracker.recordException(e, "Analytics")
            inputs to null
        }

    private fun compute(inputs: AnalyticsInputs): AnalyticsComputation {
        val transactions = inputs.transactions
        val month = inputs.selectedMonth
        val currency = inputs.baseCurrency
        val exchangeRates = currencyManagerUseCase.getCurrentExchangeRates()

        val counts = transactions.groupingBy { MonthKey(it.date.year, it.date.monthNumber) }.eachCount()
        val lifetime = loadHistoricalAnalyticsUseCase(
            transactions = transactions,
            anchorMonth = chartAnchorMonth(counts),
            monthCount = LIFETIME_MONTHS,
            baseCurrency = currency
        )
        val current = calculateMonthlyAnalyticsUseCase(
            transactions,
            month.firstDay(),
            month.firstDayOfNextMonth(),
            currency
        )
        // Baseline = per-month averages of the 6 and 12 months BEFORE the
        // selected one (months with no transactions excluded), so a single
        // odd month can't swing every card.
        val trailing = loadHistoricalAnalyticsUseCase(
            transactions = transactions,
            anchorMonth = month.previousMonth(),
            monthCount = TRAILING_AVERAGE_MONTHS,
            baseCurrency = currency
        )
        val metrics = calculateAnalyticsMetricsUseCase(
            currentRevenue = current.totalRevenue,
            currentExpenses = current.totalExpenses,
            currentTransactions = current.transactions,
            baselines = COMPARISON_WINDOWS.mapNotNull { calculateTrailingAverageUseCase(trailing, it) },
            baseCurrency = currency,
            exchangeRates = exchangeRates
        )
        val sheetType = inputs.sheetType
        return AnalyticsComputation(
            monthlyCounts = counts,
            transactionsForMonth = current.transactions,
            totalRevenue = current.totalRevenue,
            topCategories = current.topCategories,
            metrics = metrics,
            lifetimeMetrics = lifetime,
            exchangeRates = exchangeRates,
            sheetCategories = if (sheetType == null) {
                emptyList()
            } else {
                computeSheet(sheetType, inputs, current.transactions, exchangeRates)
            },
            expenseBudgetTotal = if (sheetType == CategorySheetType.OPERATING_COSTS) {
                calculateTotalBudgetUseCase(inputs.categories, inputs.deselectedCategoryIds)
            } else {
                0.0
            },
            monthlyDeductions = computeDeductions(inputs, current.transactions, exchangeRates)
        )
    }

    private fun computeSheet(
        sheetType: CategorySheetType,
        inputs: AnalyticsInputs,
        currentTransactions: List<Transaction>,
        exchangeRates: ExchangeRates
    ): List<TopCategorySummary> {
        val month = inputs.selectedMonth
        val previous = month.previousMonth()
        val windowStart = month.monthsAgo(TRAILING_AVERAGE_MONTHS).firstDay()
        val windowEnd = month.firstDay()
        val trailingTransactions = inputs.transactions.filter { it.date >= windowStart && it.date < windowEnd }
        return loadCategoriesForSheetTypeUseCase(
            sheetType = sheetType,
            currentTransactions = currentTransactions,
            previousMonthTransactions = trailingTransactions.filter {
                it.date >= previous.firstDay() && it.date < previous.firstDayOfNextMonth()
            },
            baseCurrency = inputs.baseCurrency,
            exchangeRates = exchangeRates,
            selectedMonth = month,
            trailingTransactions = trailingTransactions
        )
    }

    /**
     * Base-currency sum of the selected month's transactions in a
     * deselected category, for the breakdown's hero total and bar. Only the
     * selected month: excluding "Food" is a question about THIS month, not
     * a rewrite of history.
     */
    private fun computeDeductions(
        inputs: AnalyticsInputs,
        currentTransactions: List<Transaction>,
        exchangeRates: ExchangeRates
    ): Map<MonthKey, Double> {
        val deselected = inputs.deselectedCategoryIds
        val sheetType = inputs.sheetType
        if (deselected.isEmpty() || sheetType == null) return emptyMap()
        val relevantType = when (sheetType) {
            CategorySheetType.REVENUE -> CategoryType.INCOME
            CategorySheetType.OPERATING_COSTS, CategorySheetType.TAXES -> CategoryType.EXPENSE
        }
        val deduction = currentTransactions
            .asSequence()
            .filter { it.subcategory.type == relevantType }
            .filter { tx ->
                val cat = tx.subcategory
                cat.id in deselected || cat.parent?.id in deselected || cat.getRoot().id in deselected
            }
            .sumOf { exchangeRates.convert(it.amount, it.account.currency, inputs.baseCurrency) }
        return mapOf(inputs.selectedMonth to deduction)
    }

    private fun apply(inputs: AnalyticsInputs, result: AnalyticsComputation) {
        _state.update {
            it.copy(
                monthlyTransactionCounts = result.monthlyCounts,
                transactionsForMonth = result.transactionsForMonth,
                totalRevenuePlnForMonth = result.totalRevenue,
                topCategories = result.topCategories,
                metrics = result.metrics,
                historicalMetrics = result.lifetimeMetrics.takeLast(HISTORICAL_MONTHS),
                lifetimeMetrics = result.lifetimeMetrics,
                exchangeRates = result.exchangeRates,
                sheetCategories = result.sheetCategories,
                lastLoadedSheetType = inputs.sheetType,
                expenseBudgetTotal = result.expenseBudgetTotal,
                monthlyDeductions = result.monthlyDeductions,
                isLoading = false,
                isInitialLoading = false,
                isLifetimeLoading = false,
                isSheetLoading = false
            )
        }
        clampSelectedMonthIfNeeded(result.monthlyCounts)
    }

    /**
     * The anchor month for the chart and lifetime windows — the furthest
     * month with data if it's past today, otherwise today. This is what
     * makes a planned Sep tx pull the 6mo window to Apr-Sep instead of
     * clipping to Mar-Aug.
     */
    private fun chartAnchorMonth(counts: Map<MonthKey, Int>): MonthKey {
        val current = MonthKey.current()
        val furthest = counts.keys.maxByOrNull { it.ordinal() }
        return if (furthest != null && furthest.ordinal() > current.ordinal()) furthest else current
    }

    private fun clampSelectedMonthIfNeeded(counts: Map<MonthKey, Int>) {
        val current = MonthKey.current()
        val selected = _state.value.selectedMonth
        if (selected.ordinal() > current.ordinal() && (counts[selected] ?: 0) == 0) {
            // User deleted the last future-month tx that made this month
            // reachable — snap back to current month.
            _state.update { it.copy(selectedMonth = current) }
        }
    }

    private fun MonthKey.ordinal(): Int = year * MONTHS_PER_YEAR + month

    private fun observeNetWorth() {
        viewModelScope.launch {
            getAccountsUseCase().collect { rawAccounts ->
                val accounts = rawAccounts.filterNotNull()
                val currency = baseCurrency.value
                val result = calculateNetWorthUseCase(
                    accounts = accounts,
                    selectedCurrency = currency,
                    baseCurrency = currency
                )
                _state.update { it.copy(currentNetWorth = result.totalNetWorth) }
            }
        }
    }

    private fun observeBaseCurrency() {
        viewModelScope.launch {
            GlobalConfig.baseCurrencyFlow.collect { baseCurrency.value = it }
        }
    }

    /**
     * Re-runs the pipeline on the same inputs. Cheap now, and the only way
     * a refreshed exchange-rate table (not part of the cache snapshot)
     * reaches the numbers.
     */
    fun refresh() {
        refreshTick.update { it + 1 }
    }

    fun onMonthSelected(month: MonthKey) {
        _state.update { it.copy(selectedMonth = month) }
    }

    fun onCategoryClicked(category: Category) {
        // Open the transactions list directly for this category and all of
        // its subcategories combined.
        val transactions = _state.value.transactionsForMonth.filterNotNull()
        val matching = transactions.filter { tx ->
            tx.subcategory.id == category.id || tx.subcategory.parent?.id == category.id
        }
        _state.update {
            it.copy(
                isTransactionsSheetOpen = true,
                transactionsSheetCategory = category,
                transactionsForCategory = matching
            )
        }
    }

    fun onSubcategorySheetDismissed() {
        _state.update {
            it.copy(
                isSubcategorySheetOpen = false,
                selectedCategory = null,
                subcategories = emptyList()
            )
        }
    }

    /**
     * Set (or clear with null) the monthly budget on a category from the
     * transactions detail sheet. The sheet stays open. The cache re-emits
     * on the write, so every surface showing budgets refreshes through the
     * pipeline; only the open sheet's own Category ref is swapped here.
     */
    fun setCategoryMonthlyLimit(categoryId: String, limit: Double?) {
        viewModelScope.launch {
            try {
                val existing = categoryDao.getById(categoryId) ?: return@launch
                if (existing.monthlyLimit == limit) return@launch
                categoryDao.upsert(existing.copy(monthlyLimit = limit))
                withContext(Dispatchers.Default) { coreRepository.reloadCategories() }
                val fresh = coreRepository.getCategoryById(categoryId)
                if (fresh != null && _state.value.transactionsSheetCategory?.id == categoryId) {
                    _state.update { it.copy(transactionsSheetCategory = fresh) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort — sheet stays open, user can retry
            }
        }
    }

    fun onLeafCategoryClicked(category: Category) {
        val transactions = _state.value.transactionsForMonth.filterNotNull()
        val matching = transactions.filter { it.subcategory.id == category.id }
        _state.update {
            it.copy(
                isTransactionsSheetOpen = true,
                transactionsSheetCategory = category,
                transactionsForCategory = matching
            )
        }
    }

    fun onTransactionsSheetDismissed() {
        _state.update {
            it.copy(
                isTransactionsSheetOpen = false,
                transactionsSheetCategory = null,
                transactionsForCategory = emptyList()
            )
        }
    }

    fun onMetricCardClicked(metricTitle: String) {
        when (metricTitle) {
            "Net Income" -> {
                _state.update { it.copy(isNetIncomeSheetOpen = true) }
            }
            else -> {
                val sheetType = when (metricTitle) {
                    "Revenue" -> CategorySheetType.REVENUE
                    "Expenses" -> CategorySheetType.OPERATING_COSTS
                    "Taxes" -> CategorySheetType.TAXES
                    else -> return
                }

                _state.update {
                    it.copy(
                        categorySheetType = sheetType,
                        isCategorySheetOpen = true
                    )
                }
                loadCategoriesForSheetType(sheetType)
            }
        }
    }

    fun onCategorySheetDismissed() {
        _state.update {
            it.copy(
                isCategorySheetOpen = false,
                categorySheetType = null
            )
        }
    }

    fun onNetIncomeSheetDismissed() {
        _state.update { it.copy(isNetIncomeSheetOpen = false) }
    }

    /**
     * Ask the pipeline for a breakdown. Switching sheet type (Revenue ↔
     * Expenses ↔ Taxes) invalidates the user's deselection — the ids would
     * no longer match the row list — and clears the stale rows so the
     * screen shows a shimmer instead of the other sheet's numbers.
     */
    fun loadCategoriesForSheetType(sheetType: CategorySheetType) {
        if (requestedSheetType.value == sheetType) return
        _state.update {
            it.copy(
                sheetCategories = emptyList(),
                deselectedCategoryIds = emptySet(),
                monthlyDeductions = emptyMap(),
                expenseBudgetTotal = 0.0,
                isSheetLoading = true
            )
        }
        requestedSheetType.value = sheetType
    }

    /**
     * Flips a category's selected state on the Expenses/Revenue breakdown.
     * Hooked up to the row's long-press; the pipeline recomputes the hero
     * total's deductions and the budget total.
     */
    fun toggleCategorySelection(categoryId: String) {
        _state.update {
            val current = it.deselectedCategoryIds
            it.copy(deselectedCategoryIds = if (categoryId in current) current - categoryId else current + categoryId)
        }
    }

    private companion object {
        const val LIFETIME_MONTHS = 60
        const val HISTORICAL_MONTHS = 12
        const val TRAILING_AVERAGE_MONTHS = 12
        const val MONTHS_PER_YEAR = 12
        /** Shortest first — the cards and breakdown rows print them in this order. */
        val COMPARISON_WINDOWS = listOf(6, TRAILING_AVERAGE_MONTHS)
    }
}
