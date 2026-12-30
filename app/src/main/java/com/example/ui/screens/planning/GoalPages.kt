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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.GoalCategory
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.SavingsGoalsEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.theme.LocalFinancialColors

/** The goal with a new target, marked complete or reopened to match what is already saved. */
internal fun SavingsGoalEntity.withTarget(targetPaise: Long, now: Long = System.currentTimeMillis()): SavingsGoalEntity {
    val done = savedAmountPaise >= targetPaise
    return copy(targetAmountPaise = targetPaise, isCompleted = done, completedAtMillis = if (done) completedAtMillis ?: now else null)
}

private fun deadlineText(goal: SavingsGoalEntity): String = when {
    goal.isCompleted -> goal.completedAtMillis?.let { "Completed ${DateUtils.formatShortDate(it)}" } ?: "Completed"
    else -> "By ${DateUtils.formatShortDate(goal.deadlineMillis)}"
}

private fun SavingsGoalEntity.isOverdue() = !isCompleted && deadlineMillis < System.currentTimeMillis()

@Composable
internal fun GoalsPage(state: PlanningUiState, onOpen: (String) -> Unit, onCreate: () -> Unit) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val goals = state.goals.sortedWith(compareBy({ it.isCompleted }, { it.deadlineMillis }))
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("goals_page"), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
        if (goals.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Savings,
                    title = "No savings goals",
                    subtitle = "Set aside money for an emergency fund, a trip or a down payment, and see what to save each month.",
                    primaryActionLabel = "Create goal",
                    onPrimaryAction = onCreate
                )
            }
            return@LazyColumn
        }
        item {
            val saved = goals.sumOf { it.savedAmountPaise }
            val target = goals.sumOf { it.targetAmountPaise }
            val percent = (saved * 100 / target.coerceAtLeast(1L)).toInt()
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Total saved of ${MoneyFormatter.formatPaise(target, masked)}",
                        style = StitchTextStyles.labelMd,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StitchAmount(saved, masked, style = StitchTextStyles.displayMobile, modifier = Modifier.weight(1f))
                        StitchTag("$percent%", fin.income)
                    }
                    StitchProgressTrack(percent / 100f)
                    Row {
                        StitchFigure("Still to save", goals.sumOf { (it.targetAmountPaise - it.savedAmountPaise).coerceAtLeast(0L) }, masked, Modifier.weight(1f))
                        StitchFigure(
                            "Next target date",
                            goals.firstOrNull { !it.isCompleted }?.let { DateUtils.formatShortDate(it.deadlineMillis) } ?: "All done",
                            Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        item { StitchGroupLabel("Goals", modifier = Modifier.padding(top = 24.dp)) }
        items(goals, key = { it.id }) { GoalRow(it, masked) { onOpen(it.id) } }
        item {
            StitchPillButton(
                "Create goal", icon = Icons.Filled.Add, onClick = onCreate,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
            )
        }
    }
}

@Composable
private fun GoalRow(goal: SavingsGoalEntity, masked: Boolean, onClick: () -> Unit) {
    val fin = LocalFinancialColors.current
    val percent = SavingsGoalsEngine.evaluateGoal(goal).progressPercent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    goal.name, style = StitchTextStyles.titleMd, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                when {
                    goal.isCompleted -> StitchTag("Achieved", fin.income)
                    goal.isOverdue() -> StitchTag("Past date", fin.warning)
                    else -> StitchTag("$percent%", fin.income)
                }
            }
            StitchAmount(goal.savedAmountPaise, masked)
        }
        StitchProgressTrack(percent / 100f)
        Text(
            "Target ${MoneyFormatter.formatPaise(goal.targetAmountPaise, masked)} · ${deadlineText(goal)}",
            style = StitchTextStyles.bodySm,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun GoalDetailPage(
    goal: SavingsGoalEntity,
    state: PlanningUiState,
    onContribute: () -> Unit,
    onWithdraw: () -> Unit,
    onSimulate: () -> Unit,
    onDelete: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val eval = SavingsGoalsEngine.evaluateGoal(goal)
    val history = remember(state.contributions, goal.id) {
        state.contributions.filter { it.goalId == goal.id }.sortedByDescending { it.timestampMillis }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("goal_detail"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            runCatching { GoalCategory.valueOf(goal.category).label }.getOrDefault("Savings"),
                            style = StitchTextStyles.labelMd,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        StitchTag(if (goal.isCompleted) "Achieved" else "${eval.progressPercent}%", fin.income)
                    }
                    StitchAmount(goal.savedAmountPaise, masked, style = StitchTextStyles.displayMobile)
                    Text(
                        "of ${MoneyFormatter.formatPaise(goal.targetAmountPaise, masked)} · ${MoneyFormatter.formatPaise(eval.remainingPaise, masked)} remaining",
                        style = StitchTextStyles.bodyMd,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StitchProgressTrack(eval.progressPercent / 100f)
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Details")
                StitchKeyValue("Target date", DateUtils.formatShortDate(goal.deadlineMillis) + if (goal.isOverdue()) " (passed)" else "")
                if (goal.isCompleted) goal.completedAtMillis?.let { StitchKeyValue("Completed", DateUtils.formatShortDate(it)) }
                else StitchKeyValue(
                    if (eval.monthsRemaining > 0) "To save each month" else "To save now",
                    eval.requiredMonthlyContributionPaise,
                    masked
                )
                if (goal.notes.isNotBlank()) StitchKeyValue("Notes", goal.notes)
                if (!goal.isCompleted) StitchListRow(
                    "Goal simulator",
                    supporting = "Chance of success, and saving compared with a loan",
                    onClick = onSimulate,
                    trailing = { StitchChevron() },
                    showBottomDivider = true
                )
            }
        }
        item { StitchGroupLabel("History", modifier = Modifier.padding(top = 24.dp)) }
        items(history, key = { it.id }) { c ->
            val account = state.accounts.firstOrNull { it.id == c.accountId }?.name
            StitchListRow(
                title = c.notes.ifBlank { if (c.amountPaise < 0L) "Withdrawal" else "Contribution" },
                supporting = listOfNotNull(DateUtils.formatShortDate(c.timestampMillis), account).joinToString(" · "),
                trailing = { StitchAmount(c.amountPaise, masked, showPlusForPositive = true) },
                showBottomDivider = true
            )
        }
        // Savings can predate the history, for example when a goal was imported with a balance.
        val untracked = goal.savedAmountPaise - history.sumOf { it.amountPaise }
        if (untracked > 0L) item { StitchKeyValue("Saved before this history", untracked, masked) }
        else if (history.isEmpty()) item {
            Text(
                "No contributions yet.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StitchPillButton("Add contribution", icon = Icons.Filled.Add, onClick = onContribute, modifier = Modifier.fillMaxWidth())
                Text(
                    "Goals earmark money you already have. Nothing moves between accounts.",
                    style = StitchTextStyles.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (goal.savedAmountPaise > 0L) StitchTextAction("Withdraw", onClick = onWithdraw)
                StitchTextAction("Delete goal", onClick = onDelete, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
