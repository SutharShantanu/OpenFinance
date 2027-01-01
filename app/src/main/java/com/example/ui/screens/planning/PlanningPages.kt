package com.example.ui.screens.planning

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AmortizationRow
import com.example.domain.engine.CreditCardEngine
import com.example.domain.engine.CreditCardSummary
import com.example.domain.engine.LoanEmiCalculator
import com.example.platform.email.CachedCardStatement
import com.example.platform.email.GmailStatements
import com.example.ui.components.StitchAmount
import com.example.ui.screens.home.BudgetProgressUi
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSwitchRow
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.screens.salary.Note
import com.example.ui.theme.LocalFinancialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun SubPage(tag: String, content: LazyListScope.() -> Unit) = LazyColumn(
    modifier = Modifier.fillMaxSize().testTag(tag),
    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
    content = content
)

@Composable
private fun Empty(text: String) = Text(text, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))

private val Top = Modifier.padding(top = 24.dp)

// Cards

/** Bill payments made to [card], newest first. */
internal fun cardPayments(card: CreditCardEntity, transactions: List<TransactionEntity>): List<TransactionEntity> = transactions.filter {
    !it.isDeleted && it.status == TransactionStatus.CONFIRMED.name && it.isCreditCardBillPayment &&
        (it.creditCardId == card.id || it.paymentTarget == "card:${card.id}")
}.sortedByDescending { it.timestampMillis }

@Composable
internal fun CardActivityPage(cs: CreditCardSummary, state: PlanningUiState, transactions: List<TransactionEntity>, startOnPayments: Boolean, onRecordPayment: () -> Unit, onOpenLoan: (String) -> Unit) {
    val masked = state.prefs.hideBalances
    var tab by rememberSaveable { mutableIntStateOf(if (startOnPayments) 1 else 0) }
    val payments = remember(transactions, cs.card.id) { cardPayments(cs.card, transactions) }
    val spending = remember(transactions, cs.card.id) {
        transactions.filter { !it.isDeleted && it.creditCardId == cs.card.id && !it.isCreditCardBillPayment }.sortedByDescending { it.timestampMillis }
    }
    val emis = cardEmis(cs.card, state.loans)
    val names = remember(state.categories) { state.categories.associate { it.id to it.name } }
    SubPage("card_activity") {
        item {
            StitchUnderlineTabs(listOf(StitchTab("Transactions", "card_tab_transactions"), StitchTab("Payments", "card_tab_payments"), StitchTab("Card EMIs", "card_tab_emis")), tab, { tab = it }, Modifier.padding(bottom = 12.dp))
        }
        when (tab) {
            0 -> {
                if (spending.isEmpty()) item { Empty("No purchases recorded on this card yet.") }
                items(spending, key = { it.id }) { tx ->
                    val spent = tx.type == TransactionType.EXPENSE.name
                    StitchListRow(
                        title = tx.merchant.ifBlank { "Card transaction" },
                        supporting = listOfNotNull(names[tx.categoryId], DateUtils.formatFriendlyDateTime(tx.timestampMillis), "Refund".takeIf { tx.type == TransactionType.REFUND.name }, "Not confirmed".takeIf { tx.status != TransactionStatus.CONFIRMED.name }).joinToString(" · "),
                        trailing = { StitchAmount(if (spent) -tx.amountPaise else tx.amountPaise, masked, showPlusForPositive = true) },
                        showBottomDivider = true
                    )
                }
            }
            1 -> {
                if (payments.isEmpty()) item { Empty("No bill payments recorded for this card yet.") }
                items(payments, key = { it.id }) { tx ->
                    StitchListRow(
                        title = "${state.accounts.firstOrNull { it.id == tx.accountId }?.name ?: "Account not known"} to ${cs.card.bankName} ••${cs.card.lastFourDigits}",
                        supporting = DateUtils.formatShortDate(tx.timestampMillis) + " · Transfer, not spending",
                        trailing = { StitchAmount(tx.amountPaise, masked) },
                        showBottomDivider = true
                    )
                }
                if (!cs.card.isArchived) item {
                    StitchPillButton("Record bill payment", onRecordPayment, Modifier.fillMaxWidth().padding(top = 24.dp).testTag("record_card_payment"), icon = Icons.Filled.Payments)
                }
            }
            else -> {
                if (emis.isEmpty()) item { Empty("No running EMIs on this card. They appear from its e-mailed statement.") }
                items(emis, key = { it.id }) { loan ->
                    StitchListRow(
                        title = loan.name,
                        supporting = "${loan.paidInstallments} of ${loan.tenureMonths} paid · ${MoneyFormatter.formatPaise(LoanEmiCalculator.effectiveOutstandingPaise(loan), masked)} left",
                        onClick = { onOpenLoan(loan.id) },
                        trailing = { StitchAmount(loan.emiAmountPaise, masked) },
                        showBottomDivider = true
                    )
                }
            }
        }
    }
}

/** How far a bill was paid, from the payments made after it and before the next one. */
internal fun statementPaid(statement: CachedCardStatement, nextStatementMillis: Long?, payments: List<TransactionEntity>): String {
    val own = payments.filter { it.timestampMillis > statement.statementDateMillis && (nextStatementMillis == null || it.timestampMillis <= nextStatementMillis) }
    val paid = own.sumOf { it.amountPaise }
    return when {
        statement.totalDuePaise <= 0L -> "Nothing to pay"
        paid >= statement.totalDuePaise -> "Paid in full · ${DateUtils.formatDayMonth(own.maxOf { it.timestampMillis })}"
        paid > 0L -> "Part paid"
        else -> "No payment recorded"
    }
}

@Composable
internal fun CardBillingPage(cs: CreditCardSummary, transactions: List<TransactionEntity>, masked: Boolean, onPayments: () -> Unit) {
    val card = cs.card
    val context = LocalContext.current.applicationContext
    val decoy = com.example.ui.components.LocalDecoySession.current
    val history by produceState<List<CachedCardStatement>?>(null, card.lastFourDigits) {
        value = if (decoy) emptyList() else withContext(Dispatchers.IO) { runCatching { GmailStatements.cardStatements(context, card.lastFourDigits) }.getOrDefault(emptyList()) }
    }
    val payments = remember(transactions, card.id) { cardPayments(card, transactions) }
    val billed = card.lastStatementMillis ?: 0L
    val cycleStart = DateUtils.addMonths(billed, -1)
    val cycle = remember(transactions, card, billed) { CreditCardEngine.generateStatement(card, transactions, cycleStart + 1, billed) }
    val fin = LocalFinancialColors.current
    SubPage("card_billing") {
        item {
            StitchTonalBand {
                Column(Modifier.padding(24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (card.lastStatementMillis == null) "Last bill" else "${DateUtils.formatDayMonth(cycleStart + 86_400_000L)} – ${DateUtils.formatShortDate(billed)}", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        if (cs.statementDuePaise > 0L) StitchTag("Due ${DateUtils.formatDayMonth(cs.nextDueDateMillis)}", fin.warning)
                    }
                    StitchAmount(card.statementBalancePaise, masked, style = StitchTextStyles.displayMobile, modifier = Modifier.padding(vertical = 8.dp))
                    Note(if (card.lastStatementMillis != null) "Last bill from your bank" else "As entered. The bill's date isn't known, so entries can't be split into billing periods.")
                    StitchKeyValue("Still to pay", cs.statementDuePaise, masked)
                    StitchKeyValue("Minimum due", card.minimumDuePaise, masked)
                    StitchKeyValue("Not billed yet", cs.unbilledPaise, masked)
                }
            }
        }
        if (card.lastStatementMillis != null) item {
            Column(Top) {
                StitchGroupLabel("Recorded in this period")
                StitchKeyValue("Purchases", cycle.purchasesPaise, masked)
                StitchKeyValue("Payments received", cycle.paymentsPaise, masked)
                StitchKeyValue("Refunds", cycle.refundsPaise, masked)
                StitchKeyValue("Fees and interest", cycle.feesAndInterestPaise, masked)
                Note("Added up from the entries in this app, so it can differ from the bank's bill.", Modifier.padding(top = 8.dp))
            }
        }
        item { StitchGroupLabel("Statement history", modifier = Top) }
        val list = history
        if (list != null && list.isEmpty()) item { Empty("No earlier statements. They are kept here once e-mailed card statements are connected in Settings.") }
        items(list.orEmpty().withIndex().toList(), key = { it.value.id }) { (i, st) ->
            StitchListRow(
                title = DateUtils.formatMonthLabel(DateUtils.monthKeyFromMillis(st.statementDateMillis)),
                supporting = statementPaid(st, list.orEmpty().getOrNull(i - 1)?.statementDateMillis, payments),
                trailing = { StitchAmount(st.totalDuePaise, masked) },
                showBottomDivider = true
            )
        }
        item { StitchPillButton("View payment history", onPayments, Modifier.fillMaxWidth().padding(top = 24.dp).testTag("billing_payments")) }
    }
}

// Loans

@Composable
internal fun EmiDetailsPage(loan: LoanEntity, row: AmortizationRow, status: EmiState, state: PlanningUiState, onLink: () -> Unit) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val linked = loan.installmentPayments?.get(row.installmentNumber)
    val principal = if (row.emiPaise > 0L) row.principalComponentPaise.toFloat() / row.emiPaise else 1f
    val split = "Principal ${"%.1f".format(java.util.Locale.US, principal * 100)}% · Interest ${"%.1f".format(java.util.Locale.US, (1 - principal) * 100)}%"
    SubPage("emi_details") {
        item {
            StitchTonalBand {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Installment ${row.installmentNumber} of ${loan.tenureMonths}", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        StitchTag(status.label, emiColor(status))
                    }
                    StitchAmount(row.emiPaise, masked, style = StitchTextStyles.displayMobile)
                    Text("Due ${DateUtils.formatShortDate(row.dueDateMillis)} · ${loan.name}", style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).clearAndSetSemantics { }) {
                        Box(Modifier.weight(principal.coerceIn(0.01f, 0.99f)).height(8.dp).background(MaterialTheme.colorScheme.primary))
                        Box(Modifier.weight((1 - principal).coerceIn(0.01f, 0.99f)).height(8.dp).background(MaterialTheme.colorScheme.tertiary))
                    }
                    Note(split)
                }
            }
        }
        item {
            Column(Top) {
                StitchGroupLabel("Breakdown")
                StitchKeyValue("Principal, lowers the loan", row.principalComponentPaise, masked)
                StitchKeyValue("Interest, the cost of the loan", row.interestComponentPaise, masked)
                StitchKeyValue("Total EMI", row.emiPaise, masked)
                StitchKeyValue("Principal left after this EMI", row.closingBalancePaise, masked)
                Note("Worked out from the loan terms. Your lender's figures can differ slightly.", Modifier.padding(top = 8.dp))
            }
        }
        item {
            Column(Top) {
                StitchGroupLabel("Linked payment")
                if (linked == null) Empty(if (status == EmiState.PAID) "Counted as paid before tracking began, so no payment is linked." else "No payment linked yet.")
                else StitchListRow(
                    title = linked.merchant.ifBlank { "Bank debit" },
                    supporting = listOfNotNull(DateUtils.formatShortDate(linked.timestampMillis), state.accounts.firstOrNull { it.id == linked.accountId }?.name).joinToString(" · "),
                    trailing = { StitchAmount(-linked.amountPaise, masked) },
                    showBottomDivider = true
                )
            }
        }
        // Card EMIs are paid with the card's bill, so there is no separate debit to link.
        if (status != EmiState.PAID && !loan.isCardEmi) item {
            Column(Top, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StitchPillButton("Link EMI payment", onLink, Modifier.fillMaxWidth().testTag("link_emi"), icon = Icons.Filled.Link)
                Note("Choose the bank transaction that paid this EMI, so it is counted once.")
            }
        }
    }
}

@Composable
internal fun emiColor(status: EmiState) = when (status) {
    EmiState.PAID -> LocalFinancialColors.current.income
    EmiState.OVERDUE -> LocalFinancialColors.current.expense
    EmiState.UPCOMING -> LocalFinancialColors.current.warning
    EmiState.SCHEDULED -> MaterialTheme.colorScheme.onSurfaceVariant
}

// Budgets

@Composable
internal fun BudgetHistoryPage(history: List<BudgetMonthUi>, masked: Boolean) {
    val fin = LocalFinancialColors.current
    SubPage("budget_history") {
        if (history.isEmpty()) item { Empty("No budgets yet. Each month with a budget is listed here.") }
        else item {
            val shown = history.take(6).reversed()
            val peak = shown.maxOf { maxOf(it.spentPaise, it.limitPaise) }.coerceAtLeast(1L)
            val said = if (masked) "Budget and spending by month, amounts hidden" else "Budget and spending by month: " +
                shown.joinToString { "${DateUtils.formatMonthLabel(it.monthKey)} spent ${MoneyFormatter.formatPaise(it.spentPaise)} of ${MoneyFormatter.formatPaise(it.limitPaise)}" }
            StitchTonalBand {
                Column(Modifier.padding(24.dp).clearAndSetSemantics { contentDescription = said }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (shown.size == 1) "1 month" else "${shown.size}-month comparison", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        shown.forEach { m ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.height(80.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    // Hidden balances: equal bars, since their heights would still tell the amounts.
                                    fun size(paise: Long) = 80.dp * if (masked) 0.5f else (paise.toFloat() / peak).coerceIn(0.02f, 1f)
                                    Box(Modifier.width(14.dp).height(size(m.limitPaise)).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.outlineVariant))
                                    Box(Modifier.width(14.dp).height(size(m.spentPaise)).clip(RoundedCornerShape(3.dp)).background(if (!masked && m.spentPaise > m.limitPaise) fin.expense else MaterialTheme.colorScheme.primary))
                                }
                                Text(DateUtils.formatShortMonth(m.monthKey).take(3), style = StitchTextStyles.monoSm, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Note("Left bar: budget. Right bar: spent.")
                }
            }
        }
        if (history.isNotEmpty()) item { StitchGroupLabel("Month by month", modifier = Top) }
        items(history, key = { it.monthKey }) { m ->
            val left = m.limitPaise - m.spentPaise
            StitchListRow(
                title = DateUtils.formatMonthLabel(m.monthKey),
                supporting = "${MoneyFormatter.formatPaise(m.spentPaise, masked)} of ${MoneyFormatter.formatPaise(m.limitPaise, masked)}" + if (masked) "" else " · ${m.spentPaise * 100 / m.limitPaise.coerceAtLeast(1L)}%",
                trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        StitchAmount(kotlin.math.abs(left), masked, color = if (left < 0L) fin.expense else fin.income)
                        Note(if (left < 0L) "over" else "left")
                    }
                },
                showBottomDivider = true
            )
        }
        if (history.isNotEmpty()) item { Note("A budget for all expenses is counted alone, because the others are part of it.", Modifier.padding(top = 12.dp)) }
    }
}

/** The highest alert level [bp] has passed, or null. */
internal fun passedAlert(bp: BudgetProgressUi): Int? = with(bp.budget) {
    listOf(100 to alert100, 90 to alert90, 75 to alert75, 50 to alert50).firstOrNull { (level, on) -> on && bp.progressPercent >= level }?.first
}

internal fun alertLevels(bp: BudgetProgressUi): String = with(bp.budget) {
    listOf(50 to alert50, 75 to alert75, 90 to alert90, 100 to alert100).filter { it.second }.joinToString { "${it.first}%" }.ifEmpty { "Off" }
}

@Composable
internal fun BudgetAlertsPage(state: PlanningUiState, onOpen: (String) -> Unit, onEdit: (String) -> Unit, onPhoneAlerts: (Boolean) -> Unit) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val active = state.budgets.filter { passedAlert(it) != null }.sortedByDescending { it.progressPercent }
    SubPage("budget_alerts") {
        item { StitchGroupLabel("Active alerts · ${DateUtils.formatMonthLabel(state.selectedMonthKey)}") }
        if (active.isEmpty()) item { Empty("No budget has reached an alert level.") }
        items(active, key = { "active-${it.budget.id}" }) { bp ->
            val left = bp.effectiveLimitPaise - bp.spentPaise
            StitchListRow(
                title = if (left < 0L) "${bp.budget.name} is over its limit" else "${bp.budget.name} at ${bp.progressPercent}%",
                titleStyle = StitchTextStyles.titleMd.copy(color = if (left < 0L) fin.expense else fin.warning),
                supporting = "${MoneyFormatter.formatPaise(bp.spentPaise, masked)} of ${MoneyFormatter.formatPaise(bp.effectiveLimitPaise, masked)} · ${MoneyFormatter.formatPaise(kotlin.math.abs(left), masked)} ${if (left < 0L) "over" else "left"}",
                onClick = { onOpen(bp.budget.id) },
                trailing = { StitchChevron() },
                showBottomDivider = true
            )
        }
        item { StitchGroupLabel("Alert levels", modifier = Top) }
        if (state.budgets.isEmpty()) item { Empty("No budgets this month.") }
        items(state.budgets, key = { "level-${it.budget.id}" }) { bp ->
            StitchListRow(title = bp.budget.name, supporting = "Alerts at ${alertLevels(bp)}".replace("at Off", "off"), onClick = { onEdit(bp.budget.id) }, trailing = { StitchChevron() }, showBottomDivider = true)
        }
        item {
            Column(Top) {
                StitchGroupLabel("Phone notifications")
                StitchSwitchRow("Budget alerts", state.prefs.notifyBudgetAlerts, onPhoneAlerts)
                Note("Sent from 75% of a budget, if Android lets OpenFinance notify you. Budgets are checked on this phone; nothing is sent to a server.")
            }
        }
    }
}

// Calendar

@Composable
internal fun EventDetailsPage(event: CalendarEventUi, state: PlanningUiState, onOpenSource: () -> Unit) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val month = state.selectedMonthKey
    val bill = state.recurringPayments.firstOrNull { event.kind == "Bill" && it.id == event.sourceId }
    val loan = state.loans.firstOrNull { event.kind == "EMI" && it.id == event.sourceId }
    val income = event.kind == "Salary" || bill?.isIncome == true
    val p = state.prefs
    val (label, reminder) = when (event.kind) {
        "Salary" -> "Expected income" to if (p.notifySalaryReminders) "From 2 days before" else "Off"
        "Card" -> "Card bill" to if (p.notifyCardReminders) "From 3 days before" else "Off"
        "EMI" -> "Loan EMI" to if (p.notifyEmiReminders) "From 3 days before" else "Off"
        else -> (if (income) "Recurring income" else "Recurring bill") to if (p.notifyRecurringReminders && bill != null) reminderLabel(bill.reminderDaysBefore) else "Off"
    }
    SubPage("event_details") {
        item {
            StitchTonalBand {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StitchTag(label, if (income) fin.income else fin.warning)
                    Text(event.title, style = StitchTextStyles.headlineMd)
                    StitchAmount(event.amountPaise, masked, style = StitchTextStyles.displayMobile, color = if (income) fin.income else MaterialTheme.colorScheme.onSurface, showPlusForPositive = income)
                    Text("Expected ${event.dayOfMonth} ${DateUtils.formatMonthLabel(month)}" + (bill?.let { " · ${it.frequencyLabel}" } ?: ""), style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Column(Top) {
                StitchGroupLabel("Details")
                val account = state.accounts.firstOrNull { it.id == (bill?.accountId ?: loan?.linkedAccountId) }?.name
                if (account != null || bill != null || loan != null) StitchKeyValue(if (income) "Paid into" else "Paid from", account ?: "Not set")
                bill?.categoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.let { StitchKeyValue("Category", it.name) } }
                StitchKeyValue("Reminder", reminder)
                Note("A date to plan for. Nothing is paid or received by OpenFinance.", Modifier.padding(top = 8.dp))
            }
        }
        item {
            StitchPillButton(
                when (event.kind) { "Salary" -> "Open salary"; "Card" -> "Open card"; "EMI" -> "Open loan"; else -> "Open bill" },
                onOpenSource, Modifier.fillMaxWidth().padding(top = 24.dp).testTag("event_source")
            )
        }
    }
}
