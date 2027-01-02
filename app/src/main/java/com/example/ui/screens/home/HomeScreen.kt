@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SouthEast
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.data.local.entity.TransactionType
import com.example.ui.components.StitchAmount
import androidx.compose.ui.semantics.semantics
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.SplitupTotals
import com.example.domain.engine.DebtPosition
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchDot
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchIconButton
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchMonthArrows
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchSixMonthBars
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchTopBar
import com.example.ui.components.StitchVerticalHairline
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.rememberHaptics
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToActivity: () -> Unit,
    onNavigateToInsights: () -> Unit,
    onNavigateToPlanning: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    onOpenGuide: (String) -> Unit = {},
    onOpenData: (String) -> Unit = {}
) {
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val syncStatus by viewModel.smsSyncStatus.collectAsStateWithLifecycle()
    val haptic = rememberHaptics()
    val finColors = LocalFinancialColors.current

    var editorInitialType by remember { mutableStateOf<TransactionType?>(null) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var manualRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(syncStatus.running) {
        if (!syncStatus.running) manualRefreshing = false
    }

    val pullState = rememberPullToRefreshState()
    val todayLabel = remember {
        runCatching { SimpleDateFormat("EEEE, d MMM", Locale.US).format(Date()) }.getOrDefault("")
    }
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val firstName = state.prefs.googleName.trim().substringBefore(' ')
    val greetingLine = if (firstName.isNotBlank()) "$greeting, $firstName" else greeting

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            StitchTopBar(
                trailing = {
                    StitchIconButton(
                        icon = Icons.Filled.Notifications,
                        contentDescription = "Alerts",
                        badgeCount = state.alerts.size,
                        testTag = "home_notification_button",
                        onClick = { showAlertsSheet = true }
                    )
                    StitchIconButton(
                        icon = if (state.prefs.hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "Hide or show balances",
                        onClick = { viewModel.toggleHideBalances() }
                    )
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = manualRefreshing && syncStatus.running,
            onRefresh = {
                manualRefreshing = true
                viewModel.syncFromSms()
            },
            state = pullState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .background(MaterialTheme.colorScheme.background),
            indicator = {
                if ((manualRefreshing && syncStatus.running) || pullState.distanceFraction > 0.02f) {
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$todayLabel · Local vault",
                                style = StitchTextStyles.bodySm,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = greetingLine,
                                style = StitchTextStyles.headlineLg,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = DateUtils.formatMonthLabel(state.selectedMonthKey),
                                style = StitchTextStyles.labelMd,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        StitchMonthArrows(
                            onPrev = { viewModel.shiftMonth(-1) },
                            onNext = { viewModel.shiftMonth(1) }
                        )
                    }
                }

                if (state.isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else if (state.isEmptyState) {
                    item {
                        FirstRunHome(notices, state.prefs.hideBalances, onOpenGuide, onOpenData, viewModel::loadDemoData, viewModel::syncFromSms)
                    }
                } else {
                    if (notices.resumeSetup || notices.backup != null || notices.removed > 0) item {
                        Column {
                            StitchHairline()
                            if (notices.removed > 0) StitchListRow("Check for missing entries", supporting = "An old fault may have deleted ${notices.removed} of yours. Look at them and choose what to restore.", onClick = { onOpenData("removed") }, showBottomDivider = true, trailing = { StitchChevron() }, modifier = Modifier.testTag("home_removed"))
                            if (notices.resumeSetup) StitchListRow("Finish setting up", supporting = "${notices.stepsDone} of ${notices.stepsDone + notices.stepsLeft} steps done. The rest is optional.", onClick = { onOpenGuide("resume") }, showBottomDivider = true, trailing = { StitchChevron() }, modifier = Modifier.testTag("home_resume_setup"))
                            notices.backup?.let { StitchListRow("Time for a backup", supporting = it, onClick = { onOpenData("create") }, showBottomDivider = true, trailing = { StitchChevron() }, modifier = Modifier.testTag("home_backup_reminder")) }
                        }
                    }
                    // ── Net worth tonal band ───────────────────────────────────
                    item {
                        val nw = state.netWorthBreakdown
                        val savings = state.monthlyCashFlow.savingsPaise
                        StitchTonalBand(
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) {
                                haptic(ExpressiveHaptic.Tap)
                                onNavigateToInsights()
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Total net worth",
                                    style = StitchTextStyles.labelMd,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StitchAmount(
                                    paise = state.netWorthPaise,
                                    masked = state.prefs.hideBalances,
                                    style = StitchTextStyles.displayMobile,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (savings >= 0L) Icons.Filled.NorthEast else Icons.Filled.SouthEast,
                                        contentDescription = null,
                                        tint = if (savings >= 0L) finColors.income else finColors.expense,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val deltaText = if (state.prefs.hideBalances) "•••• saved this month"
                                    else (if (savings >= 0L) "+" else "") + com.example.core.util.MoneyFormatter.formatCompactPaise(savings) + " saved this month"
                                    Text(
                                        text = deltaText,
                                        style = StitchTextStyles.labelMd,
                                        color = if (savings >= 0L) finColors.income else finColors.expense
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                StitchHairline()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .padding(top = 8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    val investAndPf = (nw?.fixedDepositsPaise ?: 0L) + (nw?.epfAndPpfPaise ?: 0L) +
                                        (nw?.npsAndMarketPaise ?: 0L) + (nw?.otherInvestmentsPaise ?: 0L)
                                    NetWorthColumn(
                                        label = "Bank cash",
                                        paise = nw?.liquidBankAndCashPaise ?: state.totalAvailableBalancePaise,
                                        masked = state.prefs.hideBalances,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("home_bank_cash")
                                            .clickable(role = Role.Button, onClickLabel = "Open accounts", onClick = onOpenAccounts)
                                    )
                                    StitchVerticalHairline(modifier = Modifier.padding(horizontal = 10.dp))
                                    NetWorthColumn(
                                        label = "Invest & PF",
                                        paise = investAndPf,
                                        masked = state.prefs.hideBalances,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StitchVerticalHairline(modifier = Modifier.padding(horizontal = 10.dp))
                                    NetWorthColumn(
                                        label = "Liabilities",
                                        paise = nw?.totalLiabilitiesPaise ?: 0L,
                                        masked = state.prefs.hideBalances,
                                        color = finColors.credit,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SavingsAndDebt(
                            position = state.debtPosition,
                            splitup = state.prefs.splitup,
                            hasAccounts = state.accountSummaries.isNotEmpty(),
                            masked = state.prefs.hideBalances
                        )
                    }

                    // ── Cash flow ──────────────────────────────────────────────
                    item {
                        val monthName = DateUtils.formatMonthLabel(state.selectedMonthKey).substringBefore(' ')
                        val flow = state.monthlyCashFlow
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            StitchSectionHeader(
                                title = "$monthName cash flow",
                                actionLabel = "Full analytics",
                                onActionClick = onNavigateToInsights
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Income",
                                        style = StitchTextStyles.labelMd,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StitchAmount(
                                        paise = flow.incomePaise,
                                        masked = state.prefs.hideBalances,
                                        style = StitchTextStyles.headlineLg,
                                        color = finColors.income
                                    )
                                    Text(
                                        "Transfers excluded",
                                        style = StitchTextStyles.bodySm,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StitchVerticalHairline(modifier = Modifier.padding(horizontal = 14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Expenses",
                                        style = StitchTextStyles.labelMd,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StitchAmount(
                                        paise = flow.expensePaise,
                                        masked = state.prefs.hideBalances,
                                        style = StitchTextStyles.headlineLg,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val savedLabel = if (flow.savingsRatePercent >= 0) {
                                        "${flow.savingsRatePercent}% saved"
                                    } else {
                                        "${kotlin.math.abs(flow.savingsRatePercent)}% overspent"
                                    }
                                    Text(
                                        savedLabel,
                                        style = StitchTextStyles.bodySm,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StitchSixMonthBars(
                                summaries = state.monthlyTrend,
                                masked = state.prefs.hideBalances,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }

                    // ── Upcoming commitments ───────────────────────────────────
                    if (state.upcomingObligations.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StitchSectionHeader(
                                    title = "Upcoming commitments",
                                    actionLabel = "Schedule",
                                    onActionClick = onNavigateToPlanning
                                )
                                StitchHairline()
                                state.upcomingObligations.forEach { item ->
                                    val dotColor = when (item.kind) {
                                        "Card" -> finColors.expense
                                        "EMI" -> finColors.warning
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    StitchListRow(
                                        title = item.title,
                                        supporting = "${item.subtitle} · Due ${DateUtils.formatDayMonth(item.dueDateMillis)}",
                                        showBottomDivider = true,
                                        leading = { StitchDot(color = dotColor) },
                                        trailing = {
                                            StitchAmount(
                                                paise = item.amountPaise,
                                                masked = state.prefs.hideBalances,
                                                style = StitchTextStyles.titleMd
                                            )
                                        },
                                        onClick = {
                                            haptic(ExpressiveHaptic.Tap)
                                            onNavigateToPlanning()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // ── Recent activity ────────────────────────────────────────
                    item {
                        val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StitchSectionHeader(
                                title = "Recent activity",
                                actionLabel = "View ledger",
                                onActionClick = onNavigateToActivity
                            )
                            if (state.recentTransactions.isEmpty()) {
                                Text(
                                    text = "No transactions recorded for ${DateUtils.formatMonthLabel(state.selectedMonthKey)}.",
                                    style = StitchTextStyles.bodyMd,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            } else {
                                StitchHairline()
                                state.recentTransactions.forEach { tx ->
                                    val cat = categoriesById[tx.categoryId]
                                    val signedPaise = when (tx.type) {
                                        TransactionType.EXPENSE.name -> -tx.amountPaise
                                        else -> tx.amountPaise
                                    }
                                    val amountColor = when (tx.type) {
                                        TransactionType.EXPENSE.name -> finColors.expense
                                        TransactionType.INCOME.name -> finColors.income
                                        else -> finColors.transfer
                                    }
                                    StitchListRow(
                                        title = tx.merchant.ifBlank { cat?.name ?: tx.type },
                                        supporting = "${cat?.name ?: tx.paymentMethod} · ${DateUtils.formatFriendlyDateTime(tx.timestampMillis)}",
                                        showBottomDivider = true,
                                        trailing = {
                                            StitchAmount(
                                                paise = signedPaise,
                                                masked = state.prefs.hideBalances,
                                                style = StitchTextStyles.titleMd,
                                                color = amountColor,
                                                showPlusForPositive = tx.type == TransactionType.INCOME.name
                                            )
                                        },
                                        onClick = {
                                            haptic(ExpressiveHaptic.Tap)
                                            onNavigateToActivity()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // ── Primary action ─────────────────────────────────────────
                    item {
                        StitchPillButton(
                            text = "Record transaction",
                            icon = Icons.Filled.Add,
                            onClick = {
                                haptic(ExpressiveHaptic.Tap)
                                editorInitialType = TransactionType.EXPENSE
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_add_expense")
                        )
                    }
                }
            }
        }
    }

    if (showAlertsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAlertsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Financial alerts", style = StitchTextStyles.headlineMd)
                if (state.alerts.isEmpty()) {
                    Text(
                        "Everything looks healthy. No overdue alerts or over-budget warnings.",
                        style = StitchTextStyles.bodyMd,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    StitchHairline()
                    state.alerts.forEach { alert ->
                        StitchListRow(
                            title = alert.title,
                            supporting = alert.message,
                            showBottomDivider = true,
                            leading = {
                                StitchDot(
                                    color = if (alert.isWarning) finColors.warning else MaterialTheme.colorScheme.primary,
                                    size = 8.dp
                                )
                            },
                            onClick = {
                                showAlertsSheet = false
                                if (state.pendingDetectionCount > 0 || state.uncategorizedCount > 0) {
                                    onNavigateToActivity()
                                } else {
                                    onNavigateToPlanning()
                                }
                            }
                        )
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
            onSaveWithSplits = { tx, splits ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveTransaction(tx, splits)
                editorInitialType = null
            },
            hideBalances = state.prefs.hideBalances,
            onDismiss = { editorInitialType = null }
        )
    }
}

/** What accounts and money lent could pay off today. Investments and PF are left out, so it isn't net worth. */
@Composable
internal fun SavingsAndDebt(position: DebtPosition, splitup: SplitupTotals, hasAccounts: Boolean, masked: Boolean, nowMillis: Long = System.currentTimeMillis()) {
    fun money(paise: Long) = MoneyFormatter.formatCompactPaise(paise)
    val known = hasAccounts || position.savingsPaise > 0L
    val percent = position.coveragePercent
    Column(Modifier.fillMaxWidth().testTag("home_debt_cover")) {
        StitchSectionHeader(title = "Savings and debt")
        StitchHairline()
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                when {
                    !known -> "Savings not known yet"
                    position.debtPaise <= 0L -> "No debt recorded"
                    masked -> "Savings cover •• of your debt"
                    percent < 1 && position.savingsPaise > 0L -> "Savings cover less than 1% of your debt"
                    percent >= 100 -> "Savings cover all of your debt"
                    else -> "Savings cover $percent% of your debt"
                },
                style = StitchTextStyles.titleMd, color = MaterialTheme.colorScheme.onSurface
            )
            if (known && !masked && position.debtPaise > 0L) StitchProgressTrack((percent / 100f).coerceIn(0f, 1f))
            Text(
                when {
                    !known -> "Add a bank account to compare it with what you owe."
                    masked -> "Accounts and money lent, against cards, loans and money borrowed."
                    position.debtPaise <= 0L -> "${money(position.savingsPaise)} in accounts and money lent."
                    else -> "${money(position.savingsPaise)} in accounts and money lent, against ${money(position.debtPaise)} owed on cards, loans and to people."
                },
                style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StitchHairline()
        if (known) {
            StitchKeyValue("Left after all debt", position.netPaise, masked)
            Text("Without investments and PF, which net worth includes.", style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
        if (splitup.owedPaise > 0L || splitup.owePaise > 0L) Text(
            (if (masked) "Includes Splitup" else "Includes Splitup: ${money(splitup.owedPaise)} owed to you, ${money(splitup.owePaise)} you owe") +
                (if (nowMillis - splitup.updatedMillis > 86_400_000L) " (${DateUtils.formatShortDate(splitup.updatedMillis)})" else ""),
            style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp).testTag("home_splitup")
        )
    }
}

@Composable
private fun NetWorthColumn(
    label: String,
    paise: Long,
    masked: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = StitchTextStyles.bodySm,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        StitchAmount(
            paise = paise,
            masked = masked,
            style = StitchTextStyles.monoMd,
            color = color,
            compact = true
        )
    }
}
