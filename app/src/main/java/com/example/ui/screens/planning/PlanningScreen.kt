@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.planning

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.CreditCardSummary
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.SlidingTabContent
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTopBar
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.LocalFinancialColors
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
    /** A section to open, optionally with an item and "schedule": "CARDS", "CARDS:id", "LOANS:id:schedule". */
    openTarget: String? = null,
    onConsumedTarget: () -> Unit = {},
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
    // The item opened inside its section. [sub] is one level deeper: "schedule", "emi:42", "activity", "payments",
    // "billing", "history", "alerts" or "event:id".
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    // Keeps the scroll position and chosen tab of a page while a deeper one is open.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val openBudget = state.budgets.firstOrNull { activeSection == PlanningSection.BUDGETS && it.budget.id == detailId }
    val openCard = state.cardSummaries.firstOrNull { activeSection == PlanningSection.CARDS && it.card.id == detailId }
    val openLoan = state.loans.firstOrNull { activeSection == PlanningSection.LOANS && it.id == detailId }
    val openGoal = state.goals.firstOrNull { activeSection == PlanningSection.GOALS && it.id == detailId }
    val openBill = state.recurringPayments.firstOrNull { activeSection == PlanningSection.RECURRING && it.id == detailId }
    val inDetail = openBudget != null || openCard != null || openLoan != null || openGoal != null || openBill != null
    fun open(section: PlanningSection?, id: String? = null) {
        haptic(ExpressiveHaptic.Tap)
        activeSection = section
        detailId = id
        sub = null
    }
    androidx.compose.runtime.LaunchedEffect(openTarget) {
        val parts = openTarget?.split(':') ?: return@LaunchedEffect
        open(PlanningSection.entries.firstOrNull { it.name == parts[0] }, parts.getOrNull(1))
        sub = parts.getOrNull(2)
        onConsumedTarget()
    }
    val event = state.calendarEvents.firstOrNull { activeSection == PlanningSection.CALENDAR && "event:${it.id}" == sub }
    val subTitle = when (sub?.substringBefore(':')) {
        null -> null
        "schedule" -> "Repayment schedule"
        "emi" -> "EMI details"
        "activity", "payments" -> openCard?.let { "${it.card.bankName} ••${it.card.lastFourDigits} activity" }
        "billing" -> "Statements & billing"
        "history" -> "Budget history"
        "alerts" -> "Budget alerts"
        else -> "Event details"
    }
    val goBack: () -> Unit = {
        when {
            sub?.startsWith("emi:") == true -> sub = "schedule"
            sub == "payments" -> sub = "billing"
            sub != null -> sub = null
            inDetail -> detailId = null
            else -> open(null)
        }
    }
    androidx.activity.compose.BackHandler(enabled = activeSection != null, onBack = goBack)
    var editingBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var editingBill by remember { mutableStateOf<RecurringPaymentEntity?>(null) }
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

    var recordingCardPayment by remember { mutableStateOf(false) }
    var cardPaymentError by remember { mutableStateOf<String?>(null) }
    var payInstallment by remember { mutableStateOf<Int?>(null) }

    var pendingDeleteBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    var pendingDeleteCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var smartPayCard by remember { mutableStateOf<com.example.domain.engine.CreditCardSummary?>(null) }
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
                    subTitle != null -> subTitle
                    openBudget != null -> openBudget.budget.name
                    openCard != null -> openCard.displayName
                    openLoan != null -> openLoan.name
                    openGoal != null -> openGoal.name
                    openBill != null -> openBill.title
                    else -> section.title
                },
                onBack = goBack
            ) {
                if (sub != null) Unit
                else if (inDetail) {
                    StitchTextAction(
                        text = if (openLoan?.isCardEmi == true) "Rename" else "Edit",
                        testTag = "planning_edit",
                        onClick = {
                            haptic(ExpressiveHaptic.Tap)
                            when {
                                openBudget != null -> editingBudget = openBudget.budget
                                openCard != null -> editingCard = openCard.card
                                openGoal != null -> editingGoal = openGoal
                                openBill != null -> editingBill = openBill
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
            SlidingTabContent(
                targetState = activeSection,
                order = listOf<PlanningSection?>(null) + PlanningSection.entries,
                modifier = Modifier.weight(1f)
            ) { shown -> pages.SaveableStateProvider("$shown|$detailId|$sub") {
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

                    PlanningSection.BUDGETS -> if (sub == "history") BudgetHistoryPage(state.budgetHistory, state.prefs.hideBalances)
                    else if (sub == "alerts") BudgetAlertsPage(
                        state = state,
                        onOpen = { open(PlanningSection.BUDGETS, it) },
                        onEdit = { id -> editingBudget = state.budgets.firstOrNull { it.budget.id == id }?.budget },
                        onPhoneAlerts = viewModel::setBudgetAlerts
                    ) else if (openBudget != null) BudgetDetailPage(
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
                        onCreate = { showCreateBudget = true },
                        onHistory = { sub = "history" },
                        onAlerts = { sub = "alerts" }
                    )

                    PlanningSection.CARDS -> if (openCard != null && (sub == "activity" || sub == "payments")) CardActivityPage(
                        cs = openCard,
                        state = state,
                        transactions = transactions,
                        startOnPayments = sub == "payments",
                        onRecordPayment = { cardPaymentError = null; recordingCardPayment = true },
                        onOpenLoan = { open(PlanningSection.LOANS, it) }
                    ) else if (openCard != null && sub == "billing") CardBillingPage(openCard, transactions, state.prefs.hideBalances) { sub = "payments" }
                    else if (openCard != null) CardDetailPage(
                        cs = openCard,
                        state = state,
                        transactions = transactions,
                        onPay = { smartPayCard = openCard },
                        onActivity = { sub = "activity" },
                        onBilling = { sub = "billing" },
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
                        sub == "schedule" -> LoanSchedulePage(openLoan, state.prefs.hideBalances) { sub = "emi:$it" }
                        sub?.startsWith("emi:") == true -> {
                            val rows = remember(openLoan) {
                                val schedule = com.example.domain.engine.LoanEmiCalculator.generateSchedule(openLoan)
                                schedule.zip(emiStates(schedule, System.currentTimeMillis()))
                            }
                            val number = sub?.substringAfter(':')?.toIntOrNull()
                            rows.firstOrNull { it.first.installmentNumber == number }?.let { (row, status) ->
                                EmiDetailsPage(openLoan, row, status, state) {
                                    payTarget = com.example.domain.engine.BillItem(
                                        "l-${openLoan.id}", openLoan.name, com.example.domain.engine.BillKind.EMI,
                                        row.emiPaise, row.dueDateMillis, loan = openLoan
                                    )
                                    payInstallment = row.installmentNumber
                                }
                            }
                        }
                        else -> LoanDetailPage(
                            loan = openLoan,
                            state = state,
                            onOpenSchedule = { sub = "schedule" },
                            onOpenEmi = { sub = "emi:$it" },
                            onSimulate = { inspectingLoan = openLoan },
                            onHistory = { historyLoan = openLoan },
                            onRemove = { pendingDeleteLoan = openLoan }
                        )
                    }

                    PlanningSection.GOALS -> if (openGoal != null) GoalDetailPage(
                        goal = openGoal,
                        state = state,
                        onContribute = { contributingGoal = openGoal },
                        onWithdraw = { withdrawingGoal = openGoal },
                        onSimulate = { simulatingGoal = openGoal },
                        onDelete = { pendingDeleteGoal = openGoal }
                    ) else GoalsPage(
                        state = state,
                        onOpen = { open(PlanningSection.GOALS, it) },
                        onCreate = { showCreateGoal = true }
                    )

                    PlanningSection.RECURRING -> if (openBill != null) BillDetailPage(
                        bill = openBill,
                        state = state,
                        transactions = transactions,
                        onConfirm = { haptic(ExpressiveHaptic.Confirm); viewModel.confirmRecurring(openBill) },
                        onLink = {
                            payTarget = com.example.domain.engine.BillItem(
                                "r-${openBill.id}", openBill.title, com.example.domain.engine.BillKind.BILL,
                                openBill.amountPaise, openBill.nextDueDateMillis, recurring = openBill
                            )
                        },
                        onRecordNow = {
                            scope.launch {
                                val tx = runCatching { viewModel.executeRecurringPayment(openBill) }.getOrNull()
                                if (tx != null) haptic(ExpressiveHaptic.Confirm)
                                snackbar.showSnackbar(if (tx != null) "Payment added to your ledger." else "Not recorded. This payment may already be in your ledger.")
                            }
                        },
                        onSkip = {
                            viewModel.skipRecurringCycle(openBill)
                            scope.launch { snackbar.showSnackbar("Skipped. Moved to the next due date.") }
                        },
                        onTogglePause = { haptic(ExpressiveHaptic.Tap); viewModel.toggleRecurringActive(openBill) },
                        onRemove = { pendingDeleteRecurring = openBill }
                    ) else BillsPage(
                        state = state,
                        onOpen = ::open,
                        onAdd = { showCreateRecurring = true },
                        onAcceptCandidate = viewModel::acceptDetectedRecurring,
                        onDismissCandidate = viewModel::dismissDetectedRecurring,
                        onDismissPriceAlert = viewModel::dismissPriceAlert
                    )

                    PlanningSection.CALENDAR -> if (event != null) EventDetailsPage(
                        event = event,
                        state = state,
                        onOpenSource = {
                            when (event.kind) {
                                "Card" -> open(PlanningSection.CARDS, event.sourceId)
                                "EMI" -> open(PlanningSection.LOANS, event.sourceId)
                                "Salary" -> onOpenSalary()
                                else -> open(PlanningSection.RECURRING, event.sourceId)
                            }
                        }
                    ) else CalendarPage(
                        state = state,
                        onShiftMonth = viewModel::shiftMonth,
                        onOpenEvent = { sub = "event:${it.id}" }
                    )
                }
            } }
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
            installment = payInstallment,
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
    if (recordingCardPayment && openCard != null) PayCardBillSheet(
        card = openCard.card,
        outstandingPaise = openCard.statementDuePaise.takeIf { it > 0L } ?: openCard.currentOutstandingPaise,
        accounts = state.accounts,
        error = cardPaymentError,
        onPay = { accountId, paise ->
            scope.launch {
                viewModel.recordCardPayment(openCard.card.id, accountId, paise)
                    .onSuccess {
                        haptic(ExpressiveHaptic.Confirm)
                        recordingCardPayment = false
                        snackbar.showSnackbar("Payment recorded as a transfer.")
                    }
                    .onFailure { cardPaymentError = it.message ?: "Could not record this payment." }
            }
        },
        onDismiss = { recordingCardPayment = false }
    )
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
    editingGoal?.let { goal ->
        CreateGoalSheet(existing = goal, onSave = { viewModel.saveGoal(it); editingGoal = null }, onDismiss = { editingGoal = null })
    }
    editingBill?.let { bill ->
        CreateRecurringSheet(
            accounts = state.accounts,
            existing = bill,
            onSave = { viewModel.saveRecurring(it); editingBill = null },
            onDismiss = { editingBill = null }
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
            onContribute = { amountPaise, accountId, notes, date ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.addGoalContribution(goal, amountPaise, accountId, notes, date)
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
            message = "Stop tracking '${r.title}'? Payments already in your ledger stay.",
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
        GoalWithdrawalSheet(
            goal = goal,
            masked = state.prefs.hideBalances,
            onWithdraw = { viewModel.withdrawGoalContribution(goal, it, null, "Withdrawal"); withdrawingGoal = null },
            onDismiss = { withdrawingGoal = null }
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
