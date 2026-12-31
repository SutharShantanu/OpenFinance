@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.insights

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.domain.engine.OpportunityKind
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.components.StitchTopBar
import com.example.ui.theme.ExpressiveHaptic
import com.example.ui.theme.rememberHaptics
import kotlinx.coroutines.launch

@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel,
    onOpenSalarySettings: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    /** "CARDS", "CARDS:id" or "LOANS:id:schedule"; see PlanningScreen. */
    onOpenPlanning: (String) -> Unit = {},
    onOpenAccount: (String) -> Unit = {},
    onOpenIous: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    // null = the Insights landing page.
    var stack by rememberSaveable { mutableStateOf(listOf<String>()) }
    val section = stack.lastOrNull()
    val go = { page: String -> haptic(ExpressiveHaptic.Tap); stack = ArrayList(stack + page) }
    val pop = { stack = ArrayList(stack.dropLast(1)) }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    androidx.activity.compose.BackHandler(enabled = section != null, onBack = pop)
    var rateTarget by remember { mutableStateOf<com.example.domain.engine.AccountInterestEstimate?>(null) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showInvestmentDialog by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<com.example.data.local.entity.InvestmentEntity?>(null) }
    var deletingInvestment by remember { mutableStateOf<com.example.data.local.entity.InvestmentEntity?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.loadCachedSlips(context)
    }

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
                        context.contentResolver.openOutputStream(uri)!!.use { out ->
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

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("insights_screen"),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val open = section
            if (open == null) StitchTopBar {
                StitchTextAction(text = "Reports", onClick = { go("exports") })
            }
            else StitchSubHeader(title = insightsTitle(open, state), onBack = pop) {
                when (open) {
                    "health" -> StitchTextAction("Next steps", { go("opportunities") })
                    "spending" -> StitchTextAction("Alerts", { go("unusual") })
                    "cash" -> StitchTextAction("History", { go("cashHistory") })
                    "worth" -> StitchTextAction("History", { go("worthHistory") })
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = if (section == "tax" || section == "career" || section == "opportunities") 16.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // These three keep their own layout and need the month bar; the other pages bring theirs.
            val older = section == "tax" || section == "career" || section == "opportunities"
            if (older) MonthSelectorBar(
                monthKey = state.selectedMonthKey,
                hideBalances = state.prefs.hideBalances,
                onPrevMonth = { viewModel.shiftMonth(-1) },
                onNextMonth = { viewModel.shiftMonth(1) },
                onToggleHideBalances = { viewModel.toggleHideBalances() }
            )
            val page = section
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                if (page == null) InsightsHub(state, viewModel::shiftMonth, go, onOpenSalarySettings)
                else pages.SaveableStateProvider(page) {
                    val arg = page.substringAfter(':', "")
                    val shift = viewModel::shiftMonth
                    when (page.substringBefore(':')) {
                        "cash" -> CashFlowPage(state, shift, go, onOpenSalarySettings) { onOpenPlanning("RECURRING") }
                        "month" -> CashFlowMonthPage(arg, state) { go("category:$it@$arg") }
                        "cashHistory" -> CashFlowHistoryPage(state, go)
                        "year" -> YearPage(state)
                        "spending" -> SpendingPage(state, shift, go)
                        "categories" -> CategoriesPage(state, shift, go)
                        "category" -> CategoryPage(arg.substringBefore('@').ifEmpty { null }, arg.substringAfter('@', state.selectedMonthKey), state) { onOpenPlanning(if (it == null) "BUDGETS" else "BUDGETS:$it") }
                        "merchants" -> MerchantsPage(state, shift)
                        "unusual" -> UnusualPage(state, shift)
                        "savings" -> SavingsPage(state, shift) { onOpenPlanning("GOALS") }
                        "worth" -> NetWorthPage(state, shift, go)
                        "worthHistory" -> NetWorthHistoryPage(state)
                        "assets" -> AssetsPage(state, go, onOpenAccount, onOpenSalarySettings, onOpenPlanning, onOpenIous, { editingInvestment = null; showInvestmentDialog = true }, viewModel::importEpfFromSalaryOrSms)
                        "holding" -> HoldingPage(arg, state, { editingInvestment = it; showInvestmentDialog = true }) { deletingInvestment = it }
                        "interest" -> InterestPage(state) { rateTarget = it }
                        "health" -> HealthPage(state, shift, go)
                        "healthDetails" -> HealthDetailsPage(state, go, onOpenPlanning)
                        "debt" -> DebtPage(state, go)
                        "utilization" -> UtilizationPage(state, onOpenPlanning)
                        "repayment" -> RepaymentPage(arg, state, onOpenPlanning)
                        "exports" -> InsightsExportsPage(state, onOpenReports, ::exportMonthlyPdf, ::exportAnnualPdf, ::exportCsv, ::exportJson) {
                            val text = "OpenFinance ${DateUtils.formatMonthLabel(state.selectedMonthKey)}: Savings Rate ${state.monthlyTrend.lastOrNull()?.savingsRatePercent ?: 0}%."
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "Share Monthly Summary"))
                        }
                        "tax" -> TaxRegimeTab(state = state, onUpdateTaxInputs = viewModel::updateTaxInputs)
                        "career" -> CareerGrowthTab(
                            state = state,
                            onImportEpf = viewModel::importEpfFromSalaryOrSms,
                            onImportEpfoPassbook = { uri -> viewModel.importEpfoPassbook(context, uri) },
                            onOpenSalarySettings = onOpenSalarySettings
                        )
                        "opportunities" -> OpportunitiesTab(state) { kind ->
                            when (kind) {
                                OpportunityKind.UNUSUAL -> go("unusual")
                                OpportunityKind.CASH -> go("cash")
                                OpportunityKind.PAYSLIP -> onOpenSalarySettings()
                                OpportunityKind.BUDGET -> onOpenPlanning("BUDGETS")
                                OpportunityKind.CARD -> go("utilization")
                                OpportunityKind.LOAN -> onOpenPlanning("LOANS")
                            }
                        }
                    }
                }
            }
        }
    }

    rateTarget?.let { SavingsRateDialog(it, { a, bps -> viewModel.updateAccountInterestRate(a, bps); rateTarget = null }) { rateTarget = null } }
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
