@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.example.ui.screens.activity

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryAccountingRole
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.parsedTags
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpandableSection
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveContextualTopBar
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SlidingTabContent
import com.example.ui.components.StitchAmount
import com.example.ui.components.StitchDot
import com.example.ui.components.StitchHairline
import com.example.ui.components.StitchIconButton
import com.example.ui.components.StitchSearchField
import com.example.ui.components.StitchTab
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTextStyles
import com.example.ui.components.StitchTonalBand
import com.example.ui.components.StitchTopBar
import com.example.ui.components.StitchUnderlineTabs
import com.example.ui.components.SwipeToRevealRow
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.components.categoryIconForName
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.appIconButtonShapes
import com.example.ui.theme.rememberHaptics
import java.util.Calendar

@Composable
fun ActivityScreen(
    viewModel: ActivityViewModel,
    openIous: Boolean = false,
    onConsumedOpenIous: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiCategorizing by viewModel.aiCategorizing.collectAsStateWithLifecycle()
    val aiProgress by viewModel.aiProgress.collectAsStateWithLifecycle()
    val haptic = rememberHaptics()
    val finColors = LocalFinancialColors.current

    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0=Transactions, 1=Review, 2=Categories, 3=IOUs
    LaunchedEffect(openIous) {
        if (openIous) {
            subTab = 3
            onConsumedOpenIous()
        }
    }
    var filtersExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var creatingType by remember { mutableStateOf<TransactionType?>(null) }
    var inspectingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var deletingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var deletingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var editingDetection by remember { mutableStateOf<DetectionRecordEntity?>(null) }
    var showPasteSmsDialog by remember { mutableStateOf(false) }
    var syncSpin by remember { mutableStateOf(0) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddDebtDialog by remember { mutableStateOf(false) }
    var iouPrefillTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var settlingDebt by remember { mutableStateOf<PersonDebtEntity?>(null) }
    var deletingDebt by remember { mutableStateOf<PersonDebtEntity?>(null) }
    var selectedTxIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("activity_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AnimatedContent(
                targetState = selectedTxIds.isNotEmpty(),
                transitionSpec = { ExpressiveMotion.fadeThrough() },
                label = "activity_topbar_mode"
            ) { selecting ->
                if (selecting) {
                    ExpressiveContextualTopBar(
                        selectionCount = selectedTxIds.size,
                        onClearSelection = { selectedTxIds = emptySet() },
                        modifier = Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic(ExpressiveHaptic.Confirm)
                                val targets = state.filteredConfirmed.filter { it.id in selectedTxIds }
                                targets.forEach { viewModel.markReviewed(it) }
                                selectedTxIds = emptySet()
                            },
                            shapes = appIconButtonShapes()
                        ) {
                            Icon(Icons.Filled.DoneAll, contentDescription = "Mark selected reviewed")
                        }
                        IconButton(
                            onClick = {
                                haptic(ExpressiveHaptic.Reject)
                                val targets = state.filteredConfirmed.filter { it.id in selectedTxIds }
                                targets.forEach { viewModel.deleteTransaction(it) }
                                selectedTxIds = emptySet()
                            },
                            shapes = appIconButtonShapes()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete selected")
                        }
                    }
                } else {
                    StitchTopBar(
                        trailing = {
                            StitchIconButton(
                                icon = Icons.Filled.Sync,
                                contentDescription = "Sync bank SMS",
                                onClick = { syncSpin++; viewModel.syncFromSms() }
                            )
                            StitchIconButton(
                                icon = Icons.Filled.Add,
                                contentDescription = "Record transaction",
                                testTag = "activity_add_button",
                                onClick = { creatingType = TransactionType.EXPENSE }
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val pendingCount = state.pendingDetections.size + state.filteredPending.size + state.needsCategorization.size
            val openIouCount = state.personDebts.count { it.amountPaise > it.settledPaise }
            StitchUnderlineTabs(
                tabs = listOf(
                    StitchTab("Transactions", "activity_tab_transactions"),
                    StitchTab(if (pendingCount > 0) "Review ($pendingCount)" else "Review", "activity_tab_review"),
                    StitchTab("Categories", "activity_tab_categories"),
                    StitchTab(if (openIouCount > 0) "IOUs ($openIouCount)" else "IOUs", "activity_tab_ious")
                ),
                selectedIndex = subTab,
                onSelect = { subTab = it },
                compact = true
            )

            SlidingTabContent(
                targetState = subTab,
                order = listOf(0, 1, 2, 3),
                modifier = Modifier.weight(1f)
            ) { currentTab ->
                when (currentTab) {
                    0 -> TransactionsLedgerTab(
                        state = state,
                        filtersExpanded = filtersExpanded,
                        onToggleFilters = { filtersExpanded = !filtersExpanded },
                        onToggleUncategorized = {
                            viewModel.updateFilters { f -> f.copy(uncategorizedOnly = !f.uncategorizedOnly) }
                        },
                        aiCategorizing = aiCategorizing,
                        aiProgress = aiProgress,
                        onAiCategorize = viewModel::aiCategorize,
                        onOpenDatePicker = { showDatePicker = true },
                        onOpenReview = { subTab = 1 },
                        onPasteSms = { showPasteSmsDialog = true },
                        selectedIds = selectedTxIds,
                        onToggleSelection = { txId ->
                            selectedTxIds = if (txId in selectedTxIds) selectedTxIds - txId else selectedTxIds + txId
                        },
                        onInspectTx = { inspectingTx = it },
                        onDeleteTx = { deletingTx = it },
                        onSearchChange = { q -> viewModel.updateFilters { it.copy(searchQuery = q) } },
                        onTypeFilterChange = { t -> viewModel.updateFilters { it.copy(typeFilter = t) } },
                        onSortChange = { s -> viewModel.updateFilters { it.copy(sortOption = s) } },
                        onAccountFilterChange = { id -> viewModel.updateFilters { it.copy(accountFilterId = id) } },
                        onSourceFilterChange = { src -> viewModel.updateFilters { it.copy(sourceFilter = src) } },
                        onTagFilterChange = { tag -> viewModel.updateFilters { it.copy(tagFilter = if (it.tagFilter == tag) null else tag) } },
                        onClearFilters = { viewModel.clearFilters() },
                        onCreateExpense = { creatingType = TransactionType.EXPENSE }
                    )

                    1 -> ReviewQueueTab(
                        state = state,
                        onQuickApprove = { det ->
                            haptic(ExpressiveHaptic.Confirm)
                            viewModel.quickApproveDetection(det)
                        },
                        onEditDetection = { editingDetection = it },
                        onDismissDetection = { det ->
                            haptic(ExpressiveHaptic.Tap)
                            viewModel.dismissDetection(det)
                        },
                        onCategorizeTx = { inspectingTx = it },
                        onMarkAsTransfer = { tx ->
                            haptic(ExpressiveHaptic.Confirm)
                            viewModel.categorizeTransaction(tx, null, TransactionType.TRANSFER)
                        },
                        onConfirmPendingTx = { tx ->
                            haptic(ExpressiveHaptic.Confirm)
                            viewModel.markReviewed(tx.copy(status = "CONFIRMED"))
                        },
                        onPasteSms = { showPasteSmsDialog = true }
                    )

                    2 -> CategoriesManagerTab(
                        categories = state.categories,
                        rulesJson = state.prefs.payeeRulesJson,
                        onAddCategory = { showAddCategoryDialog = true },
                        onDeleteCategory = { deletingCategory = it },
                        onSaveRule = viewModel::savePayeeRule,
                        onDeleteRule = viewModel::deletePayeeRule
                    )

                    else -> PersonDebtsTab(
                        state = state,
                        onAddDebt = { iouPrefillTx = null; showAddDebtDialog = true },
                        onSettleDebt = { settlingDebt = it },
                        onDeleteDebt = { deletingDebt = it }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.filters.startDateMillis,
            initialSelectedEndDateMillis = state.filters.endDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateFilters {
                            it.copy(
                                startDateMillis = pickerState.selectedStartDateMillis,
                                endDateMillis = pickerState.selectedEndDateMillis?.let { end -> end + 86_399_999L }
                            )
                        }
                        showDatePicker = false
                    },
                    shapes = appButtonShapes()
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.filters.startDateMillis != null || state.filters.endDateMillis != null) {
                        TextButton(
                            onClick = {
                                viewModel.updateFilters { it.copy(startDateMillis = null, endDateMillis = null) }
                                showDatePicker = false
                            },
                            shapes = appButtonShapes()
                        ) {
                            Text("Clear")
                        }
                    }
                    OutlinedButton(
                        onClick = { showDatePicker = false },
                        shapes = appButtonShapes()
                    ) {
                        Text("Cancel")
                    }
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
            )
        }
    }

    inspectingTx?.let { tx ->
        val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
        val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
        val cardsById = remember(state.creditCards) { state.creditCards.associateBy { it.id } }
        ModalBottomSheet(
            onDismissRequest = { inspectingTx = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            tx.merchant.ifBlank { categoriesById[tx.categoryId]?.name ?: tx.type },
                            style = MaterialTheme.typography.headlineSmallEmphasized
                        )
                        Text(
                            DateUtils.formatDateTime(tx.timestampMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AmountText(
                        paise = if (tx.type == TransactionType.EXPENSE.name) -tx.amountPaise else tx.amountPaise,
                        masked = state.prefs.hideBalances,
                        style = ExpressiveTextStyles.numeralMedium
                    )
                }

                if (tx.source != TransactionSource.MANUAL.name || tx.categoryId == null) {
                    val activeCats = remember(state.categories) { state.categories.filter { !it.isArchived } }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (tx.categoryId == null) "PICK CATEGORY TO FILE THIS" else "RE-FILE UNDER CATEGORY",
                            style = ExpressiveTextStyles.eyebrow,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = tx.type == TransactionType.TRANSFER.name,
                                onClick = {
                                    haptic(ExpressiveHaptic.Confirm)
                                    viewModel.categorizeTransaction(tx, null, TransactionType.TRANSFER)
                                    inspectingTx = null
                                },
                                label = { Text("Transfer") },
                                shape = CircleShape
                            )
                            // Lent / borrowed / settlement work in either direction (money in or out).
                            activeCats.filter { it.accountingRole == CategoryAccountingRole.TRANSFER.name }.forEach { cat ->
                                FilterChip(
                                    selected = tx.categoryId == cat.id,
                                    onClick = {
                                        haptic(ExpressiveHaptic.Confirm)
                                        viewModel.categorizeTransaction(tx, cat, TransactionType.TRANSFER)
                                        inspectingTx = null
                                    },
                                    label = { Text(cat.name) },
                                    shape = CircleShape
                                )
                            }
                            activeCats.filter { it.type == CategoryType.EXPENSE.name && it.accountingRole != CategoryAccountingRole.TRANSFER.name }.forEach { cat ->
                                FilterChip(
                                    selected = tx.categoryId == cat.id,
                                    onClick = {
                                        haptic(ExpressiveHaptic.Confirm)
                                        viewModel.categorizeTransaction(tx, cat, TransactionType.EXPENSE)
                                        inspectingTx = null
                                    },
                                    label = { Text(cat.name) },
                                    shape = CircleShape
                                )
                            }
                        }
                        if (tx.source != TransactionSource.MANUAL.name) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeCats.filter { it.type == CategoryType.INCOME.name }.forEach { cat ->
                                    val asType = if (cat.id == "cat_refund") TransactionType.REFUND else TransactionType.INCOME
                                    FilterChip(
                                        selected = tx.categoryId == cat.id,
                                        onClick = {
                                            haptic(ExpressiveHaptic.Confirm)
                                            viewModel.categorizeTransaction(tx, cat, asType)
                                            inspectingTx = null
                                        },
                                        label = { Text(cat.name) },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    val accountName = accountsById[tx.accountId]?.name
                        ?: cardsById[tx.creditCardId]?.let { "${it.bankName} ${it.nickname}" }
                        ?: "Unspecified"
                    val txSplits = state.splitsByTxId[tx.id].orEmpty()
                    val catSummary = if (txSplits.isNotEmpty()) {
                        txSplits.joinToString(", ") { s ->
                            val cName = categoriesById[s.categoryId]?.name ?: "Other"
                            "$cName (${MoneyFormatter.formatCompactPaise(s.amountPaise)})"
                        }
                    } else {
                        categoriesById[tx.categoryId]?.name ?: "Uncategorized"
                    }
                    val tagsLabel = tx.parsedTags().takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" }
                    val rows = listOfNotNull(
                        "Type" to tx.type,
                        "Account / Card" to accountName,
                        (if (txSplits.isNotEmpty()) "Split Categories" else "Category") to catSummary,
                        tagsLabel?.let { "Tags" to it },
                        "Payment Method" to tx.paymentMethod,
                        "Source" to tx.source,
                        tx.notes.takeIf { it.isNotBlank() }?.let { "Notes" to it }
                    )
                    rows.forEachIndexed { idx, (k, v) ->
                        ExpressiveSegmentedItem(
                            index = idx,
                            count = rows.size,
                            headline = v,
                            overline = k.uppercase(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    }
                }

                EncryptedReceiptAndWarrantyBlock(
                    receiptUri = tx.receiptUri,
                    warrantyUntilMillis = tx.warrantyUntilMillis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = {
                            haptic(ExpressiveHaptic.Confirm)
                            viewModel.duplicateTransaction(tx)
                            inspectingTx = null
                        },
                        shapes = appButtonShapes(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Duplicate")
                    }
                    androidx.compose.material3.FilledTonalButton(
                        onClick = {
                            iouPrefillTx = tx
                            inspectingTx = null
                            showAddDebtDialog = true
                        },
                        shapes = appButtonShapes(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Track IOU")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            editingTx = tx
                            inspectingTx = null
                        },
                        shapes = appButtonShapes(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = {
                            deletingTx = tx
                            inspectingTx = null
                        },
                        shapes = appButtonShapes(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }

    creatingType?.let { type ->
        TransactionEditorSheet(
            initialTransaction = null,
            initialType = type,
            accounts = state.accounts,
            creditCards = state.creditCards,
            categories = state.categories,
            recentTransactions = state.allTransactions,
            onSave = { tx ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveTransaction(tx)
                creatingType = null
            },
            onSaveWithSplits = { tx, splits ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveTransaction(tx, splits)
                creatingType = null
            },
            onDismiss = { creatingType = null }
        )
    }

    editingTx?.let { tx ->
        TransactionEditorSheet(
            initialTransaction = tx,
            accounts = state.accounts,
            creditCards = state.creditCards,
            categories = state.categories,
            recentTransactions = state.allTransactions,
            initialSplits = state.splitsByTxId[tx.id].orEmpty(),
            onSave = { updated ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveTransaction(updated)
                editingTx = null
            },
            onSaveWithSplits = { updated, splits ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.saveTransaction(updated, splits)
                editingTx = null
            },
            onDismiss = { editingTx = null }
        )
    }

    if (showAddDebtDialog) {
        val prefill = iouPrefillTx
        val defaultDir = if (prefill?.type == TransactionType.INCOME.name) DebtDirection.BORROWED else DebtDirection.LENT
        AddPersonDebtDialog(
            initialPersonName = prefill?.merchant.orEmpty(),
            initialAmountPaise = prefill?.amountPaise ?: 0L,
            initialDirection = defaultDir,
            linkedTransactionId = prefill?.id,
            onSave = { person, dir, amt, due, linkedId, note ->
                viewModel.savePersonDebt(person, dir, amt, due, linkedId, note)
                showAddDebtDialog = false
                iouPrefillTx = null
            },
            onDismiss = { showAddDebtDialog = false; iouPrefillTx = null }
        )
    }

    settlingDebt?.let { debt ->
        SettlePersonDebtDialog(
            debt = debt,
            onSettle = { settledAmt ->
                viewModel.settlePersonDebt(debt, settledAmt)
                settlingDebt = null
            },
            onDismiss = { settlingDebt = null }
        )
    }

    deletingDebt?.let { debt ->
        ConfirmDestructiveDialog(
            title = "Remove IOU",
            message = "Delete IOU record with ${debt.personName}?",
            onConfirm = {
                viewModel.deletePersonDebt(debt)
                deletingDebt = null
            },
            onDismiss = { deletingDebt = null }
        )
    }

    deletingTx?.let { tx ->
        ConfirmDestructiveDialog(
            title = "Delete transaction",
            message = "Remove '${tx.merchant.ifBlank { tx.type }}' from your ledger? Reconciled balances remain protected.",
            onConfirm = {
                viewModel.deleteTransaction(tx)
                deletingTx = null
            },
            onDismiss = { deletingTx = null }
        )
    }

    deletingCategory?.let { cat ->
        ConfirmDestructiveDialog(
            title = "Remove category",
            message = "Archive '${cat.name}'? Existing transactions stay untouched.",
            onConfirm = {
                viewModel.deleteCategory(cat)
                deletingCategory = null
            },
            onDismiss = { deletingCategory = null }
        )
    }

    editingDetection?.let { det ->
        EditApproveDetectionSheet(
            det = det,
            accounts = state.accounts,
            cards = state.creditCards,
            categories = state.categories,
            onApprove = { accountId, cardId, categoryId, merchant, txType, isCcBill ->
                haptic(ExpressiveHaptic.Confirm)
                viewModel.approveDetection(det, accountId, cardId, categoryId, merchant, txType, isCcBill)
                editingDetection = null
            },
            onDismiss = { editingDetection = null }
        )
    }

    if (showPasteSmsDialog) {
        var smsInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteSmsDialog = false },
            shape = ExpressiveShapes.Dialog,
            title = { Text("Parse bank SMS", style = MaterialTheme.typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste any bank alert or UPI SMS to test extraction into the Review Queue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = smsInput,
                        onValueChange = { smsInput = it },
                        label = { Text("SMS text") },
                        shape = ExpressiveShapes.CardCompact,
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.parsePastedSms(smsInput)
                        showPasteSmsDialog = false
                    },
                    enabled = smsInput.isNotBlank(),
                    shapes = appButtonShapes()
                ) {
                    Text("Parse SMS")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showPasteSmsDialog = false },
                    shapes = appButtonShapes()
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddCategoryDialog) {
        var catName by remember { mutableStateOf("") }
        var catType by remember { mutableStateOf(CategoryType.EXPENSE) }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            shape = ExpressiveShapes.Dialog,
            title = { Text("New category", style = MaterialTheme.typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = catName,
                        onValueChange = { catName = it },
                        label = { Text("Category name") },
                        singleLine = true,
                        shape = ExpressiveShapes.CardCompact,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ExpressiveConnectedButtonGroup(
                        options = CategoryType.entries.map { ConnectedGroupOption(it, it.label) },
                        selected = catType,
                        onSelect = { catType = it }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCategory(catName, catType)
                        showAddCategoryDialog = false
                    },
                    enabled = catName.isNotBlank(),
                    shapes = appButtonShapes()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showAddCategoryDialog = false },
                    shapes = appButtonShapes()
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TransactionsLedgerTab(
    state: ActivityUiState,
    filtersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    onToggleUncategorized: () -> Unit,
    aiCategorizing: Boolean,
    aiProgress: AiCategorizeProgress?,
    onAiCategorize: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenReview: () -> Unit,
    onPasteSms: () -> Unit,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onInspectTx: (TransactionEntity) -> Unit,
    onDeleteTx: (TransactionEntity) -> Unit,
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (TransactionType?) -> Unit,
    onSortChange: (TransactionSortOption) -> Unit,
    onAccountFilterChange: (String?) -> Unit,
    onSourceFilterChange: (TransactionSource?) -> Unit = {},
    onTagFilterChange: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onCreateExpense: () -> Unit
) {
    val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
    val groupedByYear = remember(state.filteredConfirmed) {
        state.filteredConfirmed.groupBy { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.timestampMillis }.get(Calendar.YEAR)
        }
    }
    val selectedMonthLabel = remember(state.filteredConfirmed) {
        val sample = state.filteredConfirmed.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
        runCatching {
            java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.US).format(java.util.Date(sample))
        }.getOrDefault(DateUtils.currentMonthKey())
    }
    val entryCount = state.filteredConfirmed.size
    val pendingReviewCount = state.pendingDetections.size + state.filteredPending.size + state.needsCategorization.size
    val typeTabIndex = when (state.filters.typeFilter) {
        null -> 0
        TransactionType.EXPENSE -> 1
        TransactionType.INCOME -> 2
        TransactionType.TRANSFER -> 3
        else -> 0
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("activity_transaction_list"),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ── Ledger masthead ───────────────────────────────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$selectedMonthLabel · $entryCount ${if (entryCount == 1) "entry" else "entries"}",
                        style = StitchTextStyles.bodySm,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Activity ledger",
                        style = StitchTextStyles.headlineLg,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StitchTextAction(
                    text = "Paste SMS",
                    onClick = onPasteSms
                )
            }
        }

        // ── Search ────────────────────────────────────────────────────────
        item {
            StitchSearchField(
                value = state.filters.searchQuery,
                onValueChange = onSearchChange,
                placeholder = "Search merchant, UPI ref, or ₹ amount",
                testTag = "tx_search_input"
            )
        }

        // ── Underline type tabs ───────────────────────────────────────────
        item {
            StitchUnderlineTabs(
                tabs = listOf(
                    StitchTab("All"),
                    StitchTab("Expenses"),
                    StitchTab("Income"),
                    StitchTab("Transfers")
                ),
                selectedIndex = typeTabIndex,
                onSelect = { idx ->
                    onTypeFilterChange(
                        when (idx) {
                            0 -> null
                            1 -> TransactionType.EXPENSE
                            2 -> TransactionType.INCOME
                            else -> TransactionType.TRANSFER
                        }
                    )
                }
            )
        }

        // ── Quiet review strip ────────────────────────────────────────────
        if (pendingReviewCount > 0) {
            item {
                StitchTonalBand {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StitchDot(color = MaterialTheme.colorScheme.tertiary, size = 8.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "$pendingReviewCount SMS ${if (pendingReviewCount == 1) "entry" else "entries"} awaiting confirmation",
                            style = StitchTextStyles.bodyMd,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StitchTextAction(text = "Review", onClick = onOpenReview)
                    }
                }
            }
        }

        // ── AI categorize (retained action when needed) ───────────────────
        if (state.needsCategorization.isNotEmpty() || aiCategorizing) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (aiCategorizing) {
                        Text(
                            text = aiProgress?.let { "${it.filed} filed · ${it.done}/${it.total} batches" }
                                ?: "Categorizing…",
                            style = StitchTextStyles.bodySm,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    androidx.compose.material3.TextButton(
                        onClick = onAiCategorize,
                        modifier = Modifier.testTag("activity_ai_categorize")
                    ) {
                        Icon(
                            imageVector = if (aiCategorizing) Icons.Filled.Stop else Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (aiCategorizing) "Stop categorizing" else "Auto-categorize ${state.needsCategorization.size}",
                            style = StitchTextStyles.labelMd
                        )
                    }
                }
            }
        }

        // ── Filters row ───────────────────────────────────────────────────
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = filtersExpanded || state.filters.typeFilter != null || state.filters.accountFilterId != null,
                    onClick = onToggleFilters,
                    label = { Text("Filters") },
                    leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    shape = CircleShape
                )
                if (state.needsCategorization.isNotEmpty() || state.filters.uncategorizedOnly) {
                    FilterChip(
                        selected = state.filters.uncategorizedOnly,
                        onClick = onToggleUncategorized,
                        label = { Text("Needs category (${state.needsCategorization.size})") },
                        leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        shape = CircleShape
                    )
                }
                FilterChip(
                    selected = state.filters.startDateMillis != null,
                    onClick = onOpenDatePicker,
                    label = {
                        val s = state.filters.startDateMillis
                        val e = state.filters.endDateMillis
                        Text(if (s != null && e != null) "${DateUtils.formatDayMonth(s)} – ${DateUtils.formatDayMonth(e)}" else "Date Range")
                    },
                    leadingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    shape = CircleShape
                )
                if (state.filters.typeFilter != null || state.filters.accountFilterId != null ||
                    state.filters.sourceFilter != null ||
                    state.filters.tagFilter != null ||
                    state.filters.uncategorizedOnly || state.filters.startDateMillis != null ||
                    state.filters.searchQuery.isNotBlank()
                ) {
                    FilterChip(
                        selected = false,
                        onClick = onClearFilters,
                        label = { Text("Clear all") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            labelColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = CircleShape
                    )
                }
            }
        }

        item {
            ExpandableSection(visible = filtersExpanded) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("TRANSACTION TYPE", style = StitchTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                        val typeOptions = listOf(ConnectedGroupOption<TransactionType?>(null, "All")) +
                            listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).map {
                                ConnectedGroupOption<TransactionType?>(it, it.label)
                            }
                        ExpressiveConnectedButtonGroup(
                            options = typeOptions,
                            selected = state.filters.typeFilter,
                            onSelect = onTypeFilterChange
                        )
                        Text("SORT ORDER", style = StitchTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                        ExpressiveConnectedButtonGroup(
                            options = TransactionSortOption.entries.map { ConnectedGroupOption(it, it.label) },
                            selected = state.filters.sortOption,
                            onSelect = onSortChange
                        )
                        Text("SOURCE", style = StitchTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.filters.sourceFilter == null,
                                onClick = { onSourceFilterChange(null) },
                                label = { Text("All sources") },
                                shape = CircleShape
                            )
                            TransactionSource.entries.forEach { src ->
                                FilterChip(
                                    selected = state.filters.sourceFilter == src,
                                    onClick = { onSourceFilterChange(if (state.filters.sourceFilter == src) null else src) },
                                    label = { Text(src.label) },
                                    shape = CircleShape
                                )
                            }
                        }
                        if (state.accounts.isNotEmpty()) {
                            Text("ACCOUNT", style = StitchTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.filters.accountFilterId == null,
                                    onClick = { onAccountFilterChange(null) },
                                    label = { Text("All accounts") },
                                    shape = CircleShape
                                )
                                state.accounts.filter { !it.isArchived }.forEach { acct ->
                                    FilterChip(
                                        selected = state.filters.accountFilterId == acct.id,
                                        onClick = { onAccountFilterChange(acct.id) },
                                        label = { Text(acct.name) },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                        if (state.availableTags.isNotEmpty()) {
                            Text("TAGS", style = StitchTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                state.availableTags.forEach { tag ->
                                    FilterChip(
                                        selected = state.filters.tagFilter == tag,
                                        onClick = { onTagFilterChange(tag) },
                                        label = { Text("#$tag") },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Ledger rows ───────────────────────────────────────────────────
        if (state.filteredConfirmed.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No matching entries",
                    subtitle = "Adjust filters, sync bank SMS, or record a new expense.",
                    primaryActionLabel = "Record Expense",
                    onPrimaryAction = onCreateExpense
                )
            }
        } else {
            groupedByYear.forEach { (year, yearTxs) ->
                item(key = "year_$year") {
                    Text(
                        text = year.toString(),
                        style = StitchTextStyles.eyebrow,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 8.dp, start = 2.dp)
                            .testTag("activity_year_header_$year")
                    )
                }
                yearTxs.groupBy { DateUtils.formatDayMonth(it.timestampMillis) }
                    .forEach { (dateHeader, dayTxs) ->
                        item(key = "header_${year}_$dateHeader") {
                            Column {
                                Text(
                                    text = dateHeader.uppercase(),
                                    style = StitchTextStyles.eyebrow,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp, start = 2.dp)
                                )
                                StitchHairline()
                            }
                        }
                        dayTxs.forEach { tx ->
                            item(key = "tx_${tx.id}") {
                                val cat = categoriesById[tx.categoryId]
                                val splits = state.splitsByTxId[tx.id].orEmpty()
                                val tags = tx.parsedTags()
                                val isSelected = tx.id in selectedIds
                                val signed = if (tx.type == TransactionType.EXPENSE.name) -tx.amountPaise else tx.amountPaise
                                val needsCategoryLabel = cat == null &&
                                    splits.isEmpty() &&
                                    tx.type != TransactionType.TRANSFER.name &&
                                    tx.type != TransactionType.REVERSAL.name
                                val extras = buildList {
                                    if (splits.isNotEmpty()) add("Split ×${splits.size}")
                                    if (tags.isNotEmpty()) add(tags.take(2).joinToString(" ") { "#$it" })
                                    if (!tx.receiptUri.isNullOrBlank()) add("Receipt")
                                    tx.warrantyUntilMillis?.let { add("Warranty") }
                                }.joinToString(" · ")
                                val baseSupport = "${if (needsCategoryLabel) "Pick category" else (cat?.name ?: tx.paymentMethod)} · ${DateUtils.formatFriendlyDateTime(tx.timestampMillis)}"
                                SwipeToRevealRow(onDelete = { onDeleteTx(tx) }) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.background)
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectedIds.isNotEmpty()) onToggleSelection(tx.id) else onInspectTx(tx)
                                                },
                                                onLongClick = { onToggleSelection(tx.id) }
                                            )
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.merchant.ifBlank { cat?.name ?: tx.type },
                                                style = StitchTextStyles.titleMd,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = if (extras.isEmpty()) baseSupport else "$baseSupport · $extras",
                                                style = StitchTextStyles.bodySm,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        StitchAmount(
                                            paise = signed,
                                            masked = state.prefs.hideBalances,
                                            style = StitchTextStyles.titleMd,
                                            showPlusForPositive = tx.type == TransactionType.INCOME.name
                                        )
                                    }
                                }
                                StitchHairline()
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun ReviewQueueTab(
    state: ActivityUiState,
    onQuickApprove: (DetectionRecordEntity) -> Unit,
    onEditDetection: (DetectionRecordEntity) -> Unit,
    onDismissDetection: (DetectionRecordEntity) -> Unit,
    onCategorizeTx: (TransactionEntity) -> Unit,
    onMarkAsTransfer: (TransactionEntity) -> Unit,
    onConfirmPendingTx: (TransactionEntity) -> Unit,
    onPasteSms: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.pendingDetections.isEmpty() && state.filteredPending.isEmpty() && state.needsCategorization.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.MarkEmailUnread,
                    title = "Review queue is clear",
                    subtitle = "Detected UPI, bank SMS, CSV rows, and any transactions needing your category appear here.",
                    primaryActionLabel = "Paste Bank SMS",
                    onPrimaryAction = onPasteSms
                )
            }
        } else {
            itemsIndexed(state.pendingDetections, key = { _, d -> d.id }) { _, det ->
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(det.merchant, style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    "${det.sourceLabel} · ${DateUtils.formatFriendlyDateTime(det.timestampMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AmountText(
                                paise = if (det.direction == DetectionDirection.DEBIT.name) -det.amountPaise else det.amountPaise,
                                masked = state.prefs.hideBalances,
                                style = ExpressiveTextStyles.numeralMedium
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProvenanceBadge("${det.confidencePercent}% confidence")
                            if (det.suggestedCategoryId == null) {
                                ProvenanceBadge(
                                    label = "Category needed",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            if (det.accountHint.isNotBlank()) {
                                ProvenanceBadge(
                                    label = det.accountHint,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                        if (det.notes.isNotBlank()) {
                            Surface(
                                shape = ExpressiveShapes.CardCompact,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = det.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (det.suggestedCategoryId == null) onEditDetection(det)
                                    else onQuickApprove(det)
                                },
                                shapes = appButtonShapes(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (det.suggestedCategoryId == null) "Pick Category" else "Approve")
                            }
                            OutlinedButton(
                                onClick = { onEditDetection(det) },
                                shapes = appButtonShapes(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Edit")
                            }
                            IconButton(
                                onClick = { onDismissDetection(det) },
                                shapes = appIconButtonShapes()
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss")
                            }
                        }
                    }
                }
            }

            if (state.needsCategorization.isNotEmpty()) {
                item(key = "needs_cat_header") {
                    Text(
                        text = "NEEDS YOUR CATEGORY (${state.needsCategorization.size})",
                        style = ExpressiveTextStyles.eyebrow,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }
                itemsIndexed(state.needsCategorization, key = { _, tx -> "uncat_${tx.id}" }) { _, tx ->
                    Card(
                        shape = ExpressiveShapes.CardLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.merchant.ifBlank { tx.type }, style = MaterialTheme.typography.titleMediumEmphasized)
                                    Text(
                                        "${tx.type.lowercase().replaceFirstChar { it.uppercase() }} · ${DateUtils.formatFriendlyDateTime(tx.timestampMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AmountText(
                                    paise = if (tx.type == TransactionType.EXPENSE.name) -tx.amountPaise else tx.amountPaise,
                                    masked = state.prefs.hideBalances,
                                    style = ExpressiveTextStyles.numeralMedium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onCategorizeTx(tx) },
                                    shapes = appButtonShapes(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Pick category")
                                }
                                OutlinedButton(
                                    onClick = { onMarkAsTransfer(tx) },
                                    shapes = appButtonShapes(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Transfer")
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(state.filteredPending, key = { _, tx -> "ptx_${tx.id}" }) { idx, tx ->
                ExpressiveSegmentedItem(
                    index = idx,
                    count = state.filteredPending.size,
                    headline = tx.merchant.ifBlank { tx.type },
                    supporting = "Pending entry · Tap to confirm",
                    onClick = { onConfirmPendingTx(tx) },
                    trailing = {
                        AmountText(paise = tx.amountPaise, masked = state.prefs.hideBalances)
                    }
                )
            }
        }
    }
}

@Composable
private fun CategoriesManagerTab(
    categories: List<CategoryEntity>,
    rulesJson: String,
    onAddCategory: () -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onSaveRule: (com.example.domain.engine.PayeeRule) -> Unit,
    onDeleteRule: (String) -> Unit
) {
    val active = remember(categories) { categories.filter { !it.isArchived } }
    val expenseCats = remember(active) { active.filter { it.type == CategoryType.EXPENSE.name } }
    val incomeCats = remember(active) { active.filter { it.type == CategoryType.INCOME.name } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Button(
                onClick = onAddCategory,
                shapes = appButtonShapes(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add category")
            }
        }
        item {
            LearnedRulesSection(
                rulesJson = rulesJson,
                categories = categories,
                onSaveRule = onSaveRule,
                onDeleteRule = onDeleteRule
            )
        }
        if (expenseCats.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("EXPENSE CATEGORIES", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                        expenseCats.forEachIndexed { idx, cat ->
                            ExpressiveSegmentedItem(
                                index = idx,
                                count = expenseCats.size,
                                headline = cat.name,
                                leading = {
                                    ExpressiveShapeSeat(
                                        seed = cat.name,
                                        containerColor = Color(cat.colorHex).copy(alpha = 0.16f),
                                        contentColor = Color(cat.colorHex),
                                        size = 40.dp
                                    ) {
                                        Icon(categoryIconForName(cat.iconName), contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                },
                                trailing = {
                                    if (!cat.isDefault) {
                                        IconButton(onClick = { onDeleteCategory(cat) }, shapes = appIconButtonShapes()) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Archive ${cat.name}")
                                        }
                                    } else {
                                        ProvenanceBadge("Default")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        if (incomeCats.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("INCOME CATEGORIES", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                        incomeCats.forEachIndexed { idx, cat ->
                            ExpressiveSegmentedItem(
                                index = idx,
                                count = incomeCats.size,
                                headline = cat.name,
                                leading = {
                                    ExpressiveShapeSeat(
                                        seed = cat.name,
                                        containerColor = Color(cat.colorHex).copy(alpha = 0.16f),
                                        contentColor = Color(cat.colorHex),
                                        size = 40.dp
                                    ) {
                                        Icon(categoryIconForName(cat.iconName), contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                },
                                trailing = {
                                    if (!cat.isDefault) {
                                        IconButton(onClick = { onDeleteCategory(cat) }, shapes = appIconButtonShapes()) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Archive ${cat.name}")
                                        }
                                    } else {
                                        ProvenanceBadge("Default")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditApproveDetectionSheet(
    det: DetectionRecordEntity,
    accounts: List<AccountEntity>,
    cards: List<CreditCardEntity>,
    categories: List<CategoryEntity>,
    onApprove: (accountId: String?, creditCardId: String?, categoryId: String?, merchant: String, type: TransactionType, isCcBill: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    val hintDigits = remember(det.accountHint) { det.accountHint.filter(Char::isDigit) }
    val matchedCard = remember(cards, hintDigits, det.sourceLabel) {
        cards.filter { !it.isDeleted }.firstOrNull { c ->
            (hintDigits.length >= 2 && c.lastFourDigits.endsWith(hintDigits.takeLast(minOf(3, hintDigits.length)))) &&
                (hintDigits.length >= 3 || c.bankName.contains(det.sourceLabel, true) || det.sourceLabel.contains(c.bankName, true))
        }
    }
    val matchedAccount = remember(activeAccounts, hintDigits, det.sourceLabel) {
        if (matchedCard != null) null
        else activeAccounts.firstOrNull { a ->
            hintDigits.length >= 3 && a.lastFourDigits.endsWith(hintDigits.takeLast(3))
        } ?: activeAccounts.firstOrNull { a ->
            det.sourceLabel.isNotBlank() && (a.institution.contains(det.sourceLabel, true) || det.sourceLabel.contains(a.institution, true))
        } ?: activeAccounts.firstOrNull()
    }
    var merchant by remember { mutableStateOf(det.merchant) }
    var selectedAccountId by remember(matchedAccount) { mutableStateOf(matchedAccount?.id) }
    var selectedCardId by remember(matchedCard) { mutableStateOf(matchedCard?.id) }
    var selectedType by remember(det) {
        mutableStateOf(
            when {
                det.suggestedCategoryId == "cat_refund" -> TransactionType.REFUND
                det.direction == DetectionDirection.CREDIT.name -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }
        )
    }
    var selectedCategoryId by remember { mutableStateOf(det.suggestedCategoryId) }
    var isCcBillPayment by remember { mutableStateOf(matchedCard != null && selectedType == TransactionType.TRANSFER) }
    val filteredCats = remember(categories, selectedType) {
        val wantIncome = selectedType == TransactionType.INCOME || selectedType == TransactionType.REFUND
        categories.filter { !it.isArchived && it.type == if (wantIncome) CategoryType.INCOME.name else CategoryType.EXPENSE.name }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pick category & file entry", style = MaterialTheme.typography.headlineSmallEmphasized)
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Merchant") },
                singleLine = true,
                shape = ExpressiveShapes.CardCompact,
                modifier = Modifier.fillMaxWidth()
            )
            Text("PUT AS", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
            ExpressiveConnectedButtonGroup(
                options = listOf(
                    ConnectedGroupOption(TransactionType.EXPENSE, "Expense"),
                    ConnectedGroupOption(TransactionType.INCOME, "Income"),
                    ConnectedGroupOption(TransactionType.TRANSFER, "Transfer"),
                    ConnectedGroupOption(TransactionType.REFUND, "Refund")
                ),
                selected = selectedType,
                onSelect = { newType ->
                    selectedType = newType
                    val wantIncome = newType == TransactionType.INCOME || newType == TransactionType.REFUND
                    if (newType == TransactionType.TRANSFER) {
                        selectedCategoryId = null
                    } else if (newType == TransactionType.REFUND) {
                        selectedCategoryId = categories.firstOrNull { !it.isArchived && it.id == "cat_refund" }?.id
                    } else {
                        val validForType = categories.any {
                            !it.isArchived &&
                                it.id == selectedCategoryId &&
                                it.type == if (wantIncome) CategoryType.INCOME.name else CategoryType.EXPENSE.name
                        }
                        if (!validForType) selectedCategoryId = null
                    }
                },
                scrollable = true
            )
            if (activeAccounts.isNotEmpty() || cards.isNotEmpty()) {
                Text("TARGET ACCOUNT OR CARD", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeAccounts.forEach { acct ->
                        FilterChip(
                            selected = selectedAccountId == acct.id && selectedCardId == null,
                            onClick = {
                                selectedAccountId = acct.id
                                selectedCardId = null
                                isCcBillPayment = false
                            },
                            label = { Text(acct.name) },
                            shape = CircleShape
                        )
                    }
                    cards.filter { !it.isDeleted }.forEach { card ->
                        FilterChip(
                            selected = selectedCardId == card.id,
                            onClick = {
                                selectedCardId = card.id
                                if (selectedType == TransactionType.TRANSFER) {
                                    isCcBillPayment = true
                                } else {
                                    selectedAccountId = null
                                }
                            },
                            label = { Text("${card.bankName} ••${card.lastFourDigits}") },
                            shape = CircleShape
                        )
                    }
                }
            }
            if (selectedType != TransactionType.TRANSFER && filteredCats.isNotEmpty()) {
                Text(
                    text = if (selectedCategoryId == null) "PICK CATEGORY" else "CATEGORY",
                    style = ExpressiveTextStyles.eyebrow,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCats.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) },
                            shape = CircleShape
                        )
                    }
                }
            }
            Button(
                onClick = {
                    onApprove(
                        selectedAccountId,
                        selectedCardId,
                        selectedCategoryId,
                        merchant,
                        selectedType,
                        isCcBillPayment
                    )
                },
                enabled = selectedType == TransactionType.TRANSFER || selectedCategoryId != null,
                shapes = appButtonShapes(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Post to ledger")
            }
        }
    }
}
