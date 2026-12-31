package com.example.ui.screens.planning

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
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.BillItem
import com.example.domain.engine.BillPlanner
import com.example.domain.engine.DetectedRecurringCandidate
import com.example.domain.engine.RecurringPaymentsEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.theme.LocalFinancialColors

private const val MAX_HISTORY = 12

internal val RecurringPaymentEntity.frequencyLabel: String
    get() = runCatching { RecurrenceFrequency.valueOf(frequency).label }.getOrDefault("Monthly")

internal val RecurringPaymentEntity.isIncome get() = type == TransactionType.INCOME.name

internal fun reminderLabel(days: Int): String = when (days) {
    0 -> "On the due date"
    1 -> "1 day before"
    else -> "$days days before"
}

/** Payments linked to or recorded from [bill], plus ones whose merchant carries its name. */
internal fun billPayments(bill: RecurringPaymentEntity, transactions: List<TransactionEntity>): List<TransactionEntity> =
    transactions.filter { tx ->
        val target = tx.paymentTarget.orEmpty()
        !tx.isDeleted && (target == "bill:${bill.id}" || target.startsWith("bill:${bill.id}@") ||
            (target.isEmpty() && bill.title.length >= 3 && tx.merchant.contains(bill.title, ignoreCase = true)))
    }.sortedByDescending { it.timestampMillis }

@Composable
internal fun BillsPage(
    state: PlanningUiState,
    onOpen: (PlanningSection, String) -> Unit,
    onAdd: () -> Unit,
    onAcceptCandidate: (DetectedRecurringCandidate) -> Unit,
    onDismissCandidate: (String) -> Unit,
    onDismissPriceAlert: (String) -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val now = System.currentTimeMillis()
    val months = remember(state.recurringPayments, state.cardSummaries, state.loans) {
        BillPlanner.group(state.recurringPayments, state.cardSummaries.filter { !it.card.isArchived }, state.loans)
    }
    val listed = (months.thisMonth + months.nextMonth).mapNotNullTo(HashSet()) { it.recurring?.id }
    val (active, paused) = state.recurringPayments.filter { !it.isDeleted }.partition { it.isActive }
    val later = active.filter { it.id !in listed }.sortedBy { it.nextDueDateMillis }
    val empty = months.thisMonth.isEmpty() && months.nextMonth.isEmpty() && later.isEmpty() && paused.isEmpty()

    LazyColumn(modifier = Modifier.fillMaxSize().testTag("bills_page"), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
        if (empty) item {
            EmptyStateCard(
                icon = Icons.Filled.Autorenew,
                title = "No bills yet",
                subtitle = "Rent, subscriptions and utilities you add appear here with card bills and EMIs.",
                primaryActionLabel = "Add bill",
                onPrimaryAction = onAdd
            )
        } else item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Left to pay this month", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StitchAmount(months.thisMonthTotalPaise, masked, style = StitchTextStyles.displayMobile, modifier = Modifier.weight(1f))
                        StitchTag("${months.thisMonth.size} bill${if (months.thisMonth.size == 1) "" else "s"}", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row {
                        StitchFigure("Next month", months.nextMonthTotalPaise, masked, Modifier.weight(1f))
                        StitchFigure(
                            "Next due",
                            (months.thisMonth + months.nextMonth).filter { it.dueMillis >= now }.minOfOrNull { it.dueMillis }
                                ?.let(DateUtils::formatShortDate) ?: "None",
                            Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        if (state.subscriptionPriceAlerts.isNotEmpty()) {
            item { StitchGroupLabel("Price went up", modifier = Modifier.padding(top = 24.dp)) }
            items(state.subscriptionPriceAlerts, key = { "p-${it.key}" }) { alert ->
                StitchListRow(
                    title = "${alert.title} +${alert.percentChange}%",
                    supporting = if (masked) "Latest charge is higher than the one before"
                    else "${MoneyFormatter.formatPaise(alert.previousAmountPaise)} before, now ${MoneyFormatter.formatPaise(alert.latestAmountPaise)}",
                    trailing = { StitchTextAction("Dismiss", onClick = { onDismissPriceAlert(alert.key) }) },
                    showBottomDivider = true
                )
            }
        }
        if (state.detectedRecurring.isNotEmpty()) {
            item { StitchGroupLabel("Looks like a regular bill", modifier = Modifier.padding(top = 24.dp)) }
            items(state.detectedRecurring, key = { "d-${it.key}" }) { c ->
                StitchListRow(
                    title = c.title,
                    supporting = "${c.frequency.label} · about ${MoneyFormatter.formatPaise(c.estimatedAmountPaise, masked)} · ${c.occurrences} payments found",
                    trailing = {
                        Row {
                            StitchTextAction("Ignore", onClick = { onDismissCandidate(c.key) }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StitchTextAction("Track", onClick = { onAcceptCandidate(c) })
                        }
                    },
                    showBottomDivider = true
                )
            }
        }
        listOf("This month" to months.thisMonth, "Next month" to months.nextMonth).forEach { (label, bills) ->
            if (bills.isEmpty()) return@forEach
            item(key = "h-$label") { StitchGroupLabel(label, modifier = Modifier.padding(top = 24.dp)) }
            items(bills, key = { it.key }) { bill -> BillRow(bill, now, masked, onOpen) }
        }
        if (later.isNotEmpty()) {
            item { StitchGroupLabel("Later and income", modifier = Modifier.padding(top = 24.dp)) }
            items(later, key = { "later-${it.id}" }) { r ->
                StitchListRow(
                    title = r.title,
                    supporting = "${r.frequencyLabel} · Next ${DateUtils.formatShortDate(r.nextDueDateMillis)}",
                    onClick = { onOpen(PlanningSection.RECURRING, r.id) },
                    trailing = { StitchAmount(r.amountPaise, masked, showPlusForPositive = r.isIncome) },
                    showBottomDivider = true
                )
            }
        }
        if (paused.isNotEmpty()) {
            item { StitchGroupLabel("Paused", modifier = Modifier.padding(top = 24.dp)) }
            items(paused, key = { "paused-${it.id}" }) { r ->
                StitchListRow(
                    title = r.title,
                    supporting = "${r.frequencyLabel} · Not tracked",
                    onClick = { onOpen(PlanningSection.RECURRING, r.id) },
                    trailing = { StitchAmount(r.amountPaise, masked, color = fin.transfer) },
                    showBottomDivider = true
                )
            }
        }
        if (!empty) item {
            StitchPillButton(
                "Add bill", icon = Icons.Filled.Add, onClick = onAdd,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
            )
        }
    }
}

@Composable
private fun BillRow(bill: BillItem, now: Long, masked: Boolean, onOpen: (PlanningSection, String) -> Unit) {
    val fin = LocalFinancialColors.current
    val overdue = bill.dueMillis < now
    StitchListRow(
        title = bill.title,
        supporting = (if (overdue) "Was due " else "Due ") + DateUtils.formatDayMonth(bill.dueMillis) + " · " + bill.kind.label +
            (if (bill.estimated) " · Estimate" else "") + if (bill.recurring?.isConfirmed == false) " · Needs confirming" else "",
        onClick = {
            when {
                bill.recurring != null -> onOpen(PlanningSection.RECURRING, bill.recurring.id)
                bill.loan != null -> onOpen(PlanningSection.LOANS, bill.loan.id)
                bill.card != null -> onOpen(PlanningSection.CARDS, bill.card.card.id)
            }
        },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                StitchAmount(bill.amountPaise, masked, color = if (overdue) fin.expense else MaterialTheme.colorScheme.onSurface)
                if (overdue) StitchTag("Overdue", fin.expense)
            }
        },
        showBottomDivider = true
    )
}

@Composable
internal fun BillDetailPage(
    bill: RecurringPaymentEntity,
    state: PlanningUiState,
    transactions: List<TransactionEntity>,
    onConfirm: () -> Unit,
    onLink: () -> Unit,
    onRecordNow: () -> Unit,
    onSkip: () -> Unit,
    onTogglePause: () -> Unit,
    onRemove: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val payments = remember(transactions, bill) { billPayments(bill, transactions).take(MAX_HISTORY) }
    val overdue = bill.isActive && bill.nextDueDateMillis < System.currentTimeMillis()
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("bill_detail"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${bill.frequencyLabel} ${if (bill.isIncome) "income" else "bill"}",
                            style = StitchTextStyles.labelMd,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        when {
                            !bill.isActive -> StitchTag("Paused", fin.warning)
                            overdue -> StitchTag("Overdue", fin.expense)
                        }
                    }
                    StitchAmount(bill.amountPaise, masked, style = StitchTextStyles.displayMobile)
                    Text(
                        if (!bill.isActive) "Not tracked while paused. History is kept."
                        else (if (overdue) "Was due " else "Next expected ") + DateUtils.formatShortDate(bill.nextDueDateMillis),
                        style = StitchTextStyles.bodyMd,
                        color = if (overdue) fin.expense else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!bill.isConfirmed) StitchPillButton("Yes, this is my bill", onClick = onConfirm, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Schedule & reminder")
                StitchKeyValue("Paid from", state.accounts.firstOrNull { it.id == bill.accountId }?.name ?: "Not set")
                state.categories.firstOrNull { it.id == bill.categoryId }?.let { StitchKeyValue("Category", it.name) }
                StitchKeyValue("Reminder", reminderLabel(bill.reminderDaysBefore))
                bill.lastPaidMillis?.let { StitchKeyValue("Last paid", DateUtils.formatShortDate(it)) }
                val following = RecurringPaymentsEngine.previewSchedule(bill, 3).drop(1)
                if (following.isNotEmpty()) StitchKeyValue("After that", following.joinToString { DateUtils.formatShortDate(it) })
            }
        }
        item { StitchGroupLabel("Payment history", modifier = Modifier.padding(top = 24.dp)) }
        if (payments.isEmpty()) item {
            Text(
                "No payments found. Link one after the money leaves your account.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        items(payments, key = { it.id }) { tx ->
            StitchListRow(
                title = DateUtils.formatShortDate(tx.timestampMillis),
                supporting = tx.merchant.ifBlank { bill.title } + if (tx.paymentTarget.isNullOrEmpty()) " · Name match, not linked" else " · Linked",
                trailing = {
                    StitchAmount(
                        if (tx.type == TransactionType.INCOME.name) tx.amountPaise else -tx.amountPaise,
                        masked, showPlusForPositive = true
                    )
                },
                showBottomDivider = true
            )
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (bill.isActive) {
                    if (!bill.isIncome) StitchPillButton("Link a payment", icon = Icons.Filled.Link, onClick = onLink, modifier = Modifier.fillMaxWidth())
                    Row {
                        StitchTextAction("Record as paid now", onClick = onRecordNow)
                        StitchTextAction("Skip this one", onClick = onSkip)
                    }
                }
                Text(
                    "Tracking only. OpenFinance never sets up mandates or pays bills.",
                    style = StitchTextStyles.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    StitchTextAction(if (bill.isActive) "Pause tracking" else "Resume tracking", onClick = onTogglePause)
                    StitchTextAction("Remove bill", onClick = onRemove, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
