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
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.CreditCardSummary
import com.example.domain.engine.CreditScoreEngine
import com.example.domain.engine.LoanEmiCalculator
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

private const val RECENT_CARD_ACTIVITY = 20

/** Running EMIs billed on [card]. */
internal fun cardEmis(card: CreditCardEntity, loans: List<LoanEntity>): List<LoanEntity> = loans.filter {
    !it.isDeleted && it.loanType == LoanType.CREDIT_CARD_EMI.name &&
        it.lender.endsWith("••${card.lastFourDigits}") && it.paidInstallments < it.tenureMonths
}

/** Outstanding plus the EMI balance still to be billed, because banks block both against the limit. */
internal fun cardLimitUsedPaise(cs: CreditCardSummary, loans: List<LoanEntity>): Long =
    cs.currentOutstandingPaise + cardEmis(cs.card, loans).sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }

private fun percentOf(part: Long, whole: Long): Int = if (whole > 0L) (part * 100 / whole).toInt() else 0

@Composable
private fun utilizationColor(percent: Int): Color = when {
    percent >= 50 -> LocalFinancialColors.current.expense
    percent >= 30 -> LocalFinancialColors.current.warning
    else -> MaterialTheme.colorScheme.primary
}

private fun cardStatus(cs: CreditCardSummary): String = when {
    cs.currentOutstandingPaise <= 0L -> "Nothing due"
    cs.awaitingBill() -> "New bill not received yet"
    cs.statementDuePaise <= 0L -> "Bill paid"
    else -> "Due ${DateUtils.formatDayMonth(cs.nextDueDateMillis)}"
}

internal val CreditCardSummary.displayName: String
    get() = if (card.nickname.isBlank() || card.nickname == card.bankName) card.bankName else "${card.bankName} ${card.nickname}"

@Composable
internal fun CardsPage(
    state: PlanningUiState,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onOpenCreditScore: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val (archived, active) = state.cardSummaries.partition { it.card.isArchived }
    val latestScore = remember(state.prefs.creditScoreJson) {
        CreditScoreEngine.decodeEntries(state.prefs.creditScoreJson).firstOrNull()
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
        if (active.isEmpty()) item {
            EmptyStateCard(
                icon = Icons.Filled.CreditCard,
                title = "No credit cards added",
                subtitle = if (BuildConfig.DIRECT) "Track bills, minimum due, unbilled spending and credit used. Details can also come from bank SMS and e-statements." else "Track bills, minimum due, unbilled spending and credit used. Details can also come from e-statements.",
                primaryActionLabel = "Add credit card",
                onPrimaryAction = onAdd
            )
        } else {
            item {
                val withLimit = active.filter { it.card.creditLimitPaise > 0L }
                val limit = withLimit.sumOf { it.card.creditLimitPaise }
                val used = withLimit.sumOf { cardLimitUsedPaise(it, state.loans) }
                val percent = percentOf(used, limit)
                val nextDue = active.filter { it.statementDuePaise > 0L }.minOfOrNull { it.nextDueDateMillis }
                StitchTonalBand {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Total outstanding", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StitchAmount(
                                active.sumOf { it.currentOutstandingPaise }, masked,
                                style = StitchTextStyles.displayMobile, modifier = Modifier.weight(1f)
                            )
                            if (limit > 0L) StitchTag("$percent% used", utilizationColor(percent))
                        }
                        Row {
                            if (limit > 0L) StitchFigure("Available credit", (limit - used).coerceAtLeast(0L), masked, Modifier.weight(1f))
                            StitchFigure("Next payment due", nextDue?.let(DateUtils::formatShortDate) ?: "None", Modifier.weight(1f))
                        }
                    }
                }
            }
            item { StitchGroupLabel("Cards", modifier = Modifier.padding(top = 24.dp)) }
            items(active, key = { it.card.id }) { CardRow(it, masked, cardStatus(it)) { onOpen(it.card.id) } }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Credit health")
                StitchListRow(
                    title = "Credit score",
                    supporting = latestScore?.let { "${it.bureau} · ${DateUtils.formatShortDate(it.recordedAtMillis)}" }
                        ?: "Log a score or import a report",
                    onClick = onOpenCreditScore,
                    trailing = {
                        if (latestScore == null) StitchChevron()
                        else Text("${latestScore.score} · ${CreditScoreEngine.bandFor(latestScore.score)}", style = StitchTextStyles.titleMd)
                    },
                    showBottomDivider = true
                )
            }
        }
        if (archived.isNotEmpty()) {
            item { StitchGroupLabel("Archived", modifier = Modifier.padding(top = 24.dp)) }
            items(archived, key = { it.card.id }) { CardRow(it, masked, "Archived") { onOpen(it.card.id) } }
        }
        if (active.isNotEmpty()) item {
            StitchPillButton(
                "Add credit card", icon = Icons.Filled.Add, onClick = onAdd,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
            )
        }
    }
}

@Composable
private fun CardRow(cs: CreditCardSummary, masked: Boolean, status: String, onClick: () -> Unit) = StitchListRow(
    title = "${cs.displayName} · ••${cs.card.lastFourDigits}",
    supporting = (if (cs.card.creditLimitPaise > 0L) "Limit ${MoneyFormatter.formatPaise(cs.card.creditLimitPaise, masked)} · " else "") + status,
    onClick = onClick,
    trailing = { StitchAmount(cs.currentOutstandingPaise, masked) },
    showBottomDivider = true
)

@Composable
internal fun CardDetailPage(
    cs: CreditCardSummary,
    state: PlanningUiState,
    transactions: List<TransactionEntity>,
    onPay: () -> Unit,
    onActivity: () -> Unit,
    onBilling: () -> Unit,
    onOpenLoan: (String) -> Unit,
    onArchive: () -> Unit
) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val card = cs.card
    val emis = cardEmis(card, state.loans)
    val activity = remember(transactions, card.id) {
        transactions.filter { !it.isDeleted && it.creditCardId == card.id }.sortedByDescending { it.timestampMillis }.take(RECENT_CARD_ACTIVITY)
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "•••• ${card.lastFourDigits}",
                        style = StitchTextStyles.monoMd,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    StitchTag(
                        if (card.isArchived) "Archived" else cardStatus(cs),
                        if (cs.statementDuePaise > 0L) fin.warning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("Outstanding", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StitchAmount(cs.currentOutstandingPaise, masked, style = StitchTextStyles.displayMobile)
                if (card.creditLimitPaise > 0L) {
                    val used = cardLimitUsedPaise(cs, state.loans)
                    val percent = percentOf(used, card.creditLimitPaise)
                    Row {
                        Text(
                            "Credit used ($percent%)" + if (emis.isNotEmpty()) ", with EMIs" else "",
                            style = StitchTextStyles.bodySm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${MoneyFormatter.formatPaise((card.creditLimitPaise - used).coerceAtLeast(0L), masked)} available",
                            style = StitchTextStyles.bodySm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StitchProgressTrack(percent / 100f, activeColor = utilizationColor(percent))
                }
            }
        }
        item {
            Column(modifier = Modifier.padding(top = 24.dp)) {
                StitchGroupLabel("Statement & billing")
                StitchKeyValue("Last statement", card.statementBalancePaise, masked)
                StitchKeyValue("Still to pay on it", cs.statementDuePaise, masked)
                StitchKeyValue("Minimum due", card.minimumDuePaise, masked)
                StitchKeyValue("Not billed yet", cs.unbilledPaise, masked)
                StitchKeyValue("Credit limit", if (card.creditLimitPaise > 0L) MoneyFormatter.formatPaise(card.creditLimitPaise, masked) else "Not set")
                card.lastStatementMillis?.let { StitchKeyValue("Statement generated", DateUtils.formatShortDate(it)) }
                StitchKeyValue("Pay by", DateUtils.formatShortDate(cs.nextDueDateMillis))
                StitchKeyValue(
                    "Next statement",
                    DateUtils.formatShortDate(DateUtils.nextOccurrenceForDayOfMonth(card.billingDayOfMonth, System.currentTimeMillis()))
                )
                StitchListRow("Statements & billing", supporting = "This bill, its period and earlier ones", onClick = onBilling, trailing = { StitchChevron() }, showBottomDivider = true)
                StitchListRow("Activity & payments", supporting = "All purchases, bill payments and EMIs", onClick = onActivity, trailing = { StitchChevron() }, showBottomDivider = true)
            }
        }
        if (emis.isNotEmpty()) {
            item { StitchGroupLabel("EMIs on this card", modifier = Modifier.padding(top = 24.dp)) }
            items(emis, key = { "emi-${it.id}" }) { loan ->
                StitchListRow(
                    title = loan.name,
                    supporting = "${loan.paidInstallments} of ${loan.tenureMonths} paid · ${MoneyFormatter.formatPaise(LoanEmiCalculator.effectiveOutstandingPaise(loan), masked)} left",
                    onClick = { onOpenLoan(loan.id) },
                    trailing = { StitchAmount(loan.emiAmountPaise, masked) },
                    showBottomDivider = true
                )
            }
        }
        item { StitchGroupLabel("Recent activity", modifier = Modifier.padding(top = 24.dp)) }
        if (activity.isEmpty()) item {
            Text(
                "No purchases or payments recorded on this card.",
                style = StitchTextStyles.bodyMd,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }
        items(activity, key = { "tx-${it.id}" }) { tx ->
            val spent = tx.type == TransactionType.EXPENSE.name
            StitchListRow(
                title = tx.merchant.ifBlank { if (tx.isCreditCardBillPayment) "Bill payment" else "Card transaction" },
                supporting = DateUtils.formatFriendlyDateTime(tx.timestampMillis) + when {
                    tx.isCreditCardBillPayment -> " · Bill payment"
                    tx.type == TransactionType.REFUND.name -> " · Refund"
                    else -> ""
                },
                trailing = { StitchAmount(if (spent) -tx.amountPaise else tx.amountPaise, masked, showPlusForPositive = true) },
                showBottomDivider = true
            )
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!card.isArchived) StitchPillButton("Pay card bill", icon = Icons.Filled.Payments, onClick = onPay, modifier = Modifier.fillMaxWidth())
                Text(
                    "OpenFinance opens your payment app. It never moves money itself.",
                    style = StitchTextStyles.bodySm,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StitchTextAction(
                    if (card.isArchived) "Reactivate card" else "Archive card",
                    onClick = onArchive,
                    color = if (card.isArchived) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
