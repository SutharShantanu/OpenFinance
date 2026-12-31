package com.example.ui.screens.planning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountingEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchMonthArrows
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.screens.home.BudgetProgressUi
import com.example.ui.theme.LocalFinancialColors
import java.util.Calendar

private const val NEEDS_ATTENTION_PERCENT = 75

/** One transaction's effect on a budget: positive spends it, negative (a refund) gives it back. */
internal data class BudgetEntry(val tx: TransactionEntity, val paise: Long)

/** The month's transactions that count towards [budget], by the same rules as its spent total. */
internal fun budgetEntries(
    budget: BudgetEntity,
    monthTransactions: List<TransactionEntity>,
    txById: Map<String, TransactionEntity>,
    splits: List<TransactionSplitEntity>
): List<BudgetEntry> = monthTransactions.mapNotNull { tx ->
    // The engine floors at zero, so a refund is measured as the expense it cancels.
    val refund = tx.type == TransactionType.REFUND.name
    val probe = if (!refund) tx else tx.copy(
        type = TransactionType.EXPENSE.name,
        categoryId = AccountingEngine.effectiveRefundCategoryId(tx, txById)
    )
    val paise = AccountingEngine.computeMonthlyBudgetSpentPaise(budget, listOf(probe), txById, if (refund) emptyList() else splits)
    if (paise == 0L) null else BudgetEntry(tx, if (refund) -paise else paise)
}.sortedByDescending { it.tx.timestampMillis }

/** Net spending for days 1–7, 8–14, 15–21 and 22 to month end. */
internal fun weeklySpend(entries: List<BudgetEntry>): List<Long> {
    val weeks = LongArray(4)
    entries.forEach { weeks[((DateUtils.dayOfMonth(it.tx.timestampMillis) - 1) / 7).coerceAtMost(3)] += it.paise }
    return weeks.map { it.coerceAtLeast(0L) }
}

/** An overall budget already contains every category, so it is used alone rather than added to them. */
internal fun budgetTotals(budgets: List<BudgetProgressUi>): Pair<Long, Long> {
    val counted = budgets.filter { it.budget.categoryId == null }.ifEmpty { budgets }
    return counted.sumOf { it.spentPaise } to counted.sumOf { it.effectiveLimitPaise }
}

@Composable
internal fun BudgetsPage(
    state: PlanningUiState,
    onShiftMonth: (Int) -> Unit,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    onHistory: () -> Unit,
    onAlerts: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val isCurrentMonth = state.selectedMonthKey == DateUtils.currentMonthKey()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    DateUtils.formatMonthLabel(state.selectedMonthKey),
                    style = StitchTextStyles.labelLg,
                    modifier = Modifier.weight(1f)
                )
                StitchMonthArrows(onPrev = { onShiftMonth(-1) }, onNext = { onShiftMonth(1) })
            }
        }
        if (state.budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "No budgets for ${DateUtils.formatMonthLabel(state.selectedMonthKey)}",
                    subtitle = "Set a limit for a category, carry over what you don't spend, and get alerts as you near it.",
                    primaryActionLabel = "Create budget",
                    onPrimaryAction = onCreate
                )
            }
        } else {
            item {
                val (spent, limit) = budgetTotals(state.budgets)
                val percent = (spent * 100 / limit.coerceAtLeast(1L)).toInt()
                val color = budgetColor(percent)
                StitchTonalBand {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val over = spent > limit
                        Text(
                            "${if (over) "Over" else "Remaining of"} ${if (masked) "₹ •••••" else MoneyFormatter.formatPaise(limit)}",
                            style = StitchTextStyles.labelMd,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StitchAmount(
                                if (over) spent - limit else limit - spent,
                                masked,
                                style = StitchTextStyles.displayMobile,
                                color = if (over) fin.expense else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            StitchTag("$percent% used", color)
                        }
                        StitchProgressTrack(percent / 100f, activeColor = color)
                        Row {
                            StitchFigure("Total spent", spent, masked, Modifier.weight(1f))
                            if (isCurrentMonth) StitchFigure("Days left after today", "${daysLeftInMonth()}", Modifier.weight(1f))
                        }
                    }
                }
            }
            val (attention, onTrack) = state.budgets.sortedByDescending { it.progressPercent }
                .partition { it.progressPercent >= NEEDS_ATTENTION_PERCENT }
            listOf("Needs attention" to attention, "On track" to onTrack).forEach { (label, group) ->
                if (group.isNotEmpty()) {
                    item(key = label) { StitchGroupLabel(label) }
                    items(group, key = { it.budget.id }) { BudgetRow(it, masked) { onOpen(it.budget.id) } }
                }
            }
        }
        if (isCurrentMonth && state.accounts.isNotEmpty()) item {
            val s = state.safeToSpend
            Column {
                StitchGroupLabel("Safe to spend")
                StitchKeyValue("Left after bills", s.safeToSpendPaise, masked)
                StitchKeyValue("Per day", s.dailyAllowancePaise, masked)
                StitchKeyValue("Bank and cash balance", s.liquidBalancePaise, masked)
                StitchKeyValue("Reserved for ${s.upcomingItemsCount} bill${if (s.upcomingItemsCount == 1) "" else "s"}", s.upcomingBillsThisMonthPaise, masked)
            }
        }
        val env = state.envelopeSummary
        if (env.envelopesCount > 0 || env.monthlyIncomeBaselinePaise > 0L) item {
            Column {
                StitchGroupLabel("Income plan")
                StitchKeyValue("Monthly income", env.monthlyIncomeBaselinePaise, masked)
                StitchKeyValue("Given to ${env.envelopesCount} budget${if (env.envelopesCount == 1) "" else "s"}", env.totalAllocatedPaise, masked)
                StitchKeyValue(
                    if (env.unallocatedPaise >= 0L) "Not budgeted yet" else "Budgeted above income",
                    kotlin.math.abs(env.unallocatedPaise),
                    masked,
                    color = if (env.unallocatedPaise >= 0L) MaterialTheme.colorScheme.onSurface else fin.expense
                )
            }
        }
        if (state.budgetHistory.isNotEmpty()) item {
            Column {
                StitchGroupLabel("More")
                val passed = state.budgets.count { passedAlert(it) != null }
                StitchListRow("Budget alerts", supporting = if (passed == 0) "No alert level reached" else "$passed active", onClick = onAlerts, trailing = { StitchChevron() }, showBottomDivider = true)
                StitchListRow("Budget history", supporting = "Compare months", onClick = onHistory, trailing = { StitchChevron() }, showBottomDivider = true)
            }
        }
        if (state.budgets.isNotEmpty()) item {
            StitchPillButton("Create budget", icon = Icons.Filled.Add, onClick = onCreate, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun BudgetRow(bp: BudgetProgressUi, masked: Boolean, onClick: () -> Unit) {
    val fin = LocalFinancialColors.current
    val left = bp.effectiveLimitPaise - bp.spentPaise
    val color = budgetColor(bp.progressPercent)
    fun m(p: Long) = MoneyFormatter.formatPaise(p, masked)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    bp.budget.name,
                    style = StitchTextStyles.titleMd,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (left < 0L) StitchTag("Exceeded", fin.expense)
            }
            Text(
                "${m(bp.spentPaise)} / ${m(bp.effectiveLimitPaise)}",
                style = StitchTextStyles.labelLg,
                color = if (left < 0L) fin.expense else MaterialTheme.colorScheme.onSurface
            )
        }
        StitchProgressTrack(bp.progressPercent / 100f, activeColor = color)
        Text(
            (if (left < 0L) "${m(-left)} over the limit" else "${m(left)} remaining · ${bp.progressPercent}% used") +
                if (bp.budget.rolloverEnabled) " · Carries over" else "",
            style = StitchTextStyles.bodySm,
            color = if (left < 0L) fin.expense else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun BudgetDetailPage(
    bp: BudgetProgressUi,
    state: PlanningUiState,
    transactions: List<TransactionEntity>,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val entries = remember(bp, state.monthTransactions, transactions, state.splits) {
        budgetEntries(bp.budget, state.monthTransactions, transactions.associateBy { it.id }, state.splits)
    }
    val left = bp.effectiveLimitPaise - bp.spentPaise
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val category = state.categories.firstOrNull { it.id == bp.budget.categoryId }?.name ?: "All expenses"
                        Text(
                            "$category · ${DateUtils.formatMonthLabel(bp.budget.monthKey)}",
                            style = StitchTextStyles.labelMd,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        StitchTag("${bp.progressPercent}%", budgetColor(bp.progressPercent))
                    }
                    StitchAmount(bp.spentPaise, masked, style = StitchTextStyles.displayMobile)
                    Text(
                        "of ${MoneyFormatter.formatPaise(bp.effectiveLimitPaise, masked)} · ${MoneyFormatter.formatPaise(kotlin.math.abs(left), masked)} ${if (left < 0L) "over" else "remaining"}",
                        style = StitchTextStyles.bodyMd,
                        color = if (left < 0L) fin.expense else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StitchProgressTrack(bp.progressPercent / 100f, activeColor = budgetColor(bp.progressPercent))
                }
            }
        }
        if (entries.isNotEmpty()) item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Spending by week")
                WeekBars(weeklySpend(entries), masked)
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Setup")
                StitchKeyValue("Limit", bp.budget.limitPaise, masked)
                if (bp.budget.rolloverCarriedPaise != 0L) StitchKeyValue("Carried over", bp.budget.rolloverCarriedPaise, masked)
                StitchKeyValue("Carry over unspent", if (bp.budget.rolloverEnabled) "On" else "Off")
                StitchKeyValue("Alerts at", alertLevels(bp))
            }
        }
        item { StitchGroupLabel("Transactions", modifier = Modifier.padding(top = 24.dp)) }
        if (entries.isEmpty()) item {
            Text(
                "Nothing has counted towards this budget yet.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        items(entries, key = { it.tx.id }) { (tx, paise) ->
            StitchListRow(
                title = tx.merchant.ifBlank { tx.type.lowercase().replaceFirstChar(Char::uppercase) },
                supporting = DateUtils.formatFriendlyDateTime(tx.timestampMillis) + if (paise < 0L) " · Refund" else "",
                trailing = { StitchAmount(-paise, masked, showPlusForPositive = true) },
                showBottomDivider = true
            )
        }
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                StitchPillButton("Copy to next month", onClick = onDuplicate, modifier = Modifier.fillMaxWidth())
                StitchTextAction("Delete budget", onClick = onDelete, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun WeekBars(weeks: List<Long>, masked: Boolean) {
    val max = weeks.max().coerceAtLeast(1L)
    val labels = listOf("1–7", "8–14", "15–21", "22+")
    val description = if (masked) "Spending by week, amounts hidden" else "Spending by week: " +
        weeks.indices.joinToString { "days ${labels[it]} ${MoneyFormatter.formatPaise(weeks[it])}" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.Bottom
    ) {
        weeks.forEachIndexed { i, paise ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!masked) Text(MoneyFormatter.formatCompactPaise(paise), style = StitchTextStyles.monoSm)
                // Hidden balances: equal bars, since their heights would still reveal spending.
                val fraction = if (masked) 0.5f else (paise.toFloat() / max).coerceIn(0.03f, 1f)
                Box(
                    Modifier
                        .width(40.dp)
                        .height(64.dp * fraction)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(labels[i], style = StitchTextStyles.monoSm, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun budgetColor(percent: Int) = when {
    percent > 100 -> LocalFinancialColors.current.expense
    percent >= NEEDS_ATTENTION_PERCENT -> LocalFinancialColors.current.warning
    else -> MaterialTheme.colorScheme.primary
}

internal fun daysLeftInMonth(): Int = Calendar.getInstance().let {
    it.getActualMaximum(Calendar.DAY_OF_MONTH) - it.get(Calendar.DAY_OF_MONTH)
}
