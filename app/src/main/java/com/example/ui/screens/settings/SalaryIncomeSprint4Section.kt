@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.example.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.IncomeSourceEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.domain.engine.AnnualIncomeSummaryEngine
import com.example.domain.engine.EpfEpsEngine
import com.example.domain.engine.IncomeEngine
import com.example.domain.engine.IncomeEntryStatus
import com.example.domain.engine.IncomeSourceKind
import com.example.domain.engine.ReconciliationStatus
import com.example.domain.engine.SalaryEngine
import com.example.ui.components.AmountText
import com.example.ui.components.BadgeTone
import com.example.ui.components.DayBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpressiveLoadingIndicator
import com.example.ui.components.ExpressiveSegmentedItem
import com.example.ui.components.MoreActionsButton
import com.example.ui.components.RoundBackButton
import com.example.ui.components.RowAction
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ExpressiveShapes
import com.example.ui.theme.ExpressiveTextStyles
import com.example.ui.theme.ListStyle
import com.example.ui.theme.appButtonShapes
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun IncomeManagementTab(
    viewModel: SettingsViewModel,
    masked: Boolean
) {
    val sources by viewModel.incomeSources.collectAsStateWithLifecycle()
    val entries by viewModel.incomeEntries.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val txs by viewModel.allTransactionsForIncome.collectAsStateWithLifecycle()
    val accounts = uiState.accountSummaries.map { it.account }.filter { !it.isArchived }

    var showArchived by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf<IncomeEntryStatus?>(null) }
    var editingSource by remember { mutableStateOf<IncomeSourceEntity?>(null) }
    var creatingSource by remember { mutableStateOf(false) }
    var creatingEntryFor by remember { mutableStateOf<IncomeSourceEntity?>(null) }
    var recordingReceiptFor by remember { mutableStateOf<Pair<IncomeEntryEntity, IncomeSourceEntity>?>(null) }

    val now = System.currentTimeMillis()
    val visibleSources = sources.filter { showArchived || !it.isArchived }
    val sourceById = sources.associateBy { it.id }
    val evaluations = remember(entries, now) {
        entries.map { e ->
            e to IncomeEngine.evaluateEntry(
                id = e.id,
                sourceId = e.sourceId,
                periodKey = e.periodKey,
                storedStatus = e.status,
                expectedAmountPaise = e.expectedAmountPaise,
                receivedAmountPaise = e.receivedAmountPaise,
                expectedDateMillis = e.expectedDateMillis,
                nowMillis = now
            )
        }
    }
    val summary = remember(evaluations) { IncomeEngine.summarize(evaluations.map { it.second }) }
    val filteredEntries = evaluations.filter { (_, ev) -> statusFilter == null || ev.effectiveStatus == statusFilter }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = ExpressiveShapes.CardLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("EXPECTED VS RECEIVED INCOME", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricMini("Received (actual)", summary.totalReceivedPaise, masked, Modifier.weight(1f))
                    MetricMini("Pending (scheduled)", summary.totalPendingPaise, masked, Modifier.weight(1f))
                }
                Text(
                    "Expected or overdue schedules never affect account balances until received and recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { creatingSource = true },
                shapes = appButtonShapes(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add source")
            }
            if (sources.any { it.isArchived }) {
                OutlinedButton(
                    onClick = { showArchived = !showArchived },
                    shapes = appButtonShapes(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (showArchived) "Hide archived" else "Show archived")
                }
            }
        }

        SectionHeader(title = "Income sources", subtitle = "Salary, freelance, rental, dividends & more")
        if (visibleSources.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Filled.Payments,
                title = "No income sources yet",
                subtitle = "Add freelance clients, rental income, interest, dividends, or bonus sources to track expected vs received payments.",
                primaryActionLabel = "Add income source",
                onPrimaryAction = { creatingSource = true }
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                visibleSources.forEachIndexed { idx, src ->
                    val kindLabel = runCatching { IncomeSourceKind.valueOf(src.kind).label }.getOrDefault(src.kind)
                    ExpressiveSegmentedItem(
                        index = idx,
                        count = visibleSources.size,
                        overline = if (src.isArchived) "Archived · $kindLabel" else kindLabel,
                        headline = src.name,
                        supporting = "Expected ${MoneyFormatter.formatPaise(src.expectedAmountPaise, masked)} · Day ${src.expectedDayOfMonth}",
                        onClick = { editingSource = src },
                        leading = { Icon(Icons.Filled.Payments, contentDescription = null) },
                        trailing = {
                            MoreActionsButton(
                                contentDescription = "Actions for ${src.name}",
                                actions = listOfNotNull(
                                    if (!src.isArchived) RowAction("Schedule expected", Icons.Filled.Add) { creatingEntryFor = src } else null,
                                    RowAction("Edit", Icons.Filled.Edit) { editingSource = src },
                                    if (!src.isArchived) RowAction("Archive", Icons.Filled.Archive) { viewModel.archiveIncomeSource(src) }
                                    else RowAction("Reactivate", Icons.Filled.Restore) { viewModel.reactivateIncomeSource(src) }
                                )
                            )
                        }
                    )
                }
            }
        }

        SectionHeader(title = "Expected & received entries", subtitle = "Filter by receipt status")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All") })
            listOf(IncomeEntryStatus.EXPECTED, IncomeEntryStatus.PARTIAL, IncomeEntryStatus.OVERDUE, IncomeEntryStatus.RECEIVED).forEach { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = if (statusFilter == st) null else st },
                    label = { Text(st.label) }
                )
            }
        }
        if (filteredEntries.isEmpty()) {
            Text(
                "No entries match this filter. Use a source's menu to schedule an expected payment.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                filteredEntries.forEachIndexed { idx, (entry, ev) ->
                    val src = sourceById[entry.sourceId]
                    val tone = when (ev.effectiveStatus) {
                        IncomeEntryStatus.RECEIVED -> BadgeTone.Done
                        IncomeEntryStatus.OVERDUE -> BadgeTone.Urgent
                        IncomeEntryStatus.PARTIAL -> BadgeTone.Soon
                        else -> BadgeTone.Neutral
                    }
                    ExpressiveSegmentedItem(
                        index = idx,
                        count = filteredEntries.size,
                        overline = "${entry.periodKey} · ${ev.effectiveStatus.label}",
                        headline = src?.name ?: "Income entry",
                        supporting = "Received ${MoneyFormatter.formatPaise(ev.receivedAmountPaise, masked)} of ${MoneyFormatter.formatPaise(ev.expectedAmountPaise, masked)}",
                        onClick = if (src != null && ev.effectiveStatus != IncomeEntryStatus.RECEIVED) {
                            { recordingReceiptFor = entry to src }
                        } else null,
                        trailing = {
                            DayBadge(text = ev.effectiveStatus.label, tone = tone)
                        }
                    )
                }
            }
        }
    }

    if (creatingSource || editingSource != null) {
        IncomeSourceEditorDialog(
            initial = editingSource,
            accounts = accounts,
            onSave = {
                viewModel.saveIncomeSource(it)
                creatingSource = false
                editingSource = null
            },
            onDismiss = {
                creatingSource = false
                editingSource = null
            }
        )
    }
    creatingEntryFor?.let { src ->
        ScheduleIncomeEntryDialog(
            source = src,
            onSave = {
                viewModel.saveIncomeEntry(it)
                creatingEntryFor = null
            },
            onDismiss = { creatingEntryFor = null }
        )
    }
    recordingReceiptFor?.let { (entry, src) ->
        RecordIncomeReceiptDialog(
            entry = entry,
            source = src,
            accounts = accounts,
            existingTransactions = txs,
            onConfirm = { amountPaise, accountId, notes, createTx, existingTxId ->
                viewModel.recordIncomeReceipt(
                    entry = entry,
                    source = src,
                    amountPaise = amountPaise,
                    accountId = accountId,
                    notes = notes,
                    createLedgerTransaction = createTx,
                    existingTransactionId = existingTxId
                )
                recordingReceiptFor = null
            },
            onDismiss = { recordingReceiptFor = null }
        )
    }
}

@Composable
internal fun PayslipsManagementTab(
    viewModel: SettingsViewModel,
    masked: Boolean,
    expectedInHandPaise: Long,
    syncRequest: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localSlips by viewModel.payslipRecords.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    var draftReview by remember { mutableStateOf<PayslipRecordEntity?>(null) }
    var pendingLockedUri by remember { mutableStateOf<Uri?>(null) }
    var unlockPassword by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var viewingLocal by remember { mutableStateOf<PayslipRecordEntity?>(null) }
    var importing by remember { mutableStateOf(false) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            importing = true
            unlockError = null
            unlockPassword = ""
            scope.launch {
                val draft = viewModel.importLocalPayslipDraft(context, uri)
                importing = false
                if (draft != null) {
                    pendingLockedUri = if (draft.isLocked) uri else null
                    draftReview = draft
                } else {
                    viewModel.showStatusMessage("Could not read that PDF file. Try adding details manually.")
                }
            }
        }
    }

    val filtered = remember(localSlips, search) {
        val q = search.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) localSlips
        else localSlips.filter {
            it.monthKey.contains(q) ||
                it.employerName.lowercase(Locale.ROOT).contains(q) ||
                it.localFileName.lowercase(Locale.ROOT).contains(q)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                shapes = appButtonShapes(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import payslip PDF")
            }
            OutlinedButton(
                onClick = {
                    val mk = SimpleDateFormat("yyyy-MM", Locale.ROOT).format(Date())
                    draftReview = PayslipRecordEntity(monthKey = mk, source = "MANUAL", reviewedByUser = true)
                },
                shapes = appButtonShapes(),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Add manually")
            }
        }

        if (importing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveLoadingIndicator(size = 28.dp)
                Text("Extracting figures on-device (review required before saving)…", style = MaterialTheme.typography.bodySmall)
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Filter by month, year or employer") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        SectionHeader(title = "Saved payslips", subtitle = "Local SAF imports & manually reviewed records")
        if (filtered.isEmpty()) {
            Text(
                "No saved payslip records yet. Import a PDF or add one manually — extracted amounts always require your review.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                filtered.forEachIndexed { idx, slip ->
                    val details = buildList {
                        slip.grossPaise?.let { add("Gross ${MoneyFormatter.formatPaise(it, masked)}") }
                        slip.totalDeductionsPaise?.let { add("Ded ${MoneyFormatter.formatPaise(it, masked)}") }
                        slip.netPaise?.let { add("Net ${MoneyFormatter.formatPaise(it, masked)}") }
                        if (slip.isLocked) add("Password-protected")
                        add(slip.source)
                    }.joinToString(" · ")
                    ExpressiveSegmentedItem(
                        index = idx,
                        count = filtered.size,
                        overline = "${slip.monthKey}${if (slip.employerName.isNotBlank()) " · ${slip.employerName}" else ""}",
                        headline = slip.localFileName.ifBlank { "Payslip ${slip.monthKey}" },
                        supporting = details,
                        onClick = if (!slip.localFilePath.isNullOrBlank()) { { viewingLocal = slip } } else { { draftReview = slip } },
                        leading = { Icon(Icons.Filled.Description, contentDescription = null) },
                        trailing = {
                            MoreActionsButton(
                                contentDescription = "Actions for payslip ${slip.monthKey}",
                                actions = listOf(
                                    RowAction("Review / Edit", Icons.Filled.Edit) { draftReview = slip },
                                    RowAction("Delete", Icons.Filled.Delete, destructive = true) { viewModel.deletePayslipRecord(slip) }
                                )
                            )
                        }
                    )
                }
            }
        }

        // Preserve existing Google Drive MonthlyPaySection untouched (with privacy masking fixed!).
        MonthlyPaySection(
            viewModel = viewModel,
            expectedInHandPaise = expectedInHandPaise,
            syncRequest = syncRequest,
            masked = masked
        )
    }

    draftReview?.let { draft ->
        PayslipReviewDialog(
            draft = draft,
            canRetryUnlock = pendingLockedUri != null && draft.isLocked,
            unlockPassword = unlockPassword,
            unlockError = unlockError,
            onUnlockPasswordChange = { unlockPassword = it; unlockError = null },
            onRetryUnlock = {
                val uri = pendingLockedUri ?: return@PayslipReviewDialog
                if (unlockPassword.isBlank()) { unlockError = "Enter PDF password."; return@PayslipReviewDialog }
                importing = true
                scope.launch {
                    val retried = viewModel.importLocalPayslipDraft(context, uri, unlockPassword)
                    importing = false
                    if (retried != null && !retried.isLocked) {
                        unlockPassword = ""
                        unlockError = null
                        pendingLockedUri = null
                        draftReview = retried
                    } else {
                        unlockError = "Incorrect password. You can retry or enter figures manually."
                    }
                }
            },
            onSave = { reviewed ->
                viewModel.savePayslipRecord(reviewed.copy(reviewedByUser = true))
                unlockPassword = ""
                unlockError = null
                pendingLockedUri = null
                draftReview = null
            },
            onDismiss = {
                unlockPassword = ""
                unlockError = null
                pendingLockedUri = null
                draftReview = null
            }
        )
    }
    viewingLocal?.let { slip ->
        LocalPdfViewerDialog(
            title = slip.localFileName.ifBlank { "Payslip ${slip.monthKey}" },
            filePath = slip.localFilePath.orEmpty(),
            onDismiss = { viewingLocal = null }
        )
    }
}

@Composable
internal fun ReconciliationTab(
    viewModel: SettingsViewModel,
    masked: Boolean
) {
    val rows by viewModel.salaryReconciliations.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = ExpressiveShapes.CardLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SALARY RECONCILIATION", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                Text(
                    "Compares expected salary, payslip gross/deductions/net, and actual bank credit(s). Read-only & idempotent — never creates duplicate transactions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (rows.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Filled.CheckCircle,
                title = "Nothing to reconcile yet",
                subtitle = "Add a salary record, import a payslip, or categorize salary credits in Activity to inspect monthly discrepancies."
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                rows.forEachIndexed { idx, r ->
                    val tone = when (r.status) {
                        ReconciliationStatus.EXACT_MATCH, ReconciliationStatus.MULTIPLE_CREDITS_MATCHED -> BadgeTone.Done
                        ReconciliationStatus.PARTIAL_CREDIT, ReconciliationStatus.DELAYED -> BadgeTone.Soon
                        ReconciliationStatus.SHORTFALL, ReconciliationStatus.OVERPAID -> BadgeTone.Urgent
                        else -> BadgeTone.Neutral
                    }
                    val lines = buildList {
                        r.expectedNetPaise?.let { add("Expected net ${MoneyFormatter.formatPaise(it, masked)}") }
                        r.payslipNetPaise?.let {
                            val grossPart = r.payslipGrossPaise?.let { g -> "Gross ${MoneyFormatter.formatPaise(g, masked)} · " }.orEmpty()
                            add("${grossPart}Payslip net ${MoneyFormatter.formatPaise(it, masked)}")
                        }
                        add("Bank credited ${MoneyFormatter.formatPaise(r.actualBankTotalPaise, masked)} (${r.matchedTransactionIds.size} tx${if (r.distinctAccountCount > 1) ", ${r.distinctAccountCount} accts" else ""})")
                        if (r.bonusAndReimbursementPaise > 0L) {
                            add("Bonus/Reimb ${MoneyFormatter.formatPaise(r.bonusAndReimbursementPaise, masked)}")
                        }
                        r.discrepancyReason?.let { add(it) }
                    }.joinToString("\n")

                    ExpressiveSegmentedItem(
                        index = idx,
                        count = rows.size,
                        overline = "Worked month ${r.monthKey}",
                        headline = if (r.discrepancyPaise == 0L) r.status.label else "${r.status.label} · Δ ${MoneyFormatter.formatPaise(kotlin.math.abs(r.discrepancyPaise), masked)}",
                        supporting = lines,
                        supportingMaxLines = 6,
                        trailing = { DayBadge(text = if (r.isReconciled) "Match" else r.status.label, tone = tone) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun EpfEpsManagementTab(
    viewModel: SettingsViewModel,
    latestSalary: SalaryRecordEntity?,
    withdrawals: List<TransactionEntity>,
    masked: Boolean
) {
    val contributions by viewModel.epfContributions.collectAsStateWithLifecycle()
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var editing by remember { mutableStateOf<EpfContributionEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    val summary = remember(contributions, selectedYear) {
        EpfEpsEngine.summarizeYear(selectedYear, contributions)
    }

    val empMonthly = latestSalary?.let { if (it.employeeEpfPaise > 0L) it.employeeEpfPaise else it.pfContributionPaise } ?: 0L
    val emprMonthly = latestSalary?.employerEpfPaise ?: 0L
    val epsMonthly = latestSalary?.epsPaise ?: 0L

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Strictly separated 3-bucket summary card (NEVER combines EPS with EPF!).
        Card(
            shape = ExpressiveShapes.CardLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SEPARATE STATUTORY BUCKETS ($selectedYear)", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricMini("Employee EPF", summary.totalEmployeeEpfPaise.takeIf { summary.hasAnyRecords } ?: 0L, masked, Modifier.weight(1f))
                    MetricMini("Employer EPF", summary.totalEmployerEpfPaise.takeIf { summary.hasAnyRecords } ?: 0L, masked, Modifier.weight(1f))
                    MetricMini("EPS (Pension)", summary.totalEpsPaise.takeIf { summary.hasAnyRecords } ?: 0L, masked, Modifier.weight(1f))
                }
                Text(
                    "Monthly baseline from salary setup — Emp EPF: ${MoneyFormatter.formatPaise(empMonthly, masked)}, Empr EPF: ${MoneyFormatter.formatPaise(emprMonthly, masked)}, EPS: ${MoneyFormatter.formatPaise(epsMonthly, masked)}. Employer EPF & EPS are non-cash retirement buckets, never cash income.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (summary.missingMonths.isNotEmpty()) {
                    Text(
                        "Missing months recorded in $selectedYear: ${summary.missingMonths.take(6).joinToString(", ")}${if (summary.missingMonths.size > 6) "…" else ""}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedYear -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year") }
                Text("$selectedYear", style = MaterialTheme.typography.titleMediumEmphasized)
                IconButton(onClick = { selectedYear += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year") }
            }
            Button(onClick = { creating = true }, shapes = appButtonShapes(), modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Log month")
            }
        }

        SectionHeader(title = "Monthly contribution ledger", subtitle = "With manual correction audit trail")
        val yearRows = contributions.filter { it.monthKey.startsWith("$selectedYear-") }
        if (yearRows.isEmpty()) {
            Text(
                "No EPF/EPS contribution rows logged for $selectedYear yet. Balances are never fabricated.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                yearRows.forEachIndexed { idx, row ->
                    val label = "Emp EPF ${MoneyFormatter.formatPaise(row.employeeEpfPaise, masked)} · Empr EPF ${MoneyFormatter.formatPaise(row.employerEpfPaise, masked)} · EPS ${MoneyFormatter.formatPaise(row.epsPaise, masked)}"
                    val meta = listOfNotNull(
                        if (row.isEstimated) "ESTIMATED" else row.source,
                        row.employerName.takeIf { it.isNotBlank() },
                        row.auditNote.takeIf { it.isNotBlank() }?.let { "Audit: $it" }
                    ).joinToString(" · ")
                    ExpressiveSegmentedItem(
                        index = idx,
                        count = yearRows.size,
                        overline = meta,
                        headline = row.monthKey,
                        supporting = label,
                        onClick = { editing = row },
                        leading = { Icon(Icons.Filled.Savings, contentDescription = null) }
                    )
                }
            }
        }

        // Preserve existing EPFO SMS & withdrawal panel with privacy masking fixed!
        PfPanel(monthlyPfPaise = empMonthly, withdrawals = withdrawals, masked = masked)
    }

    if (creating || editing != null) {
        EpfContributionDialog(
            initial = editing,
            defaultYear = selectedYear,
            defaultEmployer = latestSalary?.employerName.orEmpty(),
            onSave = {
                viewModel.saveEpfContribution(it)
                creating = false
                editing = null
            },
            onDelete = editing?.let { existing ->
                {
                    viewModel.deleteEpfContribution(existing)
                    editing = null
                }
            },
            onDismiss = {
                creating = false
                editing = null
            }
        )
    }
}

@Composable
internal fun AnnualIncomeSummaryTab(
    viewModel: SettingsViewModel,
    masked: Boolean
) {
    val txs by viewModel.allTransactionsForIncome.collectAsStateWithLifecycle()
    val slips by viewModel.payslipRecords.collectAsStateWithLifecycle()
    val entries by viewModel.incomeEntries.collectAsStateWithLifecycle()
    val epfRows by viewModel.epfContributions.collectAsStateWithLifecycle()

    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var year by remember { mutableIntStateOf(currentYear) }

    val summary = remember(year, txs, slips, entries, epfRows) {
        AnnualIncomeSummaryEngine.buildAnnualSummary(
            year = year,
            transactions = txs,
            payslips = slips,
            incomeEntries = entries,
            epfContributions = epfRows
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { year -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year") }
            Text("Annual Summary · $year", style = MaterialTheme.typography.titleMediumEmphasized)
            IconButton(onClick = { year += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year") }
        }

        if (!summary.hasData) {
            EmptyStateCard(
                icon = Icons.Filled.Work,
                title = "No recorded income for $year",
                subtitle = "Annual summaries reflect only real recorded transactions, payslips, and EPF/EPS logs — never synthetic data."
            )
            return
        }

        Card(
            shape = ExpressiveShapes.CardLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ACTUAL CASH RECEIVED ($year)", style = ExpressiveTextStyles.eyebrow, color = MaterialTheme.colorScheme.onPrimaryContainer)
                AmountText(paise = summary.totalCashReceivedPaise, masked = masked, style = ExpressiveTextStyles.numeralLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                summary.yoyChangeBps?.let { bps ->
                    Text(
                        "vs ${year - 1}: ${SalaryEngine.formatBpsPercent(bps)} (${MoneyFormatter.formatPaise(kotlin.math.abs(summary.yoyChangePaise ?: 0L), masked)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
            val lines = listOfNotNull(
                if (summary.hasPayslipGrossData) "Gross (from payslips)" to summary.totalGrossSalaryPaise else null,
                "Net salary received" to summary.totalNetSalaryReceivedPaise,
                "Variable & bonuses" to summary.totalVariableAndBonusPaise,
                "Reimbursements" to summary.totalReimbursementsPaise,
                "Other income" to summary.totalOtherIncomePaise,
                if (summary.hasPayslipGrossData) "Deductions (from payslips)" to summary.totalDeductionsPaise else null,
                if (summary.totalExpectedPendingPaise > 0L) "Expected (not yet received)" to summary.totalExpectedPendingPaise else null,
                "Employee EPF (non-cash)" to summary.totalEmployeeEpfPaise,
                "Employer EPF (non-cash)" to summary.totalEmployerEpfPaise,
                "EPS Pension (non-cash)" to summary.totalEpsPaise
            )
            lines.forEachIndexed { i, (label, amount) ->
                ExpressiveSegmentedItem(
                    index = i,
                    count = lines.size,
                    headline = label,
                    trailing = { AmountText(paise = amount, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
                )
            }
        }

        if (summary.hasEstimatedEpfValues) {
            Text(
                "Note: One or more EPF/EPS entries for $year are marked ESTIMATED.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionHeader(title = "Monthly breakdown", subtitle = "Months with recorded activity in $year")
        val activeMonths = summary.monthlyBreakdown.filter {
            it.totalCashReceivedPaise > 0L || it.expectedIncomePaise > 0L || it.employeeEpfPaise > 0L || it.employerEpfPaise > 0L || it.epsPaise > 0L
        }
        Column(verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
            activeMonths.forEachIndexed { idx, m ->
                ExpressiveSegmentedItem(
                    index = idx,
                    count = activeMonths.size,
                    headline = m.monthKey,
                    supporting = "Salary ${MoneyFormatter.formatPaise(m.actualNetSalaryPaise, masked)} · Var/Bonus ${MoneyFormatter.formatPaise(m.variableAndBonusPaise, masked)} · Other ${MoneyFormatter.formatPaise(m.otherIncomePaise, masked)}",
                    trailing = { AmountText(paise = m.totalCashReceivedPaise, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized) }
                )
            }
        }
    }
}

@Composable
private fun MetricMini(label: String, paise: Long, masked: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AmountText(paise = paise, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized)
    }
}

@Composable
private fun IncomeSourceEditorDialog(
    initial: IncomeSourceEntity?,
    accounts: List<AccountEntity>,
    onSave: (IncomeSourceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var kind by remember { mutableStateOf(runCatching { IncomeSourceKind.valueOf(initial?.kind ?: "") }.getOrDefault(IncomeSourceKind.FREELANCE)) }
    var expectedRupees by remember { mutableStateOf(initial?.expectedAmountPaise?.takeIf { it > 0L }?.let { (it / 100L).toString() }.orEmpty()) }
    var dayText by remember { mutableStateOf((initial?.expectedDayOfMonth ?: 1).toString()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add income source" else "Edit income source") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Source name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IncomeSourceKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                    }
                }
                OutlinedTextField(
                    value = expectedRupees,
                    onValueChange = { expectedRupees = it },
                    label = { Text("Expected amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Expected day of month (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amount = MoneyFormatter.parseNonNegativeRupeesToPaise(expectedRupees.ifBlank { "0" }) ?: 0L
                val day = dayText.toIntOrNull() ?: 1
                val errs = IncomeEngine.validateSource(name, amount, day)
                if (errs.isNotEmpty()) { error = errs.joinToString(" "); return@Button }
                onSave(
                    (initial ?: IncomeSourceEntity(name = name.trim())).copy(
                        name = name.trim(),
                        kind = kind.name,
                        expectedAmountPaise = amount,
                        expectedDayOfMonth = day,
                        accountId = initial?.accountId ?: accounts.firstOrNull()?.id,
                        categoryId = kind.defaultCategoryId,
                        notes = notes.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ScheduleIncomeEntryDialog(
    source: IncomeSourceEntity,
    onSave: (IncomeEntryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val defaultMonth = remember { SimpleDateFormat("yyyy-MM", Locale.ROOT).format(Date()) }
    var periodKey by remember { mutableStateOf(defaultMonth) }
    var expectedText by remember { mutableStateOf((source.expectedAmountPaise / 100L).toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule expected · ${source.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scheduled income will NOT change account balances until received.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = periodKey, onValueChange = { periodKey = it }, label = { Text("Period (yyyy-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = expectedText,
                    onValueChange = { expectedText = it },
                    label = { Text("Expected amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amount = MoneyFormatter.parseNonNegativeRupeesToPaise(expectedText) ?: 0L
                if (!Regex("""^\d{4}-\d{2}$""").matches(periodKey)) { error = "Use yyyy-MM format."; return@Button }
                if (amount <= 0L) { error = "Expected amount must be positive."; return@Button }
                val expectedMillis = Calendar.getInstance().apply {
                    set(Calendar.YEAR, periodKey.substring(0, 4).toInt())
                    set(Calendar.MONTH, periodKey.substring(5, 7).toInt() - 1)
                    set(Calendar.DAY_OF_MONTH, source.expectedDayOfMonth.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
                }.timeInMillis
                onSave(
                    IncomeEntryEntity(
                        sourceId = source.id,
                        periodKey = periodKey,
                        expectedAmountPaise = amount,
                        expectedDateMillis = expectedMillis,
                        accountId = source.accountId
                    )
                )
            }) { Text("Schedule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordIncomeReceiptDialog(
    entry: IncomeEntryEntity,
    source: IncomeSourceEntity,
    accounts: List<AccountEntity>,
    existingTransactions: List<TransactionEntity>,
    onConfirm: (Long, String?, String, Boolean, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val remaining = (entry.expectedAmountPaise - entry.receivedAmountPaise).coerceAtLeast(0L)
    var amountText by remember { mutableStateOf((remaining / 100L).toString()) }
    var selectedAccountId by remember { mutableStateOf(entry.accountId ?: source.accountId ?: accounts.firstOrNull()?.id) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedAmount = MoneyFormatter.parseNonNegativeRupeesToPaise(amountText) ?: 0L
    val duplicate = remember(parsedAmount, selectedAccountId, existingTransactions) {
        if (parsedAmount > 0L) IncomeEngine.findPotentialDuplicateTransaction(
            existingTransactions = existingTransactions,
            amountPaise = parsedAmount,
            timestampMillis = System.currentTimeMillis(),
            accountId = selectedAccountId
        ) else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record received · ${source.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount received (₹, partial allowed)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            FilterChip(selected = selectedAccountId == acc.id, onClick = { selectedAccountId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                }
                if (duplicate != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Text(
                            "Matching transaction found (${duplicate.merchant}). Link it to avoid duplicating income.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            if (duplicate != null) {
                Button(onClick = {
                    if (parsedAmount <= 0L) { error = "Amount must be positive."; return@Button }
                    onConfirm(parsedAmount, selectedAccountId, notes, false, duplicate.id)
                }) { Text("Link existing") }
            } else {
                Button(onClick = {
                    if (parsedAmount <= 0L) { error = "Amount must be positive."; return@Button }
                    onConfirm(parsedAmount, selectedAccountId, notes, true, null)
                }) { Text("Record & post") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PayslipReviewDialog(
    draft: PayslipRecordEntity,
    canRetryUnlock: Boolean = false,
    unlockPassword: String = "",
    unlockError: String? = null,
    onUnlockPasswordChange: (String) -> Unit = {},
    onRetryUnlock: () -> Unit = {},
    onSave: (PayslipRecordEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var monthKey by remember(draft.id, draft.monthKey) { mutableStateOf(draft.monthKey) }
    var employer by remember(draft.id, draft.employerName) { mutableStateOf(draft.employerName) }
    var grossText by remember(draft.id, draft.grossPaise) { mutableStateOf(draft.grossPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var dedText by remember(draft.id, draft.totalDeductionsPaise) { mutableStateOf(draft.totalDeductionsPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var netText by remember(draft.id, draft.netPaise) { mutableStateOf(draft.netPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var empEpfText by remember(draft.id, draft.employeeEpfPaise) { mutableStateOf(draft.employeeEpfPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var emprEpfText by remember(draft.id, draft.employerEpfPaise) { mutableStateOf(draft.employerEpfPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var epsText by remember(draft.id, draft.epsPaise) { mutableStateOf(draft.epsPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review payslip figures") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (draft.isLocked) "PDF is password-protected. Unlock in memory (password is never saved/logged) or enter figures manually."
                    else "Confirm extracted amounts before saving. Raw PDF text is never logged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (canRetryUnlock) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = unlockPassword,
                            onValueChange = onUnlockPasswordChange,
                            label = { Text("PDF password") },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(onClick = onRetryUnlock, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Unlock")
                        }
                    }
                    unlockError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
                OutlinedTextField(value = monthKey, onValueChange = { monthKey = it }, label = { Text("Pay month (yyyy-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = employer, onValueChange = { employer = it }, label = { Text("Employer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = grossText, onValueChange = { grossText = it }, label = { Text("Gross earnings (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dedText, onValueChange = { dedText = it }, label = { Text("Total deductions (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = netText, onValueChange = { netText = it }, label = { Text("Net salary (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = empEpfText, onValueChange = { empEpfText = it }, label = { Text("Employee EPF (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emprEpfText, onValueChange = { emprEpfText = it }, label = { Text("Employer EPF (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = epsText, onValueChange = { epsText = it }, label = { Text("EPS Pension (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (!Regex("""^\d{4}-\d{2}$""").matches(monthKey)) { error = "Use yyyy-MM format."; return@Button }
                onSave(
                    draft.copy(
                        monthKey = monthKey,
                        employerName = employer.trim(),
                        grossPaise = grossText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseNonNegativeRupeesToPaise(it) },
                        totalDeductionsPaise = dedText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseNonNegativeRupeesToPaise(it) },
                        netPaise = netText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseNonNegativeRupeesToPaise(it) },
                        employeeEpfPaise = empEpfText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseNonNegativeRupeesToPaise(it) },
                        employerEpfPaise = emprEpfText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseNonNegativeRupeesToPaise(it) },
                        epsPaise = epsText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseNonNegativeRupeesToPaise(it) }
                    )
                )
            }) { Text("Confirm & save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EpfContributionDialog(
    initial: EpfContributionEntity?,
    defaultYear: Int,
    defaultEmployer: String,
    onSave: (EpfContributionEntity) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val defaultMonth = remember(defaultYear) {
        val m = Calendar.getInstance().get(Calendar.MONTH) + 1
        "%04d-%02d".format(defaultYear, m)
    }
    var monthKey by remember { mutableStateOf(initial?.monthKey ?: defaultMonth) }
    var employer by remember { mutableStateOf(initial?.employerName ?: defaultEmployer) }
    var empEpfText by remember { mutableStateOf(initial?.employeeEpfPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var emprEpfText by remember { mutableStateOf(initial?.employerEpfPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var epsText by remember { mutableStateOf(initial?.epsPaise?.let { (it / 100L).toString() }.orEmpty()) }
    var auditNote by remember { mutableStateOf(initial?.auditNote.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Log EPF/EPS contribution" else "Edit EPF/EPS contribution") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Keep Employee EPF, Employer EPF, and EPS separate. Never merged.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = monthKey, onValueChange = { monthKey = it }, label = { Text("Wage month (yyyy-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = employer, onValueChange = { employer = it }, label = { Text("Employer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = empEpfText, onValueChange = { empEpfText = it }, label = { Text("Employee EPF (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emprEpfText, onValueChange = { emprEpfText = it }, label = { Text("Employer EPF (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = epsText, onValueChange = { epsText = it }, label = { Text("EPS Pension (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = auditNote, onValueChange = { auditNote = it }, label = { Text(if (initial != null) "Correction reason / audit note" else "Note (optional)") }, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val entry = (initial ?: EpfContributionEntity(monthKey = monthKey)).copy(
                    monthKey = monthKey.trim(),
                    employerName = employer.trim(),
                    employeeEpfPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(empEpfText.ifBlank { "0" }) ?: 0L,
                    employerEpfPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(emprEpfText.ifBlank { "0" }) ?: 0L,
                    epsPaise = MoneyFormatter.parseNonNegativeRupeesToPaise(epsText.ifBlank { "0" }) ?: 0L,
                    auditNote = auditNote.trim(),
                    source = initial?.source ?: "MANUAL"
                )
                val errs = EpfEpsEngine.validateContribution(entry)
                if (errs.isNotEmpty()) { error = errs.joinToString(" "); return@Button }
                onSave(entry)
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
internal fun SalaryComponentsDialog(
    record: SalaryRecordEntity,
    masked: Boolean,
    onSave: (SalaryRecordEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var items by remember(record.id) { mutableStateOf(SalaryEngine.decodeComponents(record.componentsJson)) }
    var newName by remember { mutableStateOf("Basic") }
    var newKind by remember { mutableStateOf(com.example.domain.engine.SalaryComponentKind.BASIC) }
    var newRupees by remember { mutableStateOf("") }
    var newFixed by remember { mutableStateOf(true) }
    var newPeriod by remember { mutableStateOf(com.example.domain.engine.SalaryComponentPeriod.MONTHLY) }
    var error by remember { mutableStateOf<String?>(null) }

    val breakdown = remember(items) { SalaryEngine.computeStructureBreakdown(items) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Salary components") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (items.isNotEmpty()) {
                    Text(
                        "Gross ${MoneyFormatter.formatPaise(breakdown.monthlyGrossEarningsPaise, masked)}/mo · Ded ${MoneyFormatter.formatPaise(breakdown.totalMonthlyDeductionsPaise, masked)} · Net ${MoneyFormatter.formatPaise(breakdown.estimatedMonthlyNetPaise, masked)} · CTC ${MoneyFormatter.formatCompactPaise(breakdown.annualCtcPaise, masked)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Emp EPF ${MoneyFormatter.formatPaise(breakdown.monthlyEmployeeEpfPaise, masked)} · Empr EPF ${MoneyFormatter.formatPaise(breakdown.monthlyEmployerEpfPaise, masked)} · EPS ${MoneyFormatter.formatPaise(breakdown.monthlyEpsPaise, masked)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items.forEach { comp ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(comp.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${comp.kind.label} · ${comp.period.label}${if (!comp.isFixed) " · Variable" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AmountText(paise = comp.amountPaise, masked = masked, style = MaterialTheme.typography.titleSmallEmphasized)
                        IconButton(onClick = { items = items.filterNot { it.id == comp.id } }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove ${comp.name}")
                        }
                    }
                }
                SectionHeader(title = "Add component")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.domain.engine.SalaryComponentKind.entries.forEach { k ->
                        FilterChip(selected = newKind == k, onClick = { newKind = k; newName = k.label }, label = { Text(k.label) })
                    }
                }
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Component name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = newRupees,
                    onValueChange = { newRupees = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.domain.engine.SalaryComponentPeriod.entries.forEach { pd ->
                        FilterChip(selected = newPeriod == pd, onClick = { newPeriod = pd }, label = { Text(pd.label) })
                    }
                    FilterChip(selected = newFixed, onClick = { newFixed = !newFixed }, label = { Text(if (newFixed) "Fixed" else "Variable") })
                }
                FilledTonalButton(
                    onClick = {
                        val paise = MoneyFormatter.parseNonNegativeRupeesToPaise(newRupees) ?: -1L
                        if (newName.isBlank() || paise < 0L) { error = "Enter valid name and amount."; return@FilledTonalButton }
                        items = items + com.example.domain.engine.SalaryComponent(
                            name = newName.trim(),
                            kind = newKind,
                            amountPaise = paise,
                            isFixed = newFixed,
                            isRecurring = newPeriod != com.example.domain.engine.SalaryComponentPeriod.ONE_TIME,
                            period = newPeriod
                        )
                        newRupees = ""
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Add component") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val updated = if (items.isNotEmpty()) {
                    record.copy(
                        componentsJson = SalaryEngine.encodeComponents(items),
                        monthlyGrossPaise = breakdown.monthlyGrossEarningsPaise,
                        deductionsPaise = breakdown.monthlyOtherDeductionsPaise,
                        employeeEpfPaise = breakdown.monthlyEmployeeEpfPaise,
                        employerEpfPaise = breakdown.monthlyEmployerEpfPaise,
                        epsPaise = breakdown.monthlyEpsPaise,
                        pfContributionPaise = breakdown.monthlyEmployeeEpfPaise,
                        actualInHandPaise = breakdown.estimatedMonthlyNetPaise,
                        annualCtcPaise = breakdown.annualCtcPaise
                    )
                } else record.copy(componentsJson = "[]")
                onSave(updated)
            }) { Text("Apply & save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun LocalPdfViewerDialog(title: String, filePath: String, onDismiss: () -> Unit) {
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val pages by produceState<List<android.graphics.Bitmap>?>(null, filePath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath).takeIf { it.exists() } ?: return@runCatching emptyList()
                android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    android.graphics.pdf.PdfRenderer(fd).use { r ->
                        (0 until r.pageCount).map { i ->
                            r.openPage(i).use { page ->
                                val bmp = android.graphics.Bitmap.createBitmap(widthPx, widthPx * page.height / page.width, android.graphics.Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { RoundBackButton(onClick = onDismiss) }
                )
                when (val loaded = pages) {
                    null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
                    else -> if (loaded.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("Unable to preview this PDF (file missing, corrupted, or password-protected).", textAlign = TextAlign.Center)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(loaded.size, key = { "$title-$it" }) { i ->
                                Image(
                                    bitmap = loaded[i].asImageBitmap(),
                                    contentDescription = "Page ${i + 1} of $title",
                                    modifier = Modifier.fillMaxWidth(),
                                    contentScale = ContentScale.FillWidth
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
