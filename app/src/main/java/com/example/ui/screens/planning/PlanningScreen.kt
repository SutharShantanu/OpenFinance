@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.planning

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.CreditCardSummary
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SlidingTabContent
import com.example.ui.components.MoreActionsButton
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTopBar
import com.example.ui.components.RowAction
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.rememberHaptics

internal enum class PlanningSection(val title: String, val addLabel: String) {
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
    epfBalancePaise: Long = 0L,
    onOpenIous: () -> Unit = {},
    onOpenSalary: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = rememberHaptics()
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val finColors = LocalFinancialColors.current

    val personDebts by viewModel.personDebts.collectAsStateWithLifecycle()

    // null = the Planning landing page.
    var activeSection by rememberSaveable { mutableStateOf<PlanningSection?>(null) }
    // A budget, card or loan opened inside its section; [showSchedule] is one level deeper for loans.
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSchedule by rememberSaveable { mutableStateOf(false) }
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val openBudget = state.budgets.firstOrNull { activeSection == PlanningSection.BUDGETS && it.budget.id == detailId }
    val openCard = state.cardSummaries.firstOrNull { activeSection == PlanningSection.CARDS && it.card.id == detailId }
    val openLoan = state.loans.firstOrNull { activeSection == PlanningSection.LOANS && it.id == detailId }
    fun open(section: PlanningSection?, id: String? = null) {
        haptic(ExpressiveHaptic.Tap)
        activeSection = section
        detailId = id
        showSchedule = false
    }
    val goBack: () -> Unit = {
        when {
            openLoan != null && showSchedule -> showSchedule = false
            openBudget != null || openCard != null || openLoan != null -> detailId = null
            else -> open(null)
        }
    }
    androidx.activity.compose.BackHandler(enabled = activeSection != null, onBack = goBack)
    var editingBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    var editingCard by remember { mutableStateOf<CreditCardEntity?>(null) }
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

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("planning_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        topBar = {
            val section = activeSection
            if (section == null) StitchTopBar()
            else StitchSubHeader(
                title = when {
                    openBudget != null -> openBudget.budget.name
                    openCard != null -> openCard.displayName
                    openLoan != null -> if (showSchedule) "Repayment schedule" else openLoan.name
                    else -> section.title
                },
                onBack = goBack
            ) {
                if (openBudget != null || openCard != null || openLoan != null) {
                    if (!showSchedule) StitchTextAction(
                        text = if (openLoan?.isCardEmi == true) "Rename" else "Edit",
                        testTag = "planning_edit",
                        onClick = {
                            haptic(ExpressiveHaptic.Tap)
                            when {
                                openBudget != null -> editingBudget = openBudget.budget
                                openCard != null -> editingCard = openCard.card
                                openLoan != null -> if (openLoan.isCardEmi) renamingLoan = openLoan else editingLoan = openLoan
                            }
                        }
                    )
                } else if (section != PlanningSection.CALENDAR) {
                    StitchTextAction(
                        text = section.addLabel,
                        testTag = "planning_add",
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
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = if (activeSection == null) 0.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeSection == PlanningSection.CALENDAR) MonthSelectorBar(
                monthKey = state.selectedMonthKey,
                hideBalances = state.prefs.hideBalances,
                onPrevMonth = { viewModel.shiftMonth(-1) },
                onNextMonth = { viewModel.shiftMonth(1) },
                onToggleHideBalances = { viewModel.toggleHideBalances() }
            )

            SlidingTabContent(
                targetState = activeSection,
                order = listOf<PlanningSection?>(null) + PlanningSection.entries,
                modifier = Modifier.weight(1f)
            ) { shown ->
                when (shown) {
                    null -> PlanningHub(
                        state = state,
                        personDebts = personDebts,
                        epfBalancePaise = epfBalancePaise,
                        onShiftMonth = viewModel::shiftMonth,
                        onOpen = ::open,
                        onOpenIous = onOpenIous,
                        onOpenSalary = onOpenSalary
                    )

                    PlanningSection.BUDGETS -> if (openBudget != null) BudgetDetailPage(
                        bp = openBudget,
                        state = state,
                        transactions = transactions,
                        onDuplicate = {
                            haptic(ExpressiveHaptic.Confirm)
                            viewModel.duplicateBudget(openBudget.budget)
                            scope.launch { snackbar.showSnackbar("Copied to next month.") }
                        },
                        onDelete = { pendingDeleteBudget = openBudget.budget }
                    ) else BudgetsPage(
                        state = state,
                        onShiftMonth = viewModel::shiftMonth,
                        onOpen = { open(PlanningSection.BUDGETS, it) },
                        onCreate = { showCreateBudget = true }
                    )

                    PlanningSection.CARDS -> if (openCard != null) CardDetailPage(
                        cs = openCard,
                        state = state,
                        transactions = transactions,
                        onPay = { smartPayCard = openCard },
                        onOpenLoan = { open(PlanningSection.LOANS, it) },
                        onArchive = { pendingDeleteCard = openCard.card }
                    ) else CardsPage(
                        state = state,
                        onOpen = { open(PlanningSection.CARDS, it) },
                        onAdd = { showCreateCard = true },
                        onOpenCreditScore = { showCreditScoreSheet = true }
                    )

                    PlanningSection.LOANS -> when {
                        openLoan == null -> LoansPage(
                            state = state,
                            onOpen = { open(PlanningSection.LOANS, it) },
                            onAdd = { showCreateLoan = true },
                            onConvertEmi = { convertingEmi = it }
                        )
                        showSchedule -> LoanSchedulePage(openLoan, state.prefs.hideBalances)
                        else -> LoanDetailPage(
                            loan = openLoan,
                            state = state,
                            onOpenSchedule = { showSchedule = true },
                            onSimulate = { inspectingLoan = openLoan },
                            onHistory = { historyLoan = openLoan },
                            onRemove = { pendingDeleteLoan = openLoan }
                        )
                    }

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
    editingBudget?.let { budget ->
        CreateBudgetSheet(
            monthKey = budget.monthKey,
            categories = state.categories,
            existing = budget,
            onSave = { viewModel.saveBudget(it); editingBudget = null },
            onDismiss = { editingBudget = null }
        )
    }
    editingCard?.let { card ->
        CreateCreditCardSheet(
            existing = card,
            onSave = { viewModel.saveCreditCard(it); editingCard = null },
            onDismiss = { editingCard = null }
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
