package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.security.DecryptedReceipt
import com.example.core.security.ReceiptCryptoManager
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.parsedTags
import com.example.ui.theme.ExpressiveShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class DraftSplitLine(
    val id: String = java.util.UUID.randomUUID().toString(),
    val categoryId: String?,
    val amountRupees: String
)

private val SUGGESTED_TAGS = listOf("work", "reimbursable", "tax-deductible", "travel", "family", "warranty")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    initialTransaction: TransactionEntity?,
    initialType: TransactionType = TransactionType.EXPENSE,
    accounts: List<AccountEntity>,
    creditCards: List<CreditCardEntity>,
    categories: List<CategoryEntity>,
    recentTransactions: List<TransactionEntity>,
    onSave: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit,
    initialSplits: List<TransactionSplitEntity> = emptyList(),
    onSaveWithSplits: ((TransactionEntity, List<TransactionSplitEntity>) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    val isManualCreation = initialTransaction == null
    val canReclassifyType = initialTransaction != null && initialTransaction.source != TransactionSource.MANUAL.name
    var selectedType by remember {
        mutableStateOf(
            if (isManualCreation) initialType
            else initialTransaction?.let { runCatching { TransactionType.valueOf(it.type) }.getOrNull() } ?: initialType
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
    var decryptedPreview by remember { mutableStateOf<DecryptedReceipt?>(null) }
    var tags by remember { mutableStateOf(initialTransaction?.parsedTags().orEmpty()) }
    var customTagText by remember { mutableStateOf("") }
    var warrantyUntilMillis by remember { mutableStateOf(initialTransaction?.warrantyUntilMillis) }
    var splitEnabled by remember { mutableStateOf(initialSplits.isNotEmpty()) }
    var splitLines by remember {
        mutableStateOf<List<DraftSplitLine>>(
            if (initialSplits.isNotEmpty()) {
                initialSplits.map { DraftSplitLine(it.id, it.categoryId, MoneyFormatter.paiseToEditableString(it.amountPaise)) }
            } else {
                emptyList()
            }
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(receiptUri) {
        val current = receiptUri
        decryptedPreview = if (current != null && ReceiptCryptoManager.isEncryptedReceiptUri(current)) {
            withContext(Dispatchers.IO) { ReceiptCryptoManager.loadDecryptedPreview(context, current) }
        } else {
            null
        }
    }

    fun attachEncryptedUri(source: Uri) {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { ReceiptCryptoManager.importFromUri(context, source) }
            }.onSuccess { encryptedScheme ->
                receiptUri = encryptedScheme
                errorMsg = null
            }.onFailure { err ->
                errorMsg = err.message ?: "Could not encrypt attachment."
            }
        }
    }

    // Zero-permission Android Photo Picker per Play Policy; bytes copied & encrypted into app storage
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? -> uri?.let(::attachEncryptedUri) }
    )
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? -> uri?.let(::attachEncryptedUri) }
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
                label = { Text("Merchant / payee") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_merchant_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Account / Card Picker
            if (selectedType == TransactionType.TRANSFER) {
                AccountDropdown(
                    label = "From account",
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
                        Text("Pay credit card bill?", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isCcBillPayment, onCheckedChange = null)
                    }
                }
                if (isCcBillPayment && creditCards.isNotEmpty()) {
                    CardDropdown(
                        label = "To credit card",
                        cards = creditCards,
                        selectedId = selectedCardId,
                        onSelect = { selectedCardId = it; errorMsg = null }
                    )
                } else {
                    AccountDropdown(
                        label = "To account",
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
                        Text("Paid via credit card?", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = useCreditCard, onCheckedChange = null)
                    }
                }
                if (useCreditCard && creditCards.isNotEmpty()) {
                    CardDropdown(
                        label = "Credit card",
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
                if (onSaveWithSplits != null && (selectedType == TransactionType.EXPENSE || selectedType == TransactionType.INCOME)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Split across categories", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = splitEnabled,
                            onCheckedChange = { enabled ->
                                splitEnabled = enabled
                                if (enabled && splitLines.isEmpty()) {
                                    val totalP = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: 0L
                                    val half = totalP / 2L
                                    val firstCat = selectedCategoryId ?: filteredCategories.firstOrNull()?.id
                                    val secondCat = filteredCategories.firstOrNull { it.id != firstCat }?.id ?: firstCat
                                    splitLines = listOf(
                                        DraftSplitLine(categoryId = firstCat, amountRupees = if (half > 0) MoneyFormatter.paiseToEditableString(half) else ""),
                                        DraftSplitLine(categoryId = secondCat, amountRupees = if (totalP - half > 0) MoneyFormatter.paiseToEditableString(totalP - half) else "")
                                    )
                                }
                            }
                        )
                    }
                    if (splitEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            splitLines.forEachIndexed { idx, line ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var catOpen by remember { mutableStateOf(false) }
                                    val catName = categories.firstOrNull { it.id == line.categoryId }?.name ?: "Category"
                                    ExposedDropdownMenuBox(
                                        expanded = catOpen,
                                        onExpandedChange = { catOpen = !catOpen },
                                        modifier = Modifier.weight(1.2f)
                                    ) {
                                        OutlinedTextField(
                                            value = catName,
                                            onValueChange = {},
                                            readOnly = true,
                                            singleLine = true,
                                            label = { Text("Split ${idx + 1}") },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catOpen) },
                                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                                        )
                                        DropdownMenu(expanded = catOpen, onDismissRequest = { catOpen = false }) {
                                            filteredCategories.forEach { cat ->
                                                DropdownMenuItem(
                                                    text = { Text(cat.name) },
                                                    onClick = {
                                                        splitLines = splitLines.toMutableList().also { it[idx] = line.copy(categoryId = cat.id) }
                                                        catOpen = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = line.amountRupees,
                                        onValueChange = { txt ->
                                            splitLines = splitLines.toMutableList().also { it[idx] = line.copy(amountRupees = txt) }
                                        },
                                        label = { Text("INR") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    if (splitLines.size > 2) {
                                        IconButton(onClick = { splitLines = splitLines.filterIndexed { i, _ -> i != idx } }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Remove split")
                                        }
                                    }
                                }
                            }
                            if (splitLines.size < 5) {
                                TextButton(onClick = {
                                    val totalP = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: 0L
                                    val assigned = splitLines.sumOf { MoneyFormatter.parseNonNegativeRupeesToPaise(it.amountRupees) ?: 0L }
                                    val rem = (totalP - assigned).coerceAtLeast(0L)
                                    splitLines = splitLines + DraftSplitLine(
                                        categoryId = filteredCategories.firstOrNull()?.id,
                                        amountRupees = if (rem > 0L) MoneyFormatter.paiseToEditableString(rem) else ""
                                    )
                                }) {
                                    Text("+ Add split line")
                                }
                            }
                        }
                    }
                }
            }

            Text("Payment method", style = MaterialTheme.typography.labelLarge)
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

            // Linked transaction picker for Refunds / Reversals + smart matching chips
            if ((selectedType == TransactionType.REFUND || selectedType == TransactionType.REVERSAL) &&
                recentTransactions.isNotEmpty()
            ) {
                val ts = initialTransaction?.timestampMillis ?: System.currentTimeMillis()
                val previewTx = remember(merchant, amountText, ts, initialTransaction?.id) {
                    TransactionEntity(
                        id = initialTransaction?.id ?: "draft",
                        type = selectedType.name,
                        amountPaise = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: 0L,
                        merchant = merchant,
                        timestampMillis = ts
                    )
                }
                val suggestions = remember(previewTx.merchant, previewTx.amountPaise, recentTransactions) {
                    com.example.domain.engine.RefundMatcher.suggestOriginalExpenses(previewTx, recentTransactions)
                }
                if (suggestions.isNotEmpty() && linkedTxId == null) {
                    Text(
                        "Suggested original spends",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { s ->
                            FilterChip(
                                selected = linkedTxId == s.expense.id,
                                onClick = { linkedTxId = s.expense.id; errorMsg = null },
                                label = {
                                    Text("${s.expense.merchant} · ${MoneyFormatter.formatCompactPaise(s.expense.amountPaise)} (${s.reason})")
                                }
                            )
                        }
                    }
                }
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

            // Net cost summary when an expense has linked refunds / friend repayments
            if (selectedType == TransactionType.EXPENSE && initialTransaction != null) {
                val (linkedCount, linkedPaise) = remember(initialTransaction.id, recentTransactions) {
                    com.example.domain.engine.RefundMatcher.totalLinkedAgainst(initialTransaction.id, recentTransactions)
                }
                if (linkedCount > 0) {
                    val gross = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: initialTransaction.amountPaise
                    val net = (gross - linkedPaise).coerceAtLeast(0L)
                    androidx.compose.material3.Surface(
                        shape = ExpressiveShapes.CardCompact,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Gross ${MoneyFormatter.formatPaise(gross)} − $linkedCount linked refund/repayment(s) ${MoneyFormatter.formatPaise(linkedPaise)} = Net ${MoneyFormatter.formatPaise(net)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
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
                    Text("Mark as pending", style = MaterialTheme.typography.bodyMedium)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (receiptUri == null) "Receipt" else "Replace")
                    }
                    OutlinedButton(
                        onClick = {
                            docPickerLauncher.launch(arrayOf("image/*", "application/pdf"))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("PDF")
                    }
                }
            }

            if (!receiptUri.isNullOrBlank()) {
                val preview = decryptedPreview
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (preview != null && !preview.meta.mimeType.contains("pdf", true)) {
                        AsyncImage(
                            model = preview.previewFile,
                            contentDescription = "Encrypted receipt preview",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(ExpressiveShapes.CardCompact),
                            contentScale = ContentScale.Crop
                        )
                    } else if (!ReceiptCryptoManager.isEncryptedReceiptUri(receiptUri)) {
                        AsyncImage(
                            model = receiptUri,
                            contentDescription = "Receipt attachment preview",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(ExpressiveShapes.CardCompact),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preview?.meta?.displayName ?: "Encrypted receipt",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (ReceiptCryptoManager.isEncryptedReceiptUri(receiptUri)) "Encrypted on device" else "Attached receipt",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (preview != null) {
                        TextButton(onClick = {
                            runCatching {
                                val shareUri = ReceiptCryptoManager.shareableUriForPreviewFile(context, preview.previewFile)
                                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(shareUri, preview.meta.mimeType)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(viewIntent)
                            }
                        }) {
                            Text("View")
                        }
                    }
                    TextButton(onClick = {
                        ReceiptCryptoManager.deleteEncryptedReceipt(context, receiptUri)
                        receiptUri = null
                    }) {
                        Text("Remove")
                    }
                }
            }

            Text("Tags", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (SUGGESTED_TAGS + tags).distinct().forEach { tag ->
                    val selected = tag in tags
                    FilterChip(
                        selected = selected,
                        onClick = {
                            tags = if (selected) tags - tag else tags + tag
                        },
                        label = { Text("#$tag") }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customTagText,
                    onValueChange = { customTagText = it },
                    label = { Text("Custom tag") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    val clean = customTagText.trim().lowercase().removePrefix("#").replace(",", "")
                    if (clean.isNotEmpty() && clean !in tags) {
                        tags = tags + clean
                    }
                    customTagText = ""
                }) {
                    Text("Add")
                }
            }

            if (selectedType == TransactionType.EXPENSE) {
                Text("Warranty reminder", style = MaterialTheme.typography.labelLarge)
                val baseMillis = initialTransaction?.timestampMillis ?: System.currentTimeMillis()
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "None", 6 to "6 mo", 12 to "1 yr", 24 to "2 yr", 36 to "3 yr").forEach { (months, label) ->
                        val targetMillis = if (months == 0) null else DateUtils.addMonths(baseMillis, months)
                        val selected = if (months == 0) {
                            warrantyUntilMillis == null
                        } else {
                            warrantyUntilMillis != null && kotlin.math.abs((warrantyUntilMillis ?: 0L) - (targetMillis ?: 0L)) < 3L * 86_400_000L
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { warrantyUntilMillis = targetMillis },
                            label = { Text(label) }
                        )
                    }
                }
                warrantyUntilMillis?.let { until ->
                    Text(
                        "Protected until ${DateUtils.formatShortDate(until)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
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

                    val resolvedSplits = if (splitEnabled && selectedType != TransactionType.TRANSFER) {
                        val built = splitLines.mapNotNull { line ->
                            val linePaise = MoneyFormatter.parsePositiveRupeesToPaise(line.amountRupees) ?: return@mapNotNull null
                            TransactionSplitEntity(
                                id = line.id,
                                transactionId = initialTransaction?.id ?: "",
                                categoryId = line.categoryId,
                                amountPaise = linePaise
                            )
                        }
                        if (built.size != splitLines.size) {
                            errorMsg = "Every split line must have a positive INR amount."
                            return@Button
                        }
                        if (built.sumOf { it.amountPaise } != paise) {
                            errorMsg = "Split amounts must total ${MoneyFormatter.formatPaise(paise)}."
                            return@Button
                        }
                        built
                    } else {
                        emptyList()
                    }

                    val entity = (initialTransaction ?: TransactionEntity(amountPaise = paise)).copy(
                        amountPaise = paise,
                        type = selectedType.name,
                        accountId = finalAccount,
                        destinationAccountId = finalDest,
                        creditCardId = finalCard,
                        categoryId = if (selectedType == TransactionType.TRANSFER) null else (resolvedSplits.firstOrNull()?.categoryId ?: selectedCategoryId),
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
                        isCreditCardBillPayment = selectedType == TransactionType.TRANSFER && isCcBillPayment,
                        tagsCsv = tags.joinToString(","),
                        warrantyUntilMillis = if (selectedType == TransactionType.EXPENSE) warrantyUntilMillis else null
                    )
                    val validation = com.example.domain.engine.LedgerValidator.validateTransaction(entity)
                    if (validation is com.example.domain.engine.LedgerValidationResult.Invalid) {
                        errorMsg = validation.message
                        return@Button
                    }
                    if (onSaveWithSplits != null) {
                        onSaveWithSplits(entity, resolvedSplits)
                    } else {
                        onSave(entity)
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("tx_save_button")
            ) {
                Text(if (isManualCreation) "Save ${selectedType.label}" else "Update Transaction")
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
            label = { Text("Link to original transaction") },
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
