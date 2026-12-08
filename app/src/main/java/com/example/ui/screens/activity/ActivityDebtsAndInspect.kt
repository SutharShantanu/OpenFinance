@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.activity

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.security.DecryptedReceipt
import com.example.core.security.ReceiptCryptoManager
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.isSettled
import com.example.data.local.entity.remainingPaise
import com.example.ui.components.AmountText
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.DayBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EncryptedReceiptAndWarrantyBlock(
    receiptUri: String?,
    warrantyUntilMillis: Long?
) {
    val context = LocalContext.current
    var decrypted by remember(receiptUri) { mutableStateOf<DecryptedReceipt?>(null) }

    LaunchedEffect(receiptUri) {
        val currentUri = receiptUri
        decrypted = if (currentUri != null && ReceiptCryptoManager.isEncryptedReceiptUri(currentUri)) {
            withContext(Dispatchers.IO) { ReceiptCryptoManager.loadDecryptedPreview(context, currentUri) }
        } else {
            null
        }
    }

    if (receiptUri.isNullOrBlank() && warrantyUntilMillis == null) return

    Card(
        shape = ExpressiveShapes.CardMedium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!receiptUri.isNullOrBlank()) {
                val preview = decrypted
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (preview != null && !preview.meta.mimeType.contains("pdf", true)) {
                        AsyncImage(
                            model = preview.previewFile,
                            contentDescription = "Encrypted receipt thumbnail",
                            modifier = Modifier.size(56.dp).clip(ExpressiveShapes.CardCompact),
                            contentScale = ContentScale.Crop
                        )
                    } else if (!ReceiptCryptoManager.isEncryptedReceiptUri(receiptUri)) {
                        AsyncImage(
                            model = receiptUri,
                            contentDescription = "Receipt thumbnail",
                            modifier = Modifier.size(56.dp).clip(ExpressiveShapes.CardCompact),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        ExpressiveShapeSeat(
                            seed = receiptUri,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = 44.dp
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preview?.meta?.displayName ?: "Encrypted receipt",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (ReceiptCryptoManager.isEncryptedReceiptUri(receiptUri)) {
                                "Stored encrypted on device"
                            } else {
                                "Receipt attachment"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (preview != null) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    val shareUri = ReceiptCryptoManager.shareableUriForPreviewFile(context, preview.previewFile)
                                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(shareUri, preview.meta.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(viewIntent)
                                }
                            },
                            shapes = appButtonShapes()
                        ) {
                            Text("Open")
                        }
                    }
                }
            }
            if (warrantyUntilMillis != null) {
                val daysLeft = DateUtils.daysUntil(warrantyUntilMillis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = if (daysLeft < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (daysLeft < 0) {
                            "Warranty expired ${DateUtils.formatShortDate(warrantyUntilMillis)}"
                        } else {
                            "Warranty until ${DateUtils.formatShortDate(warrantyUntilMillis)} ($daysLeft days left)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (daysLeft in 0..14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun PersonDebtsTab(
    state: ActivityUiState,
    onAddDebt: () -> Unit,
    onSettleDebt: (PersonDebtEntity) -> Unit,
    onDeleteDebt: (PersonDebtEntity) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val active = state.personDebts.filter { !it.isSettled }
    val settled = state.personDebts.filter { it.isSettled }
    val totalLent = active.filter { it.direction == DebtDirection.LENT.name }.sumOf { it.remainingPaise }
    val totalBorrowed = active.filter { it.direction == DebtDirection.BORROWED.name }.sumOf { it.remainingPaise }
    val netFriend = totalLent - totalBorrowed

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("FRIEND IOUs & DEBTS", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                            AmountText(
                                paise = netFriend,
                                masked = state.prefs.hideBalances,
                                showPlusForPositive = true,
                                style = MaterialTheme.typography.headlineSmallEmphasized
                            )
                        }
                        FilledTonalButton(onClick = onAddDebt, shapes = appButtonShapes()) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add IOU")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = ExpressiveShapes.CardCompact,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("Owed to you", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AmountText(paise = totalLent, masked = state.prefs.hideBalances, color = finColors.income, style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = ExpressiveShapes.CardCompact,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("You owe", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AmountText(paise = totalBorrowed, masked = state.prefs.hideBalances, color = finColors.expense, style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }

        if (state.personDebts.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Group,
                    title = "No person-level IOUs tracked",
                    subtitle = "Track money lent to or borrowed from friends by person with partial settlements and due reminders.",
                    primaryActionLabel = "Log First IOU",
                    onPrimaryAction = onAddDebt
                )
            }
        } else {
            if (active.isNotEmpty()) {
                item { SectionHeader(title = "Open (${active.size})") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                        active.forEachIndexed { idx, debt ->
                            val isLent = debt.direction == DebtDirection.LENT.name
                            val dueSuffix = debt.dueMillis?.let { " · Due ${DateUtils.formatShortDate(it)}" }.orEmpty()
                            val settledSuffix = if (debt.settledPaise > 0L) " · ${MoneyFormatter.formatCompactPaise(debt.settledPaise)} settled" else ""
                            ExpressiveSegmentedItem(
                                index = idx,
                                count = active.size,
                                overline = if (isLent) "OWED BY FRIEND" else "YOU OWE FRIEND",
                                headline = debt.personName,
                                supporting = debt.note.ifBlank { if (isLent) "Receivable" else "Payable" } + settledSuffix + dueSuffix,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AmountText(
                                            paise = debt.remainingPaise,
                                            masked = state.prefs.hideBalances,
                                            color = if (isLent) finColors.income else finColors.expense,
                                            style = MaterialTheme.typography.titleSmallEmphasized
                                        )
                                        FilledTonalButton(onClick = { onSettleDebt(debt) }, shapes = appButtonShapes()) {
                                            Text("Settle")
                                        }
                                    }
                                },
                                onLongClick = { onDeleteDebt(debt) }
                            )
                        }
                    }
                }
            }

            if (settled.isNotEmpty()) {
                item { SectionHeader(title = "Settled (${settled.size})") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                        settled.forEachIndexed { idx, debt ->
                            ExpressiveSegmentedItem(
                                index = idx,
                                count = settled.size,
                                headline = debt.personName,
                                supporting = "Settled · ${MoneyFormatter.formatPaise(debt.amountPaise)}",
                                trailing = { DayBadge("Settled", BadgeTone.Done) },
                                onLongClick = { onDeleteDebt(debt) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddPersonDebtDialog(
    initialPersonName: String = "",
    initialAmountPaise: Long = 0L,
    initialDirection: DebtDirection = DebtDirection.LENT,
    linkedTransactionId: String? = null,
    onSave: (person: String, dir: DebtDirection, amountPaise: Long, dueMillis: Long?, linkedTxId: String?, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var person by remember { mutableStateOf(initialPersonName) }
    var direction by remember { mutableStateOf(initialDirection) }
    var amountText by remember {
        mutableStateOf(if (initialAmountPaise > 0L) MoneyFormatter.paiseToEditableString(initialAmountPaise) else "")
    }
    var note by remember { mutableStateOf("") }
    var dueDays by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("Track Friend IOU", style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveConnectedButtonGroup(
                    options = DebtDirection.entries.map { ConnectedGroupOption(it, if (it == DebtDirection.LENT) "I Lent" else "I Borrowed") },
                    selected = direction,
                    onSelect = { direction = it }
                )
                OutlinedTextField(
                    value = person,
                    onValueChange = { person = it },
                    label = { Text("Person / friend name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (INR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(null to "No due date", 7 to "7 days", 30 to "30 days").forEach { (days, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = dueDays == days,
                            onClick = { dueDays = days },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reason / note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: return@Button
                    val due = dueDays?.let { System.currentTimeMillis() + it * 86_400_000L }
                    onSave(person, direction, paise, due, linkedTransactionId, note)
                },
                enabled = person.isNotBlank() && (MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: 0L) > 0L,
                shapes = appButtonShapes()
            ) {
                Text("Save IOU")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shapes = appButtonShapes()) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun SettlePersonDebtDialog(
    debt: PersonDebtEntity,
    onSettle: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf(MoneyFormatter.paiseToEditableString(debt.remainingPaise)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.Dialog,
        title = { Text("Settle with ${debt.personName}", style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Remaining: ${MoneyFormatter.formatPaise(debt.remainingPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Settlement amount (INR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: return@Button
                    onSettle(paise)
                },
                enabled = (MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: 0L) > 0L,
                shapes = appButtonShapes()
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Record settlement")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shapes = appButtonShapes()) {
                Text("Cancel")
            }
        }
    )
}
