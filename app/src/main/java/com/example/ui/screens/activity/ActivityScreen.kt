package com.example.ui.screens.activity

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CategoryType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveFabMenu
import com.example.ui.components.FabActionItem
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.components.categoryIconForName
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.expressivePressScale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    viewModel: ActivityViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showFilters by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var showNewTransaction by remember { mutableStateOf(false) }
    var initialTransactionType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var fabExpanded by remember { mutableStateOf(false) }
    var selectedDetailTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var confirmDeleteTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var confirmDeleteCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var refundTemplateTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var reversalTemplateTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var showPasteSmsDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var editingDetection by remember { mutableStateOf<DetectionRecordEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        modifier = modifier.testTag("activity_screen"),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExpressiveFabMenu(
                    expanded = fabExpanded,
                    onExpandedChange = { fabExpanded = it },
                    items = listOf(
                        FabActionItem(
                            label = "Add Expense",
                            icon = Icons.Filled.Add,
                            onClick = {
                                initialTransactionType = TransactionType.EXPENSE
                                showNewTransaction = true
                            },
                            testTag = "fab_add_expense"
                        ),
                        FabActionItem(
                            label = "Add Income",
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            onClick = {
                                initialTransactionType = TransactionType.INCOME
                                showNewTransaction = true
                            },
                            testTag = "fab_add_income"
                        ),
                        FabActionItem(
                            label = "Transfer / Card Pay",
                            icon = Icons.Filled.Repeat,
                            onClick = {
                                initialTransactionType = TransactionType.TRANSFER
                                showNewTransaction = true
                            },
                            testTag = "fab_add_transfer"
                        ),
                        FabActionItem(
                            label = "Paste SMS / Alert",
                            icon = Icons.Filled.ContentPaste,
                            onClick = { showPasteSmsDialog = true },
                            testTag = "fab_paste_sms"
                        )
                    ),
                    primaryContentDescription = "Open transaction actions menu"
                )
            } else if (selectedTab == 2) {
                FloatingActionButton(
                    onClick = { showAddCategoryDialog = true },
                    shape = ExpressiveShapes.CardMedium,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_category")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add category")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                ExpressiveConnectedButtonGroup(
                    options = listOf(
                        ConnectedGroupOption(0, "Transactions", testTag = "activity_tab_transactions"),
                        ConnectedGroupOption(
                            1,
                            "Review",
                            badgeCount = state.pendingDetections.size,
                            testTag = "activity_tab_review"
                        ),
                        ConnectedGroupOption(2, "Categories", testTag = "activity_tab_categories")
                    ),
                    selected = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(ExpressiveMotion.effectsDefault()) togetherWith
                        fadeOut(ExpressiveMotion.effectsFast())
                },
                label = "activity_tab_content"
            ) { tab ->
                when (tab) {
                    0 -> TransactionsTabContent(
                        state = state,
                        showFilters = showFilters,
                        onToggleFilters = { showFilters = !showFilters },
                        onUpdateFilters = viewModel::updateFilters,
                        onClearFilters = viewModel::clearFilters,
                        onSelectTransaction = { selectedDetailTx = it },
                        onOpenAdd = { showNewTransaction = true }
                    )
                    1 -> ReviewQueueContent(
                        detections = state.pendingDetections,
                        categories = state.categories,
                        masked = state.prefs.hideBalances,
                        onOpenPasteSms = { showPasteSmsDialog = true },
                        onQuickApprove = viewModel::quickApproveDetection,
                        onEditApprove = { editingDetection = it },
                        onDismiss = viewModel::dismissDetection
                    )
                    2 -> CategoriesContent(
                        categories = state.categories,
                        onDeleteCategory = { confirmDeleteCategory = it }
                    )
                }
            }
        }
    }

    if (showNewTransaction || editingTransaction != null || refundTemplateTx != null || reversalTemplateTx != null) {
        val initialTx = editingTransaction
            ?: refundTemplateTx?.let { orig ->
                TransactionEntity(
                    amountPaise = orig.amountPaise,
                    type = TransactionType.REFUND.name,
                    accountId = orig.accountId,
                    creditCardId = orig.creditCardId,
                    merchant = orig.merchant,
                    description = "Refund for ${orig.merchant}",
                    linkedTransactionId = orig.id
                )
            }
            ?: reversalTemplateTx?.let { orig ->
                TransactionEntity(
                    amountPaise = orig.amountPaise,
                    type = TransactionType.REVERSAL.name,
                    accountId = orig.accountId,
                    creditCardId = orig.creditCardId,
                    merchant = orig.merchant,
                    description = "Reversal for ${orig.merchant}",
                    linkedTransactionId = orig.id
                )
            }
        TransactionEditorSheet(
            initialTransaction = initialTx,
            initialType = initialTx?.let { TransactionType.valueOf(it.type) } ?: initialTransactionType,
            accounts = state.accounts,
            creditCards = state.creditCards,
            categories = state.categories,
            recentTransactions = state.allTransactions,
            onSave = { tx ->
                viewModel.saveTransaction(tx)
                showNewTransaction = false
                editingTransaction = null
                refundTemplateTx = null
                reversalTemplateTx = null
            },
            onDismiss = {
                showNewTransaction = false
                editingTransaction = null
                refundTemplateTx = null
                reversalTemplateTx = null
            }
        )
    }

    selectedDetailTx?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            accountName = state.accounts.firstOrNull { it.id == tx.accountId }?.name
                ?: state.creditCards.firstOrNull { it.id == tx.creditCardId }?.let { "${it.bankName} ${it.nickname}" }
                ?: "Unassigned",
            categoryName = state.categories.firstOrNull { it.id == tx.categoryId }?.name ?: "Uncategorized",
            masked = state.prefs.hideBalances,
            onMarkReviewed = {
                viewModel.markReviewed(tx)
                selectedDetailTx = null
            },
            onEdit = {
                selectedDetailTx = null
                editingTransaction = tx
            },
            onRecordRefund = {
                selectedDetailTx = null
                refundTemplateTx = tx
            },
            onRecordReversal = {
                selectedDetailTx = null
                reversalTemplateTx = tx
            },
            onDelete = {
                selectedDetailTx = null
                confirmDeleteTx = tx
            },
            onDismiss = { selectedDetailTx = null }
        )
    }

    confirmDeleteTx?.let { tx ->
        ConfirmDestructiveDialog(
            title = "Delete Transaction?",
            message = "Remove ${tx.merchant} (${MoneyFormatter.formatPaise(tx.amountPaise)})?",
            onConfirm = {
                viewModel.deleteTransaction(tx)
                confirmDeleteTx = null
            },
            onDismiss = { confirmDeleteTx = null }
        )
    }

    confirmDeleteCategory?.let { cat ->
        ConfirmDestructiveDialog(
            title = "Delete Category?",
            message = "Remove custom category '${cat.name}'? Existing transactions keep their historical records.",
            onConfirm = {
                viewModel.deleteCategory(cat)
                confirmDeleteCategory = null
            },
            onDismiss = { confirmDeleteCategory = null }
        )
    }

    if (showPasteSmsDialog) {
        PasteSmsDialog(
            onParse = { raw ->
                viewModel.parsePastedSms(raw)
                showPasteSmsDialog = false
            },
            onDismiss = { showPasteSmsDialog = false }
        )
    }

    if (showAddCategoryDialog) {
        AddCategoryDialog(
            onCreate = { name, type ->
                viewModel.saveCategory(name, type)
                showAddCategoryDialog = false
            },
            onDismiss = { showAddCategoryDialog = false }
        )
    }

    editingDetection?.let { det ->
        EditApproveDetectionSheet(
            det = det,
            accounts = state.accounts.filter { !it.isArchived },
            cards = state.creditCards,
            categories = state.categories,
            onApprove = { acctId, cardId, catId, merchant ->
                viewModel.approveDetection(det, acctId, cardId, catId, merchant)
                editingDetection = null
            },
            onDismiss = { editingDetection = null }
        )
    }
}

@Composable
private fun TransactionsTabContent(
    state: ActivityUiState,
    showFilters: Boolean,
    onToggleFilters: () -> Unit,
    onUpdateFilters: ((ActivityFilterState) -> ActivityFilterState) -> Unit,
    onClearFilters: () -> Unit,
    onSelectTransaction: (TransactionEntity) -> Unit,
    onOpenAdd: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.filters.searchQuery,
                    onValueChange = { q -> onUpdateFilters { it.copy(searchQuery = q) } },
                    placeholder = { Text("Search merchant, notes...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = CircleShape,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_search_input")
                )
                Surface(
                    shape = ExpressiveShapes.SquircleIcon,
                    color = if (showFilters) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    IconButton(
                        onClick = onToggleFilters,
                        modifier = Modifier.testTag("tx_filter_toggle")
                    ) {
                        Icon(
                            Icons.Filled.FilterList,
                            contentDescription = "Toggle filters",
                            tint = if (showFilters) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = showFilters,
                enter = expandVertically(ExpressiveMotion.spatialDefault()) + fadeIn(ExpressiveMotion.effectsDefault()),
                exit = shrinkVertically(ExpressiveMotion.spatialFast()) + fadeOut(ExpressiveMotion.effectsFast())
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Filter by Type", style = MaterialTheme.typography.labelLarge)
                        val typeOptions = listOf(ConnectedGroupOption<TransactionType?>(null, "All")) +
                            TransactionType.entries.map { ConnectedGroupOption<TransactionType?>(it, it.label) }
                        ExpressiveConnectedButtonGroup(
                            options = typeOptions,
                            selected = state.filters.typeFilter,
                            onSelect = { t -> onUpdateFilters { it.copy(typeFilter = t) } },
                            scrollable = true
                        )

                        Text("Sort Order", style = MaterialTheme.typography.labelLarge)
                        ExpressiveConnectedButtonGroup(
                            options = TransactionSortOption.entries.map { ConnectedGroupOption(it, it.label) },
                            selected = state.filters.sortOption,
                            onSelect = { opt -> onUpdateFilters { it.copy(sortOption = opt) } },
                            scrollable = true
                        )

                        if (state.accounts.isNotEmpty()) {
                            Text("Filter by Account", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = state.filters.accountFilterId == null,
                                    onClick = { onUpdateFilters { it.copy(accountFilterId = null) } },
                                    label = { Text("All Accounts") }
                                )
                                state.accounts.forEach { acct ->
                                    FilterChip(
                                        selected = state.filters.accountFilterId == acct.id,
                                        onClick = { onUpdateFilters { it.copy(accountFilterId = acct.id) } },
                                        label = { Text(acct.name) }
                                    )
                                }
                            }
                        }

                        if (state.categories.isNotEmpty()) {
                            Text("Filter by Category", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = state.filters.categoryFilterId == null,
                                    onClick = { onUpdateFilters { it.copy(categoryFilterId = null) } },
                                    label = { Text("All Categories") }
                                )
                                state.categories.forEach { cat ->
                                    FilterChip(
                                        selected = state.filters.categoryFilterId == cat.id,
                                        onClick = { onUpdateFilters { it.copy(categoryFilterId = cat.id) } },
                                        label = { Text(cat.name) }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.filters.minRupees,
                                onValueChange = { v -> onUpdateFilters { it.copy(minRupees = v) } },
                                label = { Text("Min ₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = state.filters.maxRupees,
                                onValueChange = { v -> onUpdateFilters { it.copy(maxRupees = v) } },
                                label = { Text("Max ₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        TextButton(onClick = onClearFilters) {
                            Text("Reset All Filters")
                        }
                    }
                }
            }
        }

        if (state.filteredPending.isNotEmpty()) {
            item {
                Text(
                    text = "Pending Transactions (${state.filteredPending.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = finColors.warning
                )
            }
            items(state.filteredPending, key = { "p_${it.id}" }) { tx ->
                TransactionRowCard(
                    tx = tx,
                    category = categoryMap[tx.categoryId],
                    masked = state.prefs.hideBalances,
                    onClick = { onSelectTransaction(tx) }
                )
            }
        }

        if (state.filteredConfirmed.isEmpty() && state.filteredPending.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No Transactions Found",
                    subtitle = "Add your first manual entry, paste a bank alert in the Review tab, or adjust active search filters.",
                    primaryActionLabel = "Record Transaction",
                    onPrimaryAction = onOpenAdd
                )
            }
        } else {
            items(state.filteredConfirmed, key = { it.id }) { tx ->
                TransactionRowCard(
                    tx = tx,
                    category = categoryMap[tx.categoryId],
                    masked = state.prefs.hideBalances,
                    onClick = { onSelectTransaction(tx) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun TransactionRowCard(
    tx: TransactionEntity,
    category: CategoryEntity?,
    masked: Boolean,
    onClick: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val txType = runCatching { TransactionType.valueOf(tx.type) }.getOrDefault(TransactionType.EXPENSE)
    val amtColor = when (txType) {
        TransactionType.INCOME, TransactionType.REFUND -> finColors.income
        TransactionType.EXPENSE -> finColors.expense
        else -> MaterialTheme.colorScheme.onSurface
    }
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = ExpressiveShapes.CardCompact,
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(ExpressiveShapes.SquircleIcon)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIconForName(category?.iconName ?: "category"),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = tx.merchant.ifBlank { txType.label },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${category?.name ?: txType.label} • ${tx.paymentMethod} • ${DateUtils.formatFriendlyDateTime(tx.timestampMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                AmountText(
                    paise = if (txType == TransactionType.EXPENSE) -tx.amountPaise else tx.amountPaise,
                    masked = masked,
                    showPlusSign = txType == TransactionType.INCOME || txType == TransactionType.REFUND,
                    style = MaterialTheme.typography.titleSmall,
                    color = amtColor
                )
                if (!tx.isReviewed) {
                    ProvenanceBadge("Unreviewed")
                }
            }
        }
    }
}

@Composable
private fun ReviewQueueContent(
    detections: List<DetectionRecordEntity>,
    categories: List<CategoryEntity>,
    masked: Boolean,
    onOpenPasteSms: () -> Unit,
    onQuickApprove: (DetectionRecordEntity) -> Unit,
    onEditApprove: (DetectionRecordEntity) -> Unit,
    onDismiss: (DetectionRecordEntity) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedButton(
                onClick = onOpenPasteSms,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paste_sms_button")
            ) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Paste Bank SMS / Alert Text")
            }
        }

        if (detections.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Check,
                    title = "Review Queue Clear",
                    subtitle = "Captured UPI/bank notifications, pasted SMS alerts, and imported CSV entries appear here for confirmation."
                )
            }
        } else {
            items(detections, key = { it.id }) { det ->
                val catName = categoryMap[det.suggestedCategoryId]?.name ?: "Suggested"
                val confTier = when {
                    det.confidencePercent >= 90 -> "High (${det.confidencePercent}%)"
                    det.confidencePercent >= 70 -> "Medium (${det.confidencePercent}%)"
                    else -> "Low (${det.confidencePercent}%)"
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(det.merchant, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${det.sourceLabel} • ${DateUtils.formatFriendlyDateTime(det.timestampMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            AmountText(
                                paise = if (det.direction == DetectionDirection.DEBIT.name) -det.amountPaise else det.amountPaise,
                                masked = masked,
                                showPlusSign = det.direction == DetectionDirection.CREDIT.name,
                                color = if (det.direction == DetectionDirection.CREDIT.name) finColors.income else finColors.expense
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProvenanceBadge(confTier)
                            ProvenanceBadge(catName)
                            if (det.accountHint.isNotEmpty()) {
                                ProvenanceBadge(det.accountHint)
                            }
                        }

                        if (det.matchedDuplicateTxId != null) {
                            Surface(
                                color = finColors.warningContainer,
                                shape = ExpressiveShapes.CardCompact,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = finColors.warning, modifier = Modifier.size(16.dp))
                                    Text(
                                        "Possible duplicate of an existing transaction",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onDismiss(det) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Dismiss")
                            }
                            OutlinedButton(
                                onClick = { onEditApprove(det) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Edit")
                            }
                            Button(
                                onClick = { onQuickApprove(det) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Approve")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun CategoriesContent(
    categories: List<CategoryEntity>,
    onDeleteCategory: (CategoryEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories, key = { it.id }) { cat ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = ExpressiveShapes.CardCompact
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIconForName(cat.iconName),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                cat.type.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!cat.isDefault) {
                        IconButton(
                            onClick = { onDeleteCategory(cat) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete category")
                        }
                    } else {
                        ProvenanceBadge("Default")
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDetailSheet(
    tx: TransactionEntity,
    accountName: String,
    categoryName: String,
    masked: Boolean,
    onMarkReviewed: () -> Unit,
    onEdit: () -> Unit,
    onRecordRefund: () -> Unit,
    onRecordReversal: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tx.merchant.ifBlank { tx.type },
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close details")
                }
            }

            AmountText(
                paise = tx.amountPaise,
                masked = masked,
                style = MaterialTheme.typography.headlineMedium
            )
            Text("Type: ${tx.type} • Status: ${tx.status}", style = MaterialTheme.typography.bodyMedium)
            Text("Account / Card: $accountName", style = MaterialTheme.typography.bodySmall)
            Text("Category: $categoryName • Method: ${tx.paymentMethod}", style = MaterialTheme.typography.bodySmall)
            Text("Source: ${tx.source} • ${DateUtils.formatDateTime(tx.timestampMillis)}", style = MaterialTheme.typography.bodySmall)
            if (tx.description.isNotBlank()) Text("Description: ${tx.description}", style = MaterialTheme.typography.bodySmall)
            if (tx.notes.isNotBlank()) Text("Notes: ${tx.notes}", style = MaterialTheme.typography.bodySmall)

            if (!tx.receiptUri.isNullOrBlank()) {
                AsyncImage(
                    model = tx.receiptUri,
                    contentDescription = "Receipt photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(ExpressiveShapes.CardCompact),
                    contentScale = ContentScale.Crop
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!tx.isReviewed) {
                    OutlinedButton(onClick = onMarkReviewed, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mark Reviewed")
                    }
                }
                if (tx.type == TransactionType.EXPENSE.name) {
                    OutlinedButton(onClick = onRecordRefund, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refund")
                    }
                    OutlinedButton(onClick = onRecordReversal, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reversal")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = onEdit,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
            }
        }
    }
}

@Composable
private fun PasteSmsDialog(
    onParse: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var smsText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text("Paste Bank SMS / Alert") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Parsed locally on-device. OTPs and promotional messages are automatically ignored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = smsText,
                    onValueChange = { smsText = it; errorMsg = null },
                    label = { Text("SMS or alert message") },
                    placeholder = { Text("e.g. INR 1,450.00 debited from A/c XX4821 at Swiggy...") },
                    isError = errorMsg != null,
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (smsText.isBlank()) {
                        errorMsg = "Paste an SMS or bank alert message to parse."
                        return@Button
                    }
                    onParse(smsText)
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Parse Locally")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddCategoryDialog(
    onCreate: (String, CategoryType) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(CategoryType.EXPENSE) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text("New Category") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Category Name") },
                    isError = errorMsg != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                errorMsg?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Enter a category name."
                        return@Button
                    }
                    onCreate(name.trim(), type)
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditApproveDetectionSheet(
    det: DetectionRecordEntity,
    accounts: List<AccountEntity>,
    cards: List<CreditCardEntity>,
    categories: List<CategoryEntity>,
    onApprove: (String?, String?, String?, String) -> Unit,
    onDismiss: () -> Unit
) {
    val hintDigits = remember(det.accountHint) { det.accountHint.filter { it.isDigit() } }
    val preMatchedCard = remember(cards, hintDigits) {
        if (hintDigits.length == 4) cards.firstOrNull { it.lastFourDigits == hintDigits } else null
    }
    val preMatchedAcct = remember(accounts, hintDigits) {
        if (hintDigits.length == 4) accounts.firstOrNull { it.lastFourDigits == hintDigits } else null
    }
    val wantType = if (det.direction == DetectionDirection.CREDIT.name) "INCOME" else "EXPENSE"
    val filteredCats = remember(categories, wantType) {
        categories.filter { it.type == wantType }.ifEmpty { categories }
    }

    var merchant by remember { mutableStateOf(det.merchant) }
    var useCard by remember { mutableStateOf(preMatchedCard != null) }
    var selectedAccountId by remember { mutableStateOf(preMatchedAcct?.id ?: accounts.firstOrNull()?.id) }
    var selectedCardId by remember { mutableStateOf(preMatchedCard?.id ?: cards.firstOrNull()?.id) }
    var selectedCatId by remember {
        mutableStateOf(
            det.suggestedCategoryId?.takeIf { id -> filteredCats.any { it.id == id } }
                ?: filteredCats.firstOrNull()?.id
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                Text("Review & Confirm Detection", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it; errorMsg = null },
                label = { Text("Merchant") },
                isError = errorMsg != null && merchant.isBlank(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (cards.isNotEmpty() && det.direction == DetectionDirection.DEBIT.name) {
                ExpressiveConnectedButtonGroup(
                    options = listOf(
                        ConnectedGroupOption(false, "Bank Account"),
                        ConnectedGroupOption(true, "Credit Card")
                    ),
                    selected = useCard,
                    onSelect = { useCard = it; errorMsg = null }
                )
            }

            if (useCard && cards.isNotEmpty()) {
                Text("Credit Card", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cards.forEach { card ->
                        FilterChip(
                            selected = selectedCardId == card.id,
                            onClick = { selectedCardId = card.id; errorMsg = null },
                            label = { Text("${card.nickname} ••${card.lastFourDigits}") }
                        )
                    }
                }
            } else if (accounts.isNotEmpty()) {
                Text("Account", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    accounts.forEach { acct ->
                        FilterChip(
                            selected = selectedAccountId == acct.id,
                            onClick = { selectedAccountId = acct.id; errorMsg = null },
                            label = { Text(acct.name) }
                        )
                    }
                }
            }

            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filteredCats.forEach { cat ->
                    FilterChip(
                        selected = selectedCatId == cat.id,
                        onClick = { selectedCatId = cat.id },
                        label = { Text(cat.name) }
                    )
                }
            }

            errorMsg?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                )
            }

            Button(
                onClick = {
                    val cleanMerchant = merchant.trim()
                    if (cleanMerchant.isEmpty()) {
                        errorMsg = "Merchant name cannot be blank."
                        return@Button
                    }
                    if (useCard && selectedCardId == null) {
                        errorMsg = "Select a credit card."
                        return@Button
                    }
                    onApprove(
                        if (useCard) null else selectedAccountId,
                        if (useCard) selectedCardId else null,
                        selectedCatId,
                        cleanMerchant
                    )
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Text("Confirm & Post")
            }
        }
    }
}
