@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountBalanceSummary
import com.example.ui.components.AmountText
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveProgressBar
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ExpressiveSplitButton
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.HeaderButtonGroup
import com.example.ui.components.MenuAction
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.OdometerAmountText
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SplitButtonDropdownItem
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.components.categoryIconForName
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.core.util.MoneyFormatter
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.rememberHaptics

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToActivity: () -> Unit,
    onNavigateToInsights: () -> Unit,
    onNavigateToPlanning: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val syncStatus by viewModel.smsSyncStatus.collectAsStateWithLifecycle()
    val haptic = rememberHaptics()
    val finColors = LocalFinancialColors.current

    var editorInitialType by remember { mutableStateOf<TransactionType?>(null) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var syncSpinTrigger by remember { mutableIntStateOf(0) }
    var manualRefreshing by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(syncStatus.running) {
        if (!syncStatus.running) manualRefreshing = false
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pullState = rememberPullToRefreshState()

    val eyebrowText = when {
        syncStatus.running -> "SYNCING BANK SMS…"
        state.pendingDetectionCount > 0 -> "${state.pendingDetectionCount} DETECTIONS AWAITING REVIEW"
        else -> DateUtils.formatMonthLabel(state.selectedMonthKey).uppercase()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("home_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                modifier = Modifier.background(MaterialTheme.colorScheme.background),
                title = {
                    Text(
                        text = "OpenFinance",
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    HeaderButtonGroup(
                        actions = listOf(
                            MenuAction(
                                icon = Icons.Filled.Sync,
                                label = "Sync bank SMS",
                                spinTrigger = syncSpinTrigger,
                                onClick = {
                                    syncSpinTrigger++
                                    viewModel.syncFromSms()
                                }
                            ),
                            MenuAction(
                                icon = Icons.Filled.Notifications,
                                label = "Alerts",
                                badgeCount = state.alerts.size,
                                testTag = "home_notification_button",
                                onClick = { showAlertsSheet = true }
                            )
                            // Settings lives in the navigation bar; no duplicate action here.
                        )
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        val showPullIndicator = (manualRefreshing && syncStatus.running) || pullState.distanceFraction > 0.02f
        PullToRefreshBox(
            isRefreshing = manualRefreshing && syncStatus.running,
            onRefresh = {
                manualRefreshing = true
                syncSpinTrigger++
                viewModel.syncFromSms()
            },
            state = pullState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clipToBounds(),
            indicator = {
                if (showPullIndicator) {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullState,
                        isRefreshing = manualRefreshing && syncStatus.running,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    MonthSelectorBar(
                        monthKey = state.selectedMonthKey,
                        hideBalances = state.prefs.hideBalances,
                        onPrevMonth = { viewModel.shiftMonth(-1) },
                        onNextMonth = { viewModel.shiftMonth(1) },
                        onToggleHideBalances = { viewModel.toggleHideBalances() }
                    )
                }

                if (state.isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ExpressiveLoadingIndicator(size = 52.dp)
                        }
                    }
                } else if (state.isEmptyState) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.AccountBalance,
                            title = "Welcome to OpenFinance",
                            subtitle = "Link your Indian bank accounts via SIM-verified SMS, track UPI, credit card bills, loans & budgets offline.",
                            primaryActionLabel = "Explore Sample Data",
                            onPrimaryAction = { viewModel.loadDemoData() },
                            secondaryActionLabel = "Link Your First Account",
                            onSecondaryAction = { viewModel.syncFromSms() }
                        )
                    }
                } else {
                    // ── Hero Card (Single Focal Anchor) ────────────────────────
                    item {
                        HeroBalanceCard(
                            availablePaise = state.totalAvailableBalancePaise,
                            position = state.debtPosition,
                            splitup = state.prefs.splitup,
                            emiTotalPaise = state.upcomingEmiTotalPaise,
                            masked = state.prefs.hideBalances,
                            onNetWorthClick = onNavigateToInsights,
                            onObligationsClick = onNavigateToPlanning
                        )
                    }

                    // ── Monthly Cash-Flow Stat Tiles ──────────────────────────
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatTile(
                                label = "income",
                                paise = state.monthlyCashFlow.incomePaise,
                                accentColor = finColors.income,
                                masked = state.prefs.hideBalances,
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "spent",
                                paise = state.monthlyCashFlow.expensePaise,
                                accentColor = finColors.expense,
                                masked = state.prefs.hideBalances,
                                modifier = Modifier.weight(1f)
                            )
                            StatTile(
                                label = "net",
                                paise = state.monthlyCashFlow.savingsPaise,
                                accentColor = if (state.monthlyCashFlow.savingsPaise >= 0L) finColors.income else finColors.expense,
                                masked = state.prefs.hideBalances,
                                showPlus = true,
                                strong = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (state.accountSummaries.isNotEmpty()) {
                        item {
                            Surface(
                                shape = ExpressiveShapes.CardMedium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic(ExpressiveHaptic.Tap)
                                        onNavigateToPlanning()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            "Safe to spend (${state.safeToSpend.daysRemainingInMonth}d left)",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            "After ${state.safeToSpend.upcomingItemsCount} upcoming bill(s)/EMI(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        AmountText(
                                            paise = state.safeToSpend.safeToSpendPaise,
                                            masked = state.prefs.hideBalances,
                                            color = finColors.income,
                                            style = MaterialTheme.typography.titleSmallEmphasized
                                        )
                                        Text(
                                            "${if (state.prefs.hideBalances) "••••" else MoneyFormatter.formatCompactPaise(state.safeToSpend.dailyAllowancePaise)}/day",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Quick Actions (Manual Expense Only + SMS / Review) ─────
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveSplitButton(
                                primaryLabel = "Expense",
                                primaryIcon = Icons.Filled.Add,
                                onPrimaryClick = { editorInitialType = TransactionType.EXPENSE },
                                dropdownItems = listOf(
                                    SplitButtonDropdownItem(
                                        label = "Link bank via SMS",
                                        icon = Icons.Filled.Sms,
                                        onClick = { viewModel.syncFromSms() }
                                    )
                                ),
                                modifier = Modifier.testTag("quick_add_expense")
                            )

                            val needsReviewCount = state.pendingDetectionCount + state.uncategorizedCount
                            FilledTonalButton(
                                onClick = {
                                    haptic(ExpressiveHaptic.Tap)
                                    if (needsReviewCount > 0) {
                                        onNavigateToActivity()
                                    } else {
                                        syncSpinTrigger++
                                        viewModel.syncFromSms()
                                    }
                                },
                                shapes = appButtonShapes(),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_sync_or_review")
                            ) {
                                Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (needsReviewCount > 0) "Categorize ($needsReviewCount)" else "Sync Bank SMS",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // ── Accounts (Official M3E HorizontalMultiBrowseCarousel) ─
                    if (state.accountSummaries.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Accounts",
                                    subtitle = "${state.accountSummaries.size} active",
                                    actionLabel = "Manage",
                                    onActionClick = onNavigateToSettings
                                )
                                AccountsCarousel(
                                    summaries = state.accountSummaries,
                                    masked = state.prefs.hideBalances,
                                    onAccountClick = onNavigateToSettings
                                )
                            }
                        }
                    }

                    // ── Financial Alerts Preview Banner ───────────────────────
                    if (state.alerts.isNotEmpty()) {
                        item {
                            val topAlert = state.alerts.first()
                            Surface(
                                shape = ExpressiveShapes.CardMedium,
                                color = if (topAlert.isWarning) finColors.warningContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = if (topAlert.isWarning) finColors.onWarningContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                        haptic(ExpressiveHaptic.Tap)
                                    if (state.pendingDetectionCount > 0 || state.uncategorizedCount > 0) {
                                        onNavigateToActivity()
                                    } else {
                                        showAlertsSheet = true
                                    }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    ExpressiveShapeSeat(
                                        seed = topAlert.id,
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                        contentColor = if (topAlert.isWarning) finColors.warning else MaterialTheme.colorScheme.tertiary,
                                        size = 40.dp
                                    ) {
                                        Icon(
                                            imageVector = if (topAlert.isWarning) Icons.Filled.WarningAmber else Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = topAlert.title,
                                            style = MaterialTheme.typography.titleSmallEmphasized,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = topAlert.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (state.alerts.size > 1) {
                                        ProvenanceBadge("${state.alerts.size} alerts")
                                    }
                                }
                            }
                        }
                    }

                    // ── Budgets Highlight (Wavy Progress) ─────────────────────
                    if (state.budgetProgress.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Monthly budgets",
                                    actionLabel = "All Budgets",
                                    onActionClick = onNavigateToPlanning
                                )
                                Card(
                                    shape = ExpressiveShapes.CardLarge,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        state.budgetProgress.take(3).forEach { bp ->
                                            val pct = (bp.spentPaise.toFloat() / bp.effectiveLimitPaise.toFloat()).coerceIn(0f, 1f)
                                            val barColor = when {
                                                bp.progressPercent >= 100 -> finColors.expense
                                                bp.progressPercent >= 75 -> finColors.warning
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = bp.budget.name,
                                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        AmountText(
                                                            paise = bp.spentPaise,
                                                            masked = state.prefs.hideBalances,
                                                            style = ExpressiveTextStyles.dataSmall,
                                                            compact = true
                                                        )
                                                        Text("/", style = ExpressiveTextStyles.dataSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        AmountText(
                                                            paise = bp.effectiveLimitPaise,
                                                            masked = state.prefs.hideBalances,
                                                            style = ExpressiveTextStyles.dataSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            compact = true
                                                        )
                                                    }
                                                }
                                                ExpressiveWavyProgressBar(
                                                    progress = pct,
                                                    activeColor = barColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Upcoming Obligations (Official SegmentedListItem) ─────
                    if (state.upcomingObligations.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Upcoming bills & EMIs",
                                    actionLabel = "Calendar",
                                    onActionClick = onNavigateToPlanning
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                    val obs = state.upcomingObligations
                                    obs.forEachIndexed { index, item ->
                                        val daysLeft = DateUtils.daysUntil(item.dueDateMillis)
                                        val dueBadge = when {
                                            daysLeft < 0 -> "Overdue"
                                            daysLeft == 0 -> "Today"
                                            else -> "In ${daysLeft}d"
                                        }
                                        ExpressiveSegmentedItem(
                                            index = index,
                                            count = obs.size,
                                            headline = item.title,
                                            supporting = "${item.subtitle} · Due $dueBadge",
                                            onClick = onNavigateToPlanning,
                                            leading = {
                                                ExpressiveShapeSeat(
                                                    seed = item.kind,
                                                    containerColor = if (item.kind == "Card") {
                                                        MaterialTheme.colorScheme.tertiaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    },
                                                    contentColor = if (item.kind == "Card") {
                                                        MaterialTheme.colorScheme.onTertiaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    },
                                                    size = 40.dp
                                                ) {
                                                    Icon(
                                                        imageVector = if (item.kind == "Card") Icons.Filled.CreditCard else Icons.Filled.CalendarMonth,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            },
                                            trailing = {
                                                AmountText(
                                                    paise = item.amountPaise,
                                                    masked = state.prefs.hideBalances,
                                                    style = MaterialTheme.typography.titleSmallEmphasized
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Savings Goals ─────────────────────────────────────────
                    if (state.activeGoals.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(
                                    title = "Savings goals",
                                    actionLabel = "Plans",
                                    onActionClick = onNavigateToPlanning
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                    val goals = state.activeGoals
                                    goals.forEachIndexed { index, goal ->
                                        val pct = (goal.savedAmountPaise.toFloat() / goal.targetAmountPaise.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                        ExpressiveSegmentedItem(
                                            index = index,
                                            count = goals.size,
                                            headline = goal.name,
                                            supporting = "${(pct * 100).toInt()}% of goal funded",
                                            onClick = onNavigateToPlanning,
                                            leading = {
                                                ExpressiveShapeSeat(
                                                    seed = goal.id,
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    size = 40.dp
                                                ) {
                                                    Icon(Icons.Filled.Savings, contentDescription = null, modifier = Modifier.size(18.dp))
                                                }
                                            },
                                            trailing = {
                                                ProvenanceBadge("${(pct * 100).toInt()}%")
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Recent Transactions (Official SegmentedListItem) ───────
                    item {
                        val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeader(
                                title = "Recent activity",
                                actionLabel = "View Ledger",
                                onActionClick = onNavigateToActivity
                            )
                            if (state.recentTransactions.isEmpty()) {
                                Surface(
                                    shape = ExpressiveShapes.CardLarge,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No transactions recorded for ${DateUtils.formatMonthLabel(state.selectedMonthKey)}.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                                    val txs = state.recentTransactions
                                    txs.forEachIndexed { index, tx ->
                                        val cat = categoriesById[tx.categoryId]
                                        val signedPaise = when (tx.type) {
                                            TransactionType.EXPENSE.name -> -tx.amountPaise
                                            else -> tx.amountPaise
                                        }
                                        ExpressiveSegmentedItem(
                                            index = index,
                                            count = txs.size,
                                            headline = tx.merchant.ifBlank { cat?.name ?: tx.type },
                                            supporting = "${cat?.name ?: tx.paymentMethod} · ${DateUtils.formatFriendlyDateTime(tx.timestampMillis)}",
                                            onClick = onNavigateToActivity,
                                            leading = {
                                                val seatColor = cat?.let { Color(it.colorHex).copy(alpha = 0.16f) }
                                                    ?: MaterialTheme.colorScheme.secondaryContainer
                                                val inkColor = cat?.let { Color(it.colorHex) }
                                                    ?: MaterialTheme.colorScheme.onSecondaryContainer
                                                ExpressiveShapeSeat(
                                                    seed = cat?.name ?: tx.type,
                                                    containerColor = seatColor,
                                                    contentColor = inkColor,
                                                    size = 42.dp
                                                ) {
                                                    Icon(
                                                        imageVector = categoryIconForName(cat?.iconName ?: "category"),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            },
                                            trailing = {
                                                AmountText(
                                                    paise = signedPaise,
                                                    masked = state.prefs.hideBalances,
                                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                                    showPlusForPositive = tx.type == TransactionType.INCOME.name
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAlertsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAlertsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Financial alerts", style = MaterialTheme.typography.headlineSmallEmphasized)
                if (state.alerts.isEmpty()) {
                    Text(
                        "Everything looks healthy. No overdue alerts or over-budget warnings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                        state.alerts.forEachIndexed { idx, alert ->
                            ExpressiveSegmentedItem(
                                index = idx,
                                count = state.alerts.size,
                                headline = alert.title,
                                supporting = alert.message,
                                containerColor = if (alert.isWarning) finColors.warningContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                onClick = {
                                    showAlertsSheet = false
                                    if (state.pendingDetectionCount > 0 || state.uncategorizedCount > 0) onNavigateToActivity() else onNavigateToPlanning()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    editorInitialType?.let { initialType ->
        TransactionEditorSheet(
            initialTransaction = null,
            initialType = initialType,
            accounts = state.accountSummaries.map { it.account },
            creditCards = state.creditCards,
            categories = state.categories,
            recentTransactions = state.allTransactions,
            onSave = { tx ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveTransaction(tx)
                editorInitialType = null
            },
            onDismiss = { editorInitialType = null }
        )
    }

}

@Composable
private fun HeroBalanceCard(
    availablePaise: Long,
    position: com.example.domain.engine.DebtPosition,
    splitup: com.example.domain.engine.SplitupTotals,
    emiTotalPaise: Long,
    masked: Boolean,
    onNetWorthClick: () -> Unit,
    onObligationsClick: () -> Unit
) {
    val haptic = rememberHaptics()
    val fin = LocalFinancialColors.current
    Card(
        shape = ExpressiveShapes.CardLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOTAL AVAILABLE CASH",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                // Net position: what you have (cash + lent out) minus what you owe.
                Surface(
                    onClick = {
                        haptic(ExpressiveHaptic.Tap)
                        onNetWorthClick()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Net", style = ExpressiveTextStyles.dataSmall)
                        AmountText(
                            paise = position.netPaise,
                            masked = masked,
                            style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold),
                            compact = true
                        )
                    }
                }
            }

            OdometerAmountText(
                paise = availablePaise,
                masked = masked,
                style = MaterialTheme.typography.displaySmallEmphasized,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            // Savings (cash + money lent) against all debts.
            if (position.debtPaise > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (masked) "Savings cover •• of your debt"
                        else "Savings ${MoneyFormatter.formatCompactPaise(position.savingsPaise)} cover ${position.coveragePercent.coerceAtMost(100)}% of ${MoneyFormatter.formatCompactPaise(position.debtPaise)} debt",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = com.example.ui.theme.MoneyFontFamily
                    )
                    ExpressiveWavyProgressBar(
                        progress = (position.coveragePercent / 100f).coerceIn(0f, 1f),
                        activeColor = when {
                            position.coveragePercent >= 60 -> fin.income
                            position.coveragePercent >= 25 -> fin.warning
                            else -> fin.expense
                        },
                        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroTile("Card debt", position.cardDebtPaise, masked, Modifier.weight(1f)) { haptic(ExpressiveHaptic.Tap); onObligationsClick() }
                HeroTile("Loans left", position.loansLeftPaise, masked, Modifier.weight(1f)) { haptic(ExpressiveHaptic.Tap); onObligationsClick() }
                HeroTile("Lent out", position.lentPaise, masked, Modifier.weight(1f)) { haptic(ExpressiveHaptic.Tap); onObligationsClick() }
            }
            Text(
                if (masked) "EMIs •••• a month" else "EMIs ${MoneyFormatter.formatCompactPaise(emiTotalPaise)} a month" +
                    (if (position.borrowedPaise > 0L) " · you owe people ${MoneyFormatter.formatCompactPaise(position.borrowedPaise)}" else ""),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = com.example.ui.theme.MoneyFontFamily
            )
            if (splitup.owedPaise > 0L || splitup.owePaise > 0L) {
                val stale = System.currentTimeMillis() - splitup.updatedMillis > 86_400_000L
                Text(
                    (if (masked) "Includes Splitup" else "Includes Splitup: ${MoneyFormatter.formatCompactPaise(splitup.owedPaise)} owed to you, " +
                        "${MoneyFormatter.formatCompactPaise(splitup.owePaise)} you owe") +
                        (if (stale) " (${DateUtils.formatShortDate(splitup.updatedMillis)})" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = com.example.ui.theme.MoneyFontFamily,
                    modifier = Modifier.testTag("home_splitup")
                )
            }
        }
    }
}

@Composable
private fun HeroTile(label: String, paise: Long, masked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        // Inner radius = card radius (28) minus its padding (20).
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            AmountText(
                paise = paise,
                masked = masked,
                style = ExpressiveTextStyles.dataMedium.copy(fontWeight = FontWeight.Bold),
                compact = true
            )
        }
    }
}
@Composable
private fun StatTile(
    label: String,
    paise: Long,
    accentColor: Color,
    masked: Boolean,
    showPlus: Boolean = false,
    /** At most one tile in a row gets the strong tone: the stat the screen celebrates. */
    strong: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.CardMedium,
        color = if (strong) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AmountText(
                paise = paise,
                masked = masked,
                color = accentColor,
                style = ExpressiveTextStyles.dataMedium.copy(fontWeight = FontWeight.Bold),
                compact = true,
                showPlusForPositive = showPlus
            )
        }
    }
}

@Composable
private fun AccountsCarousel(
    summaries: List<AccountBalanceSummary>,
    masked: Boolean,
    onAccountClick: () -> Unit
) {
    val haptic = rememberHaptics()
    val state = rememberCarouselState { summaries.size }

    HorizontalUncontainedCarousel(
        state = state,
        itemWidth = 200.dp,
        itemSpacing = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
    ) { index ->
        val summary = summaries[index]
        val (container, onContainer) = when (index % 3) {
            0 -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
            1 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        }
        val acctTypeLabel = runCatching { AccountType.valueOf(summary.account.type).label }.getOrDefault(summary.account.type)
        val last4Tag = summary.account.lastFourDigits.takeIf { it.isNotBlank() }?.let { " ••${it.takeLast(4)}" }.orEmpty()
        Surface(
            shape = ExpressiveShapes.CardLarge,
            color = container,
            contentColor = onContainer,
            modifier = Modifier
                .height(144.dp)
                .maskClip(ExpressiveShapes.CardLarge)
                .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                    haptic(ExpressiveHaptic.Tap)
                    onAccountClick()
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveShapeSeat(
                        seed = summary.account.name,
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        size = 36.dp
                    ) {
                        Icon(Icons.Filled.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    if (last4Tag.isNotBlank()) {
                        ProvenanceBadge(
                            label = last4Tag.trim(),
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            contentColor = onContainer
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = summary.account.name,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summary.account.institution.ifBlank { acctTypeLabel },
                        style = MaterialTheme.typography.labelSmall,
                        color = onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    AmountText(
                        paise = summary.balancePaise,
                        masked = masked,
                        color = onContainer,
                        style = ExpressiveTextStyles.numeralMedium,
                        compact = true
                    )
                }
            }
        }
    }
}
