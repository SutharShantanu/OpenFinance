package com.example.ui.screens.salary

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.domain.engine.AnnualIncomeSummary
import com.example.domain.engine.AnnualIncomeSummaryEngine
import com.example.domain.engine.EpfEpsEngine
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.PaySchedule
import com.example.domain.engine.PfBalance
import com.example.platform.detection.EpfoSms
import com.example.platform.detection.PfSnapshot
import com.example.platform.drive.SalarySlips
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction
import com.example.ui.components.shortLabel
import com.example.ui.screens.settings.SettingsViewModel
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Everything the salary pages show, collected once by [SalaryScreen]. */
internal class SalaryData(
    val masked: Boolean,
    val now: Long,
    val months: List<SalaryMonth>,
    val records: List<SalaryRecordEntity>,
    val sources: List<IncomeSourceEntity>,
    val entries: List<IncomeEntryEntity>,
    val epf: List<EpfContributionEntity>,
    val pf: PfAccountEntity?,
    val pfWithdrawals: List<TransactionEntity>,
    val transactions: List<TransactionEntity>,
    private val slips: List<PayslipRecordEntity>,
    private val accounts: List<AccountEntity>,
    private val categories: List<CategoryEntity>,
    val epfo: PfSnapshot,
    val driveNeedsConsent: Boolean,
    val driveLoading: Boolean,
    val onMessage: (String) -> Unit
) {
    val currentMonth: String = DateUtils.currentMonthKey(now)
    val currentYear: FinancialYear = FinancialYear.ofMillis(now)
    val currentRecord: SalaryRecordEntity? = records.filter { !it.isArchived }.maxByOrNull { it.effectiveDateMillis }
    val missingSlips: List<SalaryMonth> = months.filter { !it.hasSlip && it.credits.isNotEmpty() }
    val schedule: PaySchedule = PaySchedule(records)
    val pfBalance: PfBalance? = EpfEpsEngine.pfBalance(pf, epf, pfWithdrawals)
    val years: List<FinancialYear> by lazy {
        FinancialYear.available(
            transactions.filter { it.type == "INCOME" }.map { DateUtils.monthKeyFromMillis(it.timestampMillis) } + months.map { it.key } + epf.map { it.monthKey } + entries.map { it.periodKey }, now
        ).filter { it <= currentYear }
    }
    private val summaries = mutableMapOf<FinancialYear, AnnualIncomeSummary>()
    fun year(fy: FinancialYear): AnnualIncomeSummary = summaries.getOrPut(fy) { AnnualIncomeSummaryEngine.buildFinancialYearSummary(fy, transactions, slips, entries, epf) }
    fun accountName(id: String?): String? = id?.let { accounts.firstOrNull { a -> a.id == it }?.shortLabel() }
    fun categoryName(id: String?): String? = id?.let { categories.firstOrNull { c -> c.id == it }?.name }
}

private val TITLES = mapOf(
    "" to "Salary & income", "month" to "Monthly salary", "history" to "Salary history", "compare" to "Salary comparison", "structure" to "Salary breakdown",
    "revisions" to "Salary revisions", "income" to "Income sources", "source" to "Income source", "annual" to "Annual summary", "analytics" to "Income analytics",
    "payslips" to "Payslips", "library" to "Payslip library", "payslip" to "Payslip", "payslipCompare" to "Compare payslips", "discover" to "Find payslips",
    "reconcile" to "Reconciliation", "reconcileLog" to "Reconciliation history", "match" to "Salary match",
    "epf" to "Provident fund", "epfHistory" to "Contribution history", "epfMonth" to "EPF contribution", "epfAnnual" to "Annual PF summary", "epfAccount" to "EPF account"
)

/** Salary, income, payslips, reconciliation and PF. Pages are a back stack of "name" or "name:id". */
@Composable
fun SalaryScreen(viewModel: SettingsViewModel, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val records by viewModel.salaryRecords.collectAsStateWithLifecycle()
    val reconciliations by viewModel.salaryReconciliations.collectAsStateWithLifecycle()
    val slips by viewModel.payslipRecords.collectAsStateWithLifecycle()
    val payMonths by viewModel.payMonths.collectAsStateWithLifecycle()
    val transactions by viewModel.allTransactionsForIncome.collectAsStateWithLifecycle()
    val sources by viewModel.incomeSources.collectAsStateWithLifecycle()
    val entries by viewModel.incomeEntries.collectAsStateWithLifecycle()
    val epf by viewModel.epfContributions.collectAsStateWithLifecycle()
    val pf by viewModel.pfAccount.collectAsStateWithLifecycle()
    val withdrawals by viewModel.pfWithdrawals.collectAsStateWithLifecycle()
    val driveLoading by viewModel.slipsLoading.collectAsStateWithLifecycle()
    val needConsent by viewModel.slipsNeedConsent.collectAsStateWithLifecycle()
    var epfo by remember { mutableStateOf(PfSnapshot(null, null, emptyList())) }
    // Read again on every return: EPFO's reply lands a minute after the missed call.
    val decoy = com.example.ui.components.LocalDecoySession.current
    LifecycleResumeEffect(Unit) {
        val job = scope.launch(Dispatchers.IO) { if (!decoy) epfo = EpfoSms.read(context) }
        onPauseOrDispose { job.cancel() }
    }
    LaunchedEffect(Unit) {
        viewModel.loadCachedSlips(context)
        viewModel.autoSyncSlips(context)
    }
    val accounts = ui.accountSummaries.map { it.account }
    val months = remember(reconciliations, slips, payMonths, records, transactions) {
        salaryMonths(reconciliations, slips, payMonths.mapNotNull { it.slip }, records, transactions)
    }
    val d = remember(months, records, sources, entries, epf, pf, withdrawals, transactions, slips, ui, epfo, needConsent, driveLoading) {
        SalaryData(
            ui.prefs.hideBalances, System.currentTimeMillis(), months, records, sources, entries, epf, pf, withdrawals, transactions, slips, accounts, ui.categories,
            epfo, needConsent, driveLoading, viewModel::showStatusMessage
        )
    }

    var stack by rememberSaveable { mutableStateOf(listOf("")) }
    val pages = rememberSaveableStateHolder()
    val here = stack.last()
    val go = { page: String -> stack = ArrayList(stack + page) }
    val replace = { page: String -> stack = ArrayList(stack.dropLast(1) + page) }
    val pop = { if (stack.size > 1) stack = ArrayList(stack.dropLast(1)) }
    BackHandler(enabled = stack.size > 1, onBack = pop)

    var salaryForm by remember { mutableStateOf<Pair<SalaryRecordEntity?, SalaryRecordEntity?>?>(null) }
    var deletingSalary by remember { mutableStateOf<SalaryRecordEntity?>(null) }
    var sourceForm by remember { mutableStateOf<Pair<IncomeSourceEntity?, Unit>?>(null) }
    var expecting by remember { mutableStateOf<IncomeSourceEntity?>(null) }
    var receiving by remember { mutableStateOf<IncomeEntryEntity?>(null) }
    var draft by remember { mutableStateOf<PayslipRecordEntity?>(null) }
    var lockedUri by remember { mutableStateOf<Uri?>(null) }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    var deletingSlip by remember { mutableStateOf<PayslipRecordEntity?>(null) }
    var epfForm by remember { mutableStateOf<Pair<EpfContributionEntity?, Unit>?>(null) }
    var deletingEpf by remember { mutableStateOf<EpfContributionEntity?>(null) }
    var pfForm by remember { mutableStateOf(false) }
    var using by remember { mutableStateOf<TransactionEntity?>(null) }
    var confirming by remember { mutableStateOf<SalaryMonth?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            reading = true
            viewModel.importLocalPayslipDraft(context, uri)
                .onSuccess { lockedUri = uri.takeIf { _ -> it.isLocked }; unlockError = null; draft = it }
                .onFailure { viewModel.showStatusMessage("Not imported. ${it.message ?: "The file could not be read."}") }
            reading = false
        }
    }
    val import = { picker.launch(arrayOf("application/pdf")) }
    val manualSlip = {
        lockedUri = null
        draft = PayslipRecordEntity(monthKey = DateUtils.shiftMonthKey(d.currentMonth, -1), employerName = d.currentRecord?.employerName.orEmpty(), source = "MANUAL")
    }
    val driveClient = remember { Identity.getAuthorizationClient(context) }
    val driveConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val token = if (res.resultCode == android.app.Activity.RESULT_OK) runCatching { driveClient.getAuthorizationResultFromIntent(res.data).accessToken }.getOrNull() else null
        viewModel.fetchSalarySlips(context, token)
    }
    val syncDrive = {
        driveClient.authorize(SalarySlips.authorizationRequest())
            .addOnSuccessListener { r ->
                val pending = r.pendingIntent
                if (r.hasResolution() && pending != null) driveConsent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                else viewModel.fetchSalarySlips(context, r.accessToken)
            }
            .addOnFailureListener { viewModel.showStatusMessage("Google Drive sign-in failed: ${it.message}") }
        Unit
    }

    val name = here.substringBefore(':')
    val arg = here.substringAfter(':', "")
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("salary_screen")) {
        StitchSubHeader(
            title = when (name) {
                "month", "payslip", "match" -> monthName(arg) + when (name) { "payslip" -> " payslip"; "match" -> " match"; else -> "" }
                "source" -> sources.firstOrNull { it.id == arg }?.name ?: TITLES.getValue(name)
                else -> TITLES[name] ?: "Salary & income"
            },
            onBack = if (stack.size > 1) pop else onBack
        ) {
            when (name) {
                "" -> StitchTextAction(if (d.currentRecord == null) "Add salary" else "Configure", { salaryForm = d.currentRecord to null }, testTag = "btn_add_salary")
                "history" -> StitchTextAction("Compare", { go("compare") })
                "revisions" -> StitchTextAction("+ Revision", { salaryForm = null to d.currentRecord })
                "income" -> StitchTextAction("+ Add", { sourceForm = null to Unit })
                "source" -> sources.firstOrNull { it.id == arg }?.let { s -> StitchTextAction("Edit", { sourceForm = s to Unit }, testTag = "income_edit") }
                "payslips", "library" -> StitchTextAction("+ Import", import)
                "reconcile" -> StitchTextAction("History", { go("reconcileLog") })
                "epf", "epfAccount" -> StitchTextAction("Edit", { pfForm = true }, testTag = "pf_edit")
                "epfHistory" -> StitchTextAction("+ Month", { epfForm = null to Unit })
            }
        }
        if (reading) androidx.compose.material3.LinearProgressIndicator(Modifier.testTag("payslip_reading"))
        pages.SaveableStateProvider(here) {
            when (name) {
                "" -> SalaryOverviewPage(d, go) { salaryForm = d.currentRecord to null }
                "month" -> SalaryMonthPage(arg, d, go, replace)
                "history" -> SalaryHistoryPage(d, go)
                "compare" -> ComparePage(d, payslipsOnly = false)
                "structure" -> SalaryStructurePage(
                    if (arg.isEmpty()) d.currentRecord else records.firstOrNull { it.id == arg }, d,
                    onEdit = { salaryForm = it to null },
                    onRevise = { salaryForm = null to d.currentRecord },
                    onArchive = { if (it.isArchived) viewModel.reactivateSalary(it) else viewModel.archiveSalary(it) },
                    onDelete = { deletingSalary = it }
                )
                "revisions" -> SalaryRevisionsPage(d, go)
                "income" -> IncomePage(d, go, { sourceForm = null to Unit }, { receiving = it })
                "source" -> {
                    val source = sources.firstOrNull { it.id == arg }
                    IncomeSourcePage(source, d, { expecting = source }, { receiving = it }, {
                        if (source != null) { if (source.isArchived) viewModel.reactivateIncomeSource(source) else viewModel.archiveIncomeSource(source) }
                    })
                }
                "annual" -> AnnualPage(d, go)
                "analytics" -> IncomeAnalyticsPage(d, go)
                "payslips" -> PayslipsPage(d, go, import, manualSlip)
                "library" -> PayslipLibraryPage(d, go, import)
                "payslip" -> PayslipPage(arg, d, go, { lockedUri = null; draft = it }, { deletingSlip = it })
                "payslipCompare" -> ComparePage(d, payslipsOnly = true)
                "discover" -> PayslipDiscoveryPage(d, import, syncDrive)
                "reconcile" -> ReconciliationPage(d, go)
                "reconcileLog" -> ReconciliationLogPage(d, go)
                "match" -> MatchPage(arg, d, { confirming = it }, { using = it }, import)
                "epf" -> EpfPage(d, go, { pfForm = true }, { epfForm = null to Unit })
                "epfHistory" -> EpfHistoryPage(d, go)
                "epfMonth" -> epf.firstOrNull { it.id == arg }.let { row -> EpfMonthPage(row, d, { epfForm = row to Unit }, { deletingEpf = row }) }
                "epfAnnual" -> EpfAnnualPage(d)
                "epfAccount" -> EpfAccountPage(d)
                else -> MissingPage()
            }
        }
    }

    salaryForm?.let { (existing, previous) ->
        SalaryFormSheet(existing, previous, { viewModel.saveSalary(it); salaryForm = null }, { salaryForm = null })
    }
    deletingSalary?.let { r ->
        ConfirmDestructiveDialog("Delete this salary record?", "It leaves your salary history. Payslips and bank credits stay. To keep it out of the way instead, archive it.", onConfirm = {
            viewModel.deleteSalary(r); deletingSalary = null; pop()
        }, onDismiss = { deletingSalary = null })
    }
    sourceForm?.let { (existing, _) -> IncomeSourceForm(existing, accounts, { viewModel.saveIncomeSource(it); sourceForm = null }, { sourceForm = null }) }
    expecting?.let { s -> ExpectedIncomeForm(s, d.now, { viewModel.saveIncomeEntry(it); expecting = null }, { expecting = null }) }
    receiving?.let { e ->
        val source = sources.firstOrNull { it.id == e.sourceId }
        if (source == null) receiving = null
        else ReceiveIncomeForm(e, source, accounts, transactions, entries.mapNotNull { it.linkedTransactionId }.toSet(), { r ->
            viewModel.recordIncomeReceipt(e, source, r.paise, r.accountId, r.dateMillis, r.notes, createLedgerTransaction = r.existingTransactionId == null, existingTransactionId = r.existingTransactionId)
            receiving = null
        }, { receiving = null })
    }
    draft?.let { slip ->
        val isNew = slips.none { it.id == slip.id }
        PayslipForm(
            slip, d.now, isNew, canUnlock = lockedUri != null && slip.isLocked, unlocking = reading, unlockError = unlockError,
            onUnlock = { password ->
                scope.launch {
                    reading = true
                    val read = viewModel.importLocalPayslipDraft(context, lockedUri!!, password).getOrNull()
                    if (read != null && !read.isLocked) { viewModel.discardPayslipDraft(slip); draft = read; lockedUri = null }
                    else { read?.let(viewModel::discardPayslipDraft); unlockError = "That password didn't open the PDF. Try again, or type the figures yourself." }
                    reading = false
                }
            },
            onSave = { viewModel.savePayslipRecord(it); draft = null; lockedUri = null },
            onDismiss = { if (isNew) viewModel.discardPayslipDraft(slip); draft = null; lockedUri = null }
        )
    }
    deletingSlip?.let { s ->
        ConfirmDestructiveDialog("Delete the ${monthName(s.monthKey)} payslip?", "Its figures and the PDF stored in OpenFinance are removed. Your bank credit and the original file stay.", onConfirm = {
            viewModel.deletePayslipRecord(s); deletingSlip = null; pop()
        }, onDismiss = { deletingSlip = null })
    }
    epfForm?.let { (existing, _) -> EpfContributionForm(existing, d.pf?.establishmentName?.ifBlank { null } ?: d.currentRecord?.employerName.orEmpty(), epf, d.now, { viewModel.saveEpfContribution(it); epfForm = null }, { epfForm = null }) }
    deletingEpf?.let { row ->
        ConfirmDestructiveDialog("Delete ${monthName(row.monthKey)}?", "The recorded EPF and EPS amounts for this month are removed.", onConfirm = {
            viewModel.deleteEpfContribution(row); deletingEpf = null; pop()
        }, onDismiss = { deletingEpf = null })
    }
    if (pfForm) PfAccountForm(d.pf, d.currentRecord?.employerName.orEmpty(), { viewModel.savePfAccount(it); pfForm = false }, { pfForm = false })
    using?.let { tx ->
        ConfirmDestructiveDialog("Count this as salary?", "${tx.merchant.ifBlank { "This credit" }}, ${MoneyFormatter.formatPaise(tx.amountPaise, d.masked)} on ${creditDate(tx)}, will be filed under Salary. Its amount and account don't change.", confirmLabel = "File under Salary", onConfirm = {
            viewModel.useAsSalaryCredit(tx); using = null
        }, onDismiss = { using = null })
    }
    confirming?.let { month ->
        ConfirmDestructiveDialog("Accept this difference?", "${monthName(month.key)} is marked as checked by you. No amount changes. If the figures change later, it comes back for review.", confirmLabel = "Mark as checked", onConfirm = {
            month.slip?.let { viewModel.savePayslipRecord(it.copy(reconciliationStatus = confirmationOf(month.rec))) }; confirming = null
        }, onDismiss = { confirming = null })
    }
}
