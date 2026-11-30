@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.insights

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.ui.components.AmountText
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.ConnectedGroupOption
import com.example.ui.components.DailySpendingChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveProgressBar
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.ExpressiveShapeSeat
import com.example.ui.components.ExpressiveSplitButton
import com.example.ui.components.HeaderButtonGroup
import com.example.ui.components.HealthScoreGauge
import com.example.ui.components.IncomeExpenseBarChart
import com.example.ui.components.MenuAction
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.NetWorthLineChart
import com.example.ui.components.OdometerAmountText
import com.example.ui.components.ProvenanceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SlidingTabContent
import com.example.ui.components.SplitButtonDropdownItem
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.appButtonShapes
import com.example.ui.theme.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel,
    onOpenAiSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    var subTab by remember { mutableIntStateOf(0) } // 0=Overview, 1=Categories, 2=Net Worth, 3=Health & AI
    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val payload = pendingExportContent
        pendingExportContent = null
        if (uri != null && payload != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray())
                    }
                }.onSuccess {
                    haptic(ExpressiveHaptic.Confirm)
                    snackbarHostState.showSnackbar("Report saved to device.")
                }.onFailure {
                    snackbarHostState.showSnackbar("Could not write export file.")
                }
            }
        }
    }

    fun exportCsv() {
        scope.launch {
            pendingExportContent = viewModel.generateCsvReport()
            createDocLauncher.launch("openfinance-${state.selectedMonthKey}.csv")
        }
    }

    fun exportJson() {
        scope.launch {
            pendingExportContent = viewModel.generateJsonReport()
            createDocLauncher.launch("openfinance-backup-${state.selectedMonthKey}.json")
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("insights_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Insights", style = MaterialTheme.typography.headlineLarge) },
                actions = {
                    HeaderButtonGroup(
                        actions = listOf(
                            MenuAction(Icons.Filled.Settings, "AI Settings", onClick = onOpenAiSettings)
                        )
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MonthSelectorBar(
                monthKey = state.selectedMonthKey,
                hideBalances = state.prefs.hideBalances,
                onPrevMonth = { viewModel.shiftMonth(-1) },
                onNextMonth = { viewModel.shiftMonth(1) },
                onToggleHideBalances = { viewModel.toggleHideBalances() }
            )

            ExpressiveConnectedButtonGroup(
                options = listOf(
                    ConnectedGroupOption(0, "Overview"),
                    ConnectedGroupOption(1, "Categories"),
                    ConnectedGroupOption(2, "Net Worth"),
                    ConnectedGroupOption(3, "Health & AI")
                ),
                selected = subTab,
                onSelect = { subTab = it }
            )

            SlidingTabContent(
                targetState = subTab,
                order = listOf(0, 1, 2, 3),
                modifier = Modifier.weight(1f)
            ) { tab ->
                when (tab) {
                    0 -> OverviewTab(
                        state = state,
                        onExportCsv = ::exportCsv,
                        onExportJson = ::exportJson,
                        onShareText = { summaryText ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summaryText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Monthly Summary"))
                        }
                    )

                    1 -> CategoriesBreakdownTab(state = state)

                    2 -> NetWorthTab(state = state)

                    else -> HealthAndAiTab(
                        state = state,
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
    onExportJson: () -> Unit,
    onShareText: (String) -> Unit
) {
    val currentFlow = state.monthlyTrend.lastOrNull()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.monthlyTrend.isEmpty() && state.paymentBreakdown.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.PieChart,
                    title = "No spending trends yet",
                    subtitle = "Once transactions are recorded or detected, cash-flow trends & breakdowns appear here."
                )
            }
        } else {
            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("6-Month Cash Flow", style = MaterialTheme.typography.titleMediumEmphasized)
                            ProvenanceBadge("Savings ${currentFlow?.savingsRatePercent ?: 0}%")
                        }
                        IncomeExpenseBarChart(
                            summaries = state.monthlyTrend,
                            masked = state.prefs.hideBalances
                        )
                        // Month-over-month change, as value pills (spending going up is bad news).
                        val prevFlow = state.monthlyTrend.getOrNull(state.monthlyTrend.size - 2)
                        if (currentFlow != null && prevFlow != null && !state.prefs.hideBalances) {
                            fun pct(now: Long, before: Long) = if (before == 0L) null else ((now - before) * 100 / before).toInt()
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 12.dp)
                            ) {
                                Text("vs last month", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                pct(currentFlow.expensePaise, prevFlow.expensePaise)?.let { d ->
                                    com.example.ui.components.ValuePill("spent ${kotlin.math.abs(d)}%", up = d >= 0, good = d < 0)
                                }
                                pct(currentFlow.incomePaise, prevFlow.incomePaise)?.let { d ->
                                    com.example.ui.components.ValuePill("income ${kotlin.math.abs(d)}%", up = d >= 0, good = d >= 0)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        DailySpendingChart(
                            dailySeries = state.dailySeries,
                            masked = state.prefs.hideBalances
                        )
                    }
                }
            }

            if (state.paymentBreakdown.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Payment Method Mix")
                        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                            state.paymentBreakdown.forEachIndexed { idx, pm ->
                                ExpressiveSegmentedItem(
                                    index = idx,
                                    count = state.paymentBreakdown.size,
                                    headline = pm.method.label,
                                    supporting = "${pm.count} transactions",
                                    trailing = {
                                        AmountText(
                                            paise = pm.amountPaise,
                                            masked = state.prefs.hideBalances,
                                            style = MaterialTheme.typography.titleSmallEmphasized
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Export & Reports")
                    ExpressiveSplitButton(
                        primaryLabel = "Export CSV Ledger",
                        primaryIcon = Icons.Filled.TableView,
                        onPrimaryClick = onExportCsv,
                        tonal = true,
                        dropdownItems = listOf(
                            SplitButtonDropdownItem("Export JSON Snapshot", Icons.Filled.Download, onExportJson),
                            SplitButtonDropdownItem("Share Monthly Summary", Icons.AutoMirrored.Filled.Send) {
                                val summary = "OpenFinance ${DateUtils.formatMonthLabel(state.selectedMonthKey)}: " +
                                    "Savings Rate ${currentFlow?.savingsRatePercent ?: 0}%."
                                onShareText(summary)
                            }
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoriesBreakdownTab(state: InsightsUiState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.categoryBreakdown.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.PieChart,
                    title = "No category expenses",
                    subtitle = "No categorized expenses were recorded in ${DateUtils.formatMonthLabel(state.selectedMonthKey)}."
                )
            }
        } else {
            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryDonutChart(
                            items = state.categoryBreakdown,
                            masked = state.prefs.hideBalances
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                    state.categoryBreakdown.forEachIndexed { idx, item ->
                        ExpressiveSegmentedItem(
                            index = idx,
                            count = state.categoryBreakdown.size,
                            headline = item.categoryName,
                            supporting = "${item.sharePercent}% of monthly outflow",
                            leading = {
                                ExpressiveShapeSeat(
                                    seed = item.categoryName,
                                    containerColor = Color(item.colorHex).copy(alpha = 0.16f),
                                    contentColor = Color(item.colorHex),
                                    size = 38.dp
                                ) {
                                    Text(
                                        text = "${item.sharePercent}%",
                                        style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            },
                            trailing = {
                                AmountText(
                                    paise = item.amountPaise,
                                    masked = state.prefs.hideBalances,
                                    style = MaterialTheme.typography.titleSmallEmphasized
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetWorthTab(state: InsightsUiState) {
    val finColors = LocalFinancialColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("NET WORTH", style = ExpressiveTextStyles.eyebrow)
                    OdometerAmountText(
                        paise = state.netWorthPaise,
                        masked = state.prefs.hideBalances,
                        style = MaterialTheme.typography.displaySmallEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NetWorthPill("Assets", state.totalAssetsPaise, finColors.income, state.prefs.hideBalances, Modifier.weight(1f))
                        NetWorthPill("Card Debt", state.totalCardDebtPaise, finColors.warning, state.prefs.hideBalances, Modifier.weight(1f))
                        NetWorthPill("Loans", state.totalLoanDebtPaise, finColors.expense, state.prefs.hideBalances, Modifier.weight(1f))
                    }
                }
            }
        }

        if (state.netWorthHistory.isNotEmpty()) {
            item {
                Card(
                    shape = ExpressiveShapes.CardLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Net Worth Trajectory", style = MaterialTheme.typography.titleMediumEmphasized)
                        NetWorthLineChart(
                            points = state.netWorthHistory,
                            masked = state.prefs.hideBalances
                        )
                    }
                }
            }
        }

        if (state.forecast.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "3-Month Cash-Flow Forecast")
                    Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                        state.forecast.forEachIndexed { idx, f ->
                            ExpressiveSegmentedItem(
                                index = idx,
                                count = state.forecast.size,
                                headline = f.monthLabel,
                                supporting = "Committed bills & EMIs deducted",
                                trailing = {
                                    AmountText(
                                        paise = f.projectedNetCashFlowPaise,
                                        masked = state.prefs.hideBalances,
                                        showPlusForPositive = true,
                                        style = MaterialTheme.typography.titleSmallEmphasized
                                    )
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
private fun NetWorthPill(
    label: String,
    paise: Long,
    accent: Color,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = ExpressiveShapes.CardMedium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            AmountText(
                paise = paise,
                masked = masked,
                color = accent,
                style = ExpressiveTextStyles.dataSmall.copy(fontWeight = FontWeight.Bold),
                compact = true
            )
        }
    }
}

@Composable
private fun HealthAndAiTab(
    state: InsightsUiState,
    onAskAi: (String) -> Unit,
    onOpenAiSettings: () -> Unit
) {
    var questionText by remember { mutableStateOf("") }
    val haptic = rememberHaptics()
    val finColors = LocalFinancialColors.current
    val report = state.healthReport

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("FINANCIAL WELLNESS SCORE", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                    HealthScoreGauge(
                        score = report.overallScore,
                        gradeLabel = report.gradeLabel
                    )
                    Text(
                        text = buildString {
                            append(if (report.hasSalaryRecord) "Derived from fixed salary in-hand" else "Derived from credited income")
                            append(", expenses, card debt, EMIs & repayments")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.latestSalary?.let { sal ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = if (state.prefs.hideBalances) {
                                    "CTC & PF baseline active"
                                } else {
                                    "CTC ${MoneyFormatter.formatCompactPaise(sal.annualCtcPaise)} · Gross/mo ${MoneyFormatter.formatCompactPaise(sal.monthlyGrossPaise)} · PF/ded ${MoneyFormatter.formatCompactPaise(sal.pfContributionPaise + sal.deductionsPaise)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NetWorthPill(
                            label = if (report.hasSalaryRecord) "In-Hand / mo" else "Income / mo",
                            paise = report.monthlySalaryBaselinePaise,
                            accent = finColors.income,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                        NetWorthPill(
                            label = "Spent / mo",
                            paise = report.monthlyExpensesPaise,
                            accent = finColors.expense,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NetWorthPill(
                            label = "Card Debt",
                            paise = report.totalCardDebtPaise,
                            accent = MaterialTheme.colorScheme.tertiary,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                        NetWorthPill(
                            label = "EMIs / mo",
                            paise = report.monthlyEmiPaise,
                            accent = MaterialTheme.colorScheme.primary,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                val metrics = report.metrics
                metrics.forEachIndexed { idx, metric ->
                    val barColor = when {
                        metric.score >= 80 -> finColors.income
                        metric.score >= 60 -> finColors.warning
                        else -> finColors.expense
                    }
                    Surface(
                        shape = ListStyle.Segmented.shapeFor(idx, metrics.size),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${metric.title} · ${metric.weightPercent}%",
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    modifier = Modifier.weight(1f)
                                )
                                ProvenanceBadge("${metric.score}/100")
                            }
                            Text(metric.valueLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(metric.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ExpressiveProgressBar(progress = metric.score / 100f, activeColor = barColor, wavy = true)
                        }
                    }
                }
            }
        }

        // BYOK AI Assistant
        item {
            Card(
                shape = ExpressiveShapes.CardLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExpressiveShapeSeat(
                                seed = "byok_ai",
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.tertiary,
                                size = 38.dp
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text("Private AI Insights", style = MaterialTheme.typography.titleMediumEmphasized)
                                Text(
                                    text = if (state.prefs.aiEnabled && state.prefs.hasAiKey) {
                                        "Ready (${state.prefs.aiProvider.label})"
                                    } else {
                                        "Optional BYOK API key required"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        FilledTonalButton(onClick = onOpenAiSettings, shapes = appButtonShapes()) {
                            Text("Configure")
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Where can I trim 15% this month?",
                            "How fast can I clear credit debt?",
                            "Evaluate my emergency runway"
                        ).forEach { prompt ->
                            FilterChip(
                                selected = questionText == prompt,
                                onClick = { questionText = prompt },
                                label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shape = CircleShape
                            )
                        }
                    }

                    OutlinedTextField(
                        value = questionText,
                        onValueChange = { questionText = it },
                        label = { Text("Ask about your monthly trends…") },
                        shape = ExpressiveShapes.CardMedium,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            haptic(ExpressiveHaptic.Tap)
                            onAskAi(questionText)
                        },
                        enabled = questionText.isNotBlank() && !state.aiLoading,
                        shapes = appButtonShapes(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (state.aiLoading) {
                            ExpressiveLoadingIndicator(size = 20.dp, contained = false, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing…")
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ask Private AI")
                        }
                    }

                    state.aiError?.let { err ->
                        Surface(
                            shape = ExpressiveShapes.CardCompact,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    state.aiAnswer?.let { answer ->
                        Surface(
                            shape = ExpressiveShapes.CardMedium,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(answer, style = MaterialTheme.typography.bodyMedium)
                                state.aiDisclaimer?.let { disc ->
                                    Text(
                                        text = disc,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
