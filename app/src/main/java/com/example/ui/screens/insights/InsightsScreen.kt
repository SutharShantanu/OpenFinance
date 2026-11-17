package com.example.ui.screens.insights

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.MoneyFormatter
import com.example.domain.engine.HealthWeightConfig
import com.example.ui.components.AmountText
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.DailySpendingChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveProgressBar
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.IncomeExpenseBarChart
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.NetWorthLineChart
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.LocalFinancialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val res = runCatching { writeTextToUri(context, it, viewModel.generateCsvReport()) }
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "CSV report exported." else "Failed to export CSV report."
                )
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val res = runCatching { writeTextToUri(context, it, viewModel.generateJsonReport()) }
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "JSON financial report exported." else "Failed to export JSON report."
                )
            }
        }
    }

    Scaffold(
        modifier = modifier.testTag("insights_screen"),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                MonthSelectorBar(
                    monthKey = state.selectedMonthKey,
                    hideBalances = state.prefs.hideBalances,
                    onPrevMonth = { viewModel.shiftMonth(-1) },
                    onNextMonth = { viewModel.shiftMonth(1) },
                    onToggleHideBalances = viewModel::toggleHideBalances
                )
            }

            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                ExpressiveConnectedButtonGroup(
                    options = listOf(
                        ConnectedGroupOption(0, "Overview"),
                        ConnectedGroupOption(1, "Categories"),
                        ConnectedGroupOption(2, "Net Worth"),
                        ConnectedGroupOption(3, "Health & AI")
                    ),
                    selected = selectedTab,
                    onSelect = { selectedTab = it },
                    scrollable = true
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(ExpressiveMotion.effectsDefault()) togetherWith
                        fadeOut(ExpressiveMotion.effectsFast())
                },
                label = "insights_tab_transition"
            ) { tab ->
                when (tab) {
                    0 -> OverviewTab(
                        state = state,
                        onExportCsv = { exportCsvLauncher.launch("openfinance_${state.selectedMonthKey}.csv") },
                        onExportJson = { exportJsonLauncher.launch("openfinance_${state.selectedMonthKey}.json") }
                    )
                    1 -> CategoriesTab(state = state)
                    2 -> NetWorthTab(state = state)
                    3 -> HealthAndAiTab(
                        state = state,
                        onUpdateWeights = viewModel::updateWeights,
                        onAskAi = viewModel::askAi,
                        onOpenAiSettings = onOpenAiSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewTab(
    state: InsightsUiState,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit
) {
    val currentFlow = state.monthlyTrend.lastOrNull()
    val prevFlow = state.monthlyTrend.getOrNull(state.monthlyTrend.size - 2)
    val finColors = LocalFinancialColors.current
    val hasAnyTrendData = state.monthlyTrend.any { it.incomePaise > 0L || it.expensePaise > 0L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!hasAnyTrendData && state.paymentBreakdown.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Insights,
                    title = "No Analytics Yet",
                    subtitle = "Record income, expenses, or load demo data from Home to view 6-month cash-flow trends and daily patterns."
                )
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "6-Month Income vs Expense",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            ProvenanceBadge("Savings Rate: ${currentFlow?.savingsRatePercent ?: 0}%")
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        IncomeExpenseBarChart(
                            summaries = state.monthlyTrend,
                            masked = state.prefs.hideBalances
                        )
                        if (currentFlow != null && prevFlow != null && prevFlow.expensePaise > 0L) {
                            val delta = currentFlow.expensePaise - prevFlow.expensePaise
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (delta >= 0) {
                                    "Spending is ${MoneyFormatter.formatCompactPaise(delta, state.prefs.hideBalances)} higher than last month."
                                } else {
                                    "Spending is ${MoneyFormatter.formatCompactPaise(-delta, state.prefs.hideBalances)} lower than last month."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (delta > 0) finColors.expense else finColors.income
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Daily Spending Pattern", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        DailySpendingChart(
                            dailySeries = state.dailySeries,
                            masked = state.prefs.hideBalances
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Payment Method Breakdown")
                Spacer(modifier = Modifier.height(6.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardMedium
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.paymentBreakdown.isEmpty()) {
                            Text("No confirmed expenses for this month.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            state.paymentBreakdown.forEach { pm ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${pm.method.label} (${pm.count})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AmountText(paise = pm.amountPaise, masked = state.prefs.hideBalances)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Export Reports")
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onExportCsv,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                    OutlinedButton(
                        onClick = onExportJson,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(60.dp)) }
    }
}

@Composable
private fun CategoriesTab(state: InsightsUiState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.categoryBreakdown.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Category,
                    title = "No Category Spend This Month",
                    subtitle = "Confirmed expenses for the selected month will appear here broken down by India-first categories."
                )
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardLarge,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        CategoryDonutChart(
                            items = state.categoryBreakdown,
                            masked = state.prefs.hideBalances
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Category Share", style = MaterialTheme.typography.titleMedium)
                            val total = state.categoryBreakdown.sumOf { it.amountPaise }
                            AmountText(
                                paise = total,
                                masked = state.prefs.hideBalances,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                "${state.categoryBreakdown.size} active categories",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(state.categoryBreakdown) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = ExpressiveShapes.CardCompact
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(item.colorHex))
                            )
                            Column {
                                Text(item.categoryName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${item.sharePercent}% of spending",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        AmountText(paise = item.amountPaise, masked = state.prefs.hideBalances)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(60.dp)) }
    }
}

@Composable
private fun NetWorthTab(state: InsightsUiState) {
    val finColors = LocalFinancialColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = ExpressiveShapes.HeroAsymmetric,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        "Estimated Net Worth",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    AmountText(
                        paise = state.netWorthPaise,
                        masked = state.prefs.hideBalances,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Assets",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            AmountText(
                                paise = state.totalAssetsPaise,
                                masked = state.prefs.hideBalances,
                                compact = true,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                "Total Debt (Cards + Loans)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Spacer(Modifier.height(2.dp))
                            Surface(
                                color = finColors.expenseContainer,
                                shape = CircleShape
                            ) {
                                AmountText(
                                    paise = state.totalCardDebtPaise + state.totalLoanDebtPaise,
                                    masked = state.prefs.hideBalances,
                                    compact = true,
                                    color = finColors.onExpenseContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = ExpressiveShapes.CardLarge
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Net Worth Trajectory (6 Months)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    NetWorthLineChart(
                        points = state.netWorthHistory,
                        masked = state.prefs.hideBalances
                    )
                }
            }
        }

        item {
            SectionHeader(title = "3-Month Cash-Flow Forecast")
            Spacer(Modifier.height(4.dp))
            Text(
                "Estimates based on trailing 3-month averages, confirmed recurring bills, and active EMIs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.forecast.forEach { fc ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = ExpressiveShapes.CardCompact
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(fc.monthLabel, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                AmountText(
                                    paise = fc.projectedNetCashFlowPaise,
                                    masked = state.prefs.hideBalances,
                                    showPlusSign = true,
                                    color = if (fc.projectedNetCashFlowPaise >= 0) finColors.income else finColors.expense
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (state.prefs.hideBalances) "Income • Committed • Discretionary masked"
                                else "Est. Income ${MoneyFormatter.formatCompactPaise(fc.projectedIncomePaise)} • Committed ${MoneyFormatter.formatCompactPaise(fc.committedEmisAndBillsPaise)} • Discretionary ${MoneyFormatter.formatCompactPaise(fc.estimatedDiscretionaryPaise)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(60.dp)) }
    }
}

@Composable
private fun HealthAndAiTab(
    state: InsightsUiState,
    onUpdateWeights: (HealthWeightConfig) -> Unit,
    onAskAi: (String) -> Unit,
    onOpenAiSettings: () -> Unit
) {
    var showWeightTuner by remember { mutableStateOf(false) }
    var aiQuestion by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = ExpressiveShapes.CardLarge
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Financial Health Score",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showWeightTuner = !showWeightTuner }) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Weights")
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HealthScoreGauge(
                            score = state.healthReport.overallScore,
                            gradeLabel = state.healthReport.gradeLabel
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Explainable 6-Factor Index",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Computed 100% locally from your savings rate, debt load, emergency reserve, card utilization, budgets, and financial discipline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showWeightTuner,
                        enter = expandVertically(ExpressiveMotion.spatialDefault()) + fadeIn(ExpressiveMotion.effectsDefault()),
                        exit = shrinkVertically(ExpressiveMotion.spatialFast()) + fadeOut(ExpressiveMotion.effectsFast())
                    ) {
                        val w = state.healthWeights
                        val totalWt = w.savingsRateWeight + w.debtToIncomeWeight + w.emergencyFundWeight +
                            w.creditUtilizationWeight + w.budgetAdherenceWeight + w.paymentDisciplineWeight
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Total Weight: $totalWt% (normalized)", style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = { onUpdateWeights(HealthWeightConfig()) }) {
                                    Text("Reset Defaults")
                                }
                            }
                            Text("Savings Rate (${w.savingsRateWeight}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = w.savingsRateWeight.toFloat(),
                                onValueChange = { onUpdateWeights(w.copy(savingsRateWeight = it.toInt())) },
                                valueRange = 5f..45f
                            )
                            Text("Debt-to-Income (${w.debtToIncomeWeight}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = w.debtToIncomeWeight.toFloat(),
                                onValueChange = { onUpdateWeights(w.copy(debtToIncomeWeight = it.toInt())) },
                                valueRange = 5f..40f
                            )
                            Text("Emergency Reserve (${w.emergencyFundWeight}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = w.emergencyFundWeight.toFloat(),
                                onValueChange = { onUpdateWeights(w.copy(emergencyFundWeight = it.toInt())) },
                                valueRange = 5f..40f
                            )
                            Text("Credit Utilization (${w.creditUtilizationWeight}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = w.creditUtilizationWeight.toFloat(),
                                onValueChange = { onUpdateWeights(w.copy(creditUtilizationWeight = it.toInt())) },
                                valueRange = 5f..35f
                            )
                            Text("Budget Adherence (${w.budgetAdherenceWeight}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = w.budgetAdherenceWeight.toFloat(),
                                onValueChange = { onUpdateWeights(w.copy(budgetAdherenceWeight = it.toInt())) },
                                valueRange = 5f..35f
                            )
                            Text("Financial & Payment Discipline (${w.paymentDisciplineWeight}%)", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = w.paymentDisciplineWeight.toFloat(),
                                onValueChange = { onUpdateWeights(w.copy(paymentDisciplineWeight = it.toInt())) },
                                valueRange = 5f..30f
                            )
                        }
                    }
                }
            }
        }

        items(state.healthReport.metrics, key = { it.id }) { metric ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = ExpressiveShapes.CardCompact
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${metric.title} (${metric.weightPercent}% wt)",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${metric.valueLabel} • ${metric.score}/100",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    ExpressiveProgressBar(
                        progress = metric.score / 100f,
                        contentDescription = "${metric.title} score ${metric.score} out of 100"
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(metric.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Optional BYOK AI Insights Assistant
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                shape = ExpressiveShapes.CardLarge
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Text("Optional AI Insights (BYOK)", style = MaterialTheme.typography.titleMedium)
                    }

                    if (!state.prefs.aiEnabled || !state.prefs.aiConsentGranted || !state.prefs.hasAiKey) {
                        Text(
                            "AI is disabled by default. Configure your own Gemini or OpenAI-compatible API key in Settings with explicit privacy consent if you want natural-language summaries.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(onClick = onOpenAiSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Configure BYOK AI in Settings")
                        }
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "How much did I spend on food this month?",
                                "Which category increased the most?",
                                "Can I afford a ₹10,000 purchase next month?"
                            ).forEach { prompt ->
                                AssistChip(
                                    onClick = {
                                        aiQuestion = prompt
                                        onAskAi(prompt)
                                    },
                                    label = { Text(prompt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = aiQuestion,
                            onValueChange = { aiQuestion = it },
                            label = { Text("Ask a financial question") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (!state.aiLoading && aiQuestion.isNotBlank()) {
                                        onAskAi(aiQuestion)
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onAskAi(aiQuestion) },
                            enabled = !state.aiLoading && aiQuestion.isNotBlank(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            if (state.aiLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Analyze Summary")
                        }
                        state.aiError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        state.aiAnswer?.let { answer ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = ExpressiveShapes.CardCompact,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(answer, style = MaterialTheme.typography.bodyMedium)
                                    state.aiDisclaimer?.let { disc ->
                                        Text(disc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(60.dp)) }
    }
}

private suspend fun writeTextToUri(context: Context, uri: Uri, content: String) {
    withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output stream")
    }
}
