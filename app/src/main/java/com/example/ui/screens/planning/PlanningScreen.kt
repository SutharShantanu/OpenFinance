@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.planning

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.domain.engine.installmentDate
import com.example.domain.engine.upcomingInstallments
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.CreditCardSummary
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.SalaryCalculator
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveCircularWavyProgress
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ExpressiveSplitButton
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.OdometerAmountText
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SlidingTabContent
import com.example.ui.components.SplitButtonDropdownItem
import com.example.ui.components.MoreActionsButton
import com.example.ui.components.SummaryList
import com.example.ui.components.SummaryRow
import com.example.ui.components.SummaryTone
import com.example.ui.components.BadgeTone
import com.example.ui.components.DayBadge
import com.example.ui.components.dueLabel
import com.example.ui.components.dueTone
import com.example.ui.components.days
import com.example.ui.components.RowAction
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.appIconButtonShapes
import com.example.ui.theme.rememberHaptics

private enum class PlanningSection(val title: String, val addLabel: String) {
    BUDGETS("Budgets", "New Budget"),
    CARDS("Cards", "Add Card"),
    LOANS("Loans", "Add Loan"),
    GOALS("Goals", "New Goal"),
    RECURRING("Bills", "Add Bill"),
    CALENDAR("Calendar", "")
}

@Composable
fun PlanningScreen(
    viewModel: PlanningViewModel,
    onAddFabVisibleChange: (Boolean) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = rememberHaptics()
    val scope = rememberCoroutineScope()
    val finColors = LocalFinancialColors.current

    var activeSection by remember { mutableIntStateOf(0) } // 0..6 matching PlanningSection
    androidx.compose.runtime.LaunchedEffect(activeSection) {
        onAddFabVisibleChange(PlanningSection.entries[activeSection] != PlanningSection.CALENDAR)
    }
    var showCreateBudget by remember { mutableStateOf(false) }
    var showCreateCard by remember { mutableStateOf(false) }
    var showCreateLoan by remember { mutableStateOf(false) }
    var convertingEmi by remember { mutableStateOf<com.example.data.local.entity.RecurringPaymentEntity?>(null) }
    var inspectingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var editingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var historyLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var showCreateGoal by remember { mutableStateOf(false) }
    var contributingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var withdrawingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var showCreateRecurring by remember { mutableStateOf(false) }

    var pendingDeleteBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    var pendingDeleteCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var limitCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var smartPayCard by remember { mutableStateOf<com.example.domain.engine.CreditCardSummary?>(null) }
    var historyRecurring by remember { mutableStateOf<RecurringPaymentEntity?>(null) }
    var showCreditScoreSheet by remember { mutableStateOf(false) }
    var renamingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var pendingDeleteLoan by remember { mutableStateOf<LoanEntity?>(null) }
    // What the user is marking paid; resolved only after they pick the paying transaction.
    var payTarget by remember { mutableStateOf<com.example.domain.engine.BillItem?>(null) }
    val paymentCandidates by viewModel.paymentCandidates.collectAsStateWithLifecycle()
    var pendingDeleteGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var simulatingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var pendingDeleteRecurring by remember { mutableStateOf<RecurringPaymentEntity?>(null) }

    val section = PlanningSection.entries[activeSection]
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("planning_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Planning", style = MaterialTheme.typography.headlineLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            if (section != PlanningSection.CALENDAR) {
                SmallExtendedFloatingActionButton(
                    onClick = {
                        haptic(ExpressiveHaptic.Tap)
                        when (section) {
                            PlanningSection.BUDGETS -> showCreateBudget = true
                            PlanningSection.CARDS -> showCreateCard = true
                            PlanningSection.LOANS -> showCreateLoan = true
                            PlanningSection.GOALS -> showCreateGoal = true
                            PlanningSection.RECURRING -> showCreateRecurring = true
                            PlanningSection.CALENDAR -> Unit
                        }
                    },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(section.addLabel) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("fab_planning_add")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MonthSelectorBar(
                monthKey = state.selectedMonthKey,
                hideBalances = state.prefs.hideBalances,
                onPrevMonth = { viewModel.shiftMonth(-1) },
                onNextMonth = { viewModel.shiftMonth(1) },
                onToggleHideBalances = { viewModel.toggleHideBalances() }
            )

            ExpressiveConnectedButtonGroup(
                options = PlanningSection.entries.mapIndexed { idx, section ->
                    ConnectedGroupOption(idx, section.title)
                },
                selected = activeSection,
                scrollable = true,
                onSelect = { activeSection = it }
            )

            SlidingTabContent(
                targetState = activeSection,
                order = PlanningSection.entries.indices.toList(),
                modifier = Modifier.weight(1f)
            ) { idx ->
                when (PlanningSection.entries[idx]) {
                    PlanningSection.BUDGETS -> BudgetsTab(
                        state = state,
                        onCreateBudget = { showCreateBudget = true },
                        onDuplicateBudget = { viewModel.duplicateBudget(it) },
                        onDeleteBudget = { pendingDeleteBudget = it }
                    )

                    PlanningSection.CARDS -> CardsTab(
                        state = state,
                        onAddCard = { showCreateCard = true },
                        onPayCard = { cs -> smartPayCard = cs },
                        onDeleteCard = { pendingDeleteCard = it },
                        onSetLimit = { limitCard = it },
                        onOpenCreditScore = { showCreditScoreSheet = true }
                    )

                    PlanningSection.LOANS -> LoansTab(
                        state = state,
                        onAddLoan = { showCreateLoan = true },
                        onConvertEmi = { convertingEmi = it },
                        onPayEmi = { loan ->
                            payTarget = com.example.domain.engine.BillItem(
                                "l-${loan.id}", if (loan.name.contains("EMI", true)) loan.name else "${loan.name} EMI", com.example.domain.engine.BillKind.EMI,
                                loan.emiAmountPaise, System.currentTimeMillis(), loan = loan
                            )
                        },
                        onInspectLoan = { inspectingLoan = it },
                        onLoanHistory = { historyLoan = it },
                        onEditLoan = { editingLoan = it },
                        onRenameLoan = { renamingLoan = it },
                        onDeleteLoan = { pendingDeleteLoan = it }
                    )

                    PlanningSection.GOALS -> GoalsTab(
                        state = state,
                        onAddGoal = { showCreateGoal = true },
                        onSimulate = { simulatingGoal = it },
                        onContribute = { contributingGoal = it },
                        onWithdraw = { withdrawingGoal = it },
                        onDeleteGoal = { pendingDeleteGoal = it }
                    )

                    PlanningSection.RECURRING -> RecurringTab(
                        state = state,
                        onAddRecurring = { showCreateRecurring = true },
                        onConfirm = { viewModel.confirmRecurring(it) },
                        onMarkPaid = { payTarget = it },
                        onExecuteNow = { rec ->
                            scope.launch {
                                val tx = runCatching { viewModel.executeRecurringPayment(rec) }.getOrNull()
                                if (tx != null) haptic(ExpressiveHaptic.Confirm)
                            }
                        },
                        onTogglePause = { viewModel.toggleRecurringActive(it) },
                        onSkipCycle = { viewModel.skipRecurringCycle(it) },
                        onShowHistory = { historyRecurring = it },
                        onDelete = { pendingDeleteRecurring = it },
                        onAcceptCandidate = viewModel::acceptDetectedRecurring,
                        onDismissCandidate = viewModel::dismissDetectedRecurring,
                        onDismissPriceAlert = viewModel::dismissPriceAlert
                    )

                    PlanningSection.CALENDAR -> CalendarTab(state = state)
                }
            }
        }
    }

    // ── Bottom Sheets & Dialogs ───────────────────────────────────────────────
    if (showCreateBudget) {
        CreateBudgetSheet(
            monthKey = state.selectedMonthKey,
            categories = state.categories,
            onSave = { viewModel.saveBudget(it); showCreateBudget = false },
            onDismiss = { showCreateBudget = false }
        )
    }
    if (showCreateCard) {
        CreateCreditCardSheet(
            onSave = { viewModel.saveCreditCard(it); showCreateCard = false },
            onDismiss = { showCreateCard = false }
        )
    }
    payTarget?.let { target ->
        val liveLoan = state.loans.firstOrNull { it.id == target.loan?.id }
        var linkError by remember(target.key) { mutableStateOf<String?>(null) }
        var saving by remember(target.key) { mutableStateOf(false) }
        PickPaymentTransactionSheet(
            title = target.title,
            expectedPaise = target.amountPaise,
            candidates = paymentCandidates,
            hideBalances = state.prefs.hideBalances,
            loan = liveLoan ?: target.loan,
            error = linkError,
            onPick = { tx, number ->
                if (!saving) {
                    saving = true
                    scope.launch {
                        try {
                            val linked = when {
                                liveLoan != null && number != null -> viewModel.linkEmiPayment(liveLoan, tx, number)
                                target.card != null -> viewModel.linkCardBillPayment(target.card.card, tx)
                                target.recurring != null -> viewModel.markRecurringPaid(target.recurring, tx)
                                else -> false
                            }
                            if (linked) {
                                haptic(ExpressiveHaptic.Confirm)
                                payTarget = null
                            } else linkError = "The payment or installment is no longer available. Choose another."
                        } finally {
                            saving = false
                        }
                    }
                }
            },
            onDismiss = { payTarget = null }
        )
    }
    convertingEmi?.let { r ->
        CreateLoanSheet(
            accounts = state.accounts,
            prefillName = r.title,
            prefillEmiPaise = r.amountPaise,
            prefillDay = java.util.Calendar.getInstance().apply { timeInMillis = r.nextDueDateMillis }.get(java.util.Calendar.DAY_OF_MONTH),
            onSave = { viewModel.saveLoan(it); viewModel.deleteRecurring(r); convertingEmi = null },
            onDismiss = { convertingEmi = null }
        )
    }
    editingLoan?.let { loan ->
        CreateLoanSheet(
            accounts = state.accounts,
            existing = loan,
            onSave = { viewModel.saveLoan(it); editingLoan = null },
            onDismiss = { editingLoan = null }
        )
    }
    if (showCreateLoan) {
        CreateLoanSheet(
            accounts = state.accounts,
            onSave = { viewModel.saveLoan(it); showCreateLoan = false },
            onDismiss = { showCreateLoan = false }
        )
    }
    if (showCreditScoreSheet) {
        val txs by viewModel.transactions.collectAsStateWithLifecycle()
        val entries = remember(state.prefs.creditScoreJson) {
            com.example.domain.engine.CreditScoreEngine.decodeEntries(state.prefs.creditScoreJson)
        }
        val snapshot = remember(state.cardSummaries, state.loans, txs) {
            com.example.domain.engine.CreditScoreEngine.evaluateFactors(
                cards = state.cardSummaries.map { it.card },
                loans = state.loans,
                transactions = txs
            )
        }
        CreditScoreDetailSheet(
            entries = entries,
            snapshot = snapshot,
            onAddEntry = viewModel::addCreditScoreEntry,
            onDeleteEntry = viewModel::deleteCreditScoreEntry,
            onDismiss = { showCreditScoreSheet = false }
        )
    }
    smartPayCard?.let { cs ->
        SmartPayCardSheet(
            summary = cs,
            savedUpiId = state.prefs.cardBillUpiIds[cs.card.id].orEmpty(),
            onSaveUpiId = { upi -> viewModel.setCardBillUpiId(cs.card.id, upi) },
            onLinkExistingPayment = {
                smartPayCard = null
                payTarget = com.example.domain.engine.BillItem(
                    "c-${cs.card.id}", "${cs.card.bankName} ••${cs.card.lastFourDigits}",
                    com.example.domain.engine.BillKind.CARD, cs.currentOutstandingPaise, cs.nextDueDateMillis, card = cs
                )
            },
            onDismiss = { smartPayCard = null }
        )
    }
    historyRecurring?.let { rec ->
        val txs by viewModel.transactions.collectAsStateWithLifecycle()
        val matching = remember(txs, rec.id, rec.title) {
            txs.filter {
                !it.isDeleted && (
                    it.paymentTarget == "bill:${rec.id}" ||
                        (rec.title.length >= 3 && it.merchant.contains(rec.title, ignoreCase = true))
                    )
            }.sortedByDescending { it.timestampMillis }.take(8)
        }
        RecurringHistorySheet(
            bill = rec,
            payments = matching,
            masked = state.prefs.hideBalances,
            onTogglePause = { viewModel.toggleRecurringActive(rec); historyRecurring = null },
            onSkipCycle = { viewModel.skipRecurringCycle(rec); historyRecurring = null },
            onDismiss = { historyRecurring = null }
        )
    }
    limitCard?.let { card ->
        TextValueDialog(
            title = "Credit limit for ••${card.lastFourDigits}",
            label = "Credit limit (₹)",
            initial = if (card.creditLimitPaise > 0) com.example.core.util.MoneyFormatter.paiseToEditableString(card.creditLimitPaise) else "",
            numeric = true,
            onSave = { v ->
                com.example.core.util.MoneyFormatter.parseRupeesToPaise(v.replace(",", ""))?.takeIf { it > 0 }
                    ?.let { viewModel.saveCreditCard(card.copy(creditLimitPaise = it)) }
                limitCard = null
            },
            onDismiss = { limitCard = null }
        )
    }
    renamingLoan?.let { loan ->
        TextValueDialog(
            title = "Rename EMI",
            label = "Name (e.g. what you bought)",
            initial = loan.name,
            numeric = false,
            onSave = { v -> if (v.isNotBlank()) viewModel.saveLoan(loan.copy(name = v.trim())); renamingLoan = null },
            onDismiss = { renamingLoan = null }
        )
    }
    historyLoan?.let { loan ->
        val txs by viewModel.transactions.collectAsStateWithLifecycle()
        state.loans.firstOrNull { it.id == loan.id }?.let { live ->
            LoanHistorySheet(live, txs, state.cardSummaries, state.prefs.hideBalances,
                onUnlink = { viewModel.unlinkLoanPayment(live.id, it) }, onDismiss = { historyLoan = null })
        }
    }
    inspectingLoan?.let { loan ->
        LoanScheduleAndPrepaySheet(
            loan = loan,
            masked = state.prefs.hideBalances,
            onDismiss = { inspectingLoan = null }
        )
    }
    if (showCreateGoal) {
        CreateGoalSheet(
            onSave = { viewModel.saveGoal(it); showCreateGoal = false },
            onDismiss = { showCreateGoal = false }
        )
    }
    contributingGoal?.let { goal ->
        GoalContributionSheet(
            goal = goal,
            accounts = state.accounts,
            onContribute = { amountPaise, accountId, notes ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.addGoalContribution(goal, amountPaise, accountId, notes)
                contributingGoal = null
            },
            onDismiss = { contributingGoal = null }
        )
    }
    if (showCreateRecurring) {
        CreateRecurringSheet(
            accounts = state.accounts,
            onSave = { viewModel.saveRecurring(it); showCreateRecurring = false },
            onDismiss = { showCreateRecurring = false }
        )
    }

    pendingDeleteBudget?.let { b ->
        ConfirmDestructiveDialog(
            title = "Delete budget",
            message = "Remove '${b.name}'? Underlying transactions are not affected.",
            onConfirm = { viewModel.deleteBudget(b); pendingDeleteBudget = null },
            onDismiss = { pendingDeleteBudget = null }
        )
    }
    pendingDeleteCard?.let { c ->
        ConfirmDestructiveDialog(
            title = if (c.isArchived) "Reactivate credit card?" else "Archive credit card?",
            message = if (c.isArchived) {
                "Reactivate ${c.bankName} ${c.nickname} (••${c.lastFourDigits})?"
            } else {
                "Archive ${c.bankName} ${c.nickname} (••${c.lastFourDigits})? Statement and transaction history remain preserved."
            },
            onConfirm = {
                if (c.isArchived) viewModel.reactivateCreditCard(c) else viewModel.archiveCreditCard(c)
                pendingDeleteCard = null
            },
            onDismiss = { pendingDeleteCard = null }
        )
    }
    pendingDeleteLoan?.let { l ->
        ConfirmDestructiveDialog(
            title = "Remove loan",
            message = "Archive '${l.name}' from EMI tracking?",
            onConfirm = { viewModel.deleteLoan(l); pendingDeleteLoan = null },
            onDismiss = { pendingDeleteLoan = null }
        )
    }
    pendingDeleteGoal?.let { g ->
        ConfirmDestructiveDialog(
            title = "Delete goal",
            message = "Archive '${g.name}' savings goal?",
            onConfirm = { viewModel.deleteGoal(g); pendingDeleteGoal = null },
            onDismiss = { pendingDeleteGoal = null }
        )
    }
    pendingDeleteRecurring?.let { r ->
        ConfirmDestructiveDialog(
            title = "Remove bill",
            message = "Stop tracking '${r.title}'?",
            onConfirm = { viewModel.deleteRecurring(r); pendingDeleteRecurring = null },
            onDismiss = { pendingDeleteRecurring = null }
        )
    }

    simulatingGoal?.let { goal ->
        GoalPlannerDialog(
            goal = goal,
            masked = state.prefs.hideBalances,
            onDismiss = { simulatingGoal = null }
        )
    }
    withdrawingGoal?.let { goal ->
        var amountText by remember(goal.id) { mutableStateOf("") }
        var error by remember(goal.id) { mutableStateOf<String?>(null) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { withdrawingGoal = null },
            title = { Text("Withdraw from ${goal.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Allocated: ${com.example.core.util.MoneyFormatter.formatPaise(goal.savedAmountPaise, state.prefs.hideBalances)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; error = null },
                        label = { Text("Amount to withdraw (₹)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    val paise = com.example.core.util.MoneyFormatter.parseNonNegativeRupeesToPaise(amountText) ?: 0L
                    when {
                        paise <= 0L -> error = "Enter a positive amount."
                        paise > goal.savedAmountPaise -> error = "Cannot withdraw more than allocated balance."
                        else -> {
                            viewModel.withdrawGoalContribution(goal, paise, state.accounts.firstOrNull()?.id, "Manual withdrawal")
                            withdrawingGoal = null
                        }
                    }
                }) { Text("Withdraw") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { withdrawingGoal = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BudgetsTab(
    state: PlanningUiState,
    onCreateBudget: () -> Unit,
    onDuplicateBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit
) {
    val finColors = LocalFinancialColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.accounts.isNotEmpty()) {
            item {
                SafeToSpendCard(
                    summary = state.safeToSpend,
                    masked = state.prefs.hideBalances
                )
            }
        }
        item {
            EnvelopeSummaryCard(
                envelope = state.envelopeSummary,
                masked = state.prefs.hideBalances
            )
        }
        if (state.budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "No budgets for ${DateUtils.formatMonthLabel(state.selectedMonthKey)}",
                    subtitle = "Create category caps with optional unspent rollover & 50%/75%/90% alerts.",
                    primaryActionLabel = "Create Budget",
                    onPrimaryAction = onCreateBudget
                )
            }
        } else {
            itemsIndexed(state.budgets, key = { _, bp -> bp.budget.id }) { _, bp ->
                val pct = (bp.spentPaise.toFloat() / bp.effectiveLimitPaise.toFloat()).coerceIn(0f, 1f)
                val barColor = when {
                    bp.progressPercent >= 100 -> finColors.expense
                    bp.progressPercent >= 75 -> finColors.warning
                    else -> MaterialTheme.colorScheme.primary
                }
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bp.budget.name, style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    "${bp.progressPercent}% used" + if (bp.budget.rolloverEnabled) " · Rollover on" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            MoreActionsButton(
                                "More actions for ${bp.budget.name}",
                                listOf(
                                    RowAction("Duplicate to next month", Icons.Filled.Add) { onDuplicateBudget(bp.budget) },
                                    RowAction("Delete budget", androidx.compose.material.icons.Icons.Filled.Delete, destructive = true) { onDeleteBudget(bp.budget) }
                                )
                            )
                        }
                        ExpressiveWavyProgressBar(progress = pct, activeColor = barColor)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Spent ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AmountText(paise = bp.spentPaise, masked = state.prefs.hideBalances, style = ExpressiveTextStyles.dataSmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Cap ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AmountText(paise = bp.effectiveLimitPaise, masked = state.prefs.hideBalances, style = ExpressiveTextStyles.dataSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardsTab(
    state: PlanningUiState,
    onAddCard: () -> Unit,
    onPayCard: (CreditCardSummary) -> Unit,
    onDeleteCard: (CreditCardEntity) -> Unit,
    onSetLimit: (CreditCardEntity) -> Unit,
    onOpenCreditScore: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val scoreEntries = remember(state.prefs.creditScoreJson) {
        com.example.domain.engine.CreditScoreEngine.decodeEntries(state.prefs.creditScoreJson)
    }
    val creditSnapshot = remember(state.cardSummaries, state.loans) {
        val totalLimit = state.cardSummaries.sumOf { it.card.creditLimitPaise.coerceAtLeast(0L) }
        val totalUsed = state.cardSummaries.sumOf { cs ->
            val emi = state.loans.filter {
                !it.isDeleted && it.loanType == com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name &&
                    it.lender.endsWith("••${cs.card.lastFourDigits}") && it.paidInstallments < it.tenureMonths
            }.sumOf { com.example.domain.engine.LoanEmiCalculator.effectiveOutstandingPaise(it) }
            cs.currentOutstandingPaise + emi
        }
        val util = if (totalLimit > 0L) ((totalUsed * 100L) / totalLimit).toInt() else 0
        com.example.domain.engine.CreditHealthSnapshot(util, totalUsed, totalLimit, state.cardSummaries.size, state.loans.count { !it.isDeleted && it.paidInstallments < it.tenureMonths }, emptyList())
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "credit-score-card") {
            CreditScoreSummaryCard(
                latest = scoreEntries.firstOrNull(),
                snapshot = creditSnapshot,
                onClick = onOpenCreditScore
            )
        }
        if (state.cardSummaries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CreditCard,
                    title = "No credit cards added",
                    subtitle = "Track statement bills, minimum due, unbilled spend & credit utilization automatically via SMS/email.",
                    primaryActionLabel = "Add Credit Card",
                    onPrimaryAction = onAddCard
                )
            }
        } else {
            itemsIndexed(state.cardSummaries, key = { _, cs -> cs.card.id }) { idx, cs ->
                val (container, onContainer) = when (idx % 3) {
                    0 -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    1 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                }
                val daysLeft = DateUtils.daysUntil(cs.nextDueDateMillis)
                var expanded by rememberSaveable(cs.card.id) { mutableStateOf(false) }
                val cardEmis = state.loans.filter {
                    it.loanType == com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name &&
                        it.lender.endsWith("••${cs.card.lastFourDigits}") && it.paidInstallments < it.tenureMonths
                }
                // Banks block the EMI balance left against the limit too, so "used" counts it.
                val limitUsed = cs.currentOutstandingPaise + cardEmis.sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
                val utilPercent = if (cs.card.creditLimitPaise > 0) (limitUsed * 100 / cs.card.creditLimitPaise).toInt() else 0
                val utilFraction = (utilPercent / 100f).coerceIn(0f, 1f)
                val utilColor = when {
                    utilPercent >= 50 -> finColors.expense
                    utilPercent >= 30 -> finColors.warning
                    else -> MaterialTheme.colorScheme.primary
                }
                Card(
                    onClick = { expanded = !expanded },
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = container, contentColor = onContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ExpressiveShapeSeat(
                                    seed = cs.card.nickname,
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    size = 44.dp
                                ) {
                                    Icon(Icons.Filled.CreditCard, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text("${cs.card.bankName} ${cs.card.nickname}", style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text("Card ••${cs.card.lastFourDigits}", style = MaterialTheme.typography.labelSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        if (cs.currentOutstandingPaise <= 0L) DayBadge("Paid", BadgeTone.Done)
                                        else if (cs.awaitingBill()) DayBadge("New bill not received yet", BadgeTone.Soon)
                                        else if (cs.statementDuePaise <= 0L) DayBadge("Bill paid", BadgeTone.Done)
                                        else DayBadge(dueLabel(daysLeft), dueTone(daysLeft))
                                        val billIn = DateUtils.daysUntil(DateUtils.nextOccurrenceForDayOfMonth(cs.card.billingDayOfMonth, System.currentTimeMillis()))
                                        DayBadge(if (billIn <= 0) "Bills today" else "Bills in ${days(billIn)}", BadgeTone.Neutral)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Hide details" else "Show details"
                                )
                                MoreActionsButton("More actions for card ${cs.card.lastFourDigits}", listOf(
                                    RowAction("Set credit limit", Icons.Filled.Edit) { onSetLimit(cs.card) },
                                    RowAction("Remove card", androidx.compose.material.icons.Icons.Filled.Delete, destructive = true) { onDeleteCard(cs.card) }
                                ))
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("CURRENT OUTSTANDING", style = ExpressiveTextStyles.eyebrow, color = onContainer)
                            // Digit roll: only the digits that change move when the balance updates.
                            com.example.ui.components.OdometerAmountText(
                                paise = cs.currentOutstandingPaise,
                                masked = state.prefs.hideBalances,
                                color = onContainer,
                                style = MaterialTheme.typography.headlineSmallEmphasized
                            )
                        }

                        ExpressiveWavyProgressBar(
                            progress = utilFraction,
                            activeColor = utilColor,
                            trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                        )
                        if (cs.card.creditLimitPaise > 0) Text(
                            if (state.prefs.hideBalances) "Limit used ••••"
                            else "Limit used ${com.example.core.util.MoneyFormatter.formatPaise(limitUsed)} of ${com.example.core.util.MoneyFormatter.formatPaise(cs.card.creditLimitPaise)} · $utilPercent%",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = com.example.ui.theme.MoneyFontFamily
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CardStatPill("Statement", cs.card.statementBalancePaise, state.prefs.hideBalances, Modifier.weight(1f))
                            CardStatPill("Min Due", cs.card.minimumDuePaise, state.prefs.hideBalances, Modifier.weight(1f))
                            CardStatPill("Unbilled", cs.unbilledPaise, state.prefs.hideBalances, Modifier.weight(1f))
                        }

                        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                            CardDetails(cs, cardEmis, state.prefs.hideBalances, onContainer)
                        }

                        Button(
                            onClick = { onPayCard(cs) },
                            shapes = appButtonShapes(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Pay card bill")
                        }
                    }
                }
            }
        }
    }
}

/** Small one-field dialog (rename, set a number). */
@Composable
private fun TextValueDialog(title: String, label: String, initial: String, numeric: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(initial) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = if (numeric) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text
                )
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onSave(value) }) { Text("Save") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Expanded part of a card: bill dates and amounts, then the EMIs billed on it. */
@Composable
private fun CardDetails(cs: CreditCardSummary, emis: List<LoanEntity>, masked: Boolean, onContainer: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("THIS BILL", style = ExpressiveTextStyles.eyebrow, color = onContainer)
        val nextBill = DateUtils.nextOccurrenceForDayOfMonth(cs.card.billingDayOfMonth, System.currentTimeMillis())
        val dueIn = DateUtils.daysUntil(cs.nextDueDateMillis)
        fun m(p: Long) = if (masked) "••••" else com.example.core.util.MoneyFormatter.formatPaise(p)
        SummaryList(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
            cs.card.lastStatementMillis?.let { SummaryRow("Statement generated", DateUtils.formatShortDate(it)) }
            SummaryRow("Pay by (last date)", DateUtils.formatShortDate(cs.nextDueDateMillis)) {
                when {
                    cs.currentOutstandingPaise <= 0L -> DayBadge("Paid", BadgeTone.Done)
                    cs.awaitingBill() -> DayBadge("New bill not received yet", BadgeTone.Soon)
                    cs.statementDuePaise <= 0L -> DayBadge("Bill paid", BadgeTone.Done)
                    else -> DayBadge(dueLabel(dueIn), dueTone(dueIn))
                }
            }
            SummaryRow("Next statement", DateUtils.formatShortDate(nextBill)) {
                DayBadge("in ${days(DateUtils.daysUntil(nextBill).coerceAtLeast(0))}", BadgeTone.Neutral)
            }
            SummaryRow("Minimum due", m(cs.card.minimumDuePaise))
            SummaryRow("Total due", m(cs.card.statementBalancePaise), total = true)
        }

        Text("EMIS ON THIS CARD", style = ExpressiveTextStyles.eyebrow, color = onContainer, modifier = Modifier.padding(top = 6.dp))
        if (emis.isEmpty()) {
            Text("No EMIs running on this card.", style = MaterialTheme.typography.bodySmall)
        } else {
            SummaryList(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
                SummaryRow("EMIs in each bill", if (masked) "••••" else com.example.core.util.MoneyFormatter.formatPaise(emis.sumOf { it.emiAmountPaise }), total = false)
            }
            emis.forEach { loan ->
                val left = loan.tenureMonths - loan.paidInstallments
                Surface(shape = ExpressiveShapes.CardCompact, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(loan.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            AmountText(paise = loan.emiAmountPaise, masked = masked, style = MaterialTheme.typography.titleSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            DayBadge("${loan.paidInstallments}/${loan.tenureMonths} paid", BadgeTone.Done)
                            DayBadge(if (left == 1) "Last EMI" else "$left left", if (left <= 1) BadgeTone.Soon else BadgeTone.Neutral)
                            Text(
                                (if (masked) "••••" else com.example.core.util.MoneyFormatter.formatPaise(LoanEmiCalculator.effectiveOutstandingPaise(loan))) + " to go",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = com.example.ui.theme.MoneyFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ExpressiveWavyProgressBar(progress = loan.paidInstallments / loan.tenureMonths.coerceAtLeast(1).toFloat())
                    }
                }
            }
        }
    }
}

/** Expanded part of a loan: dates, what's paid, what's left, and the rate. */
@Composable
private fun LoanDetails(
    loan: LoanEntity, outstanding: Long, interestLeft: Long, nextEmi: Long?, nextIn: Int, provenance: String, masked: Boolean
) {
    fun money(p: Long) = com.example.core.util.MoneyFormatter.formatPaise(p)
    val left = (loan.tenureMonths - loan.paidInstallments).coerceAtLeast(0)
    val cardEmi = loan.id.startsWith("ccemi-")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        fun m(p: Long) = if (masked) "••••" else money(p)
        Text("SCHEDULE", style = ExpressiveTextStyles.eyebrow)
        SummaryList {
            SummaryRow("Started", DateUtils.formatShortDate(loan.startDateMillis))
            SummaryRow("Ends", DateUtils.formatShortDate(DateUtils.addMonths(loan.startDateMillis, loan.tenureMonths - 1)))
            if (left > 0 && nextEmi != null) SummaryRow(if (cardEmi) "Next EMI (in card bill)" else "Next EMI", DateUtils.formatShortDate(nextEmi)) {
                DayBadge(dueLabel(nextIn), dueTone(nextIn))
            }
            SummaryRow("Instalments", "${loan.paidInstallments} paid · $left left", total = true)
        }

        Text("AMOUNTS", style = ExpressiveTextStyles.eyebrow, modifier = Modifier.padding(top = 6.dp))
        SummaryList(footnote = if (loan.interestRateBps > 0) "Interest rate ≈ %.2f%% p.a.".format(loan.interestRateBps / 100.0) else null) {
            SummaryRow("Borrowed", m(loan.originalPrincipalPaise))
            SummaryRow("Monthly EMI", m(loan.emiAmountPaise))
            SummaryRow("Paid so far", m(loan.paidAmountPaise), tone = SummaryTone.Positive)
            SummaryRow("Principal outstanding", m(outstanding)) {
                DayBadge(if (provenance.startsWith("Verified")) "From statement" else "Estimated", if (provenance.startsWith("Verified")) BadgeTone.Done else BadgeTone.Neutral)
            }
            SummaryRow("Interest left", m(interestLeft))
            SummaryRow("Still to pay (EMIs)", m(loan.emiAmountPaise * left), total = true)
        }
    }
}



@Composable
private fun CardStatPill(label: String, paise: Long, masked: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.CardCompact,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            AmountText(paise = paise, masked = masked, style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold), compact = true)
        }
    }
}

@Composable
private fun LoansTab(
    state: PlanningUiState,
    onAddLoan: () -> Unit,
    onConvertEmi: (com.example.data.local.entity.RecurringPaymentEntity) -> Unit,
    onPayEmi: (LoanEntity) -> Unit,
    onInspectLoan: (LoanEntity) -> Unit,
    onLoanHistory: (LoanEntity) -> Unit,
    onEditLoan: (LoanEntity) -> Unit,
    onRenameLoan: (LoanEntity) -> Unit,
    onDeleteLoan: (LoanEntity) -> Unit
) {
    // Card EMIs that the latest statement shows as finished drop off the list.
    val loans = state.loans.filter { !(it.id.startsWith("ccemi-") && it.paidInstallments >= it.tenureMonths) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // EMIs known only from SMS (amount and day, no tenure) until the user adds the loan details.
        val bareEmis = state.recurringPayments.filter {
            !it.isDeleted && it.isActive && it.categoryId == "cat_emi" && loans.none { l -> kotlin.math.abs(l.emiAmountPaise - it.amountPaise) <= 100 }
        }
        items(bareEmis, key = { "r-${it.id}" }) { r ->
            val dueIn = DateUtils.daysUntil(r.nextDueDateMillis)
            Card(shape = ExpressiveShapes.CardLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.titleMediumEmphasized)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                DayBadge(dueLabel(dueIn), dueTone(dueIn))
                                DayBadge("Tenure unknown", BadgeTone.Neutral)
                            }
                        }
                        AmountText(paise = r.amountPaise, masked = state.prefs.hideBalances, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Found from SMS: monthly amount and due day only. Add the loan amount and tenure to track paid and left.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.material3.FilledTonalButton(onClick = { onConvertEmi(r) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add loan details")
                    }
                }
            }
        }
        if (loans.isEmpty() && bareEmis.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalance,
                    title = "No loans or EMIs tracked",
                    subtitle = "Add home, vehicle, personal, or consumer EMIs to view amortization & prepayment savings.",
                    primaryActionLabel = "Add Loan",
                    onPrimaryAction = onAddLoan
                )
            }
        } else {
            itemsIndexed(loans, key = { _, l -> l.id }) { _, loan ->
                val outstanding = LoanEmiCalculator.effectiveOutstandingPaise(loan)
                val interestLeft = LoanEmiCalculator.totalInterestRemainingPaise(loan)
                val ratio = (loan.paidInstallments.toFloat() / loan.tenureMonths.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                val provenance = if (loan.verifiedOutstandingPaise != null) "Verified Balance" else "Scheduled Balance"

                var expanded by rememberSaveable(loan.id) { mutableStateOf(false) }
                val left = (loan.tenureMonths - loan.paidInstallments).coerceAtLeast(0)
                val now = System.currentTimeMillis()
                val nextEmi = if (loan.installmentPayments == null) DateUtils.nextOccurrenceForDayOfMonth(loan.paymentDayOfMonth, now)
                    else loan.upcomingInstallments(now).firstOrNull()?.let { loan.installmentDate(it) }
                val nextIn = nextEmi?.let { DateUtils.daysUntil(it) } ?: 0
                Card(
                    onClick = { expanded = !expanded },
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
                                    ExpressiveCircularWavyProgress(
                                        progress = ratio,
                                        strokeWidth = 5.dp,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text("${(ratio * 100).toInt()}%", style = ExpressiveTextStyles.dataSmall, fontWeight = FontWeight.Bold)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = loan.name,
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = loan.lender,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        DayBadge("${loan.paidInstallments}/${loan.tenureMonths} paid", BadgeTone.Done)
                                        DayBadge(if (left == 1) "Last EMI" else "$left left", if (left <= 1) BadgeTone.Soon else BadgeTone.Neutral)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Hide details" else "Show details"
                                )
                                MoreActionsButton(
                                    "More actions for ${loan.name}",
                                    listOf(
                                        RowAction("Payment history", androidx.compose.material.icons.Icons.Filled.History) { onLoanHistory(loan) },
                                        if (loan.id.startsWith("ccemi-")) RowAction("Rename", Icons.Filled.Edit) { onRenameLoan(loan) }
                                        else RowAction("Edit loan details", Icons.Filled.Edit) { onEditLoan(loan) },
                                        RowAction("Schedule & prepay simulator", androidx.compose.material.icons.Icons.Filled.Calculate) { onInspectLoan(loan) },
                                        RowAction("Remove loan", androidx.compose.material.icons.Icons.Filled.Delete, destructive = true) { onDeleteLoan(loan) }
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CardStatPill("Outstanding", outstanding, state.prefs.hideBalances, Modifier.weight(1f))
                            CardStatPill("Monthly EMI", loan.emiAmountPaise, state.prefs.hideBalances, Modifier.weight(1f))
                            CardStatPill("Interest Left", interestLeft, state.prefs.hideBalances, Modifier.weight(1f))
                        }

                        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
                            LoanDetails(loan, outstanding, interestLeft, nextEmi, nextIn, provenance, state.prefs.hideBalances)
                        }

                        if (loan.id.startsWith("ccemi-")) Text(
                            "Billed on the ${loan.lender} statement; updates from each new statement.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ) else androidx.compose.material3.OutlinedButton(
                            onClick = { onInspectLoan(loan) },
                            shapes = appButtonShapes(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Schedule & prepay simulator")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllocationRow(label: String, paise: Long, fraction: Float, color: Color, masked: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            AmountText(paise = paise, masked = masked, style = ExpressiveTextStyles.dataSmall, compact = true)
        }
        ExpressiveWavyProgressBar(progress = fraction, activeColor = color)
    }
}

@Composable
private fun GoalsTab(
    state: PlanningUiState,
    onAddGoal: () -> Unit,
    onSimulate: (SavingsGoalEntity) -> Unit,
    onContribute: (SavingsGoalEntity) -> Unit,
    onWithdraw: (SavingsGoalEntity) -> Unit,
    onDeleteGoal: (SavingsGoalEntity) -> Unit
) {
    val finColors = LocalFinancialColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.goals.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Savings,
                    title = "No savings goals",
                    subtitle = "Build an emergency fund, vacation corpus, or down payment with milestone tracking.",
                    primaryActionLabel = "Create Goal",
                    onPrimaryAction = onAddGoal
                )
            }
        } else {
            itemsIndexed(state.goals, key = { _, g -> g.id }) { _, goal ->
                val pct = (goal.savedAmountPaise.toFloat() / goal.targetAmountPaise.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ExpressiveShapeSeat(
                                    seed = goal.id,
                                    containerColor = if (goal.isCompleted) finColors.incomeContainer else MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = if (goal.isCompleted) finColors.onIncomeContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                    size = 42.dp
                                ) {
                                    Icon(Icons.Filled.Savings, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                                Column {
                                    Text(goal.name, style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        "Target by ${DateUtils.formatShortDate(goal.deadlineMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (goal.isCompleted) ProvenanceBadge("Completed")
                                MoreActionsButton(
                                    "More actions for ${goal.name}",
                                    listOfNotNull(
                                        if (goal.savedAmountPaise > 0L) RowAction("Withdraw", Icons.Filled.History) { onWithdraw(goal) } else null,
                                        RowAction("Delete goal", androidx.compose.material.icons.Icons.Filled.Delete, destructive = true) { onDeleteGoal(goal) }
                                    )
                                )
                            }
                        }
                        ExpressiveWavyProgressBar(
                            progress = pct,
                            activeColor = if (goal.isCompleted) finColors.income else MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                AmountText(paise = goal.savedAmountPaise, masked = state.prefs.hideBalances, style = ExpressiveTextStyles.dataSmall)
                                Text("of", style = ExpressiveTextStyles.dataSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AmountText(paise = goal.targetAmountPaise, masked = state.prefs.hideBalances, style = ExpressiveTextStyles.dataSmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { onSimulate(goal) }, shapes = appButtonShapes()) {
                                    Text("Odds · Loan")
                                }
                                FilledTonalButton(onClick = { onContribute(goal) }, shapes = appButtonShapes()) {
                                    Text("Contribute")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringTab(
    state: PlanningUiState,
    onAddRecurring: () -> Unit,
    onConfirm: (RecurringPaymentEntity) -> Unit,
    onMarkPaid: (com.example.domain.engine.BillItem) -> Unit,
    onExecuteNow: (RecurringPaymentEntity) -> Unit,
    onTogglePause: (RecurringPaymentEntity) -> Unit,
    onSkipCycle: (RecurringPaymentEntity) -> Unit,
    onShowHistory: (RecurringPaymentEntity) -> Unit,
    onDelete: (RecurringPaymentEntity) -> Unit,
    onAcceptCandidate: (com.example.domain.engine.DetectedRecurringCandidate) -> Unit,
    onDismissCandidate: (String) -> Unit,
    onDismissPriceAlert: (String) -> Unit
) {
    val months = remember(state.recurringPayments, state.cardSummaries, state.loans) {
        com.example.domain.engine.BillPlanner.group(state.recurringPayments, state.cardSummaries, state.loans)
    }
    val pausedBills = remember(state.recurringPayments) {
        state.recurringPayments.filter { !it.isDeleted && !it.isActive }.sortedBy { it.title }
    }
    val now = System.currentTimeMillis()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.subscriptionPriceAlerts.isNotEmpty() || state.detectedRecurring.isNotEmpty()) {
            item(key = "sub-detect") {
                SubscriptionDetectionAndPriceAlertsSection(
                    candidates = state.detectedRecurring,
                    priceAlerts = state.subscriptionPriceAlerts,
                    masked = state.prefs.hideBalances,
                    onAcceptCandidate = onAcceptCandidate,
                    onDismissCandidate = onDismissCandidate,
                    onDismissPriceAlert = onDismissPriceAlert
                )
            }
        }
        if (months.thisMonth.isEmpty() && months.nextMonth.isEmpty() && pausedBills.isEmpty() &&
            state.detectedRecurring.isEmpty() && state.subscriptionPriceAlerts.isEmpty()
        ) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Autorenew,
                    title = "No bills due",
                    subtitle = "Card bills, EMIs and recurring bills due this month and next show up here.",
                    primaryActionLabel = "Add Recurring Bill",
                    onPrimaryAction = onAddRecurring
                )
            }
        }
        listOf(
            Triple("This month", months.thisMonth, months.thisMonthTotalPaise),
            Triple("Next month", months.nextMonth, months.nextMonthTotalPaise)
        ).forEach { (label, bills, total) ->
            if (bills.isEmpty()) return@forEach
            item(key = "hdr-$label") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(label, style = MaterialTheme.typography.titleLargeEmphasized)
                        Text(
                            "${bills.size} bill${if (bills.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AmountText(paise = total, masked = state.prefs.hideBalances, style = MaterialTheme.typography.titleLargeEmphasized)
                }
            }
            item(key = "list-$label") {
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    bills.forEachIndexed { i, bill ->
                        val overdue = bill.dueMillis < now
                        val isUpcomingCopy = bill.key.endsWith("-n") || bill.key.contains("-w")
                        val rec = bill.recurring
                        com.example.ui.components.ExpressiveSegmentedItem(
                            index = i,
                            count = bills.size,
                            overline = bill.kind.label + if (bill.estimated) " · estimate" else "",
                            headline = bill.title,
                            supporting = (if (overdue) "Overdue · was due " else "Due ") + DateUtils.formatDayMonth(bill.dueMillis) +
                                if (rec?.isConfirmed == false) " · tap to confirm" else "",
                            containerColor = if (overdue) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            onClick = rec?.let { r ->
                                { if (!r.isConfirmed) onConfirm(r) else onShowHistory(r) }
                            },
                            onLongClick = rec?.let { r -> { onDelete(r) } },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    AmountText(paise = bill.amountPaise, masked = state.prefs.hideBalances, style = MaterialTheme.typography.titleSmallEmphasized)
                                    // Only the next real occurrence can be paid; projections can't.
                                    if (!isUpcomingCopy && !bill.estimated) {
                                        FilledTonalButton(onClick = { onMarkPaid(bill) }, shapes = appButtonShapes()) { Text("Link") }
                                    }
                                    if (rec != null && !isUpcomingCopy) {
                                        MoreActionsButton(
                                            "Actions for ${rec.title}",
                                            listOf(
                                                RowAction("Record payment now", Icons.Filled.Add) { onExecuteNow(rec) },
                                                RowAction("History", Icons.Filled.History) { onShowHistory(rec) },
                                                RowAction("Skip this cycle", Icons.Filled.Autorenew) { onSkipCycle(rec) },
                                                RowAction("Pause bill", Icons.Filled.PauseCircleOutline) { onTogglePause(rec) },
                                                RowAction("Remove", Icons.Filled.Delete, destructive = true) { onDelete(rec) }
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
        if (pausedBills.isNotEmpty()) {
            item(key = "hdr-paused") {
                Text(
                    "Paused (${pausedBills.size})",
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            item(key = "list-paused") {
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    pausedBills.forEachIndexed { i, rec ->
                        com.example.ui.components.ExpressiveSegmentedItem(
                            index = i,
                            count = pausedBills.size,
                            overline = "Paused · history kept",
                            headline = rec.title,
                            supporting = "Was ${com.example.core.util.MoneyFormatter.formatCompactPaise(rec.amountPaise)} · tap Resume to track again",
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            onClick = { onShowHistory(rec) },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilledTonalButton(onClick = { onTogglePause(rec) }, shapes = appButtonShapes()) {
                                        Text("Resume")
                                    }
                                    MoreActionsButton(
                                        "Actions for ${rec.title}",
                                        listOf(
                                            RowAction("History", Icons.Filled.History) { onShowHistory(rec) },
                                            RowAction("Remove", Icons.Filled.Delete, destructive = true) { onDelete(rec) }
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarTab(state: PlanningUiState) {
    val finColors = LocalFinancialColors.current
    val daysInMonth = DateUtils.daysInMonth(state.selectedMonthKey)
    val startOffset = DateUtils.firstDayOfWeekOffset(state.selectedMonthKey)
    val eventsByDay = remember(state.calendarEvents) { state.calendarEvents.groupBy { it.dayOfMonth } }
    val txByDay = remember(state.monthTransactions) {
        state.monthTransactions
            .filter { !it.isDeleted && it.status == com.example.data.local.entity.TransactionStatus.CONFIRMED.name }
            .groupBy { DateUtils.dayOfMonth(it.timestampMillis) }
    }
    val spendByDay = remember(txByDay) {
        txByDay.mapValues { (_, list) ->
            list.filter { it.type == com.example.data.local.entity.TransactionType.EXPENSE.name }
                .sumOf { it.amountPaise }
        }
    }
    val maxDaySpend = remember(spendByDay) { (spendByDay.values.maxOrNull() ?: 0L).coerceAtLeast(1L) }
    var selectedDay by remember(state.selectedMonthKey) {
        mutableIntStateOf(DateUtils.dayOfMonth(System.currentTimeMillis()).coerceIn(1, daysInMonth))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Spending Heatmap & Bills", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Peak day ${if (state.prefs.hideBalances) "••••" else com.example.core.util.MoneyFormatter.formatCompactPaise(spendByDay.values.maxOrNull() ?: 0L)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { dow ->
                            Text(
                                text = dow,
                                style = ExpressiveTextStyles.eyebrow,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val totalCells = startOffset + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - startOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val dayEvents = eventsByDay[dayNum].orEmpty()
                                    val daySpend = spendByDay[dayNum] ?: 0L
                                    val heatAlpha = if (daySpend > 0L) {
                                        (0.14f + 0.42f * (daySpend.toFloat() / maxDaySpend.toFloat())).coerceIn(0.14f, 0.56f)
                                    } else 0f
                                    val isSelected = selectedDay == dayNum
                                    val dotColor = when {
                                        dayEvents.any { it.kind == "Salary" } -> finColors.income
                                        dayEvents.any { it.kind == "Card" || it.kind == "EMI" } -> finColors.warning
                                        dayEvents.isNotEmpty() -> MaterialTheme.colorScheme.primary
                                        else -> Color.Transparent
                                    }
                                    val bg = when {
                                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                                        heatAlpha > 0f -> finColors.expense.copy(alpha = heatAlpha)
                                        dayEvents.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> Color.Transparent
                                    }
                                    Surface(
                                        onClick = { selectedDay = dayNum },
                                        shape = CircleShape,
                                        color = bg,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "$dayNum",
                                                style = ExpressiveTextStyles.dataSmall,
                                                fontWeight = if (isSelected || daySpend > 0L || dayEvents.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (dotColor != Color.Transparent) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .background(dotColor, CircleShape)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(40.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        val selSpend = spendByDay[selectedDay] ?: 0L
        val selTxs = txByDay[selectedDay].orEmpty()
        val selEvents = eventsByDay[selectedDay].orEmpty()
        item(key = "day-detail") {
            Card(
                shape = ExpressiveShapes.CardMedium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Day $selectedDay · ${selTxs.size} tx, ${selEvents.size} due", style = MaterialTheme.typography.titleSmallEmphasized)
                        AmountText(paise = selSpend, masked = state.prefs.hideBalances, style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    selEvents.forEach { ev ->
                        Text(
                            "• Due: ${ev.title} (${if (state.prefs.hideBalances) "••••" else com.example.core.util.MoneyFormatter.formatCompactPaise(ev.amountPaise)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    selTxs.take(4).forEach { tx ->
                        val sign = if (tx.type == com.example.data.local.entity.TransactionType.EXPENSE.name) "-" else "+"
                        Text(
                            "• ${tx.merchant.ifBlank { tx.type }}: $sign${if (state.prefs.hideBalances) "••••" else com.example.core.util.MoneyFormatter.formatCompactPaise(tx.amountPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Scheduled events (${state.calendarEvents.size})")
        }

        if (state.calendarEvents.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CalendarMonth,
                    title = "No scheduled obligations",
                    subtitle = "Card due dates, loan EMIs, salary credits, and recurring bills populate automatically."
                )
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    state.calendarEvents.forEachIndexed { idx, ev ->
                        ExpressiveSegmentedItem(
                            index = idx,
                            count = state.calendarEvents.size,
                            headline = ev.title,
                            supporting = "Day ${ev.dayOfMonth} · ${ev.kind}",
                            trailing = {
                                AmountText(
                                    paise = ev.amountPaise,
                                    masked = state.prefs.hideBalances,
                                    showPlusForPositive = ev.kind == "Salary",
                                    style = MaterialTheme.typography.titleSmallEmphasized
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
