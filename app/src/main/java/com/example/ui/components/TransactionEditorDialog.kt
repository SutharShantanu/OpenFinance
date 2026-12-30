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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.local.entity.CategoryType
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

/** Records a new transaction, or edits [initialTransaction] without touching the links the user leaves alone. */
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
    onSaveWithSplits: ((TransactionEntity, List<TransactionSplitEntity>) -> Unit)? = null,
    initialAccountId: String? = null,
    hideBalances: Boolean = true,
    onCreateCategory: ((String, CategoryType) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val creating = initialTransaction == null
    val types = remember { selectableTypes(initialTransaction) }
    val activeAccounts = accounts.filter { !it.isArchived }
    var type by remember { mutableStateOf(initialTransaction?.let(::typeOf) ?: initialType) }
    val amountLocked = type == TransactionType.ADJUSTMENT
    var amountText by remember { mutableStateOf(initialTransaction?.let { MoneyFormatter.paiseToEditableString(it.amountPaise) }.orEmpty()) }
    var merchant by remember { mutableStateOf(initialTransaction?.merchant.orEmpty()) }
    var description by remember { mutableStateOf(initialTransaction?.description.orEmpty()) }
    var notes by remember { mutableStateOf(initialTransaction?.notes.orEmpty()) }
    var timestampMillis by remember { mutableStateOf(initialTransaction?.timestampMillis ?: System.currentTimeMillis()) }
    var ends by remember {
        val first = (activeAccounts.firstOrNull { it.id == initialAccountId } ?: activeAccounts.firstOrNull())?.let { accountKey(it.id) }
            ?: creditCards.firstOrNull { !it.isArchived }?.let { cardKey(it.id) } ?: NOT_LINKED
        mutableStateOf(
            initialTransaction?.let(::endsOf) ?: endsAfterTypeChange(MoneyEnds(first), TransactionType.EXPENSE, initialType)
        )
    }
    var categoryId by remember {
        mutableStateOf(
            if (initialTransaction != null) initialTransaction.categoryId
            else if (initialType == TransactionType.TRANSFER) null
            else categoriesFor(initialType, categories).firstOrNull()?.id
        )
    }
    var paymentMethod by remember {
        mutableStateOf(PaymentMethod.entries.firstOrNull { it.name == initialTransaction?.paymentMethod } ?: PaymentMethod.UPI)
    }
    var status by remember {
        mutableStateOf(TransactionStatus.entries.firstOrNull { it.name == initialTransaction?.status } ?: TransactionStatus.CONFIRMED)
    }
    var linkedTxId by remember { mutableStateOf(initialTransaction?.linkedTransactionId) }
    var receiptUri by remember { mutableStateOf(initialTransaction?.receiptUri) }
    val attachedHere = remember { mutableListOf<String>() }
    var decryptedPreview by remember { mutableStateOf<DecryptedReceipt?>(null) }
    var tags by remember { mutableStateOf(initialTransaction?.parsedTags().orEmpty()) }
    var customTagText by remember { mutableStateOf("") }
    var warrantyUntilMillis by remember { mutableStateOf(initialTransaction?.warrantyUntilMillis) }
    var splitEnabled by remember { mutableStateOf(initialSplits.isNotEmpty()) }
    var splitLines by remember {
        mutableStateOf(initialSplits.map { DraftSplitLine(it.id, it.categoryId, MoneyFormatter.paiseToEditableString(it.amountPaise)) })
    }
    var pickingCategory by remember { mutableStateOf(false) }
    var showMore by remember {
        mutableStateOf(
            initialTransaction?.let {
                it.description.isNotBlank() || it.receiptUri != null || it.tagsCsv.isNotBlank() || it.warrantyUntilMillis != null || it.status == TransactionStatus.PENDING.name
            } ?: false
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
                attachedHere += encryptedScheme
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

    /** Deletes receipt files this form no longer needs. A file another entry still uses (a duplicate, say) stays. */
    fun discardReceipts(keep: String?, candidates: List<String?>) = candidates.filterNotNull().distinct()
        .filter { uri -> uri != keep && recentTransactions.none { it.id != initialTransaction?.id && it.receiptUri == uri } }
        .forEach { ReceiptCryptoManager.deleteEncryptedReceipt(context, it) }

    val cancel = {
        discardReceipts(keep = initialTransaction?.receiptUri, candidates = attachedHere)
        onDismiss()
    }
    val filteredCategories = remember(categories, type) { categoriesFor(type, categories) }
    val canSplit = onSaveWithSplits != null && type != TransactionType.TRANSFER &&
        (splitEnabled || type == TransactionType.EXPENSE || type == TransactionType.INCOME)

    fun save() {
        val paise = if (amountLocked) initialTransaction!!.amountPaise else MoneyFormatter.parsePositiveRupeesToPaise(amountText)
        if (paise == null) {
            errorMsg = "Enter a valid positive amount in INR."
            return
        }
        endsError(type, ends, initialTransaction)?.let { errorMsg = it; return }
        if (type == TransactionType.REVERSAL && recentTransactions.isNotEmpty() && linkedTxId == null) {
            errorMsg = "Select the original transaction being reversed."
            return
        }
        val splits = if (splitEnabled && type != TransactionType.TRANSFER) splitLines.map { line ->
            val linePaise = MoneyFormatter.parsePositiveRupeesToPaise(line.amountRupees)
            if (linePaise == null) {
                errorMsg = "Every split line must have a positive INR amount."
                return
            }
            TransactionSplitEntity(id = line.id, transactionId = initialTransaction?.id ?: "", categoryId = line.categoryId, amountPaise = linePaise)
        } else emptyList()
        if (splits.isNotEmpty() && splits.sumOf { it.amountPaise } != paise) {
            errorMsg = "Split amounts must total ${MoneyFormatter.formatPaise(paise)}."
            return
        }
        val entity = (initialTransaction ?: TransactionEntity(amountPaise = paise)).copy(
            amountPaise = paise,
            timestampMillis = timestampMillis,
            type = type.name,
            categoryId = splits.firstOrNull()?.categoryId ?: categoryId,
            merchant = merchant.trim().ifBlank { type.label },
            description = description.trim(),
            paymentMethod = paymentMethod.name,
            status = if (type == TransactionType.REVERSAL) TransactionStatus.REVERSED.name else status.name,
            linkedTransactionId = linkedTxId,
            receiptUri = receiptUri,
            isReviewed = true,
            notes = notes.trim(),
            tagsCsv = tags.joinToString(","),
            warrantyUntilMillis = if (type == TransactionType.EXPENSE) warrantyUntilMillis else null
        ).withEnds(type, ends, initialTransaction)
        val validation = com.example.domain.engine.LedgerValidator.validateTransaction(entity)
        if (validation is com.example.domain.engine.LedgerValidationResult.Invalid) {
            errorMsg = validation.message
            return
        }
        discardReceipts(keep = receiptUri, candidates = attachedHere + initialTransaction?.receiptUri)
        if (onSaveWithSplits != null) onSaveWithSplits(entity, splits) else onSave(entity)
    }

    StitchFormSheet(title = if (creating) "Record transaction" else "Edit transaction", onDismiss = cancel) {
        if (types.isNotEmpty()) StitchUnderlineTabs(
            tabs = types.map { StitchTab(it.label, "tx_type_${it.name.lowercase()}") },
            selectedIndex = types.indexOf(type),
            onSelect = { index ->
                val next = types[index]
                if (next != type) {
                    ends = endsAfterTypeChange(ends, type, next)
                    val offered = categoriesFor(next, categories)
                    if (offered.none { it.id == categoryId }) {
                        categoryId = if (creating && next != TransactionType.TRANSFER) offered.firstOrNull()?.id else null
                    }
                    if (splitLines.any { line -> offered.none { it.id == line.categoryId } }) {
                        splitEnabled = false
                        splitLines = emptyList()
                    }
                    type = next
                    errorMsg = null
                }
            }
        ) else Text(type.label, style = StitchTextStyles.labelLg, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (amountLocked) {
            StitchKeyValue("Balance correction", MoneyFormatter.formatPaise(initialTransaction!!.amountPaise, showPlusSign = true))
        } else StitchAmountInput("Amount (INR)", amountText, { amountText = it; errorMsg = null }, testTag = "tx_amount_input") {
            StitchHairline()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    initialTransaction?.let { "Original: ${MoneyFormatter.formatPaise(it.amountPaise, includeDecimalWhenWhole = true)}" }
                        ?: (MoneyFormatter.parsePositiveRupeesToPaise(amountText)?.let { MoneyFormatter.formatPaise(it, includeDecimalWhenWhole = true) } ?: "INR"),
                    style = StitchTextStyles.monoSm, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    initialTransaction?.let { src -> TransactionSource.entries.firstOrNull { it.name == src.source }?.label }
                        ?: when (type) {
                            TransactionType.INCOME -> "Credit"
                            TransactionType.TRANSFER -> "Not spending"
                            else -> "Debit"
                        },
                    style = StitchTextStyles.labelMd, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        StitchFormField("Merchant or payee", merchant, { merchant = it }, testTag = "tx_merchant_input", placeholder = "Who was it with?")

        val categoryName = categories.firstOrNull { it.id == categoryId }?.name
        if (type != TransactionType.ADJUSTMENT && type != TransactionType.REVERSAL && !splitEnabled) StitchPickerField(
            label = if (type == TransactionType.TRANSFER) "Category (optional)" else "Category",
            value = categoryName ?: if (type == TransactionType.TRANSFER) "None" else "Uncategorized",
            onClick = { pickingCategory = true },
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            testTag = "tx_category"
        )

        // Archived or removed accounts stay listed on entries that already use them.
        fun accountOptions(current: String) = accounts.filter { !it.isArchived || accountKey(it.id) == current }.map { account ->
            val balance = if (hideBalances) "" else " (${MoneyFormatter.formatPaise(com.example.domain.engine.AccountingEngine.computeAccountBalancePaise(account, recentTransactions))})"
            accountKey(account.id) to account.shortLabel() + balance
        }.let { list -> if (current.startsWith("a:") && list.none { it.first == current }) list + (current to "Removed account") else list }
        fun cardOptions(current: String) = creditCards.filter { !it.isArchived || cardKey(it.id) == current }.map { cardKey(it.id) to it.shortLabel() }
            .let { list -> if (current.startsWith("c:") && list.none { it.first == current }) list + (current to "Removed card") else list }
        if (type == TransactionType.TRANSFER) {
            StitchDropdownField(
                "From",
                accountOptions(ends.from) + cardOptions(ends.from).filter { it.first == ends.from } + (OUTSIDE to "Outside your accounts"),
                ends.from, { ends = ends.copy(from = it); errorMsg = null }, testTag = "tx_from"
            )
            StitchDropdownField(
                "To",
                accountOptions(ends.to) + cardOptions(ends.to).map { it.first to "Pay bill: ${it.second}" } +
                    listOfNotNull((UNMATCHED_CARD to "Card bill (card not matched)").takeIf { ends.to == UNMATCHED_CARD }) +
                    (OUTSIDE to "Outside your accounts"),
                ends.to, { ends = ends.copy(to = it); errorMsg = null }, testTag = "tx_to"
            )
            Text(
                "Transfers move money without counting as spending or income.",
                style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val options = accountOptions(ends.from) +
                (if (type == TransactionType.INCOME) emptyList() else cardOptions(ends.from)) +
                listOfNotNull((NOT_LINKED to "Not linked").takeIf { ends.from == NOT_LINKED })
            StitchDropdownField(
                if (type == TransactionType.INCOME || creditCards.isEmpty()) "Account" else "Account or card",
                options, ends.from, { ends = MoneyEnds(it); errorMsg = null }, testTag = "tx_account"
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StitchDateField("Date", timestampMillis, { timestampMillis = minOf(it, maxOf(System.currentTimeMillis(), timestampMillis)) }, Modifier.weight(1f))
            StitchDropdownField(
                "Method", PaymentMethod.entries.map { it to it.label }, paymentMethod, { paymentMethod = it }, Modifier.weight(1f)
            )
        }

        StitchFormField("Notes (optional)", notes, { notes = it }, singleLine = false, placeholder = "Add context")

        if (canSplit) {
            StitchSwitchRow("Split across categories", splitEnabled) { enabled ->
                splitEnabled = enabled
                if (enabled && splitLines.isEmpty()) {
                    val totalP = MoneyFormatter.parsePositiveRupeesToPaise(amountText) ?: 0L
                    val half = totalP / 2L
                    val firstCat = categoryId ?: filteredCategories.firstOrNull()?.id
                    val secondCat = filteredCategories.firstOrNull { it.id != firstCat }?.id ?: firstCat
                    splitLines = listOf(
                        DraftSplitLine(categoryId = firstCat, amountRupees = if (half > 0) MoneyFormatter.paiseToEditableString(half) else ""),
                        DraftSplitLine(categoryId = secondCat, amountRupees = if (totalP - half > 0) MoneyFormatter.paiseToEditableString(totalP - half) else "")
                    )
                }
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

        // Linked transaction picker for Refunds / Reversals + smart matching chips
        if ((type == TransactionType.REFUND || type == TransactionType.REVERSAL) &&
            recentTransactions.isNotEmpty()
        ) {
            val ts = timestampMillis
            val previewTx = remember(merchant, amountText, ts, initialTransaction?.id) {
                TransactionEntity(
                    id = initialTransaction?.id ?: "draft",
                    type = type.name,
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
                transactions = recentTransactions.filter { it.id != initialTransaction?.id },
                selectedId = linkedTxId,
                onSelect = { linkedTxId = it; errorMsg = null }
            )
            if (type == TransactionType.REVERSAL) {
                Text(
                    "Saving a reversal marks the linked original transaction as Reversed and removes it from net totals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Net cost summary when an expense has linked refunds / friend repayments
        if (type == TransactionType.EXPENSE && initialTransaction != null) {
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

        StitchTextAction(if (showMore) "Fewer details" else "More details: tags, receipt, pending", { showMore = !showMore }, testTag = "tx_more")
        if (showMore) {
            StitchFormField("Description", description, { description = it })
            if (status != TransactionStatus.REVERSED) StitchSwitchRow("Mark as pending", status == TransactionStatus.PENDING) {
                status = if (it) TransactionStatus.PENDING else TransactionStatus.CONFIRMED
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                StitchTextAction(if (receiptUri == null) "Attach photo" else "Replace with photo", {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
                StitchTextAction("Attach PDF", { docPickerLauncher.launch(arrayOf("image/*", "application/pdf")) })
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

            if (type == TransactionType.EXPENSE) {
                Text("Warranty reminder", style = MaterialTheme.typography.labelLarge)
                val baseMillis = timestampMillis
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

        }

        errorMsg?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = StitchTextStyles.bodyMd,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Assertive }
                    .testTag("tx_error_text")
            )
        }
        Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!creating) StitchPillButton(
                "Cancel", cancel, Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface
            )
            StitchPillButton(if (creating) "Save transaction" else "Save changes", ::save, Modifier.weight(1f).testTag("tx_save_button"))
        }
        if (creating) Text(
            "Stored only on this device",
            style = StitchTextStyles.bodySm, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }

    if (pickingCategory) CategoryPickerSheet(
        categories = filteredCategories,
        selectedId = categoryId,
        noneLabel = if (type == TransactionType.TRANSFER) "None" else "Uncategorized",
        onSelect = { categoryId = it?.id; pickingCategory = false },
        onDismiss = { pickingCategory = false },
        onCreate = if (type == TransactionType.TRANSFER) null else onCreateCategory?.let { create ->
            { name ->
                create(name, if (type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME)
            }
        }
    )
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
            transactions.take(20).forEach { tx ->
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
