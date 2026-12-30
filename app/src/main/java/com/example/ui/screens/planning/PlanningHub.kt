package com.example.ui.screens.planning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.GoalCategory
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.remainingPaise
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.SavingsGoalsEngine
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchMasthead
import com.example.ui.components.StitchMonthArrows
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.screens.home.BudgetProgressUi
import com.example.ui.theme.LocalFinancialColors

private const val MAX_HUB_BUDGETS = 4
private const val MAX_HUB_LOANS = 3

/** What active expense bills cost per month, whatever their own frequency is. */
internal fun monthlyRecurringPaise(recurring: List<RecurringPaymentEntity>): Long =
    recurring.filter { it.isActive && it.type == TransactionType.EXPENSE.name }.sumOf { r ->
        val months = runCatching { RecurrenceFrequency.valueOf(r.frequency).monthsInterval }.getOrDefault(1)
        if (months == 0) r.amountPaise * 52 / 12 else r.amountPaise / months
    }

/** Planning landing page (Stitch `planning_openfinance`): every section is one tap away. */
@Composable
internal fun PlanningHub(
    state: PlanningUiState,
    personDebts: List<PersonDebtEntity>,
    epfBalancePaise: Long,
    onShiftMonth: (Int) -> Unit,
    onOpen: (section: PlanningSection, detailId: String?) -> Unit,
    onOpenIous: () -> Unit,
    onOpenSalary: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    fun money(paise: Long) = if (masked) "₹ •••••" else MoneyFormatter.formatPaise(paise)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("planning_hub"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item {
            StitchMasthead(
                context = DateUtils.formatMonthLabel(state.selectedMonthKey),
                title = "Financial planning",
                trailing = { StitchMonthArrows(onPrev = { onShiftMonth(-1) }, onNext = { onShiftMonth(1) }) }
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val isCurrentMonth = state.selectedMonthKey == DateUtils.currentMonthKey()
                StitchSectionHeader(
                    title = "Budgets",
                    actionLabel = if (isCurrentMonth) "Manage · ${daysLeftInMonth()}d left" else "Manage",
                    onActionClick = { onOpen(PlanningSection.BUDGETS, null) }
                )
                if (state.budgets.isEmpty()) {
                    StitchListRow(
                        title = "No budgets this month",
                        supporting = "Set a limit for a category and get alerts as you near it",
                        onClick = { onOpen(PlanningSection.BUDGETS, null) },
                        trailing = { StitchChevron() },
                        showTopDivider = true,
                        showBottomDivider = true
                    )
                } else {
                    state.budgets.sortedByDescending { it.progressPercent }.take(MAX_HUB_BUDGETS).forEach { bp ->
                        BudgetLine(bp, masked) { onOpen(PlanningSection.BUDGETS, bp.budget.id) }
                    }
                }
                if (state.accounts.isNotEmpty() && isCurrentMonth) {
                    StitchListRow(
                        title = "Safe to spend",
                        supporting = "After bills and EMIs due this month",
                        onClick = { onOpen(PlanningSection.BUDGETS, null) },
                        trailing = { StitchAmount(state.safeToSpend.safeToSpendPaise, masked) },
                        showTopDivider = true,
                        showBottomDivider = true
                    )
                }
            }
        }

        item { GoalBand(state.goals, masked) { onOpen(PlanningSection.GOALS, it) } }

        item {
            Column {
                StitchSectionHeader(title = "Commitments & IOUs")
                val bills = state.recurringPayments.filter { it.isActive && it.type == TransactionType.EXPENSE.name }
                StitchListRow(
                    title = "Recurring payments",
                    supporting = if (bills.isEmpty()) "Rent, subscriptions and utility bills"
                    else "${bills.size} active · Next ${DateUtils.formatDayMonth(bills.minOf { it.nextDueDateMillis })}",
                    onClick = { onOpen(PlanningSection.RECURRING, null) },
                    trailing = {
                        if (bills.isEmpty()) StitchChevron()
                        else Text("${money(monthlyRecurringPaise(bills))}/mo", style = StitchTextStyles.titleMd)
                    },
                    showTopDivider = true,
                    showBottomDivider = true
                )
                StitchListRow(
                    title = "Financial calendar",
                    supporting = "${state.calendarEvents.size} event${if (state.calendarEvents.size == 1) "" else "s"} in " +
                        DateUtils.formatMonthLabel(state.selectedMonthKey),
                    onClick = { onOpen(PlanningSection.CALENDAR, null) },
                    trailing = { StitchChevron() },
                    showBottomDivider = true
                )
                val lent = personDebts.filter { !it.isDeleted && it.direction == DebtDirection.LENT.name }.sumOf { it.remainingPaise }
                val borrowed = personDebts.filter { !it.isDeleted && it.direction == DebtDirection.BORROWED.name }.sumOf { it.remainingPaise }
                StitchListRow(
                    title = "Money lent & borrowed",
                    supporting = if (lent == 0L && borrowed == 0L) "No open IOUs" else "Lent ${money(lent)} · Borrowed ${money(borrowed)}",
                    onClick = onOpenIous,
                    trailing = {
                        if (lent == 0L && borrowed == 0L) StitchChevron()
                        else StitchAmount(lent - borrowed, masked, showPlusForPositive = true)
                    },
                    showBottomDivider = true
                )
            }
        }

        item {
            Column {
                StitchSectionHeader(title = "Cards & loans")
                StitchHairline()
                val cards = state.cardSummaries.filter { !it.card.isArchived }
                if (cards.isEmpty()) {
                    StitchListRow(
                        title = "Credit cards",
                        supporting = "Track bills, due dates and utilization",
                        onClick = { onOpen(PlanningSection.CARDS, null) },
                        trailing = { StitchChevron() },
                        showBottomDivider = true
                    )
                }
                cards.forEach { cs ->
                    StitchListRow(
                        title = "${cs.displayName} · ••${cs.card.lastFourDigits}",
                        supporting = if (cs.currentOutstandingPaise <= 0L) "Nothing due"
                        else "${cs.utilizationPercent}% utilization · Due ${DateUtils.formatDayMonth(cs.nextDueDateMillis)}",
                        onClick = { onOpen(PlanningSection.CARDS, cs.card.id) },
                        trailing = { StitchAmount(cs.currentOutstandingPaise, masked) },
                        showBottomDivider = true
                    )
                }
                val active = state.loans.filter { it.isRunning() }
                active.take(MAX_HUB_LOANS).forEach { loan ->
                    val left = loan.tenureMonths - loan.paidInstallments
                    StitchListRow(
                        title = loan.name,
                        supporting = "EMI ${money(loan.emiAmountPaise)} · $left month${if (left == 1) "" else "s"} left",
                        onClick = { onOpen(PlanningSection.LOANS, loan.id) },
                        trailing = { StitchAmount(LoanEmiCalculator.effectiveOutstandingPaise(loan), masked) },
                        showBottomDivider = true
                    )
                }
                if (active.isEmpty() || state.loans.size > active.take(MAX_HUB_LOANS).size) {
                    StitchListRow(
                        title = if (state.loans.isEmpty()) "Loans" else "All loans",
                        supporting = if (state.loans.isEmpty()) "Track EMIs, payoff and prepayment savings"
                        else "${state.loans.size} loan${if (state.loans.size == 1) "" else "s"}, including closed ones",
                        onClick = { onOpen(PlanningSection.LOANS, null) },
                        trailing = { StitchChevron() },
                        showBottomDivider = true
                    )
                }
                StitchListRow(
                    title = "EPF / Provident Fund",
                    supporting = if (epfBalancePaise > 0L) "Balance tracked in net worth" else "Add salary and PF details",
                    onClick = onOpenSalary,
                    trailing = {
                        if (epfBalancePaise > 0L) StitchAmount(epfBalancePaise, masked, color = fin.income) else StitchChevron()
                    },
                    showBottomDivider = true
                )
            }
        }
    }
}

@Composable
private fun BudgetLine(bp: BudgetProgressUi, masked: Boolean, onClick: () -> Unit) {
    val fin = LocalFinancialColors.current
    val over = bp.spentPaise - bp.effectiveLimitPaise
    val color = when {
        over > 0L -> fin.expense
        bp.progressPercent >= 90 -> fin.warning
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                bp.budget.name,
                style = StitchTextStyles.titleMd,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = when {
                    masked -> "${bp.progressPercent}% used"
                    over > 0L -> "${MoneyFormatter.formatPaise(bp.spentPaise)} / ${MoneyFormatter.formatPaise(bp.effectiveLimitPaise)} (+${MoneyFormatter.formatPaise(over)})"
                    else -> "${MoneyFormatter.formatPaise(bp.spentPaise)} / ${MoneyFormatter.formatPaise(bp.effectiveLimitPaise)}"
                },
                style = StitchTextStyles.labelMd,
                color = if (over > 0L) fin.expense else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StitchProgressTrack(progress = bp.progressPercent / 100f, activeColor = color)
    }
}

/** The emergency fund when there is one, else the open goal with the nearest deadline. */
@Composable
private fun GoalBand(goals: List<SavingsGoalEntity>, masked: Boolean, onOpen: (String?) -> Unit) {
    val open = goals.filter { !it.isCompleted }.sortedBy { it.deadlineMillis }
    val goal = open.firstOrNull { it.category == GoalCategory.EMERGENCY_FUND.name } ?: open.firstOrNull()
    if (goal == null) {
        StitchListRow(
            title = "Savings goals",
            supporting = if (goals.isEmpty()) "Start with an emergency fund" else "All ${goals.size} completed",
            onClick = { onOpen(null) },
            trailing = { StitchChevron() },
            showTopDivider = true,
            showBottomDivider = true
        )
        return
    }
    val percent = SavingsGoalsEngine.evaluateGoal(goal).progressPercent
    StitchTonalBand(modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onOpen(goal.id.takeIf { open.size == 1 }) }) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    goal.name,
                    style = StitchTextStyles.labelMd,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text("$percent%", style = StitchTextStyles.monoMd, color = MaterialTheme.colorScheme.primary)
            }
            StitchAmount(goal.savedAmountPaise, masked, style = StitchTextStyles.headlineLg)
            val remaining = (goal.targetAmountPaise - goal.savedAmountPaise).coerceAtLeast(0L)
            Text(
                text = (if (masked) "Target " else "of ${MoneyFormatter.formatPaise(goal.targetAmountPaise)} · ${MoneyFormatter.formatPaise(remaining)} to go · ") +
                    DateUtils.formatMonthLabel(DateUtils.monthKeyFromMillis(goal.deadlineMillis)) +
                    if (open.size > 1) " · ${open.size - 1} more" else "",
                style = StitchTextStyles.bodySm,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
