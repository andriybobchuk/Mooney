package com.andriybobchuk.mooney.mooney.presentation.assets

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import com.andriybobchuk.mooney.app.appColors
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneyBottomSheet
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneyButton
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneyTextField
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MooneyCard
import com.andriybobchuk.mooney.core.presentation.designsystem.components.ButtonVariant
import com.andriybobchuk.mooney.core.presentation.designsystem.components.MeshGradientBackground
import com.andriybobchuk.mooney.core.premium.PaywallSheet
import com.andriybobchuk.mooney.core.testing.TestTags
import com.andriybobchuk.mooney.core.testing.mooneyTestTag
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andriybobchuk.mooney.core.data.database.AssetCategoryEntity
import com.andriybobchuk.mooney.core.presentation.Toolbars
import com.andriybobchuk.mooney.mooney.data.GlobalConfig
import com.andriybobchuk.mooney.mooney.data.localizedAssetCategoryTitle
import com.andriybobchuk.mooney.mooney.domain.Currency
import com.andriybobchuk.mooney.mooney.domain.FeatureFlags
import com.andriybobchuk.mooney.mooney.domain.LicensePlate
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.andriybobchuk.mooney.mooney.domain.formatWithCommas
import com.andriybobchuk.mooney.mooney.domain.parseAmountInput
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import mooney.composeapp.generated.resources.Res
import mooney.composeapp.generated.resources.*
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetsScreen(
    viewModel: AssetsViewModel = koinViewModel(),
    bottomNavbar: @Composable () -> Unit,
    onSettingsClick: () -> Unit = {},
    onGoalsClick: (() -> Unit)? = null,
    onNavigateToAssetCategories: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val assets = state.assets
    val totalNetWorth = state.totalNetWorth

    // Achieved goals count for badge
    var achievedGoalsCount by remember { mutableStateOf(0) }
    if (onGoalsClick != null) {
        val getGoalsUseCase: com.andriybobchuk.mooney.mooney.domain.usecase.GetGoalsUseCase = org.koin.compose.koinInject()
        val enrichGoalsUseCase: com.andriybobchuk.mooney.mooney.domain.usecase.EnrichGoalsWithProgressUseCase = org.koin.compose.koinInject()
        LaunchedEffect(Unit) {
            getGoalsUseCase().collect { goals ->
                val enriched = enrichGoalsUseCase(goals)
                achievedGoalsCount = enriched.count { gwp ->
                    gwp.progress?.progressPercentage?.let { it >= 100.0 } == true
                }
            }
        }
    }

    // Sheet
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showSheet by remember { mutableStateOf(false) }
    var editingAsset by remember { mutableStateOf<UiAsset?>(null) }
    var detailAsset by remember { mutableStateOf<UiAsset?>(null) }
    var reconcilingAsset by remember { mutableStateOf<UiAsset?>(null) }
    var showFlexSheet by remember { mutableStateOf(false) }
    // Overflow-menu visibility for the top-bar 3-dot button. Only ever opened
    // when state.hasLiabilities is true (button itself is hidden otherwise).
    var showAssetsMenu by remember { mutableStateOf(false) }
    var showReviewPrePrompt by remember { mutableStateOf(false) }
    var showReviewFeedback by remember { mutableStateOf(false) }
    val flexCoroutineScope = rememberCoroutineScope()
    val fileHandler = org.koin.compose.koinInject<com.andriybobchuk.mooney.core.platform.FileHandler>()
    val requestReviewUseCase = org.koin.compose.koinInject<com.andriybobchuk.mooney.core.review.RequestReviewUseCase>()
    val imageStorage = org.koin.compose.koinInject<com.andriybobchuk.mooney.core.data.ImageStorage>()
    // Wrapped shimmer flag — guarantees a visible loading state on cold start
    // even when the cache resolves within a frame.
    val showShimmer by com.andriybobchuk.mooney.core.presentation.rememberMinDisplayShimmer(state.isInitialLoading)
    // Don't treat "still loading" as empty — otherwise we'd flash the empty-state
    // CTA during the brief network rate fetch on cold start.
    val isEmptyState = assets.isEmpty() && !showShimmer

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.background(Color.Transparent),
        topBar = {
            Toolbars.Primary(
                containerColor = Color.Transparent,
                titleContent = {
                    // Currency-cycle tap removed — header always renders
                    // in base currency. Long-press still opens the Flex
                    // screen (the full-screen flex-with-chart surface).
                    @OptIn(ExperimentalFoundationApi::class)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { showFlexSheet = true }
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        // Either net worth (default) or gross-assets — toggled
                        // from the overflow menu when the user has liabilities.
                        // Conversion to the displayed currency uses the same
                        // pre-computed rate the net-worth flow uses, so totals
                        // stay consistent across the cycling currency display.
                        val displayedAmount = if (state.showAssetsOnlyInTopBar) {
                            // totalAssetsBase is in baseCurrency; convert to the
                            // currently-displayed currency via the ratio of
                            // totalNetWorth ↔ baseNetWorth (avoids re-fetching).
                            if (state.baseNetWorth != 0.0) {
                                state.totalAssetsBase * (state.totalNetWorth / state.baseNetWorth)
                            } else state.totalAssetsBase
                        } else totalNetWorth
                        Text(
                            text = "${displayedAmount.formatWithCommas()} ${state.totalNetWorthCurrency.symbol}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (state.showAssetsOnlyInTopBar) stringResource(Res.string.total_assets)
                            else stringResource(Res.string.total_net_worth),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                            )
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                // Overflow menu: only meaningful if the user has liabilities
                // to subtract from. The trailing `.toList()` materialises the
                // PrimaryActionItem list — empty when no menu should show.
                actions = emptyList(),
                // Inline button + DropdownMenu so the menu anchors directly
                // under the icon — Material3's DropdownMenu uses its enclosing
                // composable as the anchor point. Only shown when there are
                // liabilities to subtract from.
                trailingActionContent = if (state.hasLiabilities) {
                    {
                        Box {
                            com.andriybobchuk.mooney.core.presentation.Toolbars.CircleToolbarButton(
                                painter = com.andriybobchuk.mooney.core.presentation.Icons.MoreVertIcon(),
                                contentDescription = "More",
                                onClick = { showAssetsMenu = true }
                            )
                            androidx.compose.material3.DropdownMenu(
                                expanded = showAssetsMenu,
                                onDismissRequest = { showAssetsMenu = false },
                                // Standard surface background — by default
                                // Material3 picks `surfaceContainer` which is
                                // a clean off-white / off-black depending on
                                // theme. The pink the user saw was the inverse-
                                // surface coming from a stale colorScheme;
                                // explicit override removes any ambiguity.
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.showAssetsOnlyInTopBar)
                                                stringResource(Res.string.display_networth_in_header)
                                            else
                                                stringResource(Res.string.display_assets_in_header)
                                        )
                                    },
                                    onClick = {
                                        viewModel.toggleAssetsOnlyInTopBar()
                                        showAssetsMenu = false
                                    }
                                )
                            }
                        }
                    }
                } else null
            )
        },
        bottomBar = {
            Column {
                com.andriybobchuk.mooney.core.ads.AdBannerSlot(
                    placement = com.andriybobchuk.mooney.core.ads.AdPlacement.ASSETS_BANNER
                )
                bottomNavbar()
            }
        },
        floatingActionButton = {
            if (assets.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showSheet = true },
                    modifier = Modifier.mooneyTestTag(TestTags.FAB_ADD_ACCOUNT),
                    content = {
                        Icon(Icons.Outlined.Add, contentDescription = stringResource(Res.string.add_account))
                    },
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary
                )
            }
        },
        content = { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (isEmptyState) {
                    MeshGradientBackground()
                }
                // Filter assets by selected tab
                val filteredAssets = assets.filter {
                    it.isLiability == (state.selectedTab == AssetsTab.LIABILITIES)
                }

                if (state.ratesError != null) {
                    Text(
                        text = state.ratesError ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(paddingValues).padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (showShimmer) {
                    AssetsScreenShimmer(modifier = Modifier.padding(paddingValues))
                } else
                AssetsScreenContent(
                    modifier = Modifier.padding(paddingValues),
                assets = filteredAssets,
                hasLiabilities = state.hasLiabilities,
                selectedTab = state.selectedTab,
                onTabSelected = { viewModel.selectTab(it) },
                totalAssetsBase = state.totalAssetsBase,
                totalLiabilitiesBase = state.totalLiabilitiesBase,
                assetCategories = state.assetCategories,
                categoryOrder = state.categoryOrder,
                expandedCategories = state.expandedCategories,
                baseCurrency = GlobalConfig.baseCurrency,
                totalNetWorth = totalNetWorth,
                baseNetWorth = if (state.selectedTab == AssetsTab.ASSETS) state.totalAssetsBase else state.totalLiabilitiesBase,
                historicalRates = state.historicalRates,
                percentiles = state.percentiles,
                currentRates = state.currentRates,
                onAssetClick = { detailAsset = it },
                currencyInsightsEnabled = state.currencyInsightsEnabled,
                onToggleCategory = { viewModel.toggleCategoryExpansion(it) },
                onUpdateCategoryOrder = { viewModel.updateCategoryOrder(it) },
                onAddAsset = { showSheet = true }
            )
            }

            if (showSheet) {
                MooneyBottomSheet(
                    onDismissRequest = {
                        showSheet = false
                        editingAsset = null
                    },
                    sheetState = sheetState
                ) {
                    AssetSheet(
                        editingAsset = editingAsset,
                        assetCategories = state.assetCategories,
                        hasAnyAsset = state.assets.any { !it.isLiability },
                        defaultPlateCountry = viewModel.defaultPlateCountry(),
                        onEditCategories = onNavigateToAssetCategories,
                        onAdd = { title, emoji, amount, currency, categoryId, isLiability, marketValue, inNetWorth, pExpense, pIncome, plate ->
                            viewModel.upsertAsset(
                                editingAsset?.id ?: 0,
                                title,
                                emoji,
                                amount,
                                currency,
                                categoryId,
                                isLiability,
                                marketValue,
                                inNetWorth,
                                pExpense,
                                pIncome,
                                licensePlate = plate
                            )
                            // Switch to the matching tab so user sees the new account
                            viewModel.selectTab(
                                if (isLiability) AssetsTab.LIABILITIES else AssetsTab.ASSETS
                            )
                            scope.launch {
                                sheetState.hide()
                                showSheet = false
                            }
                        }
                    )
                }
            }
        }
    )

    // Asset detail sheet. CRITICAL: re-derive `freshAsset` from state.assets
    // every recomposition so that mutations (image add/remove, toggle,
    // reconcile, delete) land in the sheet immediately — the previous
    // `detailAsset` closure captured a frozen UiAsset snapshot and never
    // picked up the VM's updates, which was the "sheet doesn't update
    // when the image is added" bug the user flagged.
    detailAsset?.let { originalAsset ->
        val freshAsset = state.assets.firstOrNull { it.id == originalAsset.id } ?: originalAsset
        val hasImage = FeatureFlags.accountImagesEnabled && freshAsset.imagePath != null &&
            (freshAsset.assetCategoryId == "VEHICLE" || freshAsset.assetCategoryId == "REAL_ESTATE")
        MooneyBottomSheet(
            onDismissRequest = { detailAsset = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            // Drop the drag handle when the hero image is present so the
            // image reaches the sheet's top edge — zero white strip above
            // the photo, per the user's "edgeless on top" ask.
            dragHandle = if (hasImage) null else {
                @Composable { androidx.compose.material3.BottomSheetDefaults.DragHandle() }
            }
        ) {
            AssetDetailSheet(
                asset = freshAsset,
                baseCurrency = GlobalConfig.baseCurrency,
                historicalRates = state.historicalRates[freshAsset.originalCurrency] ?: emptyList(),
                currentRate = state.currentRates[freshAsset.originalCurrency],
                percentile = state.percentiles[freshAsset.originalCurrency],
                baseNetWorth = state.baseNetWorth,
                allTransactions = state.recentTransactions,
                isPickingImage = state.isPickingImage,
                onEdit = {
                    detailAsset = null
                    editingAsset = freshAsset
                    showSheet = true
                },
                onDelete = {
                    viewModel.deleteAsset(freshAsset.id)
                    detailAsset = null
                },
                onReconcile = {
                    detailAsset = null
                    reconcilingAsset = freshAsset
                },
                onToggleIncludeInNetWorth = { include ->
                    viewModel.toggleIncludeInNetWorth(freshAsset.id, include)
                },
                onPickImage = { viewModel.pickAccountImage(freshAsset.id) },
                onRemoveImage = { viewModel.removeAccountImage(freshAsset.id) },
                imageStorage = imageStorage
            )
        }
    }

    // Reconcile sheet — opens from AssetDetailSheet, closes on confirm.
    reconcilingAsset?.let { asset ->
        MooneyBottomSheet(
            onDismissRequest = { reconcilingAsset = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            com.andriybobchuk.mooney.mooney.presentation.reconcile.ReconcileAccountSheet(
                account = asset.toAccount(),
                isSubmitting = state.isReconciling,
                onConfirm = { newBalance ->
                    viewModel.reconcileAccount(asset.id, newBalance)
                }
            )
        }
    }

    // Dismiss reconcile sheet + fire telemetry acknowledgement once the VM
    // reports the outcome. State is cleared immediately so a second reconcile
    // doesn't re-fire this effect.
    LaunchedEffect(state.lastReconcileOutcome) {
        if (state.lastReconcileOutcome != null) {
            reconcilingAsset = null
            viewModel.clearReconcileOutcome()
        }
    }

    if (state.showPaywall) {
        PaywallSheet(
            isLoading = state.isPurchasing,
            errorMessage = state.purchaseError,
            trigger = com.andriybobchuk.mooney.core.premium.PaywallTrigger.ACCOUNT_LIMIT,
            onDismiss = { viewModel.dismissPaywall() },
            onSubscribe = { productId -> viewModel.onSubscribe(productId) },
            onRestore = { viewModel.onRestorePurchases() }
        )
    }

    if (showFlexSheet) {
        LaunchedEffect(Unit) { viewModel.loadNetWorthHistory() }
        val otherCurrencies = state.userCurrencies.filter { it != GlobalConfig.baseCurrency }
        NetWorthFlexSheet(
            totalInBaseCurrency = state.totalAssetsBase - state.totalLiabilitiesBase,
            baseCurrency = GlobalConfig.baseCurrency,
            otherCurrencies = otherCurrencies,
            exchangeRates = state.exchangeRates,
            history = state.netWorthHistory,
            onEditMonth = { date, value -> viewModel.setManualNetWorth(date, value) },
            onShareClick = { text ->
                flexCoroutineScope.launch {
                    fileHandler.shareText(text)
                    // Sharing the net-worth flex is the strongest positive signal
                    // we get — try the review pre-prompt if the user is gated in.
                    if (requestReviewUseCase.shouldShowPrePrompt()) {
                        showReviewPrePrompt = true
                    }
                }
            },
            onDismiss = { showFlexSheet = false }
        )
    }

    if (showReviewPrePrompt) {
        com.andriybobchuk.mooney.core.review.ReviewPrePromptDialog(
            onPositive = {
                showReviewPrePrompt = false
                flexCoroutineScope.launch { requestReviewUseCase.confirmReviewRequested() }
            },
            onNegative = {
                showReviewPrePrompt = false
                flexCoroutineScope.launch { requestReviewUseCase.markPromptShown() }
                showReviewFeedback = true
            },
            onDismiss = {
                showReviewPrePrompt = false
                flexCoroutineScope.launch { requestReviewUseCase.markPromptShown() }
            },
            source = "networth_share"
        )
    }

    if (showReviewFeedback) {
        com.andriybobchuk.mooney.core.feedback.FeedbackSheet(
            onDismiss = { showReviewFeedback = false }
        )
    }
}

@Composable
private fun AssetsScreenShimmer(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerAlpha"
    )
    val barColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f * (alpha * 2f).coerceAtMost(1f))
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // Section header
        Box(
            modifier = Modifier
                .padding(start = 6.dp, top = 8.dp, bottom = 12.dp)
                .height(14.dp)
                .width(120.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(barColor)
        )
        repeat(5) { idx ->
            ShimmerAssetCard(
                barColor = barColor,
                widthFractionTitle = 0.45f + (idx % 3) * 0.08f,
                widthFractionAmount = 0.18f + (idx % 2) * 0.06f
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ShimmerAssetCard(
    barColor: Color,
    widthFractionTitle: Float,
    widthFractionAmount: Float
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(barColor)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(widthFractionTitle)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.25f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor.copy(alpha = barColor.alpha * 0.6f))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(widthFractionAmount)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(barColor)
        )
    }
}

@Composable
private fun AssetsScreenContent(
    modifier: Modifier,
    assets: List<UiAsset>,
    hasLiabilities: Boolean = false,
    selectedTab: AssetsTab = AssetsTab.ASSETS,
    onTabSelected: (AssetsTab) -> Unit = {},
    totalAssetsBase: Double = 0.0,
    totalLiabilitiesBase: Double = 0.0,
    assetCategories: List<AssetCategoryEntity>,
    categoryOrder: List<String>,
    expandedCategories: Set<String>,
    baseCurrency: Currency,
    totalNetWorth: Double = 0.0,
    baseNetWorth: Double = 0.0,
    historicalRates: Map<Currency, List<com.andriybobchuk.mooney.mooney.domain.HistoricalRate>> = emptyMap(),
    percentiles: Map<Currency, Int> = emptyMap(),
    currentRates: Map<Currency, Double> = emptyMap(),
    onAssetClick: (UiAsset) -> Unit = {},
    currencyInsightsEnabled: Boolean = false,
    onToggleCategory: (String) -> Unit,
    onUpdateCategoryOrder: (List<String>) -> Unit = {},
    onAddAsset: () -> Unit = {}
) {
    // Assets grouped by category
    val groupedAssets = remember(assets) { assets.groupBy { it.assetCategoryId } }
    val allCategoryIds = remember(categoryOrder, groupedAssets) {
        categoryOrder + groupedAssets.keys.filter { it !in categoryOrder }
    }
    val visibleCategoryIds = remember(allCategoryIds, groupedAssets) {
        allCategoryIds.filter { groupedAssets.containsKey(it) }.toMutableStateList()
    }
    // Sync when external order changes
    LaunchedEffect(categoryOrder, groupedAssets) {
        val newVisible = (categoryOrder + groupedAssets.keys.filter { it !in categoryOrder })
            .filter { groupedAssets.containsKey(it) }
        if (newVisible != visibleCategoryIds.toList()) {
            visibleCategoryIds.clear()
            visibleCategoryIds.addAll(newVisible)
        }
    }

    val lazyListState = rememberLazyListState()
    val scrollToTopBus: com.andriybobchuk.mooney.app.ScrollToTopBus = org.koin.compose.koinInject()
    androidx.compose.runtime.LaunchedEffect(scrollToTopBus) {
        scrollToTopBus.events.collect { tab ->
            if (tab == com.andriybobchuk.mooney.app.ScrollToTopBus.Tab.ASSETS) {
                lazyListState.animateScrollToItem(0)
            }
        }
    }
    val reorderableLazyListState = rememberReorderableLazyListState(lazyListState) { from, to ->
        // Use keys to find category indices — keys are "category_XXXX"
        val fromKey = from.key as? String ?: return@rememberReorderableLazyListState
        val toKey = to.key as? String ?: return@rememberReorderableLazyListState
        val fromCatId = fromKey.removePrefix("category_")
        val toCatId = toKey.removePrefix("category_")
        val fromIdx = visibleCategoryIds.indexOf(fromCatId)
        val toIdx = visibleCategoryIds.indexOf(toCatId)
        if (fromIdx >= 0 && toIdx >= 0) {
            visibleCategoryIds.apply {
                add(toIdx, removeAt(fromIdx))
            }
            onUpdateCategoryOrder(visibleCategoryIds.toList())
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (assets.isNotEmpty()) Modifier.padding(horizontal = 10.dp)
                else Modifier
            ),
        userScrollEnabled = assets.isNotEmpty()
    ) {
        if (assets.isEmpty()) {
            item {
                Box(modifier = Modifier.fillParentMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Spacer(modifier = Modifier.weight(1f))

                        Text(
                            text = stringResource(Res.string.welcome_to_mooney),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(Res.string.assets_welcome_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        MooneyButton(
                            text = stringResource(Res.string.add_first_account),
                            onClick = onAddAsset,
                            variant = ButtonVariant.PRIMARY,
                            fullWidth = true,
                            modifier = Modifier.mooneyTestTag(TestTags.FAB_ADD_ACCOUNT)
                        )
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        } else {
            if (hasLiabilities) {
                // Tab bar flush against toolbar
                item {
                    val selectedIndex = AssetsTab.entries.indexOf(selectedTab)
                    TabRow(
                        selectedTabIndex = selectedIndex,
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        indicator = { tabPositions ->
                            if (selectedIndex < tabPositions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                    height = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        divider = {}
                    ) {
                        AssetsTab.entries.forEachIndexed { index, tab ->
                            val tabTotal = if (tab == AssetsTab.ASSETS) totalAssetsBase else totalLiabilitiesBase
                            Tab(
                                selected = selectedIndex == index,
                                onClick = { onTabSelected(tab) },
                                selectedContentColor = MaterialTheme.colorScheme.onBackground,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                ) {
                                    Text(
                                        text = tab.name.lowercase()
                                            .replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selectedIndex == index) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${tabTotal.formatWithCommas()} ${GlobalConfig.baseCurrency.symbol}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selectedIndex == index)
                                            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            } else {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        visibleCategoryIds.forEach { categoryId ->
            val categoryAssets = groupedAssets[categoryId] ?: return@forEach
            val isExpanded = expandedCategories.contains(categoryId)
            val categoryInfo = assetCategories.find { it.id == categoryId }

            item(key = "category_$categoryId") {
                ReorderableItem(reorderableLazyListState, key = "category_$categoryId") { isDragging ->
                    val elevation by animateFloatAsState(if (isDragging) 8f else 0f)
                    Column(
                        modifier = Modifier
                            .shadow(elevation.dp, RoundedCornerShape(8.dp))
                            .background(
                                MaterialTheme.colorScheme.background,
                                RoundedCornerShape(8.dp)
                            )
                    ) {
                        CollapsibleCategoryHeader(
                            title = categoryInfo?.let { localizedAssetCategoryTitle(it) } ?: categoryId,
                            color = categoryInfo?.color ?: 0xFF9E9E9E,
                            assetCount = categoryAssets.size,
                            totalAmount = categoryAssets.sumOf { it.baseCurrencyAmount },
                            currency = baseCurrency,
                            isExpanded = isExpanded,
                            onToggleExpand = { onToggleCategory(categoryId) },
                            dragModifier = Modifier
                        )

                        if (isExpanded) {
                            Spacer(Modifier.height(4.dp))
                            categoryAssets.forEach { asset ->
                                val pct = if (baseNetWorth > 0) (asset.baseCurrencyAmount / baseNetWorth).toFloat().coerceIn(0f, 1f) else 0f
                                Box(modifier = Modifier.padding(start = 24.dp)) {
                                    AssetCard(
                                        asset = asset,
                                        percentage = pct,
                                        baseCurrency = baseCurrency,
                                        historicalRates = if (currencyInsightsEnabled) historicalRates[asset.originalCurrency] else null,
                                        percentile = if (currencyInsightsEnabled) percentiles[asset.originalCurrency] else null,
                                        currentRate = if (currencyInsightsEnabled) currentRates[asset.originalCurrency] else null,
                                        // Single tap ALWAYS opens the detail sheet — that's the
                                        // surface where Edit / Delete / etc. live. Previously we
                                        // short-circuited to onEdit when currency insights were
                                        // off, which killed the only path to delete an account.
                                        onClick = { onAssetClick(asset) }
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
        
        item {
            Spacer(Modifier.height(80.dp)) // Space for FAB
        }
    }
}

@Composable
private fun RateTag(label: String, value: String, symbol: String?, accentColor: androidx.compose.ui.graphics.Color? = null) {
    val bgColor = accentColor?.copy(alpha = 0.12f) ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    val textColor = accentColor ?: MaterialTheme.colorScheme.onSurfaceVariant
    val text = if (label.isNotEmpty()) "$label $value${symbol ?: ""}" else "$value${symbol ?: ""}"
    Box(
        modifier = Modifier
            .background(bgColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontSize = 9.sp,
            fontWeight = if (accentColor != null) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun CollapsibleCategoryHeader(
    title: String,
    color: Long,
    assetCount: Int,
    totalAmount: Double,
    currency: Currency,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    dragModifier: Modifier = Modifier
) {
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        label = "arrow rotation"
    )
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(dragModifier)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onToggleExpand() }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                painter = com.andriybobchuk.mooney.core.presentation.Icons.ChevronRightIcon(),
                contentDescription = if (isExpanded) "Collapse" else "Expand",
                modifier = Modifier
                    .size(20.dp)
                    .rotate(rotationAngle),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (assetCount > 0) {
                    Text(
                        text = "$assetCount asset${if (assetCount != 1) "s" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
        
        Box(
            modifier = Modifier
                .background(
                    Color(color).copy(alpha = 0.15f),
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "${totalAmount.formatWithCommas()} ${currency.symbol}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AssetCard(
    asset: UiAsset,
    percentage: Float,
    baseCurrency: Currency = GlobalConfig.baseCurrency,
    historicalRates: List<com.andriybobchuk.mooney.mooney.domain.HistoricalRate>? = null,
    percentile: Int? = null,
    currentRate: Double? = null,
    onClick: () -> Unit = {}
) {
    val isForeign = asset.originalCurrency != baseCurrency

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Percentage fill background
            if (percentage > 0.001f) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(
                        color = androidx.compose.ui.graphics.Color(0xFF3562F6).copy(alpha = 0.08f),
                        size = androidx.compose.ui.geometry.Size(width = size.width * percentage, height = size.height)
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Left: title + sparkline
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        // Title + currency tag on same line when possible.
                        // Leading icon is the asset-category vector (car for
                        // Vehicle, house for Real Estate, etc.) so the row
                        // type reads at a glance without opening detail.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // A vehicle with a registration shows its own
                            // plate as the leading badge — same height as
                            // the 16dp pictogram so the row doesn't grow,
                            // the plate's real aspect ratio sets its width.
                            val plate = asset.licensePlate
                            if (asset.assetCategoryId == "VEHICLE" && plate != null && plate.text.isNotBlank()) {
                                LicensePlateView(
                                    plate = plate,
                                    modifier = Modifier.height(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = assetCategoryIcon(asset.assetCategoryId),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = asset.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isForeign) {
                                Box(modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    Text(asset.originalCurrency.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, letterSpacing = 0.3.sp)
                                }
                            }
                        }

                        // Primary badge on its own line. The label now
                        // reflects which role(s) this account is primary for
                        // (Expense-only, Income-only, or both = "Primary
                        // account"). Legacy `isPrimary` still counts as
                        // primary-for-both so pre-v20 users don't lose the
                        // badge on their previously-marked account.
                        val primaryLabel = when {
                            (asset.isPrimaryForExpenses && asset.isPrimaryForIncome) ||
                                (asset.isPrimary && !asset.isPrimaryForExpenses && !asset.isPrimaryForIncome) ->
                                stringResource(Res.string.primary_account)
                            asset.isPrimaryForExpenses -> stringResource(Res.string.primary_expense)
                            asset.isPrimaryForIncome -> stringResource(Res.string.primary_income)
                            else -> null
                        }
                        if (primaryLabel != null) {
                            Spacer(Modifier.height(3.dp))
                            Box(modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(primaryLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, letterSpacing = 0.5.sp)
                            }
                        }

                        // Opted-out of net worth — small muted chip so the
                        // user sees at a glance which accounts are excluded
                        // without opening the detail sheet.
                        if (!asset.includeInNetWorth) {
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.asset_not_counted_badge).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // Sparkline — only for Cash / Bank Account holdings
                        // where the FX rate movement is the interesting
                        // story. Illiquid categories (Real Estate, Vehicle)
                        // suppress it because the exchange-rate history isn't
                        // meaningful next to a cost-basis number.
                        val isCashLike = asset.assetCategoryId == "CASH" ||
                            asset.assetCategoryId == "BANK_ACCOUNT"
                        val hasEnoughRates = historicalRates != null && historicalRates.size > 2
                        val showSparkline = isCashLike && isForeign && hasEnoughRates
                        if (showSparkline && historicalRates != null) {
                            Spacer(Modifier.height(4.dp))
                            val sMin = historicalRates.minOf { it.rate }
                            val sMax = historicalRates.maxOf { it.rate }
                            val sparkColor = when {
                                percentile != null && percentile >= 67 -> androidx.compose.ui.graphics.Color(0xFF16A34A)
                                percentile != null && percentile <= 33 -> androidx.compose.ui.graphics.Color(0xFFDC2626)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Canvas(modifier = Modifier.fillMaxWidth(0.75f).height(24.dp)) {
                                val w = size.width
                                val h = size.height
                                val range = sMax - sMin
                                if (range == 0.0) return@Canvas
                                val path = Path()
                                historicalRates.forEachIndexed { i, hr ->
                                    val x = (i.toFloat() / (historicalRates.size - 1).coerceAtLeast(1)) * w
                                    val y = h - ((hr.rate - sMin) / range * h * 0.85f).toFloat()
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, sparkColor.copy(alpha = 0.6f), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                    }

                    // Right: amounts
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(style = SpanStyle(fontWeight = FontWeight.Medium)) { append("${asset.baseCurrencyAmount.formatWithCommas()} ") }
                                withStyle(style = SpanStyle(fontWeight = FontWeight.Normal)) { append(baseCurrency.symbol) }
                            },
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isForeign) {
                            Text("${asset.originalAmount.formatWithCommas()} ${asset.originalCurrency.symbol}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // Unrealized gain/loss for cost-basis categories.
                        // `amount` is the purchase price; `currentMarketValue`
                        // is what the user says it's worth today.
                        val supportsMarketValue = asset.assetCategoryId == "VEHICLE" ||
                            asset.assetCategoryId == "REAL_ESTATE"
                        val mv = asset.currentMarketValue
                        if (supportsMarketValue && mv != null) {
                            val delta = mv - asset.originalAmount
                            val sign = if (delta >= 0) "+" else "−"
                            val magnitude = kotlin.math.abs(delta).formatWithCommas()
                            val color = if (delta >= 0) {
                                MaterialTheme.appColors.incomeColor
                            } else {
                                MaterialTheme.appColors.expenseColor
                            }
                            Text(
                                text = "$sign$magnitude ${asset.originalCurrency.symbol}",
                                style = MaterialTheme.typography.bodySmall,
                                color = color
                            )
                        }
                    }
                }

                // Low / Now / High tags — only in currency insights mode,
                // and only for Cash / Bank (same reasoning as the sparkline).
                val isCashLikeForTags = asset.assetCategoryId == "CASH" ||
                    asset.assetCategoryId == "BANK_ACCOUNT"
                val showRateTags = isCashLikeForTags && isForeign && historicalRates != null && historicalRates.size > 2 && currentRate != null
                if (showRateTags) {
                    val minR = historicalRates.minOf { it.rate }
                    val maxR = historicalRates.maxOf { it.rate }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RateTag("Low", "${minR.formatWithCommas()}${baseCurrency.symbol}", null)
                        val nowText = if (percentile != null)
                            "Now ${currentRate.formatWithCommas()}${baseCurrency.symbol} (${percentile}th pctl)"
                        else
                            "Now ${currentRate.formatWithCommas()}${baseCurrency.symbol}"
                        RateTag("", nowText, "")
                        RateTag("High", "${maxR.formatWithCommas()}${baseCurrency.symbol}", null)
                    }
                }
            }
        }
    }

}

/** Mirrors NormalizeLicensePlateUseCase.MAX_TEXT_LENGTH so the field can't outgrow what gets saved. */
private const val PLATE_TEXT_MAX_LENGTH =
    com.andriybobchuk.mooney.mooney.domain.usecase.assets.NormalizeLicensePlateUseCase.MAX_TEXT_LENGTH

@Composable
private fun CompactToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssetSheet(
    editingAsset: UiAsset? = null,
    assetCategories: List<AssetCategoryEntity>,
    hasAnyAsset: Boolean = true,
    /** Country the plate form starts on when the asset has no plate yet. */
    defaultPlateCountry: String = "PL",
    onAdd: (String, String, Double, Currency, String, Boolean, Double?, Boolean, Boolean, Boolean, LicensePlate?) -> Unit,
    onEditCategories: () -> Unit = {}
) {
    var title by remember { mutableStateOf(editingAsset?.title ?: "") }
    var amount by remember { mutableStateOf(editingAsset?.originalAmount?.formatWithCommas() ?: "") }
    var marketValue by remember {
        mutableStateOf(editingAsset?.currentMarketValue?.formatWithCommas() ?: "")
    }
    var selectedCurrency by remember { mutableStateOf(editingAsset?.originalCurrency ?: GlobalConfig.baseCurrency) }
    var selectedCategoryId by remember { mutableStateOf(editingAsset?.assetCategoryId ?: "BANK_ACCOUNT") }
    var isLiability by remember { mutableStateOf(editingAsset?.isLiability ?: false) }
    var includeInNetWorth by remember { mutableStateOf(editingAsset?.includeInNetWorth ?: true) }
    var isPrimaryExpense by remember {
        mutableStateOf(editingAsset?.isPrimaryForExpenses ?: false)
    }
    var isPrimaryIncome by remember {
        mutableStateOf(editingAsset?.isPrimaryForIncome ?: false)
    }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    // License plate (Vehicle only). The toggle starts on when editing a
    // vehicle that already has one so the existing plate is visible and
    // editable rather than silently dropped.
    var plateEnabled by remember { mutableStateOf(editingAsset?.licensePlate != null) }
    var plateCountry by remember {
        mutableStateOf(editingAsset?.licensePlate?.countryCode ?: defaultPlateCountry)
    }
    var plateText by remember { mutableStateOf(editingAsset?.licensePlate?.text ?: "") }
    val isVehicle = selectedCategoryId == "VEHICLE"
    // Vehicle & Real Estate carry a cost-basis "amount" plus a user-set
    // "current market value" so the app can render unrealized gain/loss. All
    // other categories keep the simple single-value model.
    val supportsMarketValue = selectedCategoryId == "VEHICLE" ||
        selectedCategoryId == "REAL_ESTATE"

    // Filter categories by asset/liability type
    val filteredCategories = assetCategories.filter { it.isLiability == isLiability }
    // Auto-select first matching category when toggle changes
    LaunchedEffect(isLiability) {
        if (filteredCategories.isNotEmpty() && filteredCategories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = filteredCategories.first().id
        }
    }

    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = if (editingAsset != null) stringResource(Res.string.edit_asset) else stringResource(Res.string.add_new_asset),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Asset vs Liability explainer — surfaces near the toggle so new
        // users grasp "asset = something you own / liability = something
        // you owe" the first time they reach this sheet.
        Text(
            text = stringResource(Res.string.asset_vs_liability_explainer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // Asset / Liability toggle — hidden when the user has zero assets
        // yet (you can't owe before you own anything in the app's model).
        val showLiabilityToggle = hasAnyAsset || editingAsset != null
        if (!showLiabilityToggle && isLiability) {
            // Defensive: shouldn't happen since default is false, but reset
            // if state somehow shows liability while the toggle is gone.
            isLiability = false
        }
        if (showLiabilityToggle) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(stringResource(Res.string.asset_label) to false, stringResource(Res.string.liability_label) to true).forEach { (label, liability) ->
                val isSelected = isLiability == liability
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.background
                            else Color.Transparent
                        )
                        .clickable { isLiability = liability }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        } // end if (showLiabilityToggle)

        Spacer(Modifier.height(12.dp))

        MooneyTextField(
            modifier = Modifier.fillMaxWidth().mooneyTestTag(TestTags.ACCOUNT_TITLE_FIELD),
            value = title,
            onValueChange = { if (it.length <= 24) title = it },
            label = stringResource(Res.string.title),
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        MooneyTextField(
            modifier = Modifier.fillMaxWidth().mooneyTestTag(TestTags.ACCOUNT_AMOUNT_FIELD),
            value = amount,
            onValueChange = { amount = it },
            label = if (supportsMarketValue) {
                stringResource(Res.string.asset_purchase_price)
            } else {
                stringResource(Res.string.value)
            },
            keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Decimal),
            singleLine = true
        )

        if (supportsMarketValue) {
            Spacer(Modifier.height(8.dp))
            MooneyTextField(
                modifier = Modifier.fillMaxWidth(),
                value = marketValue,
                onValueChange = { marketValue = it },
                label = stringResource(Res.string.asset_current_market_value),
                keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
        }

        Spacer(Modifier.height(12.dp))

        // Category selector row
        val selectedCategoryInfo = filteredCategories.find { it.id == selectedCategoryId }
        Text(stringResource(Res.string.category), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showCategorySheet = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(selectedCategoryInfo?.let { localizedAssetCategoryTitle(it) } ?: selectedCategoryId, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                painter = com.andriybobchuk.mooney.core.presentation.Icons.ChevronRightIcon(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        // License plate (Vehicle only) — sits right under the asset type so
        // the "this is a car" decision and its plate read as one step.
        if (isVehicle) {
            Spacer(Modifier.height(4.dp))
            CompactToggleRow(
                label = stringResource(Res.string.asset_add_license_plate),
                checked = plateEnabled,
                onCheckedChange = { plateEnabled = it }
            )
            if (plateEnabled) {
                Text(
                    text = stringResource(Res.string.asset_plate_country),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )
                PlateCountryDropdown(
                    selected = plateCountry,
                    onSelect = { plateCountry = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                MooneyTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = plateText,
                    onValueChange = { raw ->
                        val next = raw.uppercase()
                        if (next.length <= PLATE_TEXT_MAX_LENGTH) plateText = next
                    },
                    label = stringResource(Res.string.asset_plate_number),
                    keyboardOptions = KeyboardOptions.Default.copy(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii
                    ),
                    singleLine = true
                )
                // Live preview so the user sees exactly what the detail
                // sheet will show before saving.
                if (plateText.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    LicensePlateView(
                        plate = LicensePlate(countryCode = plateCountry, text = plateText.trim()),
                        modifier = Modifier.height(40.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Currency selector row
        Text(stringResource(Res.string.currency), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showCurrencySheet = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${selectedCurrency.symbol}  ${selectedCurrency.name}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                painter = com.andriybobchuk.mooney.core.presentation.Icons.ChevronRightIcon(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        // Compact opt-out toggle — the hint / large surface was overkill for a
        // single boolean. Now a single-line row with a small Switch keeps it
        // visible without stealing focus from the primary fields.
        CompactToggleRow(
            label = stringResource(Res.string.asset_include_in_net_worth),
            checked = includeInNetWorth,
            onCheckedChange = { includeInNetWorth = it }
        )

        // Primary-for-role toggles — only shown when this account is an asset
        // (liabilities can't be a "default account for expenses/income"). Users
        // toggle independently; the VM enforces "at most one primary per role"
        // by clearing the flag on other accounts at save time.
        if (!isLiability) {
            CompactToggleRow(
                label = stringResource(Res.string.asset_primary_expense_toggle),
                checked = isPrimaryExpense,
                onCheckedChange = { isPrimaryExpense = it }
            )
            CompactToggleRow(
                label = stringResource(Res.string.asset_primary_income_toggle),
                checked = isPrimaryIncome,
                onCheckedChange = { isPrimaryIncome = it }
            )
        }

        Spacer(Modifier.height(16.dp))

        MooneyButton(
            text = if (editingAsset != null) stringResource(Res.string.update_asset) else stringResource(Res.string.add_account),
            modifier = Modifier.fillMaxWidth().mooneyTestTag(TestTags.ACCOUNT_SAVE_BUTTON),
            variant = ButtonVariant.PRIMARY,
            onClick = {
                val amt = amount.parseAmountInput() ?: 0.0
                val mv = if (supportsMarketValue) marketValue.parseAmountInput() else null
                // Liabilities can't be "primary for income/expense"; scrub
                // both flags off before persisting.
                val pe = if (isLiability) false else isPrimaryExpense
                val pi = if (isLiability) false else isPrimaryIncome
                val plate = if (isVehicle && plateEnabled && plateText.isNotBlank()) {
                    LicensePlate(countryCode = plateCountry, text = plateText)
                } else {
                    null
                }
                onAdd(
                    title, "", amt, selectedCurrency, selectedCategoryId,
                    isLiability, mv, includeInNetWorth, pe, pi, plate
                )
            },
            enabled = title.isNotBlank() && amount.isNotBlank()
        )

        Spacer(Modifier.height(20.dp))
    }

    // Category bottom sheet
    if (showCategorySheet) {
        MooneyBottomSheet(onDismissRequest = { showCategorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(Res.string.select_category), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { showCategorySheet = false; onEditCategories() }) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.add_category))
                    }
                }
                filteredCategories.forEach { category ->
                    val isSelected = selectedCategoryId == category.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { selectedCategoryId = category.id; showCategorySheet = false }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            localizedAssetCategoryTitle(category),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Currency bottom sheet
    if (showCurrencySheet) {
        MooneyBottomSheet(onDismissRequest = { showCurrencySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Text(stringResource(Res.string.select_currency), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 16.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                items(Currency.entries.size) { index ->
                    val currency = Currency.entries[index]
                    val isSelected = selectedCurrency == currency
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { selectedCurrency = currency; showCurrencySheet = false }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currency.symbol,
                            fontSize = 24.sp,
                            modifier = Modifier.padding(end = 16.dp)
                        )
                        Text(
                            text = currency.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.weight(1f))
                        if (isSelected) {
                            Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

