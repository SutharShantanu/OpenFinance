package com.example.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.TransactionType
import com.example.ui.components.AmountText
import com.example.ui.components.BankDiscoverySheet
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveProgressBar
import com.example.ui.components.ExpressiveSplitButton
import com.example.ui.components.ExpressiveSplitMenuItem
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TransactionEditorSheet
import com.example.ui.components.categoryIconForName
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.expressivePressScale

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToActivity: () -> Unit,
    onNavigateToInsights: () -> Unit,
    onNavigateToPlanning: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = LocalFinancialColors.current
    var editorInitialType by remember { mutableStateOf<TransactionType?>(null) }
    var showAddFirstAccount by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = "OpenFinance",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Offline-first Personal Finance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.pendingDetectionCount > 0) {
                        AssistChip(
                            onClick = onNavigateToActivity,
                            shape = CircleShape,
                            label = { Text("${state.pendingDetectionCount} Pending") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onNavigateToActivity,
                        modifier = Modifier
                            .testTag("home_notification_button")
                            .semantics {
                                contentDescription = if (state.pendingDetectionCount > 0) {
                                    "${state.pendingDetectionCount} pending payment notifications"
                                } else {
                                    "Notifications and Activity"
                                }
                            }
                    ) {
                        BadgedBox(
                            badge = {
                                if (state.pendingDetectionCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ) {
                                        Text(
                                            text = if (state.pendingDetectionCount > 99) "99+" else "${state.pendingDetectionCount}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (state.pendingDetectionCount > 0) {
                                    Icons.Filled.NotificationsActive
                                } else {
                                    Icons.Filled.Notifications
                                },
                                contentDescription = null,
                                tint = if (state.pendingDetectionCount > 0) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            MonthSelectorBar(
                monthKey = state.selectedMonthKey,
                hideBalances = state.prefs.hideBalances,
                onPrevMonth = { viewModel.shiftMonth(-1) },
                onNextMonth = { viewModel.shiftMonth(1) },
                onToggleHideBalances = viewModel::toggleHideBalances
            )
        }

        if (state.isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp)
                        .semantics { contentDescription = "Loading financial overview" },
                    contentAlignment = Alignment.Center
                ) {
                    ExpressiveLoadingIndicator()
                }
            }
        } else if (state.isEmptyState) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "Welcome to OpenFinance",
                    subtitle = "Your financial records stay private on this device. Start by adding your first bank/cash account, or explore with realistic Indian sample data.",
                    primaryActionLabel = "Load Realistic INR Demo Data",
                    onPrimaryAction = viewModel::loadDemoData,
                    secondaryActionLabel = "Link Bank via SIM (GPay / PhonePe)",
                    onSecondaryAction = { showAddFirstAccount = true }
                )
            }
        } else {
            // M3 Expressive Hero Balance Card (Asymmetric Container + Display Numeral)
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveShapes.HeroAsymmetric,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(22.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Available Balance",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            ProvenanceBadge("Calculated")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        AnimatedContent(
                            targetState = state.totalAvailableBalancePaise to state.prefs.hideBalances,
                            transitionSpec = {
                                fadeIn(ExpressiveMotion.effectsDefault()) togetherWith
                                    fadeOut(ExpressiveMotion.effectsFast())
                            },
                            label = "hero_balance_anim"
                        ) { (bal, hidden) ->
                            AmountText(
                                paise = bal,
                                masked = hidden,
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = ExpressiveShapes.CardMedium,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Net Worth",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                    AmountText(
                                        paise = state.netWorthPaise,
                                        masked = state.prefs.hideBalances,
                                        compact = true,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "Credit Card Debt",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                    AmountText(
                                        paise = state.totalCardDebtPaise,
                                        masked = state.prefs.hideBalances,
                                        compact = true,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Monthly Income / Expense / Savings Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatTile(
                        title = "Income",
                        paise = state.monthlyCashFlow.incomePaise,
                        masked = state.prefs.hideBalances,
                        accentColor = finColors.income,
                        containerColor = finColors.incomeContainer.copy(alpha = 0.65f),
                        icon = Icons.Filled.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        title = "Expenses",
                        paise = state.monthlyCashFlow.expensePaise,
                        masked = state.prefs.hideBalances,
                        accentColor = finColors.expense,
                        containerColor = finColors.expenseContainer.copy(alpha = 0.65f),
                        icon = Icons.Filled.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        title = "Savings",
                        paise = state.monthlyCashFlow.savingsPaise,
                        masked = state.prefs.hideBalances,
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                        icon = Icons.Filled.Savings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // M3 Expressive Split Button + Quick Pill Actions
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveSplitButton(
                        primaryLabel = "Add Expense",
                        primaryIcon = Icons.Filled.Add,
                        onPrimaryClick = { editorInitialType = TransactionType.EXPENSE },
                        primaryTestTag = "quick_add_expense",
                        menuItems = listOf(
                            ExpressiveSplitMenuItem(
                                label = "Add Income",
                                icon = Icons.Filled.ArrowDownward,
                                onClick = { editorInitialType = TransactionType.INCOME }
                            ),
                            ExpressiveSplitMenuItem(
                                label = "Transfer / Pay Card",
                                icon = Icons.AutoMirrored.Filled.CompareArrows,
                                onClick = { editorInitialType = TransactionType.TRANSFER }
                            ),
                            ExpressiveSplitMenuItem(
                                label = "Open Analytics",
                                icon = Icons.Filled.Insights,
                                onClick = onNavigateToInsights
                            )
                        )
                    )
                    FilledTonalButton(
                        onClick = { editorInitialType = TransactionType.INCOME },
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quick_add_income")
                    ) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Income")
                    }
                    FilledTonalButton(
                        onClick = { editorInitialType = TransactionType.TRANSFER },
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quick_transfer")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Transfer")
                    }
                }
            }

            // Accounts Horizontal Strip
            if (state.accountSummaries.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Accounts",
                        actionLabel = "Manage",
                        onActionClick = onNavigateToSettings
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.accountSummaries.forEach { summary ->
                            val cardInteraction = remember { MutableInteractionSource() }
                            Card(
                                modifier = Modifier
                                    .width(178.dp)
                                    .expressivePressScale(cardInteraction)
                                    .clickable(
                                        interactionSource = cardInteraction,
                                        indication = androidx.compose.material3.ripple(),
                                        onClick = onNavigateToSettings
                                    ),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                shape = ExpressiveShapes.CardMedium
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = summary.account.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = AccountType.valueOf(summary.account.type).label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    AmountText(
                                        paise = summary.balancePaise,
                                        masked = state.prefs.hideBalances,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    ProvenanceBadge(summary.account.balanceProvenance.lowercase().replaceFirstChar { it.uppercase() })
                                }
                            }
                        }
                    }
                }
            }

            // Financial Alerts
            if (state.alerts.isNotEmpty()) {
                item {
                    SectionHeader(title = "Financial Alerts")
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.alerts.take(3).forEach { alert ->
                            val onAlertClick = {
                                if (alert.id == "alert_pending_det") onNavigateToActivity() else onNavigateToPlanning()
                            }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (alert.isWarning) finColors.warningContainer else finColors.infoContainer
                                ),
                                shape = ExpressiveShapes.CardMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onAlertClick)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(ExpressiveShapes.SquircleIcon)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (alert.isWarning) Icons.Filled.WarningAmber else Icons.Filled.NotificationsActive,
                                            contentDescription = null,
                                            tint = if (alert.isWarning) finColors.warning else finColors.info
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            alert.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            alert.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Budget Progress
            if (state.budgetProgress.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Monthly Budgets",
                        actionLabel = "Planning",
                        onActionClick = onNavigateToPlanning
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = ExpressiveShapes.CardLarge,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            state.budgetProgress.take(4).forEach { bp ->
                                val progress = (bp.progressPercent / 100f).coerceIn(0f, 1f)
                                val barColor = when {
                                    bp.progressPercent >= 100 -> finColors.expense
                                    bp.progressPercent >= 75 -> finColors.warning
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(bp.budget.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (state.prefs.hideBalances) "•• / ••" else
                                                "${MoneyFormatter.formatCompactPaise(bp.spentPaise)} / ${MoneyFormatter.formatCompactPaise(bp.effectiveLimitPaise)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    ExpressiveProgressBar(
                                        progress = progress,
                                        color = barColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Upcoming Payments & EMIs
            if (state.upcomingObligations.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Upcoming Payments & EMIs",
                        actionLabel = "Calendar",
                        onActionClick = onNavigateToPlanning
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = ExpressiveShapes.CardLarge
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            state.upcomingObligations.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = ExpressiveShapes.SquircleIcon,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Filled.Schedule,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${item.subtitle} • Due ${DateUtils.formatDayMonth(item.dueDateMillis)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    AmountText(
                                        paise = item.amountPaise,
                                        masked = state.prefs.hideBalances,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Savings Goals Snapshot
            if (state.activeGoals.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Savings Goals",
                        actionLabel = "View All",
                        onActionClick = onNavigateToPlanning
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.activeGoals.forEach { goal ->
                            val pct = if (goal.targetAmountPaise > 0L) {
                                (goal.savedAmountPaise.toFloat() / goal.targetAmountPaise.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                shape = ExpressiveShapes.CardMedium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(goal.name, style = MaterialTheme.typography.titleSmall)
                                        ProvenanceBadge("${(pct * 100).toInt()}%")
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    ExpressiveProgressBar(progress = pct)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (state.prefs.hideBalances) "Target: ₹ •••••" else
                                            "${MoneyFormatter.formatCompactPaise(goal.savedAmountPaise)} saved of ${MoneyFormatter.formatCompactPaise(goal.targetAmountPaise)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Transactions
            item {
                SectionHeader(
                    title = "Recent Transactions",
                    actionLabel = "See All",
                    onActionClick = onNavigateToActivity
                )
            }
            if (state.recentTransactions.isEmpty()) {
                item {
                    Text(
                        text = "No transactions recorded for ${DateUtils.formatMonthLabel(state.selectedMonthKey)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(state.recentTransactions, key = { it.id }) { tx ->
                    val category = state.categories.firstOrNull { it.id == tx.categoryId }
                    val txType = runCatching { TransactionType.valueOf(tx.type) }.getOrDefault(TransactionType.EXPENSE)
                    val amtColor = when (txType) {
                        TransactionType.INCOME, TransactionType.REFUND -> finColors.income
                        TransactionType.EXPENSE -> finColors.expense
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val rowInteraction = remember { MutableInteractionSource() }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = ExpressiveShapes.CardCompact,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressivePressScale(rowInteraction)
                            .clickable(
                                interactionSource = rowInteraction,
                                indication = androidx.compose.material3.ripple(),
                                onClick = onNavigateToActivity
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
                                        text = "${category?.name ?: txType.label} • ${DateUtils.formatFriendlyDateTime(tx.timestampMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            AmountText(
                                paise = if (txType == TransactionType.EXPENSE) -tx.amountPaise else tx.amountPaise,
                                masked = state.prefs.hideBalances,
                                showPlusSign = txType == TransactionType.INCOME || txType == TransactionType.REFUND,
                                style = MaterialTheme.typography.titleSmall,
                                color = amtColor
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    editorInitialType?.let { initialType ->
        TransactionEditorSheet(
            initialTransaction = null,
            initialType = initialType,
            accounts = state.accountSummaries.map { it.account },
            creditCards = state.creditCards,
            categories = state.categories,
            recentTransactions = state.allTransactions,
            onSave = { tx ->
                viewModel.saveTransaction(tx)
                editorInitialType = null
            },
            onDismiss = { editorInitialType = null }
        )
    }

    if (showAddFirstAccount) {
        BankDiscoverySheet(
            existingAccounts = state.accountSummaries.map { it.account },
            notificationRecords = emptyList(),
            onLinkAccount = { acct ->
                viewModel.saveAccount(acct)
                showAddFirstAccount = false
            },
            onManualAddFallback = {
                // Keep sheet or fallback
            },
            onDismiss = { showAddFirstAccount = false }
        )
    }
}

@Composable
private fun SummaryStatTile(
    title: String,
    paise: Long,
    masked: Boolean,
    accentColor: Color,
    containerColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.CardMedium,
        color = containerColor
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = accentColor)
            }
            Spacer(modifier = Modifier.height(8.dp))
            AmountText(
                paise = paise,
                masked = masked,
                compact = true,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun QuickCreateAccountDialog(
    onCreate: (AccountEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var institution by remember { mutableStateOf("") }
    var openingBalance by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(AccountType.SAVINGS) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ExpressiveShapes.CardLarge,
        title = { Text("Add First Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Account Name (e.g. HDFC Savings)") },
                    isError = error != null && name.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Bank / Wallet Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openingBalance,
                    onValueChange = { openingBalance = it; error = null },
                    label = { Text("Opening Balance (INR)") },
                    prefix = { Text("₹ ") },
                    isError = error != null && openingBalance.isNotBlank() && MoneyFormatter.parseNonNegativeRupeesToPaise(openingBalance) == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                error?.let {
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
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        error = "Please enter an account name."
                        return@Button
                    }
                    val paise = if (openingBalance.isBlank()) 0L
                    else MoneyFormatter.parseNonNegativeRupeesToPaise(openingBalance)
                    if (paise == null) {
                        error = "Enter a valid non-negative numeric balance."
                        return@Button
                    }
                    onCreate(
                        AccountEntity(
                            name = cleanName,
                            type = selectedType.name,
                            institution = institution.trim(),
                            openingBalancePaise = paise,
                            balanceProvenance = BalanceProvenance.CALCULATED.name
                        )
                    )
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Create Account")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Cancel") }
        }
    )
}
