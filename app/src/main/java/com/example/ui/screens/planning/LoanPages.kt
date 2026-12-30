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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.domain.engine.AmortizationRow
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.LoanEngine
import com.example.domain.engine.LoanStatus
import com.example.domain.engine.installmentDate
import com.example.domain.engine.upcomingInstallments
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.theme.LocalFinancialColors
import java.util.Locale

/** Card EMIs are read from statements: they can be renamed, not edited. */
internal val LoanEntity.isCardEmi: Boolean get() = id.startsWith("ccemi-")

internal fun LoanEntity.isRunning(): Boolean =
    LoanEngine.resolveStatus(this).let { it == LoanStatus.ACTIVE || it == LoanStatus.OVERDUE }

internal fun LoanEntity.nextEmiMillis(now: Long = System.currentTimeMillis()): Long? = when {
    !isRunning() -> null
    installmentPayments == null -> DateUtils.nextOccurrenceForDayOfMonth(paymentDayOfMonth, now)
    else -> upcomingInstallments(now).firstOrNull()?.let { installmentDate(it) }
}

/** Principal repaid across [loans], as a percent of what was borrowed. */
internal fun repaidPercent(loans: List<LoanEntity>): Int {
    val borrowed = loans.sumOf { it.originalPrincipalPaise }
    if (borrowed <= 0L) return 0
    val left = loans.sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
    return ((borrowed - left) * 100 / borrowed).toInt().coerceIn(0, 100)
}

/** EMIs known only from SMS (amount and day, no tenure) until the user adds the loan details. */
internal fun untrackedEmis(recurring: List<RecurringPaymentEntity>, loans: List<LoanEntity>): List<RecurringPaymentEntity> =
    recurring.filter {
        !it.isDeleted && it.isActive && it.categoryId == "cat_emi" &&
            loans.none { l -> kotlin.math.abs(l.emiAmountPaise - it.amountPaise) <= 100 }
    }

private fun rate(bps: Int) = if (bps <= 0) "Not known" else String.format(Locale.US, "%.2f%% p.a.", bps / 100.0)

@Composable
internal fun LoansPage(
    state: PlanningUiState,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onConvertEmi: (RecurringPaymentEntity) -> Unit
) {
    val masked = state.prefs.hideBalances
    // Card EMIs that the latest statement shows as finished drop off the list.
    val loans = state.loans.filter { !(it.isCardEmi && it.paidInstallments >= it.tenureMonths) }
    val (running, closed) = loans.partition { it.isRunning() }
    val bare = untrackedEmis(state.recurringPayments, loans)
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
        if (loans.isEmpty() && bare.isEmpty()) item {
            EmptyStateCard(
                icon = Icons.Filled.AccountBalance,
                title = "No loans or EMIs tracked",
                subtitle = "Add a home, vehicle, education, personal or consumer loan to see its schedule and what prepaying would save.",
                primaryActionLabel = "Add loan",
                onPrimaryAction = onAdd
            )
        }
        if (running.isNotEmpty()) {
            item {
                StitchTonalBand {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Outstanding principal", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StitchAmount(
                                running.sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }, masked,
                                style = StitchTextStyles.displayMobile, modifier = Modifier.weight(1f)
                            )
                            StitchTag("${repaidPercent(running)}% repaid", LocalFinancialColors.current.income)
                        }
                        Row {
                            StitchFigure("Monthly EMIs", running.sumOf { it.emiAmountPaise }, masked, Modifier.weight(1f))
                            StitchFigure(
                                "Next EMI due",
                                running.mapNotNull { it.nextEmiMillis() }.minOrNull()?.let(DateUtils::formatShortDate) ?: "None",
                                Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            item { StitchGroupLabel("Active loans", modifier = Modifier.padding(top = 24.dp)) }
            items(running, key = { it.id }) { loan ->
                val left = loan.tenureMonths - loan.paidInstallments
                StitchListRow(
                    title = loan.name,
                    supporting = "EMI ${MoneyFormatter.formatPaise(loan.emiAmountPaise, masked)} · $left of ${loan.tenureMonths} left" +
                        if (loan.interestRateBps > 0) " · ${rate(loan.interestRateBps)}" else "",
                    onClick = { onOpen(loan.id) },
                    trailing = { StitchAmount(LoanEmiCalculator.effectiveOutstandingPaise(loan), masked) },
                    showBottomDivider = true
                )
            }
        }
        if (bare.isNotEmpty()) {
            item { StitchGroupLabel("Found in SMS, details missing", modifier = Modifier.padding(top = 24.dp)) }
            items(bare, key = { "r-${it.id}" }) { r ->
                StitchListRow(
                    title = r.title,
                    supporting = "${MoneyFormatter.formatPaise(r.amountPaise, masked)} · Due ${DateUtils.formatDayMonth(r.nextDueDateMillis)}. Add amount and tenure to track it.",
                    trailing = { StitchTextAction("Add details", onClick = { onConvertEmi(r) }) },
                    showBottomDivider = true
                )
            }
        }
        if (closed.isNotEmpty()) {
            item { StitchGroupLabel("Closed", modifier = Modifier.padding(top = 24.dp)) }
            items(closed, key = { it.id }) { loan ->
                StitchListRow(
                    title = loan.name,
                    supporting = "${loan.lender} · Borrowed ${MoneyFormatter.formatPaise(loan.originalPrincipalPaise, masked)}",
                    onClick = { onOpen(loan.id) },
                    trailing = { StitchChevron() },
                    showBottomDivider = true
                )
            }
        }
        if (loans.isNotEmpty() || bare.isNotEmpty()) item {
            StitchPillButton(
                "Add loan", icon = Icons.Filled.Add, onClick = onAdd,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
            )
        }
    }
}

@Composable
internal fun LoanDetailPage(
    loan: LoanEntity,
    state: PlanningUiState,
    onOpenSchedule: () -> Unit,
    onSimulate: () -> Unit,
    onHistory: () -> Unit,
    onRemove: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val outstanding = LoanEmiCalculator.effectiveOutstandingPaise(loan)
    val repaid = repaidPercent(listOf(loan))
    val left = (loan.tenureMonths - loan.paidInstallments).coerceAtLeast(0)
    val next = remember(loan) { LoanEmiCalculator.generateSchedule(loan).firstOrNull { !it.isPaid } }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("loan_detail"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val type = runCatching { LoanType.valueOf(loan.loanType).label }.getOrDefault("Loan")
                    Text(
                        listOf(loan.lender, type).filter { it.isNotBlank() }.joinToString(" · "),
                        style = StitchTextStyles.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Outstanding principal", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StitchAmount(outstanding, masked, style = StitchTextStyles.displayMobile, modifier = Modifier.weight(1f))
                        StitchTag("$repaid% repaid", fin.income)
                    }
                    StitchProgressTrack(repaid / 100f)
                    Text(
                        "${MoneyFormatter.formatPaise((loan.originalPrincipalPaise - outstanding).coerceAtLeast(0L), masked)} repaid of ${MoneyFormatter.formatPaise(loan.originalPrincipalPaise, masked)} · " +
                            if (loan.verifiedOutstandingPaise != null) "From lender balance" else "Estimated from schedule",
                        style = StitchTextStyles.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (next != null && loan.isRunning()) item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Next unpaid EMI")
                StitchListRow(
                    title = "Installment ${next.installmentNumber} of ${loan.tenureMonths}",
                    supporting = "${DateUtils.formatShortDate(next.dueDateMillis)} · Principal ${MoneyFormatter.formatPaise(next.principalComponentPaise, masked)} · Interest ${MoneyFormatter.formatPaise(next.interestComponentPaise, masked)}",
                    onClick = onOpenSchedule,
                    trailing = { StitchAmount(next.emiPaise, masked) },
                    showBottomDivider = true
                )
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Loan terms")
                StitchKeyValue("Status", LoanEngine.resolveStatus(loan).label)
                StitchKeyValue("Original principal", loan.originalPrincipalPaise, masked)
                StitchKeyValue("Interest rate", rate(loan.interestRateBps))
                StitchKeyValue("Monthly EMI", loan.emiAmountPaise, masked)
                StitchKeyValue("Paid so far", loan.paidAmountPaise, masked)
                StitchKeyValue("Interest left", LoanEmiCalculator.totalInterestRemainingPaise(loan), masked)
                StitchKeyValue("EMIs still to pay", loan.emiAmountPaise * left, masked)
                StitchKeyValue(
                    "Tenure",
                    "${DateUtils.formatShortDate(loan.startDateMillis)} – ${DateUtils.formatShortDate(LoanEmiCalculator.completionDateMillis(loan))}"
                )
                StitchKeyValue("Remaining EMIs", "$left (${loan.paidInstallments} of ${loan.tenureMonths} paid)")
                state.accounts.firstOrNull { it.id == loan.linkedAccountId }?.let { StitchKeyValue("Paid from", it.name) }
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Tools")
                StitchListRow("Payment history", supporting = "Linked and counted EMIs", onClick = onHistory, trailing = { StitchChevron() }, showBottomDivider = true)
                if (!loan.isCardEmi && loan.isRunning()) StitchListRow(
                    "Prepayment simulator", supporting = "See months and interest saved by paying extra",
                    onClick = onSimulate, trailing = { StitchChevron() }, showBottomDivider = true
                )
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StitchPillButton("View repayment schedule", icon = Icons.Filled.CalendarMonth, onClick = onOpenSchedule, modifier = Modifier.fillMaxWidth())
                Text(
                    if (loan.isCardEmi) "Billed on the ${loan.lender} statement; updates from each new statement."
                    else "Tracking only. OpenFinance never pays or auto-debits an EMI.",
                    style = StitchTextStyles.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StitchTextAction("Remove loan from tracking", onClick = onRemove, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

internal enum class EmiState(val label: String) { PAID("Paid"), OVERDUE("Overdue"), UPCOMING("Upcoming"), SCHEDULED("Scheduled") }

/** Paid and overdue as recorded; the first unpaid EMI from now on is the upcoming one. */
internal fun emiStates(rows: List<AmortizationRow>, now: Long): List<EmiState> {
    val next = rows.firstOrNull { !it.isPaid && it.dueDateMillis >= now }?.installmentNumber
    return rows.map {
        when {
            it.isPaid -> EmiState.PAID
            it.dueDateMillis < now -> EmiState.OVERDUE
            it.installmentNumber == next -> EmiState.UPCOMING
            else -> EmiState.SCHEDULED
        }
    }
}

@Composable
internal fun LoanSchedulePage(loan: LoanEntity, masked: Boolean) {
    val fin = LocalFinancialColors.current
    val rows = remember(loan) {
        val schedule = LoanEmiCalculator.generateSchedule(loan)
        schedule.zip(emiStates(schedule, System.currentTimeMillis()))
    }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val shown = when (filter) {
        1 -> rows.filter { it.second != EmiState.PAID }
        2 -> rows.filter { it.second == EmiState.PAID }
        else -> rows
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("loan_schedule"),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)
    ) {
        item {
            StitchTonalBand {
                Row(modifier = Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(loan.name, style = StitchTextStyles.titleMd)
                        Text(
                            "${loan.paidInstallments} of ${loan.tenureMonths} EMIs paid",
                            style = StitchTextStyles.bodySm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StitchFigure("Balance left", LoanEmiCalculator.effectiveOutstandingPaise(loan), masked)
                }
            }
        }
        item {
            StitchUnderlineTabs(
                tabs = listOf(StitchTab("All"), StitchTab("To pay"), StitchTab("Paid")),
                selectedIndex = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        if (shown.isEmpty()) item {
            Text(
                if (rows.isEmpty()) "Add the loan amount and tenure to see its schedule." else "Nothing here yet.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        items(shown, key = { it.first.installmentNumber }) { (row, status) ->
            StitchListRow(
                title = "#${row.installmentNumber} · ${DateUtils.formatShortDate(row.dueDateMillis)}",
                supporting = "Principal ${MoneyFormatter.formatPaise(row.principalComponentPaise, masked)} · Interest ${MoneyFormatter.formatPaise(row.interestComponentPaise, masked)} · Balance ${MoneyFormatter.formatPaise(row.closingBalancePaise, masked)}",
                trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        StitchAmount(row.emiPaise, masked)
                        StitchTag(
                            status.label,
                            when (status) {
                                EmiState.PAID -> fin.income
                                EmiState.OVERDUE -> fin.expense
                                EmiState.UPCOMING -> fin.warning
                                EmiState.SCHEDULED -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                showBottomDivider = true
            )
        }
    }
}
