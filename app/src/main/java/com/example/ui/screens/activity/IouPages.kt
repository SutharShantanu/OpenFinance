package com.example.ui.screens.activity

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.isSettled
import com.example.data.local.entity.remainingPaise
import com.example.domain.engine.IouEngine
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchAmountInput
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchDateField
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFieldPair
import com.example.ui.components.StitchFigure
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchFormSheet
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchOptionalDateField
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchProgressTrack
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.largeText
import com.example.ui.screens.salary.DECIMAL
import com.example.ui.screens.salary.FormButtons
import com.example.ui.screens.salary.FormError
import com.example.ui.screens.salary.Note
import com.example.ui.theme.LocalFinancialColors

private val PersonDebtEntity.lent: Boolean get() = direction == DebtDirection.LENT.name

/** Repayments of [debt] that were recorded with an account, newest first. Others only raise its repaid total. */
internal fun iouRepayments(debt: PersonDebtEntity, transactions: List<TransactionEntity>): List<TransactionEntity> =
    transactions.filter { !it.isDeleted && it.paymentTarget == "iou:${debt.id}" }.sortedByDescending { it.timestampMillis }

private fun statusLine(debt: PersonDebtEntity, masked: Boolean): String {
    val due = debt.dueMillis?.let { (if (it < System.currentTimeMillis() && !debt.isSettled) "Was due " else "Due ") + DateUtils.formatShortDate(it) }
    val repaid = when {
        debt.isSettled -> "Settled"
        debt.settledPaise > 0L -> "${MoneyFormatter.formatPaise(debt.settledPaise, masked)} of ${MoneyFormatter.formatPaise(debt.amountPaise, masked)} repaid"
        else -> "Nothing repaid yet"
    }
    return listOfNotNull(due.takeIf { !debt.isSettled }, repaid).joinToString(" · ")
}

@Composable
internal fun IousTab(state: ActivityUiState, onRecord: (DebtDirection) -> Unit, onOpen: (String) -> Unit) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val sum = remember(state.personDebts) { IouEngine.summarize(state.personDebts) }
    val open = state.personDebts.filter { !it.isSettled }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val shown = when (tab) {
        1 -> open.filter { it.lent }
        2 -> open.filter { !it.lent }
        3 -> state.personDebts.filter { it.isSettled }
        else -> open
    }.sortedBy { it.dueMillis ?: Long.MAX_VALUE }
    LazyColumn(Modifier.fillMaxSize().testTag("ious_page"), contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
        item { StitchSectionHeader("Money lent & borrowed", modifier = Modifier.padding(bottom = 12.dp)) }
        item {
            StitchTonalBand {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val net = sum.netPositionPaise
                    Text(if (net < 0L) "You owe overall" else "Owed to you overall", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StitchAmount(kotlin.math.abs(net), masked, style = StitchTextStyles.displayMobile, color = if (net < 0L) fin.expense else if (net > 0L) fin.income else MaterialTheme.colorScheme.onSurface)
                    Note("${open.size} open" + if (sum.overdueCount > 0) " · ${sum.overdueCount} past the due date" else "")
                    if (largeText()) {
                        StitchFigure("Money lent", sum.totalReceivablePaise, masked)
                        StitchFigure("Money borrowed", sum.totalPayablePaise, masked)
                    } else Row {
                        StitchFigure("Money lent", sum.totalReceivablePaise, masked, Modifier.weight(1f))
                        StitchFigure("Money borrowed", sum.totalPayablePaise, masked, Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            StitchUnderlineTabs(
                listOf(StitchTab("All", "iou_all"), StitchTab("Lent", "iou_lent"), StitchTab("Borrowed", "iou_borrowed"), StitchTab("Settled", "iou_settled")),
                tab, { tab = it }, Modifier.padding(vertical = 12.dp)
            )
        }
        if (shown.isEmpty()) item {
            Column(Modifier.padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (state.personDebts.isEmpty()) "No records yet" else "Nothing here", style = StitchTextStyles.titleMd)
                if (state.personDebts.isEmpty()) Note("Keep track of money you lent to people or borrowed from them, with part repayments and due dates.")
            }
        }
        items(shown, key = { it.id }) { debt ->
            StitchListRow(
                title = debt.personName,
                supporting = (if (debt.lent) "Lent · " else "Borrowed · ") + statusLine(debt, masked),
                onClick = { onOpen(debt.id) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StitchAmount(if (debt.isSettled) debt.amountPaise else debt.remainingPaise, masked, color = if (debt.isSettled) MaterialTheme.colorScheme.onSurfaceVariant else if (debt.lent) fin.income else fin.expense)
                        StitchChevron()
                    }
                },
                showBottomDivider = true
            )
        }
        item {
            StitchFieldPair(
                { StitchPillButton("Record lent", { onRecord(DebtDirection.LENT) }, it.padding(top = 24.dp).testTag("record_lent")) },
                { StitchPillButton("Record borrowed", { onRecord(DebtDirection.BORROWED) }, it.padding(top = 24.dp).testTag("record_borrowed"), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface) }
            )
        }
    }
}

@Composable
internal fun PersonDetailsPage(debt: PersonDebtEntity, state: ActivityUiState, onBack: () -> Unit, onRepay: () -> Unit, onDelete: () -> Unit, onOpenTransaction: (String) -> Unit) {
    val masked = state.prefs.hideBalances
    val fin = LocalFinancialColors.current
    val repayments = remember(debt, state.allTransactions) { iouRepayments(debt, state.allTransactions) }
    val dated = repayments.filter { it.categoryId == "cat_settlement" }.sumOf { it.amountPaise }
    val undated = (debt.settledPaise - dated).coerceAtLeast(0L)
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        StitchSubHeader("Person details", onBack)
        LazyColumn(Modifier.weight(1f).testTag("person_details"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
            item {
                StitchTonalBand {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (debt.lent) "Money lent" else "Money borrowed", style = StitchTextStyles.labelMd, color = if (debt.lent) fin.income else fin.expense, modifier = Modifier.weight(1f))
                            StitchTag(if (debt.isSettled) "Settled" else if (debt.settledPaise > 0L) "Part repaid" else "Open", if (debt.isSettled) fin.income else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(debt.personName, style = StitchTextStyles.headlineMd)
                        StitchAmount(debt.remainingPaise, masked, style = StitchTextStyles.displayMobile, color = if (debt.lent) fin.income else fin.expense)
                        Text("Left of ${MoneyFormatter.formatPaise(debt.amountPaise, masked)}" + (debt.dueMillis?.let { " · Due ${DateUtils.formatShortDate(it)}" } ?: ""), style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StitchProgressTrack(if (debt.amountPaise > 0L) debt.settledPaise.toFloat() / debt.amountPaise else 0f)
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 24.dp)) {
                    StitchGroupLabel("Details")
                    StitchKeyValue("Recorded", DateUtils.formatShortDate(debt.createdAt))
                    StitchKeyValue("Expected repayment", debt.dueMillis?.let(DateUtils::formatShortDate) ?: "Not set")
                    if (debt.note.isNotBlank()) StitchKeyValue("Notes", debt.note)
                    state.allTransactions.firstOrNull { it.id == debt.linkedTransactionId && !it.isDeleted }?.let { tx ->
                        StitchListRow("Original payment", supporting = "${tx.merchant.ifBlank { "Transaction" }} · ${DateUtils.formatShortDate(tx.timestampMillis)}", onClick = { onOpenTransaction(tx.id) }, trailing = { StitchChevron() }, showBottomDivider = true)
                    }
                }
            }
            item { StitchGroupLabel("Settlement history", modifier = Modifier.padding(top = 24.dp)) }
            if (repayments.isEmpty() && undated == 0L) item {
                Text("Nothing repaid yet.", style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
            }
            items(repayments, key = { it.id }) { tx ->
                StitchListRow(
                    title = if (tx.categoryId == "cat_settlement") "Repayment" else "Interest or fee",
                    supporting = DateUtils.formatShortDate(tx.timestampMillis) + (state.accounts.firstOrNull { it.id == (tx.destinationAccountId ?: tx.accountId) }?.let { " · ${it.name}" } ?: ""),
                    onClick = { onOpenTransaction(tx.id) },
                    trailing = { StitchAmount(tx.amountPaise, masked) },
                    showBottomDivider = true
                )
            }
            if (undated > 0L) item {
                StitchListRow("Recorded without an account", supporting = "Only the total is kept, not the dates", trailing = { StitchAmount(undated, masked) }, showBottomDivider = true)
            }
            item {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!debt.isSettled) StitchPillButton("Record repayment", onRepay, Modifier.fillMaxWidth().testTag("record_repayment"), icon = Icons.Filled.Payments)
                    StitchTextAction("Delete record", onDelete, color = MaterialTheme.colorScheme.error, testTag = "delete_iou")
                }
            }
        }
    }
}

@Composable
internal fun RecordIouSheet(
    initialPersonName: String = "",
    initialAmountPaise: Long = 0L,
    initialDirection: DebtDirection = DebtDirection.LENT,
    initialDateMillis: Long = System.currentTimeMillis(),
    linkedTransactionId: String? = null,
    onSave: (person: String, dir: DebtDirection, amountPaise: Long, dueMillis: Long?, linkedTxId: String?, note: String, dateMillis: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var person by remember { mutableStateOf(initialPersonName) }
    var direction by remember { mutableStateOf(initialDirection) }
    var amountText by remember { mutableStateOf(if (initialAmountPaise > 0L) MoneyFormatter.paiseToEditableString(initialAmountPaise) else "") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableLongStateOf(initialDateMillis) }
    var due by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
        val until = due
        when {
            paise == null -> error = "Enter an amount above ₹0."
            person.isBlank() -> error = "Enter the person's name."
            until != null && until < DateUtils.startOfDay(date) -> error = "The repayment date can't be before the date of the record."
            else -> onSave(person, direction, paise, until, linkedTransactionId, note, date)
        }
    }
    StitchFormSheet(title = if (direction == DebtDirection.LENT) "Record lending" else "Record borrowing", onDismiss = onDismiss) {
        StitchAmountInput("Amount (INR)", amountText, { amountText = it; error = null }, "iou_amount")
        StitchFormField("Person", person, { person = it; error = null }, placeholder = "Name", testTag = "iou_person")
        StitchDropdownField("What happened", listOf(DebtDirection.LENT to "I lent money", DebtDirection.BORROWED to "I borrowed money"), direction, { direction = it }, testTag = "iou_direction")
        StitchFieldPair(
            { StitchDateField("Date", date, { t -> date = t; error = null }, it) },
            { StitchOptionalDateField("Expected repayment", due, { t -> due = t; error = null }, it, testTag = "iou_due") }
        )
        StitchFormField("Notes (optional)", note, { note = it }, testTag = "iou_note")
        Note(
            (if (direction == DebtDirection.LENT) "Counts as money owed to you, not as spending." else "Counts as money you owe, not as income.") +
                (if (linkedTransactionId == null) " Your account balances don't change here. If the money went through an account, that payment needs its own entry in Transactions." else " The payment itself is already in your ledger.") +
                " OpenFinance does not send or ask for money."
        )
        FormError(error)
        FormButtons("Save record", ::save, onDismiss)
    }
}

/** [onSave] gets the principal, interest or fee, account, date and note. Without an account only the repaid total changes. */
@Composable
internal fun RecordRepaymentSheet(
    debt: PersonDebtEntity,
    accounts: List<AccountEntity>,
    masked: Boolean,
    onSave: (principal: Long, interest: Long, accountId: String?, dateMillis: Long, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val left = debt.remainingPaise
    var full by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf(MoneyFormatter.paiseToEditableString(left)) }
    var interestText by remember { mutableStateOf("") }
    var account by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
        val interest = if (account == null || interestText.isBlank()) 0L else MoneyFormatter.parseNonNegativeRupeesToPaise(interestText)
        when {
            paise == null || paise > left -> error = "Enter an amount above ₹0 and up to ${MoneyFormatter.formatPaise(left, masked)}."
            interest == null -> error = "Enter a valid interest or fee, or leave it empty."
            else -> onSave(paise, interest, account, date, note.trim())
        }
    }
    StitchFormSheet(title = "Record repayment", onDismiss = onDismiss) {
        StitchAmountInput(
            "Repayment ${if (debt.lent) "from" else "to"} ${debt.personName}", amountText,
            { amountText = it; full = MoneyFormatter.parsePositiveRupeesToPaise(it) == left; error = null }, "repayment_amount"
        ) { Note("${MoneyFormatter.formatPaise(left, masked)} is still open") }
        StitchDropdownField("Settlement", listOf(true to "Full settlement", false to "Part repayment"), full, {
            full = it
            amountText = if (it) MoneyFormatter.paiseToEditableString(left) else ""
            error = null
        }, testTag = "repayment_kind")
        StitchDropdownField(
            if (debt.lent) "Add to account" else "Take from account", listOf<Pair<String?, String>>(null to "Don't change an account") + accounts.map { it.id to it.name },
            account, { account = it }, testTag = "repayment_account"
        )
        if (account != null) {
            StitchFieldPair(
                { StitchDateField("Date", date, { t -> date = t }, it) },
                { StitchFormField("Interest or fee ₹ (optional)", interestText, { t -> interestText = t; error = null }, it, keyboardOptions = DECIMAL, testTag = "repayment_interest") }
            )
            StitchFormField("Notes (optional)", note, { note = it }, testTag = "repayment_note")
            Note("The repayment is added as a transfer, not as ${if (debt.lent) "income" else "spending"}. Only interest or a fee counts as ${if (debt.lent) "income" else "spending"}. If the bank message already added this payment, choose “Don't change an account”.")
        } else Note("Only the open amount changes. Choose an account to also add the payment to your ledger with its date. No money is moved.")
        FormError(error)
        FormButtons("Save repayment", ::save, onDismiss)
    }
}
