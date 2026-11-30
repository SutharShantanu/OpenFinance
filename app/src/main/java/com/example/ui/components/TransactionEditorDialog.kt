package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.ui.theme.ExpressiveShapes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    initialTransaction: TransactionEntity?,
    initialType: TransactionType = TransactionType.EXPENSE,
    accounts: List<AccountEntity>,
    creditCards: List<CreditCardEntity>,
    categories: List<CategoryEntity>,
    recentTransactions: List<TransactionEntity>,
    onSave: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    val isManualCreation = initialTransaction == null
    val canReclassifyType = initialTransaction != null && initialTransaction.source != TransactionSource.MANUAL.name
    var selectedType by remember {
        mutableStateOf(
            if (isManualCreation) TransactionType.EXPENSE
            else runCatching { TransactionType.valueOf(initialTransaction!!.type) }.getOrDefault(TransactionType.EXPENSE)
        )
    }
    var amountText by remember {
        mutableStateOf(
            initialTransaction?.let { MoneyFormatter.paiseToEditableString(it.amountPaise) }.orEmpty()
        )
    }
    var merchant by remember { mutableStateOf(initialTransaction?.merchant.orEmpty()) }
    var description by remember { mutableStateOf(initialTransaction?.description.orEmpty()) }
    var notes by remember { mutableStateOf(initialTransaction?.notes.orEmpty()) }
    var useCreditCard by remember {
        mutableStateOf(initialTransaction?.creditCardId != null)
    }
    var selectedAccountId by remember {
        mutableStateOf(initialTransaction?.accountId ?: activeAccounts.firstOrNull()?.id)
    }
    var selectedDestAccountId by remember {
        mutableStateOf(
            initialTransaction?.destinationAccountId
                ?: activeAccounts.getOrNull(1)?.id
                ?: activeAccounts.firstOrNull()?.id
        )
    }
    var selectedCardId by remember {
        mutableStateOf(initialTransaction?.creditCardId ?: creditCards.firstOrNull()?.id)
    }
    var isCcBillPayment by remember {
        mutableStateOf(initialTransaction?.isCreditCardBillPayment ?: false)
    }
    var selectedCategoryId by remember {
        mutableStateOf(
            if (initialTransaction != null) initialTransaction.categoryId
            else categories.firstOrNull { !it.isArchived && it.type == "EXPENSE" }?.id
                ?: categories.firstOrNull { !it.isArchived }?.id
        )
    }
    var paymentMethod by remember {
        mutableStateOf(
            initialTransaction?.let { runCatching { PaymentMethod.valueOf(it.paymentMethod) }.getOrNull() }
                ?: PaymentMethod.UPI
        )
    }
    var status by remember {
        mutableStateOf(
            initialTransaction?.let { runCatching { TransactionStatus.valueOf(it.status) }.getOrNull() }
                ?: TransactionStatus.CONFIRMED
        )
    }
    var linkedTxId by remember { mutableStateOf(initialTransaction?.linkedTransactionId) }
    var receiptUri by remember { mutableStateOf(initialTransaction?.receiptUri) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker per Play Policy
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            uri?.let { receiptUri = it.toString() }
        }
    )

    val filteredCategories = remember(categories, selectedType) {
        val wantIncome = selectedType == TransactionType.INCOME || selectedType == TransactionType.REFUND
        categories.filter {
            !it.isArchived && it.type == if (wantIncome) "INCOME" else "EXPENSE"
        }.ifEmpty { categories.filter { !it.isArchived } }
    }

    LaunchedEffect(selectedType, filteredCategories) {
        if (selectedType != TransactionType.TRANSFER &&
            selectedCategoryId != null &&
            filteredCategories.none { it.id == selectedCategoryId }
        ) {
            selectedCategoryId = if (isManualCreation) filteredCategories.firstOrNull()?.id else null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // A half-filled form must not vanish on a stray swipe or scrim tap: only Cancel / Save / back close it.
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden }
        ),
        properties = androidx.compose.material3.ModalBottomSheetProperties(shouldDismissOnClickOutside = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isManualCreation) "Record Expense" else "Edit & Categorize",
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            // Salary credit: open the payslip for the month it pays (same matching as Settings → Salary).
            val context = androidx.compose.ui.platform.LocalContext.current
            val payslip by androidx.compose.runtime.produceState<com.example.platform.drive.SalarySlip?>(null, initialTransaction?.id) {
                val tx = initialTransaction ?: return@produceState
                if (tx.type != TransactionType.INCOME.name) return@produceState
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val slips = com.example.platform.drive.SalarySlips.cached(context)
                    com.example.ui.screens.settings.payMonths(listOf(tx), 0L, slips)
                        .firstOrNull { it.salaryAtMillis == tx.timestampMillis }?.slip
                }
            }
            var viewingSlip by remember { mutableStateOf(false) }
            payslip?.let { slip ->
                androidx.compose.material3.OutlinedButton(onClick = { viewingSlip = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Description, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("View payslip · ${slip.monthKey}")
                }
                if (viewingSlip) SlipViewer(slip, onDismiss = { viewingSlip = false })
            }

            // Manual entries only record Expenses; auto-detected/imported transactions can be reclassified.
            if (canReclassifyType) {
                val allowedTypes = buildList {
                    add(TransactionType.EXPENSE)
                    add(TransactionType.INCOME)
                    add(TransactionType.TRANSFER)
                    add(TransactionType.REFUND)
                    if (selectedType == TransactionType.REVERSAL || selectedType == TransactionType.ADJUSTMENT) {
                        add(selectedType)
                    }
                }
                ExpressiveConnectedButtonGroup(
                    options = allowedTypes.map { t ->
                        ConnectedGroupOption(
                            value = t,
                            label = t.label,
                            testTag = "tx_type_${t.name.lowercase()}"
                        )
                    },
                    selected = selectedType,
                    onSelect = { t ->
                        selectedType = t
                        errorMsg = null
                        if (t == TransactionType.TRANSFER) useCreditCard = false
                    },
                    scrollable = true
                )
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Amount (INR)") },
                prefix = { Text("₹ ") },
                isError = errorMsg != null && MoneyFormatter.parsePositiveRupeesToPaise(amountText) == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input")
            )

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Merchant / Payee") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_merchant_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Account / Card Picker
            if (selectedType == TransactionType.TRANSFER) {
                AccountDropdown(
                    label = "From Account",
                    accounts = activeAccounts,
                    selectedId = selectedAccountId,
                    onSelect = { selectedAccountId = it; errorMsg = null }
                )
                if (creditCards.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = isCcBillPayment,
                                role = Role.Switch,
                                onValueChange = { isCcBillPayment = it; errorMsg = null }
                            )
                    ) {
                        Text("Pay Credit Card Bill?", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isCcBillPayment, onCheckedChange = null)
                    }
                }
                if (isCcBillPayment && creditCards.isNotEmpty()) {
                    CardDropdown(
                        label = "To Credit Card",
                        cards = creditCards,
                        selectedId = selectedCardId,
                        onSelect = { selectedCardId = it; errorMsg = null }
                    )
                } else {
                    AccountDropdown(
                        label = "To Account",
                        accounts = activeAccounts,
                        selectedId = selectedDestAccountId,
                        onSelect = { selectedDestAccountId = it; errorMsg = null }
                    )
                }
            } else {
                if (creditCards.isNotEmpty() &&
                    (selectedType == TransactionType.EXPENSE || selectedType == TransactionType.REFUND)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = useCreditCard,
                                role = Role.Switch,
                                onValueChange = { useCreditCard = it; errorMsg = null }
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Paid via Credit Card?", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useCreditCard, onCheckedChange = null)
                    }
                }
                if (useCreditCard && creditCards.isNotEmpty()) {
                    CardDropdown(
                        label = "Credit Card",
                        cards = creditCards,
                        selectedId = selectedCardId,
                        onSelect = { selectedCardId = it; errorMsg = null }
                    )
                } else if (activeAccounts.isNotEmpty()) {
                    AccountDropdown(
                        label = "Account",
                        accounts = activeAccounts,
                        selectedId = selectedAccountId,
                        onSelect = { selectedAccountId = it; errorMsg = null }
                    )
                }
            }

            if (selectedType != TransactionType.TRANSFER && filteredCategories.isNotEmpty()) {
                Text(
                    text = if (selectedCategoryId == null) "Pick Category (Uncategorized)" else "Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selectedCategoryId == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }

            Text("Payment Method", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = paymentMethod == method,
                        onClick = { paymentMethod = method },
                        label = { Text(method.label) }
                    )
                }
            }

            // Linked transaction picker for Refunds / Reversals
            if ((selectedType == TransactionType.REFUND || selectedType == TransactionType.REVERSAL) &&
                recentTransactions.isNotEmpty()
            ) {
                LinkedTxDropdown(
                    transactions = recentTransactions.take(20),
                    selectedId = linkedTxId,
                    onSelect = { linkedTxId = it; errorMsg = null }
                )
                if (selectedType == TransactionType.REVERSAL) {
                    Text(
                        "Saving a reversal marks the linked original transaction as Reversed and removes it from net totals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = status == TransactionStatus.PENDING,
                            role = Role.Checkbox,
                            onValueChange = {
                                status = if (it) TransactionStatus.PENDING else TransactionStatus.CONFIRMED
                            }
                        )
                        .padding(end = 8.dp)
                ) {
                    Checkbox(
                        checked = status == TransactionStatus.PENDING,
                        onCheckedChange = null
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Mark as Pending", style = MaterialTheme.typography.bodyMedium)
                }

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (receiptUri == null) "Attach Receipt" else "Change Receipt")
                }
            }

            if (!receiptUri.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AsyncImage(
                        model = receiptUri,
                        contentDescription = "Receipt attachment preview",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(ExpressiveShapes.CardCompact),
                        contentScale = ContentScale.Crop
                    )
                    TextButton(onClick = { receiptUri = null }) {
                        Text("Remove Receipt")
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            errorMsg?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                        .testTag("tx_error_text")
                )
            }

            Button(
                onClick = {
                    val paise = MoneyFormatter.parsePositiveRupeesToPaise(amountText)
                    if (paise == null) {
                        errorMsg = "Enter a valid positive amount in INR."
                        return@Button
                    }
                    if (selectedType == TransactionType.TRANSFER) {
                        if (selectedAccountId == null) {
                            errorMsg = "Select a source account for the transfer."
                            return@Button
                        }
                        if (isCcBillPayment) {
                            if (selectedCardId == null) {
                                errorMsg = "Select a credit card to pay."
                                return@Button
                            }
                        } else {
                            if (activeAccounts.size < 2 || selectedDestAccountId == null) {
                                errorMsg = "Add at least two active accounts for an account-to-account transfer."
                                return@Button
                            }
                            if (selectedAccountId == selectedDestAccountId) {
                                errorMsg = "Choose two different accounts for a transfer."
                                return@Button
                            }
                        }
                    } else if (useCreditCard) {
                        if (selectedCardId == null) {
                            errorMsg = "Select a credit card."
                            return@Button
                        }
                    } else if (activeAccounts.isNotEmpty() && selectedAccountId == null) {
                        errorMsg = "Select an account."
                        return@Button
                    }

                    if (selectedType == TransactionType.REVERSAL && recentTransactions.isNotEmpty() && linkedTxId == null) {
                        errorMsg = "Select the original transaction being reversed."
                        return@Button
                    }

                    val finalAccount = if (useCreditCard && selectedType != TransactionType.TRANSFER) {
                        null
                    } else {
                        selectedAccountId
                    }
                    val finalCard = when {
                        selectedType == TransactionType.TRANSFER && isCcBillPayment -> selectedCardId
                        useCreditCard && selectedType != TransactionType.TRANSFER -> selectedCardId
                        else -> null
                    }
                    val finalDest = if (selectedType == TransactionType.TRANSFER && !isCcBillPayment) {
                        selectedDestAccountId
                    } else {
                        null
                    }

                    val entity = (initialTransaction ?: TransactionEntity(amountPaise = paise)).copy(
                        amountPaise = paise,
                        type = selectedType.name,
                        accountId = finalAccount,
                        destinationAccountId = finalDest,
                        creditCardId = finalCard,
                        categoryId = if (selectedType == TransactionType.TRANSFER) null else selectedCategoryId,
                        merchant = merchant.trim().ifBlank { selectedType.label },
                        description = description.trim(),
                        paymentMethod = paymentMethod.name,
                        source = initialTransaction?.source ?: TransactionSource.MANUAL.name,
                        status = if (selectedType == TransactionType.REVERSAL) {
                            TransactionStatus.REVERSED.name
                        } else {
                            status.name
                        },
                        linkedTransactionId = linkedTxId,
                        receiptUri = receiptUri,
                        isReviewed = true,
                        notes = notes.trim(),
                        isCreditCardBillPayment = selectedType == TransactionType.TRANSFER && isCcBillPayment
                    )
                    onSave(entity)
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("tx_save_button")
            ) {
                Text(if (isManualCreation) "Save Expense" else "Update Transaction")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdown(
    label: String,
    accounts: List<AccountEntity>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = accounts.firstOrNull { it.id == selectedId }?.name ?: "Select Account"

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.exposedDropdownSize()) {
            accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(account.name) },
                    onClick = {
                        onSelect(account.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardDropdown(
    label: String,
    cards: List<CreditCardEntity>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedCard = cards.firstOrNull { it.id == selectedId }
    val selectedLabel = selectedCard?.let { "${it.bankName} ${it.nickname} (••${it.lastFourDigits})" }
        ?: "Select Card"

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.exposedDropdownSize()) {
            cards.forEach { card ->
                DropdownMenuItem(
                    text = { Text("${card.bankName} ${card.nickname} (••${card.lastFourDigits})") },
                    onClick = {
                        onSelect(card.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LinkedTxDropdown(
    transactions: List<TransactionEntity>,
    selectedId: String?,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val current = transactions.firstOrNull { it.id == selectedId }
    val label = current?.let { "${it.merchant} (${MoneyFormatter.formatPaise(it.amountPaise)})" }
        ?: "None (Optional)"

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Link to Original Transaction") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.exposedDropdownSize()) {
            DropdownMenuItem(
                text = { Text("None") },
                onClick = { onSelect(null); expanded = false }
            )
            transactions.forEach { tx ->
                DropdownMenuItem(
                    text = { Text("${tx.merchant} • ${MoneyFormatter.formatPaise(tx.amountPaise)}") },
                    onClick = {
                        onSelect(tx.id)
                        expanded = false
                    }
                )
            }
        }
    }
}
