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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.parsedTags
import com.example.domain.engine.RefundMatcher
import com.example.ui.components.CategoryPickerSheet
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchChevron
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchKeyValue
import com.example.ui.components.StitchListRow
import com.example.ui.components.StitchPillButton
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.components.shortLabel
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.rememberHaptics

private fun paymentLinkLabel(target: String): String = when (target.substringBefore(':')) {
    "loan" -> "Loan payment"
    "card" -> "Card bill payment"
    "bill" -> "Recurring bill"
    "iou" -> "Repayment between people"
    else -> "Linked payment"
}

private fun sourceExplanation(source: String): String = when (source) {
    TransactionSource.MANUAL.name -> "You recorded this in the app."
    TransactionSource.SMS_INBOX.name -> "Read on this device from a bank SMS."
    TransactionSource.SMS_PASTE.name -> "Read on this device from text you pasted or a bank alert."
    TransactionSource.NOTIFICATION.name -> "Read on this device from a payment notification."
    TransactionSource.CSV_IMPORT.name -> "Imported from a statement file."
    else -> ""
}

/** One transaction with everything that can be done to it. Shared by Activity and the account pages. */
@Composable
internal fun TransactionDetailPage(
    txId: String,
    state: ActivityUiState,
    viewModel: ActivityViewModel,
    onBack: () -> Unit
) {
    val haptic = rememberHaptics()
    val masked = state.prefs.hideBalances
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var filing by remember { mutableStateOf(false) }
    var trackingIou by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    val tx = state.allTransactions.firstOrNull { it.id == txId }
    Column(modifier = Modifier.fillMaxSize()) {
        StitchSubHeader("Transaction detail", onBack) {
            if (tx != null) StitchTextAction("Edit", { editing = true }, testTag = "tx_detail_edit")
        }
        if (tx == null) return@Column
        val type = TransactionType.entries.firstOrNull { it.name == tx.type }
        val categories = state.categories.associateBy { it.id }
        val splits = state.splitsByTxId[tx.id].orEmpty()
        val accountName = { id: String? -> id?.let { state.accounts.firstOrNull { a -> a.id == it }?.shortLabel() ?: "Removed account" } }
        val cardName = tx.creditCardId?.let { id -> state.creditCards.firstOrNull { it.id == id }?.shortLabel() ?: "Removed card" }
        val statusLabel = TransactionStatus.entries.firstOrNull { it.name == tx.status }?.label ?: tx.status

        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("tx_detail"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 20.dp)) {
                    Text("${type?.label ?: tx.type} · $statusLabel", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StitchAmount(
                        tx.signedPaise(), masked, style = StitchTextStyles.displayMobile,
                        showPlusForPositive = type == TransactionType.INCOME || type == TransactionType.REFUND || type == TransactionType.ADJUSTMENT
                    )
                    Text(tx.merchant.ifBlank { type?.label ?: tx.type }, style = StitchTextStyles.headlineMd)
                    if (tx.description.isNotBlank()) Text(tx.description, style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StitchHairline()
            }
            if (type != TransactionType.ADJUSTMENT && type != TransactionType.REVERSAL) item {
                if (splits.isEmpty()) StitchListRow(
                    title = "Category",
                    titleStyle = StitchTextStyles.bodyMd,
                    onClick = { filing = true },
                    showBottomDivider = true,
                    modifier = Modifier.testTag("tx_detail_category"),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                categories[tx.categoryId]?.name ?: if (type == TransactionType.TRANSFER) "Not needed" else "Pick category",
                                style = StitchTextStyles.labelLg,
                                color = if (tx.needsCategory()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            StitchChevron()
                        }
                    }
                ) else Column {
                    splits.forEach { StitchKeyValue(categories[it.categoryId]?.name ?: "Uncategorized", it.amountPaise, masked) }
                }
            }
            item {
                Column {
                    when {
                        type == TransactionType.TRANSFER -> {
                            StitchKeyValue("From", accountName(tx.accountId) ?: cardName.takeIf { !tx.isCreditCardBillPayment } ?: "Outside your accounts")
                            StitchKeyValue(
                                "To",
                                accountName(tx.destinationAccountId)
                                    ?: (if (tx.isCreditCardBillPayment) cardName ?: "Card bill (card not matched)" else "Outside your accounts")
                            )
                        }
                        cardName != null -> StitchKeyValue("Card", cardName)
                        else -> StitchKeyValue("Account", accountName(tx.accountId) ?: "Not linked")
                    }
                    StitchKeyValue("Date & time", "${DateUtils.formatShortDate(tx.timestampMillis)} · ${DateUtils.formatDateTime(tx.timestampMillis).substringAfter(", ")}")
                    if (type != TransactionType.ADJUSTMENT) StitchKeyValue(
                        "Payment method", PaymentMethod.entries.firstOrNull { it.name == tx.paymentMethod }?.label ?: tx.paymentMethod
                    )
                    tx.paymentTarget?.takeIf { it.isNotBlank() }?.let { StitchKeyValue("Counted as", paymentLinkLabel(it)) }
                    tx.parsedTags().takeIf { it.isNotEmpty() }?.let { tags -> StitchKeyValue("Tags", tags.joinToString(" ") { "#$it" }) }
                    tx.linkedTransactionId?.let { id ->
                        state.allTransactions.firstOrNull { it.id == id }?.let { StitchKeyValue("Original", "${it.merchant} · ${MoneyFormatter.formatPaise(it.amountPaise, masked)}") }
                    }
                    val (refunds, refunded) = RefundMatcher.totalLinkedAgainst(tx.id, state.allTransactions)
                    if (type == TransactionType.EXPENSE && refunds > 0) {
                        StitchKeyValue("Refunded or repaid", refunded, masked)
                        StitchKeyValue("Net cost", (tx.amountPaise - refunded).coerceAtLeast(0L), masked)
                    }
                    if (tx.notes.isNotBlank()) {
                        Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Notes", style = StitchTextStyles.bodyMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(tx.notes, style = StitchTextStyles.bodyMd)
                        }
                        StitchHairline()
                    }
                }
            }
            item {
                Column(modifier = Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    StitchTonalBand {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Transaction source", style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(sourceLabel(tx.source), style = StitchTextStyles.titleMd)
                            sourceExplanation(tx.source).takeIf { it.isNotEmpty() }?.let {
                                Text(it, style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    EncryptedReceiptAndWarrantyBlock(receiptUri = tx.receiptUri, warrantyUntilMillis = tx.warrantyUntilMillis)
                    StitchPillButton("Edit transaction", { editing = true }, Modifier.fillMaxWidth())
                    if (type != TransactionType.ADJUSTMENT) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val soft = MaterialTheme.colorScheme.surfaceContainerHigh
                        val onSoft = MaterialTheme.colorScheme.onSurface
                        StitchPillButton("Duplicate", {
                            haptic(ExpressiveHaptic.Confirm)
                            viewModel.duplicateTransaction(tx)
                            onBack()
                        }, Modifier.weight(1f), containerColor = soft, contentColor = onSoft)
                        StitchPillButton("Track IOU", { trackingIou = true }, Modifier.weight(1f), containerColor = soft, contentColor = onSoft)
                    }
                    StitchTextAction(
                        "Delete transaction", { deleting = true }, Modifier.align(Alignment.CenterHorizontally),
                        color = MaterialTheme.colorScheme.error, testTag = "tx_detail_delete"
                    )
                }
            }
        }
    }
    if (tx == null) return

    if (editing) TransactionEditorSheet(
        initialTransaction = tx,
        accounts = state.accounts,
        creditCards = state.creditCards,
        categories = state.categories,
        recentTransactions = state.allTransactions,
        initialSplits = state.splitsByTxId[tx.id].orEmpty(),
        hideBalances = state.prefs.hideBalances,
        onSave = { viewModel.saveTransaction(it); editing = false },
        onSaveWithSplits = { updated, splits ->
            haptic(ExpressiveHaptic.Confirm)
            viewModel.saveTransaction(updated, splits)
            editing = false
        },
        onDismiss = { editing = false },
        onCreateCategory = viewModel::saveCategory
    )
    if (filing) CategoryPickerSheet(
        categories = state.categories.filter { !it.isArchived },
        selectedId = tx.categoryId,
        noneLabel = "Transfer, not spending or income",
        onSelect = { cat ->
            haptic(ExpressiveHaptic.Confirm)
            viewModel.fileUnder(tx, cat)
            filing = false
        },
        onDismiss = { filing = false }
    )
    if (trackingIou) RecordIouSheet(
        initialPersonName = tx.merchant,
        initialAmountPaise = tx.amountPaise,
        initialDirection = if (tx.type == TransactionType.INCOME.name) DebtDirection.BORROWED else DebtDirection.LENT,
        initialDateMillis = tx.timestampMillis,
        linkedTransactionId = tx.id,
        onSave = { person, dir, amt, due, linkedId, note, date ->
            viewModel.savePersonDebt(person, dir, amt, due, linkedId, note, date)
            trackingIou = false
        },
        onDismiss = { trackingIou = false }
    )
    if (deleting) ConfirmDestructiveDialog(
        title = "Delete transaction?",
        message = "This removes “${tx.merchant.ifBlank { tx.type }}” (${MoneyFormatter.formatPaise(tx.amountPaise, masked)}) and updates your balances and totals.",
        onConfirm = {
            viewModel.deleteTransaction(tx)
            deleting = false
            onBack()
        },
        onDismiss = { deleting = false }
    )
}
