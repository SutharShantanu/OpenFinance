package com.example.ui.screens.planning

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.SalaryCalculator
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveProgressBar
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.LocalFinancialColors
import kotlin.math.max

private val PLANNING_SECTIONS = listOf(
    "Budgets", "Cards", "Loans", "Salary", "Goals", "Recurring", "Calendar"
)

private sealed interface PlanningDeleteTarget {
    data class Budget(val item: BudgetEntity) : PlanningDeleteTarget
    data class Card(val item: CreditCardEntity) : PlanningDeleteTarget
    data class Loan(val item: LoanEntity) : PlanningDeleteTarget
    data class Salary(val item: SalaryRecordEntity) : PlanningDeleteTarget
    data class Goal(val item: SavingsGoalEntity) : PlanningDeleteTarget
    data class Recurring(val item: RecurringPaymentEntity) : PlanningDeleteTarget
}

@Composable
fun PlanningScreen(
    viewModel: PlanningViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var sectionIndex by remember { mutableIntStateOf(0) }

    var showCreateBudget by remember { mutableStateOf(false) }
    var showCreateCard by remember { mutableStateOf(false) }
    var payCardTarget by remember { mutableStateOf<Pair<CreditCardEntity, Long>?>(null) }
    var showCreateLoan by remember { mutableStateOf(false) }
    var scheduleLoanTarget by remember { mutableStateOf<LoanEntity?>(null) }
    var showCreateSalary by remember { mutableStateOf(false) }
    var showCreateGoal by remember { mutableStateOf(false) }
    var contributeGoalTarget by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var showCreateRecurring by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<PlanningDeleteTarget?>(null) }

    Scaffold(
        modifier = modifier.testTag("planning_screen"),
        floatingActionButton = {
            if (sectionIndex in 0..5) {
                FloatingActionButton(
                    onClick = {
                        when (sectionIndex) {
                            0 -> showCreateBudget = true
                            1 -> showCreateCard = true
                            2 -> showCreateLoan = true
                            3 -> showCreateSalary = true
                            4 -> showCreateGoal = true
                            5 -> showCreateRecurring = true
                        }
                    },
                    shape = ExpressiveShapes.CardMedium,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_planning_add")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add ${PLANNING_SECTIONS[sectionIndex]}")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                MonthSelectorBar(
                    monthKey = state.selectedMonthKey,
                    hideBalances = state.prefs.hideBalances,
                    onPrevMonth = { viewModel.shiftMonth(-1) },
                    onNextMonth = { viewModel.shiftMonth(1) },
                    onToggleHideBalances = viewModel::toggleHideBalances
                )
            }

            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                ExpressiveConnectedButtonGroup(
                    options = PLANNING_SECTIONS.mapIndexed { idx, label ->
                        ConnectedGroupOption(idx, label)
                    },
                    selected = sectionIndex,
                    onSelect = { sectionIndex = it },
                    scrollable = true
                )
            }

            AnimatedContent(
                targetState = sectionIndex,
                transitionSpec = {
                    fadeIn(ExpressiveMotion.effectsDefault()) togetherWith
                        fadeOut(ExpressiveMotion.effectsFast())
                },
                label = "planning_section_transition"
            ) { idx ->
                when (idx) {
                    0 -> BudgetsTab(
                        state = state,
                        onAdd = { showCreateBudget = true },
                        onDelete = { deleteTarget = PlanningDeleteTarget.Budget(it) }
                    )
                    1 -> CardsTab(
                        state = state,
                        onAdd = { showCreateCard = true },
                        onPay = { c, out -> payCardTarget = c to out },
                        onDelete = { deleteTarget = PlanningDeleteTarget.Card(it) }
                    )
                    2 -> LoansTab(
                        state = state,
                        onAdd = { showCreateLoan = true },
                        onOpenSchedule = { scheduleLoanTarget = it },
                        onMarkPaid = viewModel::markNextEmiPaid,
                        onDelete = { deleteTarget = PlanningDeleteTarget.Loan(it) }
                    )
                    3 -> SalaryTab(
                        state = state,
                        onAdd = { showCreateSalary = true },
                        onDelete = { deleteTarget = PlanningDeleteTarget.Salary(it) }
                    )
                    4 -> GoalsTab(
                        state = state,
                        onAdd = { showCreateGoal = true },
                        onContribute = { contributeGoalTarget = it },
                        onDelete = { deleteTarget = PlanningDeleteTarget.Goal(it) }
                    )
                    5 -> RecurringTab(
                        state = state,
                        onAdd = { showCreateRecurring = true },
                        onConfirm = viewModel::confirmRecurring,
                        onMarkPaid = viewModel::markRecurringPaid,
                        onDelete = { deleteTarget = PlanningDeleteTarget.Recurring(it) }
                    )
                    6 -> CalendarTab(state)
                }
            }
        }
    }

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
    payCardTarget?.let { (card, outstanding) ->
        PayCardBillSheet(
            card = card,
            outstandingPaise = outstanding,
            accounts = state.accounts,
            onPay = { acctId, paise ->
                viewModel.payCreditCardBill(card.id, acctId, paise)
                payCardTarget = null
            },
            onDismiss = { payCardTarget = null }
        )
    }
    if (showCreateLoan) {
        CreateLoanSheet(
            accounts = state.accounts,
            onSave = { viewModel.saveLoan(it); showCreateLoan = false },
            onDismiss = { showCreateLoan = false }
        )
    }
    scheduleLoanTarget?.let { loan ->
        LoanScheduleAndPrepaySheet(
            loan = loan,
            masked = state.prefs.hideBalances,
            onDismiss = { scheduleLoanTarget = null }
        )
    }
    if (showCreateSalary) {
        CreateSalarySheet(
            previousCtcPaise = state.salaryRecords.firstOrNull()?.annualCtcPaise,
            onSave = { viewModel.saveSalary(it); showCreateSalary = false },
            onDismiss = { showCreateSalary = false }
        )
    }
    if (showCreateGoal) {
        CreateGoalSheet(
            onSave = { viewModel.saveGoal(it); showCreateGoal = false },
            onDismiss = { showCreateGoal = false }
        )
    }
    contributeGoalTarget?.let { goal ->
        GoalContributionSheet(
            goal = goal,
            accounts = state.accounts,
            onContribute = { amt, acctId, notes ->
                viewModel.addGoalContribution(goal, amt, acctId, notes)
                contributeGoalTarget = null
            },
            onDismiss = { contributeGoalTarget = null }
        )
    }
    if (showCreateRecurring) {
        CreateRecurringSheet(
            accounts = state.accounts,
            onSave = { viewModel.saveRecurring(it); showCreateRecurring = false },
            onDismiss = { showCreateRecurring = false }
        )
    }

    deleteTarget?.let { target ->
        val (title, message) = when (target) {
            is PlanningDeleteTarget.Budget -> "Delete Budget?" to "Remove budget \"${target.item.name}\"? Underlying transactions remain untouched."
            is PlanningDeleteTarget.Card -> "Delete Credit Card?" to "Soft-delete \"${target.item.bankName} ${target.item.nickname}\"? Historical transactions stay in your history."
            is PlanningDeleteTarget.Loan -> "Delete Loan?" to "Soft-delete \"${target.item.name}\"? Recorded EMI transactions stay in history."
            is PlanningDeleteTarget.Salary -> "Delete Salary Record?" to "Remove salary record for ${target.item.employerName}?"
            is PlanningDeleteTarget.Goal -> "Delete Savings Goal?" to "Remove goal \"${target.item.name}\"?"
            is PlanningDeleteTarget.Recurring -> "Delete Recurring Bill?" to "Remove recurring payment \"${target.item.title}\"?"
        }
        ConfirmDestructiveDialog(
            title = title,
            message = message,
            onConfirm = {
                when (target) {
                    is PlanningDeleteTarget.Budget -> viewModel.deleteBudget(target.item)
                    is PlanningDeleteTarget.Card -> viewModel.deleteCreditCard(target.item)
                    is PlanningDeleteTarget.Loan -> viewModel.deleteLoan(target.item)
                    is PlanningDeleteTarget.Salary -> viewModel.deleteSalary(target.item)
                    is PlanningDeleteTarget.Goal -> viewModel.deleteGoal(target.item)
                    is PlanningDeleteTarget.Recurring -> viewModel.deleteRecurring(target.item)
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun BudgetsTab(
    state: PlanningUiState,
    onAdd: () -> Unit,
    onDelete: (BudgetEntity) -> Unit
) {
    val finColors = LocalFinancialColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Payments,
                    title = "No Budgets for ${DateUtils.formatMonthLabel(state.selectedMonthKey)}",
                    subtitle = "Set monthly or category spending limits with customizable 50% / 75% / 90% / 100% alert thresholds.",
                    primaryActionLabel = "Create Budget",
                    onPrimaryAction = onAdd
                )
            }
        } else {
            items(state.budgets, key = { it.budget.id }) { bp ->
                val remaining = bp.effectiveLimitPaise - bp.spentPaise
                val barColor = when {
                    bp.progressPercent >= 100 -> finColors.expense
                    bp.progressPercent >= 75 -> finColors.warning
                    else -> MaterialTheme.colorScheme.primary
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bp.budget.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${bp.progressPercent}% used • Rollover: ${if (bp.budget.rolloverEnabled) "On" else "Off"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDelete(bp.budget) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete budget ${bp.budget.name}")
                            }
                        }
                        ExpressiveWavyProgressBar(
                            progress = (bp.progressPercent / 100f).coerceIn(0f, 1f),
                            amplitude = if (bp.progressPercent >= 80) 4.dp else 2.5.dp,
                            color = barColor,
                            contentDescription = "${bp.budget.name} ${bp.progressPercent} percent used"
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (state.prefs.hideBalances) "Spent: •••" else "Spent: ${MoneyFormatter.formatPaise(bp.spentPaise)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                if (state.prefs.hideBalances) "Left: •••" else "Left: ${MoneyFormatter.formatPaise(remaining)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (remaining < 0) finColors.expense else finColors.income
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun CardsTab(
    state: PlanningUiState,
    onAdd: () -> Unit,
    onPay: (CreditCardEntity, Long) -> Unit,
    onDelete: (CreditCardEntity) -> Unit
) {
    val finColors = LocalFinancialColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.cardSummaries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CreditCard,
                    title = "No Credit Cards Added",
                    subtitle = "Track statement balances, unbilled card spend, utilization %, and bill due dates without saving full card numbers.",
                    primaryActionLabel = "Add Credit Card",
                    onPrimaryAction = onAdd
                )
            }
        } else {
            items(state.cardSummaries, key = { it.card.id }) { cs ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${cs.card.bankName} ${cs.card.nickname}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "•••• ${cs.card.lastFourDigits} • Due ${DateUtils.formatDayMonth(cs.nextDueDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDelete(cs.card) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete card ${cs.card.nickname}")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Outstanding", style = MaterialTheme.typography.labelSmall)
                                AmountText(paise = cs.currentOutstandingPaise, masked = state.prefs.hideBalances)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Statement", style = MaterialTheme.typography.labelSmall)
                                AmountText(paise = cs.card.statementBalancePaise, masked = state.prefs.hideBalances)
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text("Unbilled", style = MaterialTheme.typography.labelSmall)
                                AmountText(paise = cs.unbilledPaise, masked = state.prefs.hideBalances)
                            }
                        }
                        ExpressiveProgressBar(
                            progress = (cs.utilizationPercent / 100f).coerceIn(0f, 1f),
                            color = if (cs.utilizationPercent > 30) finColors.warning else MaterialTheme.colorScheme.primary,
                            contentDescription = "Credit utilization ${cs.utilizationPercent} percent"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Utilization: ${cs.utilizationPercent}% of ${MoneyFormatter.formatCompactPaise(cs.card.creditLimitPaise, state.prefs.hideBalances)}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onPay(cs.card, cs.currentOutstandingPaise) },
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Pay Bill")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun LoansTab(
    state: PlanningUiState,
    onAdd: () -> Unit,
    onOpenSchedule: (LoanEntity) -> Unit,
    onMarkPaid: (LoanEntity) -> Unit,
    onDelete: (LoanEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.loans.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalance,
                    title = "No Loans or EMIs",
                    subtitle = "Track home, vehicle, education, personal, or consumer EMIs with amortization schedules and early prepayment simulations.",
                    primaryActionLabel = "Add Loan / EMI",
                    onPrimaryAction = onAdd
                )
            }
        } else {
            items(state.loans, key = { it.id }) { loan ->
                val outstanding = LoanEmiCalculator.effectiveOutstandingPaise(loan)
                val interestLeft = LoanEmiCalculator.totalInterestRemainingPaise(loan)
                val remainingCount = max(0, loan.tenureMonths - loan.paidInstallments)
                val provenance = if (loan.verifiedOutstandingPaise != null) "Lender Verified" else "Estimated"
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(loan.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${loan.lender} • ${loan.interestRateBps / 100.0}% (${loan.rateType.lowercase()})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ProvenanceBadge(provenance)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Outstanding", style = MaterialTheme.typography.labelSmall)
                                AmountText(paise = outstanding, masked = state.prefs.hideBalances)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Monthly EMI", style = MaterialTheme.typography.labelSmall)
                                AmountText(paise = loan.emiAmountPaise, masked = state.prefs.hideBalances)
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text("Int. Remaining", style = MaterialTheme.typography.labelSmall)
                                AmountText(paise = interestLeft, masked = state.prefs.hideBalances, compact = true)
                            }
                        }
                        Text(
                            "$remainingCount of ${loan.tenureMonths} EMIs remaining • Ends ${DateUtils.formatShortMonth(DateUtils.monthKeyFromMillis(LoanEmiCalculator.completionDateMillis(loan)))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onOpenSchedule(loan) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Schedule", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { onMarkPaid(loan) },
                                enabled = remainingCount > 0,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Pay EMI", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = { onDelete(loan) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete loan ${loan.name}")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SalaryTab(
    state: PlanningUiState,
    onAdd: () -> Unit,
    onDelete: (SalaryRecordEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.salaryRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Work,
                    title = "No Salary Records",
                    subtitle = "Log CTC, fixed vs variable pay, PF, deductions, and appraisals to view growth history and income projections.",
                    primaryActionLabel = "Add Salary Record",
                    onPrimaryAction = onAdd
                )
            }
        } else {
            val latest = state.salaryRecords.first()
            val alloc = SalaryCalculator.calculateAllocation(latest.actualInHandPaise)
            item {
                val heroText = MaterialTheme.colorScheme.onPrimaryContainer
                val heroMuted = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = ExpressiveShapes.HeroAsymmetric
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${latest.designation} @ ${latest.employerName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = heroText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Annual CTC", style = MaterialTheme.typography.labelSmall, color = heroMuted)
                                AmountText(
                                    paise = latest.annualCtcPaise,
                                    masked = state.prefs.hideBalances,
                                    color = heroText,
                                    compact = true
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Monthly In-Hand", style = MaterialTheme.typography.labelSmall, color = heroMuted)
                                AmountText(
                                    paise = latest.actualInHandPaise,
                                    masked = state.prefs.hideBalances,
                                    color = heroText
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text("Career Growth", style = MaterialTheme.typography.labelSmall, color = heroMuted)
                                Text(
                                    "+${state.salaryGrowthPercent}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = heroText
                                )
                            }
                        }
                        Text(
                            if (state.prefs.hideBalances) "Suggested 50/30/20 allocation masked"
                            else "50/30/20 Guide: Needs ${MoneyFormatter.formatCompactPaise(alloc.needsPaise)} • Wants ${MoneyFormatter.formatCompactPaise(alloc.wantsPaise)} • Savings ${MoneyFormatter.formatCompactPaise(alloc.savingsPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = heroMuted
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "5-Year Income Projection (Estimate)")
                Spacer(Modifier.height(4.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Estimate assuming 10% annual increment; not a representation of guaranteed future compensation.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.salaryProjections.forEach { p ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Year +${p.yearIndex}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (state.prefs.hideBalances) "CTC ••• / In-Hand •••"
                                    else "CTC ${MoneyFormatter.formatCompactPaise(p.projectedAnnualCtcPaise)} • ${MoneyFormatter.formatCompactPaise(p.projectedMonthlyInHandPaise)}/mo",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            items(state.salaryRecords, key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.designation} • ${rec.employerName}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${DateUtils.formatShortDate(rec.effectiveDateMillis)} • Inc +${rec.incrementPercentBps / 100.0}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AmountText(paise = rec.annualCtcPaise, masked = state.prefs.hideBalances, compact = true)
                        IconButton(
                            onClick = { onDelete(rec) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete salary ${rec.employerName}")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun GoalsTab(
    state: PlanningUiState,
    onAdd: () -> Unit,
    onContribute: (SavingsGoalEntity) -> Unit,
    onDelete: (SavingsGoalEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.goals.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Savings,
                    title = "No Savings Goals Yet",
                    subtitle = "Create emergency fund, travel, vehicle, or education goals and track required monthly contributions.",
                    primaryActionLabel = "Create Goal",
                    onPrimaryAction = onAdd
                )
            }
        } else {
            items(state.goals, key = { it.id }) { goal ->
                val pct = if (goal.targetAmountPaise > 0L) {
                    (goal.savedAmountPaise.toFloat() / goal.targetAmountPaise.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val pctInt = (pct * 100).toInt()
                val monthsLeft = max(1, DateUtils.daysUntil(goal.deadlineMillis) / 30)
                val remaining = max(0L, goal.targetAmountPaise - goal.savedAmountPaise)
                val reqMonthly = remaining / monthsLeft
                val recentContribs = remember(state.contributions, goal.id) {
                    state.contributions.filter { it.goalId == goal.id }.take(3)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(goal.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Target by ${DateUtils.formatShortDate(goal.deadlineMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (goal.isCompleted) ProvenanceBadge("Completed")
                            IconButton(
                                onClick = { onDelete(goal) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete goal ${goal.name}")
                            }
                        }
                        ExpressiveProgressBar(
                            progress = pct,
                            contentDescription = "${goal.name} $pctInt percent complete"
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (state.prefs.hideBalances) "Saved: •••"
                                else "${MoneyFormatter.formatCompactPaise(goal.savedAmountPaise)} / ${MoneyFormatter.formatCompactPaise(goal.targetAmountPaise)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                if (goal.isCompleted) "Goal achieved!"
                                else "Need ${MoneyFormatter.formatCompactPaise(reqMonthly, state.prefs.hideBalances)}/mo",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (recentContribs.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Text(
                                "Recent Contributions",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            recentContribs.forEach { contrib ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${DateUtils.formatShortDate(contrib.timestampMillis)}${if (contrib.notes.isNotBlank()) " • ${contrib.notes}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AmountText(
                                        paise = contrib.amountPaise,
                                        masked = state.prefs.hideBalances,
                                        style = MaterialTheme.typography.bodySmall,
                                        showPlusSign = true
                                    )
                                }
                            }
                        }
                        if (!goal.isCompleted) {
                            OutlinedButton(
                                onClick = { onContribute(goal) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Add Contribution")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun RecurringTab(
    state: PlanningUiState,
    onAdd: () -> Unit,
    onConfirm: (RecurringPaymentEntity) -> Unit,
    onMarkPaid: (RecurringPaymentEntity) -> Unit,
    onDelete: (RecurringPaymentEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.recurringPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Repeat,
                    title = "No Recurring Payments",
                    subtitle = "Keep tabs on rent, internet, mobile recharge, subscriptions, and insurance premiums.",
                    primaryActionLabel = "Add Recurring Bill",
                    onPrimaryAction = onAdd
                )
            }
        } else {
            items(state.recurringPayments, key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${rec.frequency} • Next due ${DateUtils.formatShortDate(rec.nextDueDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AmountText(paise = rec.amountPaise, masked = state.prefs.hideBalances)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!rec.isConfirmed) {
                                Button(
                                    onClick = { onConfirm(rec) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Confirm Suggested")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onMarkPaid(rec) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("Record Paid")
                                }
                            }
                            IconButton(
                                onClick = { onDelete(rec) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete recurring ${rec.title}")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun CalendarTab(state: PlanningUiState) {
    val daysCount = DateUtils.daysInMonth(state.selectedMonthKey)
    val offset = DateUtils.firstDayOfWeekOffset(state.selectedMonthKey)
    val eventsByDay = remember(state.calendarEvents) { state.calendarEvents.groupBy { it.dayOfMonth } }
    var selectedDay by remember(state.selectedMonthKey) { mutableStateOf<Int?>(null) }
    val visibleEvents = remember(state.calendarEvents, selectedDay) {
        if (selectedDay == null) state.calendarEvents
        else state.calendarEvents.filter { it.dayOfMonth == selectedDay }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = ExpressiveShapes.CardLarge
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                            Text(
                                d.take(1),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { contentDescription = d }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val totalCells = offset + daysCount
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val day = cellIndex - offset + 1
                                val dayEvents = if (day in 1..daysCount) eventsByDay[day].orEmpty() else emptyList()
                                val hasEvents = dayEvents.isNotEmpty()
                                val isSelected = selectedDay == day
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1.05f)
                                        .clip(CircleShape)
                                        .then(
                                            if (day in 1..daysCount) {
                                                Modifier
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                        else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0f)
                                                    )
                                                    .semantics {
                                                        contentDescription = "Day $day, ${dayEvents.size} scheduled events"
                                                    }
                                                    .clickable {
                                                        selectedDay = if (isSelected) null else day
                                                    }
                                            } else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (day in 1..daysCount) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "$day",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (hasEvents || isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    hasEvents -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                            if (hasEvents) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                            else MaterialTheme.colorScheme.primary
                                                        )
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
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = if (selectedDay != null) "Events on Day $selectedDay" else "Scheduled Financial Events",
                    modifier = Modifier.weight(1f)
                )
                if (selectedDay != null) {
                    TextButton(
                        onClick = { selectedDay = null },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Show All")
                    }
                }
            }
        }

        if (visibleEvents.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.CalendarMonth,
                    title = if (selectedDay != null) "No Events on Day $selectedDay" else "No Scheduled Events",
                    subtitle = "Salary credits, EMI dates, credit card dues, and recurring bills automatically populate your financial calendar."
                )
            }
        } else {
            items(visibleEvents, key = { it.id }) { ev ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = ExpressiveShapes.SquircleIcon,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Day ${ev.dayOfMonth}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ev.title, style = MaterialTheme.typography.titleSmall)
                            Text(ev.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AmountText(paise = ev.amountPaise, masked = state.prefs.hideBalances)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(60.dp)) }
    }
}
