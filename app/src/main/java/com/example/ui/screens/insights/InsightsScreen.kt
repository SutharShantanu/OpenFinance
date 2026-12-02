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
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.AttachFile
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

    var subTab by remember { mutableIntStateOf(0) } // 0=Overview, 1=Categories, 2=Net Worth, 3=Tax, 4=Health & AI
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showInvestmentDialog by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<com.example.data.local.entity.InvestmentEntity?>(null) }
    var deletingInvestment by remember { mutableStateOf<com.example.data.local.entity.InvestmentEntity?>(null) }

    androidx.compose.runtime.LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val payload = pendingExportBytes
        pendingExportBytes = null
        if (uri != null && payload != null) {
            scope.launch {
                runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload)
                        }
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
            pendingExportBytes = viewModel.generateCsvReport().toByteArray()
            createDocLauncher.launch("openfinance-${state.selectedMonthKey}.csv")
        }
    }

    fun exportJson() {
        scope.launch {
            pendingExportBytes = viewModel.generateJsonReport().toByteArray()
            createDocLauncher.launch("openfinance-backup-${state.selectedMonthKey}.json")
        }
    }

    fun exportMonthlyPdf() {
        scope.launch {
            pendingExportBytes = viewModel.generateMonthlyPdfBytes(context)
            createDocLauncher.launch("openfinance-statement-${state.selectedMonthKey}.pdf")
        }
    }

    fun exportAnnualPdf() {
        scope.launch {
            val yr = state.selectedMonthKey.take(4)
            pendingExportBytes = viewModel.generateAnnualPdfBytes(context)
            createDocLauncher.launch("openfinance-annual-$yr.pdf")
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
                    ConnectedGroupOption(3, "Tax"),
                    ConnectedGroupOption(4, "Health & AI")
                ),
                selected = subTab,
                scrollable = true,
                onSelect = { subTab = it }
            )

            SlidingTabContent(
                targetState = subTab,
                order = listOf(0, 1, 2, 3, 4),
                modifier = Modifier.weight(1f)
            ) { tab ->
                when (tab) {
                    0 -> OverviewTab(
                        state = state,
                        onExportCsv = ::exportCsv,
                        onExportJson = ::exportJson,
                        onExportMonthlyPdf = ::exportMonthlyPdf,
                        onExportAnnualPdf = ::exportAnnualPdf,
                        onShareText = { summaryText ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summaryText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Monthly Summary"))
                        }
                    )

                    1 -> CategoriesBreakdownTab(state = state)

                    2 -> NetWorthAndInvestmentsTab(
                        state = state,
                        onAddInvestment = { editingInvestment = null; showInvestmentDialog = true },
                        onEditInvestment = { inv -> editingInvestment = inv; showInvestmentDialog = true },
                        onDeleteInvestment = { inv -> deletingInvestment = inv },
                        onRefreshNav = viewModel::refreshInvestmentNav,
                        onImportEpf = viewModel::importEpfFromSalaryOrSms,
                        onEditAccountRate = viewModel::updateAccountInterestRate
                    )

                    3 -> TaxRegimeTab(
                        state = state,
                        onUpdateTaxInputs = viewModel::updateTaxInputs
                    )

                    else -> HealthAndAiTab(
                        state = state,
                        onAskAi = { q, doc -> viewModel.askAi(q, doc) },
                        onClearChat = viewModel::clearAiChat,
                        onOpenAiSettings = onOpenAiSettings
                    )
                }
            }
        }
    }

    if (showInvestmentDialog) {
        AddEditInvestmentDialog(
            initial = editingInvestment,
            onSave = { inv ->
                viewModel.saveInvestment(inv)
                showInvestmentDialog = false
                editingInvestment = null
            },
            onDismiss = {
                showInvestmentDialog = false
                editingInvestment = null
            }
        )
    }

    deletingInvestment?.let { inv ->
        com.example.ui.components.ConfirmDestructiveDialog(
            title = "Remove investment",
            message = "Delete '${inv.name}' from net worth tracking?",
            onConfirm = {
                viewModel.deleteInvestment(inv)
                deletingInvestment = null
            },
            onDismiss = { deletingInvestment = null }
        )
    }
}

@Composable
private fun OverviewTab(
    state: InsightsUiState,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onExportMonthlyPdf: () -> Unit,
    onExportAnnualPdf: () -> Unit,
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
                        SectionHeader(title = "Payment method mix")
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

            state.yearInReview?.let { yr ->
                item {
                    Card(
                        shape = ExpressiveShapes.CardLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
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
                                Text("Year in Review (${yr.year})", style = MaterialTheme.typography.titleMediumEmphasized)
                                ProvenanceBadge("${yr.savingsRatePercent}% saved")
                            }
                            com.example.ui.components.SummaryList {
                                fun m(p: Long) = if (state.prefs.hideBalances) "••••" else MoneyFormatter.formatCompactPaise(p)
                                com.example.ui.components.SummaryRow("Annual income", m(yr.totalIncomePaise), tone = com.example.ui.components.SummaryTone.Positive)
                                com.example.ui.components.SummaryRow("Annual spend", m(yr.totalExpensePaise))
                                com.example.ui.components.SummaryRow("Peak spend month", "${yr.highestSpendMonthLabel} (${m(yr.highestSpendMonthPaise)})")
                                com.example.ui.components.SummaryRow("Best savings month", "${yr.bestSavingsMonthLabel} (${m(yr.bestSavingsMonthPaise)})")
                                yr.topCategories.firstOrNull()?.let { c ->
                                    com.example.ui.components.SummaryRow("Top category", "${c.categoryName} (${c.sharePercent}%)")
                                }
                                yr.topMerchants.firstOrNull()?.let { merch ->
                                    com.example.ui.components.SummaryRow("Top merchant", "${merch.merchant} (${m(merch.totalPaise)})")
                                }
                                com.example.ui.components.SummaryRow("Goals completed", "${yr.goalsCompletedCount}", total = true)
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Export & PDF reports")
                    ExpressiveSplitButton(
                        primaryLabel = "Monthly PDF Statement",
                        primaryIcon = Icons.Filled.Description,
                        onPrimaryClick = onExportMonthlyPdf,
                        tonal = true,
                        dropdownItems = listOf(
                            SplitButtonDropdownItem("Annual PDF Report (${state.yearInReview?.year ?: ""})", Icons.Filled.Description, onExportAnnualPdf),
                            SplitButtonDropdownItem("Export CSV Ledger", Icons.Filled.TableView, onExportCsv),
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
private fun HealthAndAiTab(
    state: InsightsUiState,
    onAskAi: (String, com.example.platform.files.AttachedDocument?) -> Unit,
    onClearChat: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    var questionText by remember { mutableStateOf("") }
    val haptic = rememberHaptics()
    val finColors = LocalFinancialColors.current
    val report = state.healthReport
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var attachment by remember { mutableStateOf<com.example.platform.files.AttachedDocument?>(null) }
    var attachError by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val pickDocument = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            reading = true
            attachError = null
            scope.launch {
                val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { com.example.platform.files.DocumentText.read(context, uri) }
                }
                r.onSuccess { attachment = it }.onFailure { attachError = it.message ?: "Couldn't read that file" }
                reading = false
            }
        }
    }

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
                        NetWorthMetricPill(
                            label = if (report.hasSalaryRecord) "In-Hand / mo" else "Income / mo",
                            paise = report.monthlySalaryBaselinePaise,
                            accent = finColors.income,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                        NetWorthMetricPill(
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
                        NetWorthMetricPill(
                            label = "Card debt",
                            paise = report.totalCardDebtPaise,
                            accent = MaterialTheme.colorScheme.tertiary,
                            masked = state.prefs.hideBalances,
                            modifier = Modifier.weight(1f)
                        )
                        NetWorthMetricPill(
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
                                Text("Private AI insights", style = MaterialTheme.typography.titleMediumEmphasized)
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

                    // Conversation: questions on the right, answers on the left; saved and used as context.
                    state.aiChat.forEach { turn ->
                        ChatBubble(text = if (turn.attachmentName.isNotBlank()) "📎 ${turn.attachmentName}\n${turn.question}" else turn.question, mine = true)
                        AiAnswerBubble(turn)
                    }
                    if (state.aiLoading) {
                        Surface(shape = ExpressiveShapes.CardMedium, color = MaterialTheme.colorScheme.surface) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ExpressiveLoadingIndicator(size = 24.dp, contained = false)
                                Text("Thinking with your numbers…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (state.aiChat.isEmpty()) Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Where can I trim 15% this month?",
                            "How fast can I clear my debts?",
                            "Am I saving enough against my loans?"
                        ).forEach { prompt ->
                            androidx.compose.material3.SuggestionChip(
                                onClick = { questionText = prompt },
                                label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    // Attached document: read on the phone; only its text goes to your AI provider, with this question.
                    attachment?.let { doc ->
                        androidx.compose.material3.InputChip(
                            selected = true,
                            onClick = { attachment = null },
                            label = { Text("${doc.name} · ${doc.text.length / 1000}k chars", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove ${doc.name}", modifier = Modifier.size(18.dp)) }
                        )
                    }
                    if (reading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveLoadingIndicator(size = 20.dp, contained = false)
                        Text("Reading document…", style = MaterialTheme.typography.bodySmall)
                    }
                    attachError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    OutlinedTextField(
                        value = questionText,
                        onValueChange = { questionText = it },
                        placeholder = { Text(if (attachment != null) "Ask about this document…" else if (state.aiChat.isEmpty()) "Ask about your money…" else "Ask a follow-up…") },
                        leadingIcon = {
                            androidx.compose.material3.IconButton(onClick = { pickDocument.launch(arrayOf("application/pdf", "text/*")) }, enabled = !state.aiLoading && !reading) {
                                Icon(Icons.Filled.AttachFile, contentDescription = "Attach a PDF or text document")
                            }
                        },
                        shape = CircleShape,
                        maxLines = 4,
                        trailingIcon = {
                            androidx.compose.material3.FilledIconButton(
                                onClick = {
                                    haptic(ExpressiveHaptic.Tap)
                                    onAskAi(questionText.trim(), attachment)
                                    questionText = ""
                                    attachment = null
                                },
                                enabled = questionText.isNotBlank() && !state.aiLoading,
                                modifier = Modifier.padding(end = 4.dp)
                            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send") }
                        },
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.aiChat.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Remembers this chat (on this phone) for follow-ups.",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.TextButton(onClick = onClearChat) { Text("Clear chat") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(text: String, mine: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 6.dp, bottomEnd = if (mine) 6.dp else 20.dp),
            color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            contentColor = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        }
    }
}

/** An AI answer, with light formatting: headings, "- " bullets and **bold**; model and disclaimer below. */
@Composable
private fun AiAnswerBubble(turn: com.example.ui.screens.insights.AiChatTurn) {
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
        color = if (turn.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (turn.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            turn.answer.lines().filter { it.isNotBlank() }.forEach { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("#") -> Text(richText(line.trimStart('#').trim()), style = MaterialTheme.typography.titleSmall)
                    line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        Text(richText(line.drop(2)), style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> Text(richText(line), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                if (turn.isError) "Couldn't get an answer" else listOf(turn.modelUsed, "AI estimate: check figures before big decisions").filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** **bold** spans to bold text. */
private fun richText(s: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    val parts = s.split("**")
    parts.forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}
