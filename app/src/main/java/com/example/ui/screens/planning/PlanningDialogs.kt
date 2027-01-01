package com.example.ui.screens.planning

import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.LoanEntity
import com.example.domain.engine.installmentDate
import com.example.domain.engine.LoanEmiCalculator
import com.example.ui.components.StitchFormSheet
import com.example.ui.theme.ExpressiveTextStyles

@Composable
internal fun SheetErrorText(errorMsg: String?, testTag: String = "sheet_error_text") {
    if (errorMsg != null) {
        Text(
            text = errorMsg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .semantics { liveRegion = LiveRegionMode.Assertive }
                .testTag(testTag)
        )
    }
}

/** The same month and time on another day, so changing a yearly bill's day keeps its year. */
internal fun Long.withDayOfMonth(day: Int): Long = java.util.Calendar.getInstance().let {
    it.timeInMillis = this
    it.set(java.util.Calendar.DAY_OF_MONTH, day.coerceIn(1, it.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)))
    it.timeInMillis
}

/**
 * "Mark paid" always goes through here: the user picks the real money-out transaction that paid
 * the EMI / bill / card, so nothing is marked paid on faith and nothing is double counted.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun PickPaymentTransactionSheet(
    title: String,
    expectedPaise: Long,
    candidates: List<com.example.data.local.entity.TransactionEntity>,
    hideBalances: Boolean,
    loan: LoanEntity?,
    error: String?,
    onPick: (com.example.data.local.entity.TransactionEntity, Int?) -> Unit,
    onDismiss: () -> Unit,
    /** The EMI to start on; the first unpaid one when null. */
    installment: Int? = null
) {
    val unmatched = remember(loan) { loan?.let { l -> (1..l.tenureMonths).filterNot(l::isInstallmentPaid) }.orEmpty() }
    var number by remember(loan?.id, unmatched) { mutableStateOf(installment?.takeIf { it in unmatched } ?: unmatched.firstOrNull()) }
    var choosing by remember { mutableStateOf(false) }
    var selectedTxId by remember(title, candidates) { mutableStateOf<String?>(null) }
    val due = number?.let { loan?.installmentDate(it) }
    val sorted = remember(candidates, expectedPaise, due) {
        candidates.sortedWith(
            compareBy<com.example.data.local.entity.TransactionEntity> {
                it.type != com.example.data.local.entity.TransactionType.EXPENSE.name &&
                    it.type != com.example.data.local.entity.TransactionType.TRANSFER.name
            }
                .thenBy { kotlin.math.abs(it.amountPaise - expectedPaise) > 100L }
                .thenBy { if (due == null) 0L else kotlin.math.abs(it.timestampMillis - due) }
                .thenByDescending { it.timestampMillis }
        )
    }
    val selectedTx = remember(sorted, selectedTxId) { sorted.firstOrNull { it.id == selectedTxId } }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Which payment was this?", style = MaterialTheme.typography.titleLarge)
            Text(
                "$title · expected ${com.example.core.util.MoneyFormatter.formatPaise(expectedPaise, masked = hideBalances)}. " +
                    "Select any transaction (the amount paid can be more or less than expected).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (loan != null) {
                androidx.compose.foundation.layout.Box {
                    androidx.compose.material3.OutlinedButton(onClick = { choosing = true }, enabled = unmatched.isNotEmpty()) {
                        Text(number?.let { "EMI $it · ${DateUtils.formatShortDate(loan.installmentDate(it))}" } ?: "All installments linked")
                    }
                    androidx.compose.material3.DropdownMenu(choosing, { choosing = false }, modifier = Modifier.heightIn(max = 320.dp)) {
                        unmatched.forEach { n ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("EMI $n · ${DateUtils.formatShortDate(loan.installmentDate(n))}") },
                                onClick = { number = n; choosing = false }
                            )
                        }
                    }
                }
            }
            SheetErrorText(error)
            if (sorted.isEmpty()) {
                Text(
                    if (BuildConfig.DIRECT) "No transactions available yet. Sync bank SMS or import your statement first." else "No transactions available yet. Add one or import your statement first.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(com.example.ui.theme.ListStyle.Segmented.gap)
                ) {
                    items(sorted.size, key = { sorted[it].id }) { i ->
                        val tx = sorted[i]
                        val match = kotlin.math.abs(tx.amountPaise - expectedPaise) <= 100L
                        val isSelected = tx.id == selectedTxId
                        val container = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        val contentColor = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val itemShape = androidx.compose.material3.ListItemDefaults.segmentedShapes(
                            index = i,
                            count = sorted.size
                        ).shape
                        val merchantLabel = tx.merchant.ifBlank { tx.description.ifBlank { "Transaction" } }
                        val meta = buildString {
                            append(com.example.core.util.DateUtils.formatShortDate(tx.timestampMillis))
                            if (match) append(" · amount matches")
                            if (!tx.paymentTarget.isNullOrBlank()) append(" · linked")
                        }
                        Surface(
                            onClick = { selectedTxId = tx.id },
                            shape = itemShape,
                            color = container,
                            contentColor = contentColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        merchantLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        com.example.core.util.MoneyFormatter.formatPaise(tx.amountPaise, masked = hideBalances),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        fontFamily = com.example.ui.theme.MoneyFontFamily,
                                        softWrap = false,
                                        maxLines = 1,
                                        color = when {
                                            isSelected -> contentColor
                                            match -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        val picked = selectedTx ?: return@Button
                        if (loan == null || number != null) onPick(picked, number)
                    },
                    enabled = selectedTx != null && (loan == null || number != null),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                ) {
                    Text(
                        selectedTx?.let {
                            "Link ${com.example.core.util.MoneyFormatter.formatPaise(it.amountPaise, masked = hideBalances)}"
                        } ?: "Select a transaction"
                    )
                }
            }
        }
    }
}

private enum class HistoryKind { Due, Upcoming, Unmatched, Paid, Started }

/** One line of a loan's history. */
private data class LoanHistoryRow(
    val title: String, val detail: String, val millis: Long, val amountPaise: Long, val kind: HistoryKind, val split: String = "", val transactionId: String? = null
)

/**
 * A loan's history: a paid-so-far summary, then a timeline of the next EMI, the ones still to
 * come, every instalment paid (with the bank transaction that paid it when one is linked) and the
 * purchase or disbursal it started from.
 */
@Composable
fun LoanHistorySheet(
    loan: LoanEntity,
    transactions: List<com.example.data.local.entity.TransactionEntity>,
    cards: List<com.example.domain.engine.CreditCardSummary>,
    masked: Boolean,
    onUnlink: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val rows = androidx.compose.runtime.remember(loan, transactions, cards, masked) { loanHistory(loan, transactions, cards, masked) }
    fun money(p: Long) = if (masked) "••••" else MoneyFormatter.formatPaise(p)
    val left = (loan.tenureMonths - loan.paidInstallments).coerceAtLeast(0)
    val sections = listOf(
        "NEXT" to rows.filter { it.kind == HistoryKind.Due },
        "COMING UP" to rows.filter { it.kind == HistoryKind.Upcoming },
        "MISSING PAYMENT MATCH" to rows.filter { it.kind == HistoryKind.Unmatched },
        "PAID" to rows.filter { it.kind == HistoryKind.Paid },
        "HOW IT STARTED" to rows.filter { it.kind == HistoryKind.Started }
    ).filter { it.second.isNotEmpty() }

    StitchFormSheet(title = loan.name, onDismiss = onDismiss, scrollableContent = false) {
        LazyColumn(modifier = Modifier.fillMaxWidth()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(loan.lender, style = MaterialTheme.typography.labelLarge)
                        Text("PAID SO FAR", style = com.example.ui.theme.ExpressiveTextStyles.eyebrow)
                        Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                            Text(money(loan.paidAmountPaise), style = MaterialTheme.typography.headlineMedium, fontFamily = com.example.ui.theme.MoneyFontFamily)
                            Text(
                                "  of ${money(com.example.domain.engine.LoanEmiCalculator.generateSchedule(loan).sumOf { it.emiPaise }.takeIf { it > 0 } ?: (loan.emiAmountPaise * loan.tenureMonths))}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = com.example.ui.theme.MoneyFontFamily,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        com.example.ui.components.ExpressiveWavyProgressBar(
                            progress = loan.paidInstallments / loan.tenureMonths.coerceAtLeast(1).toFloat()
                        )
                        val schedule = androidx.compose.runtime.remember(loan) { com.example.domain.engine.LoanEmiCalculator.generateSchedule(loan) }
                        if (schedule.isNotEmpty()) Text(
                            "Principal ${money(loan.originalPrincipalPaise)} + interest ${money(schedule.sumOf { it.interestComponentPaise })}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = com.example.ui.theme.MoneyFontFamily
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SummaryChip("${loan.paidInstallments}/${loan.tenureMonths} paid")
                            SummaryChip(if (left == 0) "Closed" else "$left left")
                            SummaryChip("Ends ${java.text.SimpleDateFormat("MMM yyyy", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                                .format(java.util.Date(DateUtils.addMonths(loan.startDateMillis, loan.tenureMonths - 1)))}")
                        }
                    }
                }
            }
            sections.forEach { (header, list) ->
                item {
                    Text(
                        header,
                        style = com.example.ui.theme.ExpressiveTextStyles.eyebrow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                    )
                }
                items(
                    count = list.size,
                    key = { idx -> "${header}_${idx}_${list[idx].title}_${list[idx].millis}_${list[idx].transactionId.orEmpty()}" }
                ) { idx -> TimelineRow(list[idx], isLast = idx == list.lastIndex, amount = money(list[idx].amountPaise), onUnlink = onUnlink) }
            }
        }
    }
}

@Composable
private fun SummaryChip(text: String) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
        Text(text, style = MaterialTheme.typography.labelMedium, fontFamily = com.example.ui.theme.MoneyFontFamily, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Timeline entry: a status dot (with a line to the next entry) and the instalment's details. */
@Composable
private fun TimelineRow(r: LoanHistoryRow, isLast: Boolean, amount: String, onUnlink: (String) -> Unit) {
    val style: Triple<androidx.compose.ui.graphics.vector.ImageVector, androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> = when (r.kind) {
        HistoryKind.Paid -> Triple(androidx.compose.material.icons.Icons.Filled.Check, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
        HistoryKind.Unmatched, HistoryKind.Due -> Triple(androidx.compose.material.icons.Icons.Filled.Schedule, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary)
        HistoryKind.Upcoming -> Triple(androidx.compose.material.icons.Icons.Filled.Event, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
        HistoryKind.Started -> Triple(androidx.compose.material.icons.Icons.Filled.ShoppingBag, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
    }
    val (icon, bg, fg) = style
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.width(36.dp)) {
            Surface(shape = CircleShape, color = bg, contentColor = fg, modifier = Modifier.size(32.dp)) {
                androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            if (!isLast) androidx.compose.foundation.layout.Box(
                Modifier.width(2.dp).weight(1f).background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
        Row(
            Modifier.weight(1f).padding(start = 12.dp, bottom = if (isLast) 0.dp else 16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.Top
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleSmall)
                Text(DateUtils.formatShortDate(r.millis), style = MaterialTheme.typography.bodySmall, fontFamily = com.example.ui.theme.MoneyFontFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (r.detail.isNotBlank()) Text(r.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                r.transactionId?.let { id -> androidx.compose.material3.TextButton(onClick = { onUnlink(id) }) { Text("Unlink payment") } }
                if (r.split.isNotBlank()) Text(r.split, style = MaterialTheme.typography.bodySmall, fontFamily = com.example.ui.theme.MoneyFontFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(amount, style = MaterialTheme.typography.titleSmall, fontFamily = com.example.ui.theme.MoneyFontFamily)
        }
    }
}

private fun loanHistory(
    loan: LoanEntity,
    transactions: List<com.example.data.local.entity.TransactionEntity>,
    cards: List<com.example.domain.engine.CreditCardSummary>,
    masked: Boolean
): List<LoanHistoryRow> {
    val live = transactions.filter { !it.isDeleted }
    val schedule = com.example.domain.engine.LoanEmiCalculator.generateSchedule(loan)
    fun split(i: Int) = schedule.getOrNull(i - 1)?.let {
        if (masked) "Principal •••• · Interest ••••"
        else "Principal ${MoneyFormatter.formatPaise(it.principalComponentPaise)} · Interest ${MoneyFormatter.formatPaise(it.interestComponentPaise)}"
    }.orEmpty()
    val day = 86_400_000L
    val card = cards.firstOrNull { loan.lender.endsWith("••${it.card.lastFourDigits}") }
    // Card EMIs fall on their booking day (or the statement day); other loans on their payment day.
    val billedOn = card?.let { "Billed on ${it.card.bankName} ••${it.card.lastFourDigits}" }
    val rows = mutableListOf<LoanHistoryRow>()
    val today = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    var nextShown = false
    for (n in 1..loan.tenureMonths) {
        val due = loan.installmentDate(n)
        val tx = loan.installmentPayments?.get(n)
        val kind = when {
            loan.isInstallmentPaid(n) -> HistoryKind.Paid
            due < today -> HistoryKind.Unmatched
            nextShown -> HistoryKind.Upcoming
            else -> HistoryKind.Due.also { nextShown = true }
        }
        val detail = when {
            tx != null -> "Paid via ${tx.merchant.ifBlank { "bank debit" }} · due ${DateUtils.formatDayMonth(due)}"
            billedOn != null -> billedOn
            kind == HistoryKind.Unmatched -> "No linked debit"
            else -> ""
        }
        rows += LoanHistoryRow("EMI $n of ${loan.tenureMonths}", detail, tx?.timestampMillis ?: due,
            tx?.amountPaise ?: loan.emiAmountPaise, kind, split(n), tx?.id)
    }
    // Where it started: the card purchase converted to EMI (amount within Rs 100, within 60 days of booking).
    val origin = if (card != null) live.filter {
        it.creditCardId == card.card.id && kotlin.math.abs(it.amountPaise - loan.originalPrincipalPaise) <= 10_000 &&
            kotlin.math.abs(it.timestampMillis - loan.startDateMillis) <= 60 * day
    }.minByOrNull { kotlin.math.abs(it.amountPaise - loan.originalPrincipalPaise) } else null
    rows += if (origin != null) LoanHistoryRow("Purchase converted to EMI", origin.merchant, origin.timestampMillis, origin.amountPaise, HistoryKind.Started)
    else LoanHistoryRow(if (card != null) "EMI booked" else "Loan started", loan.lender, loan.startDateMillis, loan.originalPrincipalPaise, HistoryKind.Started)
    return rows
}
