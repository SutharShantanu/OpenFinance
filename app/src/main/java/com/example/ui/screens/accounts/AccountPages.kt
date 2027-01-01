package com.example.ui.screens.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.AccountEngine
import com.example.domain.engine.AccountLedgerEntry
import com.example.domain.engine.AccountMatcher
import com.example.domain.engine.AccountingEngine
import com.example.data.local.entity.TransactionEntity
import com.example.ui.components.StitchSwitchRow
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchAmountInput
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchDropdownField
import com.example.ui.components.StitchFormField
import com.example.ui.components.StitchFormSheet
import com.example.ui.components.StitchGroupLabel
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSectionHeader
import com.example.ui.components.StitchSearchField
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTag
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchTrendLine
import com.example.ui.components.shortLabel
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.activity.DayHeader
import com.example.ui.screens.activity.TransactionDetailPage
import com.example.ui.screens.activity.dayLabel
import com.example.ui.theme.LocalFinancialColors

private fun typeLabel(account: AccountEntity) = AccountType.entries.firstOrNull { it.name == account.type }?.label ?: account.type

private fun balanceSource(account: AccountEntity) = when (account.balanceProvenance) {
    BalanceProvenance.DISCOVERED.name -> "Balance from bank messages"
    BalanceProvenance.RECONCILED.name -> "Balance set earlier"
    BalanceProvenance.MANUAL.name -> "Manual balance"
    else -> "Balance entered by you"
}

/** Where the balance came from and when: the newest of a bank message, a correction and the balance first typed in. */
internal fun balanceNote(account: AccountEntity, transactions: List<TransactionEntity>, messageAt: Long?): String {
    val correctedAt = AccountMatcher.correctedAtMillis(account, transactions)
    val manual = AccountMatcher.keepsManualBalance(account)
    val knownAt = DateUtils.formatFriendlyDateTime(AccountMatcher.balanceKnownAtMillis(account, transactions, messageAt))
    return when {
        correctedAt > (messageAt ?: 0L) -> "Corrected by you, $knownAt" + if (manual) " · stays manual" else ""
        manual -> "Kept manual since $knownAt"
        AccountMatcher.isTyped(account) -> "Entered by you, $knownAt"
        messageAt != null -> "From a bank message, $knownAt"
        else -> balanceSource(account)
    }
}

/** Why the account can't be saved, or null. Bank messages can't tell two accounts with the same bank and digits apart. */
internal fun accountFormError(name: String, bank: String, digits: String, balancePaise: Long?, id: String?, others: List<AccountEntity>): String? = when {
    balancePaise == null -> "Enter the current balance in INR."
    name.isBlank() -> "Give the account a name."
    digits.isNotEmpty() && (digits.length != 4 || !digits.all(Char::isDigit)) -> "Enter exactly the last 4 digits, or leave it empty."
    digits.isNotEmpty() && bank.isBlank() -> "Add the bank name, so messages from other banks can't match these digits."
    digits.isNotEmpty() && others.any { it.id != id && !it.isDeleted && AccountMatcher.isSameAccount(it, bank, digits) } ->
        "You already have a $bank account ending in $digits. Edit that one instead."
    else -> null
}

/** Balance as editable text. Overdrawn accounts keep their minus sign. */
internal fun editableBalance(paise: Long) = (if (paise < 0) "-" else "") + MoneyFormatter.paiseToEditableString(paise)

/** The accounts list, placed inside the settings page that also holds cards and SMS sync. */
internal fun LazyListScope.accountsOverview(
    summaries: List<AccountBalanceSummary>,
    masked: Boolean,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onScanSms: () -> Unit
) {
    val (archived, active) = summaries.partition { it.account.isArchived }
    if (active.isEmpty()) item {
        EmptyStateCard(
            icon = Icons.Filled.AccountBalance,
            title = "No accounts yet",
            subtitle = if (BuildConfig.DIRECT) "Scan your bank SMS to find accounts and balances, or add one yourself." else "Add one yourself, or connect Gmail to read bank statements.",
            primaryActionLabel = if (BuildConfig.DIRECT) "Scan bank SMS" else "Add an account",
            onPrimaryAction = if (BuildConfig.DIRECT) onScanSms else onAdd,
            secondaryActionLabel = if (BuildConfig.DIRECT) "Add an account" else null,
            onSecondaryAction = onAdd,
            modifier = Modifier.testTag("btn_empty_link_sim")
        )
    } else {
        item {
            StitchTonalBand {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Total in accounts", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StitchAmount(active.sumOf { it.balancePaise }, masked, style = StitchTextStyles.displayMobile)
                    Text(
                        if (active.size == 1) "In 1 active account" else "Across ${active.size} active accounts",
                        style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { AccountGroup("Accounts", active, masked, onOpen) }
        item { StitchPillButton("Add bank account", onAdd, Modifier.fillMaxWidth().testTag("account_add"), icon = Icons.Filled.Add) }
    }
    if (archived.isNotEmpty()) item { AccountGroup("Archived, not counted in totals", archived, masked, onOpen) }
}

@Composable
private fun AccountGroup(title: String, accounts: List<AccountBalanceSummary>, masked: Boolean, onOpen: (String) -> Unit) = Column {
    StitchGroupLabel(title)
    accounts.forEach { (account, balance) ->
        StitchListRow(
            title = account.shortLabel(),
            supporting = "${account.institution.ifBlank { typeLabel(account) }} · ${balanceSource(account)}",
            onClick = { onOpen(account.id) },
            showBottomDivider = true,
            modifier = Modifier.testTag("account_row"),
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StitchAmount(balance, masked)
                    StitchChevron()
                }
            }
        )
    }
}

@Composable
internal fun AccountFormSheet(
    existing: AccountEntity?,
    balancePaise: Long,
    accounts: List<AccountEntity>,
    onSave: (AccountEntity, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var balanceText by remember { mutableStateOf(if (existing != null) editableBalance(balancePaise) else "") }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var bank by remember { mutableStateOf(existing?.institution.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: AccountType.SAVINGS.name) }
    var digits by remember { mutableStateOf(existing?.lastFourDigits.orEmpty()) }
    var followsBank by remember { mutableStateOf(existing == null || !AccountMatcher.keepsManualBalance(existing)) }
    var error by remember { mutableStateOf<String?>(null) }
    val entered = MoneyFormatter.parseRupeesToPaise(balanceText)
    StitchFormSheet(title = if (existing == null) "Add bank account" else "Edit account", onDismiss = onDismiss) {
        StitchAmountInput("Current balance (INR)", balanceText, { balanceText = it; error = null }, testTag = "account_balance_input") {
            val delta = if (existing != null && entered != null) entered - balancePaise else 0L
            if (delta != 0L) Text(
                "Adds a ${MoneyFormatter.formatPaise(delta, showPlusSign = true)} correction dated today. Earlier entries don't change.",
                style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StitchFormField("Account name", name, { name = it; error = null }, placeholder = "Salary account", testTag = "account_name_input")
        StitchFormField("Bank name", bank, { bank = it }, placeholder = "HDFC Bank")
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StitchDropdownField("Account type", AccountType.entries.map { it.name to it.label }, type, { type = it }, Modifier.weight(1f))
            StitchFormField(
                "Last 4 digits", digits, { digits = it.filter(Char::isDigit).take(4); error = null }, Modifier.weight(1f), "Optional",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), testTag = "account_digits_input"
            )
        }
        StitchSwitchRow("Update balance from bank messages", followsBank) { followsBank = it }
        Text(
            if (followsBank) "Only messages from this bank about these digits count. The newest balance wins, so an older message never replaces the one you enter."
            else "The balance stays as you set it. Bank messages can still add entries, which move it.",
            style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        error?.let {
            Text(
                it, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("account_error").semantics { liveRegion = LiveRegionMode.Assertive }
            )
        }
        Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StitchPillButton(
                "Cancel", onDismiss, Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface
            )
            StitchPillButton("Save account", {
                // Digits found by an SMS scan can be shorter than four; leave them alone unless edited.
                val checkedDigits = if (digits == existing?.lastFourDigits && bank.trim() == existing.institution) "" else digits
                error = accountFormError(name.trim(), bank.trim(), checkedDigits, entered, existing?.id, accounts)
                if (error == null) {
                    val base = existing ?: AccountEntity(name = name.trim())
                    val source = when {
                        !followsBank -> BalanceProvenance.MANUAL.name
                        AccountMatcher.keepsManualBalance(base) -> BalanceProvenance.CALCULATED.name
                        else -> base.balanceProvenance
                    }
                    onSave(base.copy(balanceProvenance = source, name = name.trim(), institution = bank.trim(), type = type, lastFourDigits = digits), entered!!)
                }
            }, Modifier.weight(1f).testTag("account_save"))
        }
    }
}

private enum class AccountView { DETAILS, LEDGER, HISTORY }

/** One account: details, its ledger, its balance history and the transactions opened from them. */
@Composable
fun AccountScreen(
    accountId: String,
    viewModel: ActivityViewModel,
    onBack: () -> Unit,
    onCheckBalance: (AccountEntity) -> Unit = {},
    onOpenUpi: () -> Unit = {},
    onDialUssd: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val masked = state.prefs.hideBalances
    var view by rememberSaveable(accountId) { mutableStateOf(AccountView.DETAILS) }
    var txId by rememberSaveable(accountId) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(accountId) { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var archiving by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val ledgerScroll = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.statusBanner) {
        state.statusBanner?.let {
            snackbar.showSnackbar(it)
            viewModel.clearBanner()
        }
    }
    val goBack = { if (view == AccountView.DETAILS) onBack() else view = AccountView.DETAILS }
    BackHandler(onBack = goBack)

    val account = state.accounts.firstOrNull { it.id == accountId }
    Scaffold(
        modifier = Modifier.fillMaxSize().testTag("account_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val openTx = txId
            if (openTx != null) {
                TransactionDetailPage(openTx, state, viewModel, onBack = { txId = null })
                return@Column
            }
            StitchSubHeader(
                when {
                    account == null -> "Account"
                    view == AccountView.LEDGER -> "Account ledger"
                    view == AccountView.HISTORY -> "Balance history"
                    else -> account.institution.ifBlank { account.name }
                },
                goBack
            ) {
                if (account != null && view == AccountView.DETAILS) StitchTextAction("Edit", { editing = true }, testTag = "account_edit")
                if (account != null && view == AccountView.LEDGER && !account.isArchived) StitchTextAction("+ Add", { recording = true }, testTag = "account_tx_add")
            }
            if (account == null) return@Column
            val balance = remember(account, state.allTransactions) { AccountingEngine.computeAccountBalancePaise(account, state.allTransactions) }
            val ledger = remember(account, state.allTransactions) { AccountEngine.accountLedgerWithRunningBalances(account, state.allTransactions) }
            val months = remember(account, state.allTransactions) { AccountEngine.monthlyClosingBalances(account, state.allTransactions) }
            val categories = remember(state.categories) { state.categories.associateBy { it.id } }
            when (view) {
                AccountView.DETAILS -> LazyColumn(
                    modifier = Modifier.testTag("account_details"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp)
                ) {
                    item { AccountHead(account, "${account.name}${if (account.isArchived) " · Archived" else ""}", balance, masked, balanceNote(account, state.allTransactions, state.prefs.whatsappBalanceTimestamps[account.id])) }
                    if (months.size > 1) item {
                        StitchTonalBand(modifier = Modifier.padding(top = 20.dp)) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${months.size}-month balance trend", style = StitchTextStyles.labelMd,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
                                    )
                                    StitchTextAction("History", { view = AccountView.HISTORY }, testTag = "account_history")
                                }
                                StitchTrendLine(months.map { it.second }, masked, describe(months))
                            }
                        }
                    }
                    item {
                        StitchSectionHeader(
                            "Recent activity", Modifier.padding(top = 20.dp),
                            actionLabel = "All transactions", onActionClick = { view = AccountView.LEDGER }
                        )
                        StitchHairline()
                        if (ledger.isEmpty()) Text(
                            "No entries in this account yet.", style = StitchTextStyles.bodyMd,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                    items(ledger.take(4), key = { it.transaction.id }) { AccountEntryRow(it, categories, masked, showDate = true) { txId = it.transaction.id } }
                    item {
                        StitchSectionHeader("Account settings", Modifier.padding(top = 20.dp))
                        StitchHairline()
                        StitchKeyValue("Account type", typeLabel(account))
                        StitchKeyValue("Counted in net worth", if (account.isArchived) "No, archived" else "Yes")
                        StitchKeyValue(
                            "Bank message matching",
                            if (account.lastFourDigits.isBlank()) "Off, no digits saved" else "${account.institution.ifBlank { account.name }}, ending in ${account.lastFourDigits}"
                        )
                        StitchKeyValue("Balance updates", if (AccountMatcher.keepsManualBalance(account)) "Only by you" else "Newest bank message or your correction")
                        if (!account.isArchived) {
                            StitchListRow("Check balance with bank", supporting = if (BuildConfig.DIRECT) "Ask the bank by SMS, WhatsApp or missed call" else "Ask the bank by WhatsApp or missed call", onClick = { onCheckBalance(account) }, showBottomDivider = true, trailing = { StitchChevron() })
                            StitchListRow("Check balance in UPI app", onClick = onOpenUpi, showBottomDivider = true, trailing = { StitchChevron() })
                            StitchListRow("Check balance with *99#", onClick = onDialUssd, showBottomDivider = true, trailing = { StitchChevron() })
                        }
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            StitchTextAction(
                                if (account.isArchived) "Reactivate account" else "Archive account",
                                { if (account.isArchived) viewModel.setAccountArchived(account, false) else archiving = true },
                                testTag = "account_archive"
                            )
                            if (ledger.isEmpty()) StitchTextAction("Remove account", { removing = true }, color = MaterialTheme.colorScheme.error, testTag = "account_remove")
                        }
                    }
                }

                AccountView.LEDGER -> {
                    val shown = remember(ledger, query) {
                        ledger.filter { e ->
                            query.isBlank() || listOf(e.transaction.merchant, e.transaction.description, e.transaction.notes).any { it.contains(query.trim(), ignoreCase = true) }
                        }
                    }
                    LazyColumn(
                        state = ledgerScroll,
                        modifier = Modifier.testTag("account_ledger"),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(account.shortLabel(), style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                StitchAmount(balance, masked, style = StitchTextStyles.headlineMd)
                            }
                            StitchSearchField(query, { query = it }, "Search this account")
                        }
                        if (shown.isEmpty()) item {
                            Text(
                                if (ledger.isEmpty()) "No entries in this account yet." else "No entry matches your search.",
                                style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                        shown.groupBy { DateUtils.formatShortDate(it.transaction.timestampMillis) }.forEach { (day, entries) ->
                            item(key = "day_$day") {
                                val at = entries.first().transaction.timestampMillis
                                val thisYear = DateUtils.currentMonthKey().take(4) == DateUtils.monthKeyFromMillis(at).take(4)
                                DayHeader(if (thisYear) dayLabel(at) else day, entries.sumOf { it.signedDeltaPaise }, masked)
                            }
                            items(entries, key = { it.transaction.id }) { AccountEntryRow(it, categories, masked, showDate = false) { txId = it.transaction.id } }
                        }
                    }
                }

                AccountView.HISTORY -> LazyColumn(
                    modifier = Modifier.testTag("account_balance_history"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp)
                ) {
                    item {
                        val change = balance - months.first().second
                        AccountHead(
                            account, account.shortLabel(), balance, masked,
                            if (masked || months.size < 2) balanceSource(account)
                            else "${MoneyFormatter.formatPaise(change, showPlusSign = true)} since the end of ${DateUtils.formatMonthLabel(months.first().first)}",
                            highlight = change > 0 && !masked && months.size > 1
                        )
                        StitchTonalBand(modifier = Modifier.padding(vertical = 20.dp)) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                StitchTrendLine(months.map { it.second }, masked, describe(months))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    months.forEach { StitchTag(DateUtils.formatShortMonth(it.first).substringBefore(' '), MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                        StitchGroupLabel("Monthly closing balances")
                    }
                    items(months.reversed(), key = { it.first }) { (key, paise) ->
                        StitchKeyValue(DateUtils.formatMonthLabel(key) + if (key == DateUtils.currentMonthKey()) " (current)" else "", paise, masked)
                    }
                    item {
                        Text(
                            "Worked out from the entries in OpenFinance. A month with missing entries can differ from your bank statement.",
                            style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                }
            }
            if (editing) AccountFormSheet(
                existing = account, balancePaise = balance, accounts = state.accounts,
                onSave = { updated, newBalance -> viewModel.saveAccount(updated, newBalance); editing = false },
                onDismiss = { editing = false }
            )
        }
    }

    if (recording) TransactionEditorSheet(
        initialTransaction = null,
        accounts = state.accounts,
        creditCards = state.creditCards,
        categories = state.categories,
        recentTransactions = state.allTransactions,
        initialAccountId = accountId,
        hideBalances = masked,
        onSave = { viewModel.saveTransaction(it); recording = false },
        onSaveWithSplits = { tx, splits -> viewModel.saveTransaction(tx, splits); recording = false },
        onDismiss = { recording = false },
        onCreateCategory = viewModel::saveCategory
    )
    if (archiving && account != null) ConfirmDestructiveDialog(
        title = "Archive ${account.name}?",
        message = "It stops counting in your balances and net worth. Its entries are kept, and you can reactivate it anytime.",
        confirmLabel = "Archive",
        onConfirm = { viewModel.setAccountArchived(account, true); archiving = false },
        onDismiss = { archiving = false }
    )
    if (removing && account != null) ConfirmDestructiveDialog(
        title = "Remove ${account.name}?",
        message = "The account has no entries. Its balance leaves your totals.",
        confirmLabel = "Remove",
        onConfirm = { viewModel.removeAccount(account); removing = false; onBack() },
        onDismiss = { removing = false }
    )
}

private fun describe(months: List<Pair<String, Long>>) =
    "Closing balances: " + months.joinToString { "${DateUtils.formatShortMonth(it.first)} ${MoneyFormatter.formatCompactPaise(it.second)}" }

@Composable
private fun AccountHead(account: AccountEntity, title: String, balance: Long, masked: Boolean, note: String, highlight: Boolean = false) =
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (account.lastFourDigits.isNotBlank() && !title.contains(account.lastFourDigits)) StitchTag("•••• ${account.lastFourDigits}", MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StitchAmount(balance, masked, style = StitchTextStyles.displayMobile)
        Text(note, style = StitchTextStyles.bodySm, color = if (highlight) LocalFinancialColors.current.income else MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable
private fun AccountEntryRow(entry: AccountLedgerEntry, categories: Map<String, CategoryEntity>, masked: Boolean, showDate: Boolean, onClick: () -> Unit) {
    val tx = entry.transaction
    val counted = tx.status == TransactionStatus.CONFIRMED.name
    val type = TransactionType.entries.firstOrNull { it.name == tx.type }
    StitchListRow(
        title = tx.merchant.ifBlank { type?.label ?: tx.type },
        supporting = listOfNotNull(
            categories[tx.categoryId]?.name ?: type?.label,
            if (showDate) DateUtils.formatFriendlyDateTime(tx.timestampMillis) else null,
            if (counted) "Balance ${MoneyFormatter.formatPaise(entry.runningBalancePaise, masked)}"
            else "${TransactionStatus.entries.firstOrNull { it.name == tx.status }?.label ?: tx.status}, not in balance"
        ).joinToString(" · "),
        onClick = onClick,
        showBottomDivider = true,
        trailing = {
            // Card spending or pending entries move nothing here yet, so show what was entered in a neutral colour.
            if (entry.signedDeltaPaise != 0L) StitchAmount(entry.signedDeltaPaise, masked, showPlusForPositive = true)
            else StitchAmount(tx.amountPaise, masked, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    )
}
