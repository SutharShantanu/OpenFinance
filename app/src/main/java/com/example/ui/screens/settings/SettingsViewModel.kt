package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.SyncOutboxEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.AiProviderType
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.ParsedTransactionResult
import com.example.domain.engine.TransactionParserEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val accountSummaries: List<AccountBalanceSummary> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val syncOutbox: List<SyncOutboxEntity> = emptyList(),
    val statusMessage: String? = null
)

data class SplitupUiState(
    val loading: Boolean = false,
    val data: com.example.data.network.SplitupSnapshot? = null,
    val error: String? = null
)

/** One added MCP server and what it offers. */
data class McpUiState(
    val server: com.example.data.network.McpServer,
    val loading: Boolean = false,
    val tools: com.example.data.network.McpToolList? = null,
    val error: String? = null
)

data class McpAddState(val loading: Boolean = false, val error: String? = null, val done: Boolean = false)

class SettingsViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val syncSms: suspend () -> com.example.data.repository.SmsSyncResult? = { null },
    private val syncEmail: suspend () -> String = { "" },
    private val disconnectEmail: suspend () -> Unit = {},
    private val refreshWidgets: suspend () -> Unit = {},
    private val isDecoy: Boolean = false,
    private val scheduler: com.example.platform.schedule.TaskScheduler? = null,
    private val localMcpServer: com.example.platform.mcp.LocalMcpServerController? = null
) : ViewModel() {

    val taskStatuses: StateFlow<List<com.example.platform.schedule.TaskStatus>> =
        (scheduler?.status() ?: kotlinx.coroutines.flow.flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setTaskEnabled(task: com.example.platform.schedule.ScheduledTask, enabled: Boolean) = withScheduler { it.setEnabled(task, enabled) }
    fun setTaskTime(task: com.example.platform.schedule.ScheduledTask, minutes: Int) = withScheduler { it.setTime(task, minutes) }
    fun runTaskNow(task: com.example.platform.schedule.ScheduledTask) = withScheduler { it.runNow(task) }

    private fun withScheduler(block: suspend (com.example.platform.schedule.TaskScheduler) -> Unit) {
        val s = scheduler ?: run { showStatusMessage("Not available in this profile."); return }
        viewModelScope.launch { block(s) }
    }

    private val splitupFlow = MutableStateFlow(SplitupUiState())
    val splitup: StateFlow<SplitupUiState> = splitupFlow
    private var splitupJob: kotlinx.coroutines.Job? = null

    /** Saves the token only after Splitup accepts it. */
    fun connectSplitup(token: String) = loadSplitup { token.trim().also { if (it.any { c -> c.code !in 33..126 }) throw com.example.data.network.SplitupException("That token has characters a token can't contain.") } }

    fun refreshSplitup() = loadSplitup {
        prefsRepo.getSplitupToken() ?: throw com.example.data.network.SplitupException("Saved token can't be read. Disconnect and connect again.")
    }

    private fun loadSplitup(token: suspend () -> String) {
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        splitupJob?.cancel()
        splitupJob = viewModelScope.launch {
            splitupFlow.value = splitupFlow.value.copy(loading = true, error = null)
            try {
                val t = token()
                val data = com.example.data.network.SplitupMcp.fetch(t)
                if (prefsRepo.getSplitupToken() != t) prefsRepo.saveSplitupToken(t)
                prefsRepo.saveSplitupTotals(data.inrTotals())
                splitupFlow.value = SplitupUiState(data = data)
                refreshWidgets()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                splitupFlow.value = splitupFlow.value.copy(loading = false, error = e.message ?: "Could not read Splitup.")
            }
        }
    }

    fun disconnectSplitup() {
        splitupJob?.cancel()
        viewModelScope.launch {
            prefsRepo.saveSplitupToken(null)
            splitupFlow.value = SplitupUiState()
            refreshWidgets()
        }
    }

    private val mcpClient = com.example.data.network.McpClient()
    private val mcpFlow = MutableStateFlow<List<McpUiState>>(emptyList())
    val mcpServers: StateFlow<List<McpUiState>> = mcpFlow
    private val mcpAddFlow = MutableStateFlow(McpAddState())
    val mcpAdd: StateFlow<McpAddState> = mcpAddFlow
    private var mcpAddJob: kotlinx.coroutines.Job? = null

    fun loadMcpServers() {
        if (isDecoy || mcpFlow.value.isNotEmpty()) return
        viewModelScope.launch {
            mcpFlow.value = prefsRepo.getMcpServers().map { McpUiState(it) }
            mcpFlow.value.forEach { syncMcp(it.server.id) }
        }
    }

    fun resetMcpAdd() {
        mcpAddJob?.cancel()
        mcpAddFlow.value = McpAddState()
    }

    /** Saves the server only after it answers. Splitup's own link goes to its built-in card. */
    fun addMcp(name: String, url: String, token: String) {
        if (isDecoy) { mcpAddFlow.value = McpAddState(error = "Not available in this profile."); return }
        mcpAddJob?.cancel()
        mcpAddJob = viewModelScope.launch {
            mcpAddFlow.value = McpAddState(loading = true)
            try {
                val server = com.example.data.network.McpClient.server(name, url, token)
                if (server.url.trimEnd('/') == com.example.data.network.SplitupMcp.ENDPOINT) {
                    connectSplitup(server.token)
                } else {
                    val saved = prefsRepo.getMcpServers()
                    if (saved.any { it.url == server.url }) throw com.example.data.network.McpException("That link is already added.")
                    val tools = mcpClient.listTools(server)
                    prefsRepo.saveMcpServers(saved + server)
                    mcpFlow.value = mcpFlow.value + McpUiState(server, tools = tools)
                }
                mcpAddFlow.value = McpAddState(done = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                mcpAddFlow.value = McpAddState(error = e.message ?: "Could not add that app.")
            }
        }
    }

    fun syncMcp(id: String) {
        val server = mcpFlow.value.firstOrNull { it.server.id == id && !it.loading }?.server ?: return
        fun update(change: (McpUiState) -> McpUiState) { mcpFlow.value = mcpFlow.value.map { if (it.server.id == id) change(it) else it } }
        update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val tools = mcpClient.listTools(server)
                update { it.copy(loading = false, tools = tools) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                update { it.copy(loading = false, error = e.message ?: "Could not read this app.") }
            }
        }
    }

    fun removeMcp(id: String) {
        viewModelScope.launch {
            prefsRepo.saveMcpServers(prefsRepo.getMcpServers().filter { it.id != id })
            mcpFlow.value = mcpFlow.value.filter { it.server.id != id }
        }
    }

    suspend fun readMcp(server: com.example.data.network.McpServer, tool: com.example.data.network.McpTool): String = mcpClient.read(server, tool)

    fun onGmailAuthorized() {
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        viewModelScope.launch {
            prefsRepo.setGmailConnected(true)
            showStatusMessage("Gmail connected. Reading statements…")
            showStatusMessage(syncEmail())
        }
    }

    fun syncEmailStatements() {
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        viewModelScope.launch {
            showStatusMessage("Checking Gmail for statements…")
            showStatusMessage(syncEmail())
        }
    }

    fun saveStatementIdentity(name: String, dobDdMmYyyy: String) {
        viewModelScope.launch {
            try {
                prefsRepo.saveStatementIdentity(name, dobDdMmYyyy)
                if (uiState.value.prefs.gmailConnected) showStatusMessage(syncEmail())
                else showStatusMessage("Saved. Connect Gmail to read statements.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                showStatusMessage(e.message ?: "Could not save statement identity.")
            }
        }
    }

    fun saveStatementTemplate(bankCode: String, kind: String, template: String) {
        viewModelScope.launch {
            prefsRepo.setStatementTemplate(bankCode, kind, template)
            showStatusMessage(syncEmail())
        }
    }

    /** Name + DOB for previewing recipes in the dialog; never leaves the device. */
    suspend fun statementIdentity(): Pair<String, String>? = prefsRepo.getStatementIdentity()

    suspend fun statementTemplates(): Map<String, String> = prefsRepo.getStatementTemplates()

    fun disconnectGmail() {
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        viewModelScope.launch {
            disconnectEmail()
            prefsRepo.setGmailConnected(false)
            prefsRepo.setGmailStatus("")
            syncSms()
            showStatusMessage("Gmail disconnected and cached statements removed.")
        }
    }

    /** Cards as detected from SMS / statements, with live outstanding for the Accounts section. */
    /** Loans, so card rows can count EMI balances blocked against each card's limit. */
    val loans: StateFlow<List<com.example.data.local.entity.LoanEntity>> = repo.loans
        .map { list -> list.filter { !it.isDeleted } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cardSummaries: StateFlow<List<com.example.domain.engine.CreditCardSummary>> =
        combine(repo.creditCards, repo.transactions) { cards, txs ->
            cards.filter { !it.isDeleted }.map { AccountingEngine.computeCreditCardSummary(it, txs) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun archiveCard(card: com.example.data.local.entity.CreditCardEntity) {
        viewModelScope.launch { repo.deleteCreditCardSoft(card) }
    }

    fun onGoogleAuthorized(accessToken: String?) {
        viewModelScope.launch {
            val profile = accessToken?.let {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.platform.auth.GoogleAccount.fetchProfile(it) }
            }
            if (profile == null) {
                showStatusMessage("Google sign-in failed. Check your connection and try again.")
                return@launch
            }
            prefsRepo.setGoogleProfile(profile.name, profile.email, profile.photoUrl)
            showStatusMessage("Signed in as ${profile.email}")
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            prefsRepo.clearGoogleProfile()
            showStatusMessage("Signed out of Google. Gmail statements stay connected until you disconnect them.")
        }
    }

    fun setBiometricEnabled(on: Boolean) { viewModelScope.launch { prefsRepo.setBiometricEnabled(on) } }

    private var stagedDriveBackupPassphrase: String? = null

    fun stageDriveBackupPassphrase(passphrase: String?) {
        stagedDriveBackupPassphrase = passphrase?.takeIf { it.length >= 6 }
    }

    /** Encrypts and uploads the local backup to Drive (hidden app folder) and turns on daily auto-backup. */
    fun backupToDrive(token: String?, passphrase: String? = null) {
        val staged = stagedDriveBackupPassphrase
        stagedDriveBackupPassphrase = null
        val supplied = passphrase?.takeIf { it.length >= 6 } ?: staged
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        if (token == null) { showStatusMessage("Google Drive access was not granted."); return }
        viewModelScope.launch {
            try {
                val activePassphrase = supplied ?: prefsRepo.getDriveBackupPassphrase()
                if (activePassphrase == null) {
                    showStatusMessage("Choose a Drive backup passphrase first.")
                    return@launch
                }
                val stamp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val json = repo.exportJsonBackupString()
                    com.example.platform.backup.DriveBackup.uploadEncrypted(token, json, activePassphrase)
                }
                if (supplied != null) prefsRepo.saveDriveBackupPassphrase(activePassphrase)
                prefsRepo.setDriveBackupEnabled(true)
                prefsRepo.setLastDriveBackup(stamp)
                showStatusMessage("Encrypted backup uploaded to Google Drive. Daily backups are on.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                showStatusMessage("Drive backup failed: ${e.message}")
            }
        }
    }

    fun changeDriveBackupPassphrase(passphrase: String) {
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        viewModelScope.launch {
            runCatching { prefsRepo.saveDriveBackupPassphrase(passphrase) }
                .onSuccess { showStatusMessage("Drive backup passphrase saved. Future backups use this passphrase.") }
                .onFailure { showStatusMessage("Could not save passphrase: ${it.message}") }
        }
    }

    fun restoreFromDrive(token: String?) {
        if (isDecoy) { showStatusMessage("Not available in this profile."); return }
        if (token == null) { showStatusMessage("Google Drive access was not granted."); return }
        viewModelScope.launch {
            try {
                val payload = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.platform.backup.DriveBackup.download(token)
                }
                if (payload == null) {
                    showStatusMessage("No OpenFinance backup in this Google account yet.")
                    return@launch
                }
                if (com.example.platform.backup.DriveBackup.isEncryptedEnvelopePayload(payload)) {
                    val savedPass = prefsRepo.getDriveBackupPassphrase()
                    if (savedPass == null) {
                        pendingDriveRestoreFlow.value = payload
                        return@launch
                    }
                    val decrypted = runCatching {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.platform.backup.DriveBackup.decryptPayload(payload, savedPass)
                        }
                    }.getOrNull()
                    if (decrypted == null) {
                        pendingDriveRestoreFlow.value = payload
                        showStatusMessage("Enter the passphrase for this Google Drive backup.")
                        return@launch
                    }
                    val summary = repo.restoreFromJsonPayload(decrypted, replaceExisting = false)
                    showStatusMessage("Decrypted and merged ${summary.addedOrUpdated} Drive record(s) into this phone.")
                } else {
                    val summary = repo.restoreFromJsonPayload(payload, replaceExisting = false)
                    showStatusMessage("Merged ${summary.addedOrUpdated} Drive record(s) into this phone.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                showStatusMessage("Drive restore failed: ${e.message}")
            }
        }
    }

    fun unlockAndRestoreDriveBackup(passphrase: String) {
        if (isDecoy) { pendingDriveRestoreFlow.value = null; showStatusMessage("Not available in this profile."); return }
        val envelope = pendingDriveRestoreFlow.value ?: return
        pendingDriveRestoreFlow.value = null
        viewModelScope.launch {
            try {
                val plain = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.platform.backup.DriveBackup.decryptPayload(envelope, passphrase)
                }
                val summary = repo.restoreFromJsonPayload(plain, replaceExisting = false)
                if (prefsRepo.getDriveBackupPassphrase() == null) {
                    runCatching { prefsRepo.saveDriveBackupPassphrase(passphrase) }
                }
                showStatusMessage("Decrypted and merged ${summary.addedOrUpdated} Drive record(s) into this phone.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                showStatusMessage("Drive restore failed: incorrect passphrase or corrupted backup.")
            }
        }
    }

    fun dismissPendingDriveRestore() {
        pendingDriveRestoreFlow.value = null
    }

    fun setDriveBackupEnabled(on: Boolean) { viewModelScope.launch { prefsRepo.setDriveBackupEnabled(on) } }



    val pfWithdrawals: StateFlow<List<com.example.data.local.entity.TransactionEntity>> = repo.transactions.map { txs ->
        txs.filter { !it.isDeleted && it.categoryId == "cat_pf" }.sortedByDescending { it.timestampMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val slipsFlow = MutableStateFlow<List<com.example.platform.drive.SalarySlip>>(emptyList())
    val slipsLoading = MutableStateFlow(false)
    /** True when Drive read access hasn't been granted yet: the sync button asks for it. */
    val slipsNeedConsent = MutableStateFlow(false)

    /** One row per pay month: its payslip, the salary credit for it (paid next month) and variable pay. */
    val payMonths: StateFlow<List<PayMonth>> = combine(slipsFlow, repo.transactions, repo.salaryRecords) { slips, txs, recs ->
        val expected = recs.filter { !it.isDeleted }.maxByOrNull { it.effectiveDateMillis }?.actualInHandPaise ?: 0L
        payMonths(txs, expected, slips)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun loadCachedSlips(context: android.content.Context) {
        if (slipsFlow.value.isNotEmpty()) return
        viewModelScope.launch {
            slipsFlow.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.platform.drive.SalarySlips.cached(context.applicationContext)
            }
        }
    }

    /** Pulls new payslips without asking, when Drive access was granted before. */
    fun autoSyncSlips(context: android.content.Context) {
        viewModelScope.launch {
            val token = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.platform.drive.SalarySlips.silentToken(context.applicationContext)
            }
            slipsNeedConsent.value = token == null
            if (token != null) fetchSalarySlips(context, token, quiet = true)
        }
    }

    fun fetchSalarySlips(context: android.content.Context, token: String?, quiet: Boolean = false) {
        if (isDecoy) return
        if (token == null) { showStatusMessage("Google Drive access wasn't granted."); return }
        slipsNeedConsent.value = false
        if (slipsLoading.value) return
        viewModelScope.launch {
            slipsLoading.value = true
            runCatching {
                val passwords = prefsRepo.getStatementIdentity()?.let { (name, dob) ->
                    com.example.domain.engine.StatementTextParser.passwordCandidates(name, dob, emptyList())
                }.orEmpty()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.example.platform.drive.SalarySlips.fetch(context.applicationContext, token, passwords)
                }
            }.onSuccess {
                slipsFlow.value = it
                if (!quiet) showStatusMessage(if (it.isEmpty()) "No payslips found in a Drive folder named like \"Salary Slips\"." else "Payslips up to date (${it.size}).")
            }.onFailure { if (!quiet) showStatusMessage("Couldn't read payslips: ${it.message}") }
            slipsLoading.value = false
        }
    }

    private val aiService = com.example.data.ai.ByokAiService()


    // Salary lives in Settings: it is a baseline (drives Health & income), not a monthly plan.
    val salaryRecords: StateFlow<List<com.example.data.local.entity.SalaryRecordEntity>> = repo.salaryRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveSalary(record: com.example.data.local.entity.SalaryRecordEntity) {
        viewModelScope.launch {
            repo.saveSalaryRecord(record)
            showStatusMessage("Salary saved. Health score now uses your in-hand salary.")
        }
    }

    fun deleteSalary(record: com.example.data.local.entity.SalaryRecordEntity) {
        viewModelScope.launch { repo.deleteSalaryRecordSoft(record) }
    }

    fun archiveSalary(record: com.example.data.local.entity.SalaryRecordEntity) {
        viewModelScope.launch {
            repo.archiveSalaryRecord(record)
            showStatusMessage("Salary revision archived. History preserved.")
        }
    }

    fun reactivateSalary(record: com.example.data.local.entity.SalaryRecordEntity) {
        viewModelScope.launch {
            repo.reactivateSalaryRecord(record)
            showStatusMessage("Salary revision restored to active.")
        }
    }

    // Sprint 4 — Unified Income, Payslips, Reconciliation & EPF/EPS
    val incomeSources: StateFlow<List<com.example.data.local.entity.IncomeSourceEntity>> = repo.incomeSources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incomeEntries: StateFlow<List<com.example.data.local.entity.IncomeEntryEntity>> = repo.incomeEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val payslipRecords: StateFlow<List<com.example.data.local.entity.PayslipRecordEntity>> = repo.payslipRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val epfContributions: StateFlow<List<com.example.data.local.entity.EpfContributionEntity>> = repo.epfContributions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pfAccount: StateFlow<com.example.data.local.entity.PfAccountEntity?> = repo.pfAccount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun savePfAccount(account: com.example.data.local.entity.PfAccountEntity) {
        viewModelScope.launch {
            runCatching { repo.savePfAccount(account) }
                .onSuccess { showStatusMessage("PF details saved.") }
                .onFailure { showStatusMessage(it.message ?: "Could not save PF details.") }
        }
    }

    /** Files an unfiled bank credit as salary, only when the user picks it. The amount and account stay the same. */
    fun useAsSalaryCredit(tx: TransactionEntity) {
        viewModelScope.launch {
            repo.saveTransaction(tx.copy(categoryId = "cat_salary", isReviewed = true))
            showStatusMessage("Filed under Salary.")
        }
    }

    val allTransactionsForIncome: StateFlow<List<TransactionEntity>> = repo.transactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val salaryReconciliations: StateFlow<List<com.example.domain.engine.SalaryPeriodReconciliation>> =
        combine(repo.salaryRecords, repo.payslipRecords, slipsFlow, repo.transactions) { salaries, localSlips, driveSlips, txs ->
            val keyFmt = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT)
            fun workedMonth(millis: Long) = java.util.Calendar.getInstance().apply {
                timeInMillis = millis; add(java.util.Calendar.MONTH, -1)
            }.let { keyFmt.format(it.time) }

            val activeSalaries = salaries.filter { !it.isDeleted && !it.isArchived }.sortedBy { it.effectiveDateMillis }
            val latest = activeSalaries.lastOrNull()
            val localSlipByMonth = localSlips.filter { !it.isDeleted }.groupBy { it.monthKey }.mapValues { it.value.first() }
            val driveSlipByMonth = driveSlips.associateBy { it.monthKey }

            val incomeTxs = txs.filter { !it.isDeleted && it.type == com.example.data.local.entity.TransactionType.INCOME.name }
            val salaryCreditsByMonth = incomeTxs.filter {
                it.categoryId == "cat_salary" || (isPayDay(it.timestampMillis) && it.categoryId.isNullOrBlank())
            }.groupBy { workedMonth(it.timestampMillis) }
            val bonusCreditsByMonth = incomeTxs.filter {
                it.categoryId == "cat_freelance" || it.categoryId == "cat_refund"
            }.groupBy { workedMonth(it.timestampMillis) }

            val months = (localSlipByMonth.keys + driveSlipByMonth.keys + salaryCreditsByMonth.keys + bonusCreditsByMonth.keys)
                .distinct()
                .sortedDescending()

            months.map { mk ->
                val localSlip = localSlipByMonth[mk]
                val driveSlip = driveSlipByMonth[mk]
                val salaryRec = activeSalaries.lastOrNull { rec ->
                    val recMk = keyFmt.format(java.util.Date(rec.effectiveDateMillis))
                    recMk <= mk
                } ?: latest
                val expectedPayDate = com.example.domain.engine.SalaryReconciliationEngine.expectedPayDateMillis(
                    mk, salaryRec?.payDayOfMonth ?: SALARY_PAY_DAY
                )
                com.example.domain.engine.SalaryReconciliationEngine.reconcilePeriod(
                    monthKey = mk,
                    expectedGrossPaise = salaryRec?.monthlyGrossPaise?.takeIf { it > 0L },
                    expectedDeductionsPaise = salaryRec?.let {
                        val empEpf = if (it.employeeEpfPaise > 0L) it.employeeEpfPaise else it.pfContributionPaise
                        (it.deductionsPaise + empEpf).takeIf { d -> d > 0L }
                    },
                    expectedNetPaise = salaryRec?.actualInHandPaise?.takeIf { it > 0L },
                    payslipGrossPaise = localSlip?.grossPaise ?: driveSlip?.grossPaise,
                    payslipDeductionsPaise = localSlip?.totalDeductionsPaise ?: driveSlip?.pfPaise,
                    payslipNetPaise = localSlip?.netPaise ?: driveSlip?.netPaise,
                    bankSalaryCredits = salaryCreditsByMonth[mk].orEmpty(),
                    bonusOrReimbursementCredits = bonusCreditsByMonth[mk].orEmpty(),
                    expectedPayDateMillis = expectedPayDate
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveIncomeSource(source: com.example.data.local.entity.IncomeSourceEntity) {
        viewModelScope.launch {
            runCatching { repo.saveIncomeSource(source) }
                .onSuccess { showStatusMessage("Income source '${source.name}' saved.") }
                .onFailure { showStatusMessage(it.message ?: "Could not save income source.") }
        }
    }

    fun archiveIncomeSource(source: com.example.data.local.entity.IncomeSourceEntity) {
        viewModelScope.launch {
            repo.archiveIncomeSource(source)
            showStatusMessage("Archived '${source.name}'.")
        }
    }

    fun reactivateIncomeSource(source: com.example.data.local.entity.IncomeSourceEntity) {
        viewModelScope.launch {
            repo.reactivateIncomeSource(source)
            showStatusMessage("Reactivated '${source.name}'.")
        }
    }

    fun saveIncomeEntry(entry: com.example.data.local.entity.IncomeEntryEntity) {
        viewModelScope.launch {
            runCatching { repo.saveIncomeEntry(entry) }
                .onSuccess { showStatusMessage("Expected income entry saved (does not alter balances until received).") }
                .onFailure { showStatusMessage(it.message ?: "Could not save income entry.") }
        }
    }

    fun recordIncomeReceipt(
        entry: com.example.data.local.entity.IncomeEntryEntity,
        source: com.example.data.local.entity.IncomeSourceEntity,
        amountPaise: Long,
        accountId: String?,
        receivedDateMillis: Long = System.currentTimeMillis(),
        notes: String = "",
        createLedgerTransaction: Boolean = true,
        existingTransactionId: String? = null
    ) {
        viewModelScope.launch {
            runCatching {
                repo.recordIncomeReceipt(
                    entry = entry,
                    source = source,
                    amountPaise = amountPaise,
                    accountId = accountId,
                    receivedDateMillis = receivedDateMillis,
                    notes = notes,
                    createLedgerTransaction = createLedgerTransaction,
                    existingTransactionId = existingTransactionId
                )
            }.onSuccess {
                showStatusMessage("Income payment recorded.")
            }.onFailure {
                showStatusMessage(it.message ?: "Could not record income payment.")
            }
        }
    }

    fun savePayslipRecord(record: com.example.data.local.entity.PayslipRecordEntity) {
        viewModelScope.launch {
            runCatching {
                val path = record.localFilePath
                check(path == null || java.io.File(path).exists() || payslipRecords.value.any { it.id == record.id }) { "The PDF could not be stored. Import it again." }
                repo.savePayslipRecord(record)
            }
                .onSuccess { showStatusMessage("Payslip record saved for ${record.monthKey}.") }
                .onFailure { showStatusMessage(it.message ?: "Could not save payslip record.") }
        }
    }

    fun deletePayslipRecord(record: com.example.data.local.entity.PayslipRecordEntity) {
        viewModelScope.launch {
            repo.deletePayslipRecordSoft(record)
            record.localFilePath?.let { java.io.File(it).delete() }
            showStatusMessage("Payslip removed.")
        }
    }

    /**
     * Copies a user-selected SAF payslip PDF into app-private storage and attempts best-effort
     * extraction without logging document text or passwords. Always returns a draft for user review.
     */
    suspend fun importLocalPayslipDraft(
        context: android.content.Context,
        uri: android.net.Uri,
        password: String = ""
    ): Result<com.example.data.local.entity.PayslipRecordEntity> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "payslip_${System.currentTimeMillis()}.pdf"
            val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                ?: error("The file can't be opened. It may have been moved, or access was withdrawn.")
            if (bytes.isEmpty()) error("That file is empty.")
            if (!String(bytes.copyOf(minOf(1024, bytes.size)), Charsets.ISO_8859_1).contains("%PDF")) error("That file isn't a PDF.")

            val dir = java.io.File(context.filesDir, "payslips_local").apply { mkdirs() }
            val id = java.util.UUID.randomUUID().toString()
            val safeFile = java.io.File(dir, "$id.pdf")
            safeFile.writeBytes(bytes)

            com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context.applicationContext)
            var locked = false
            val text = try {
                com.tom_roush.pdfbox.pdmodel.PDDocument.load(bytes, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    com.tom_roush.pdfbox.text.PDFTextStripper().apply { sortByPosition = true }.getText(doc)
                }
            } catch (_: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
                locked = true
                null
            } catch (_: Throwable) {
                null
            }
            val parsed = text?.let { com.example.platform.drive.SalarySlips.parse(id, displayName, it) }
            val monthKey = parsed?.monthKey
                ?: com.example.platform.drive.SalarySlips.monthKeyFromName(displayName)
                ?: java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT).format(java.util.Date())
            val gross = parsed?.grossPaise
            val net = parsed?.netPaise
            val ded = if (gross != null && net != null && gross >= net) gross - net else parsed?.pfPaise
            com.example.data.local.entity.PayslipRecordEntity(
                id = id,
                employerName = salaryRecords.value.firstOrNull { !it.isArchived }?.employerName.orEmpty(),
                monthKey = monthKey,
                source = "SAF_PDF",
                localFileName = displayName,
                localFilePath = safeFile.absolutePath,
                grossPaise = gross,
                totalDeductionsPaise = ded,
                netPaise = net,
                employeeEpfPaise = parsed?.pfPaise,
                isLocked = locked,
                reviewedByUser = false
            )
        }
    }

    /** Removes the PDF copied for a draft the user didn't save. */
    fun discardPayslipDraft(draft: com.example.data.local.entity.PayslipRecordEntity) {
        if (payslipRecords.value.none { it.localFilePath == draft.localFilePath }) draft.localFilePath?.let { java.io.File(it).delete() }
    }

    fun saveEpfContribution(entry: com.example.data.local.entity.EpfContributionEntity) {
        viewModelScope.launch {
            runCatching { repo.saveEpfContribution(entry) }
                .onSuccess { showStatusMessage("EPF/EPS contribution saved for ${entry.monthKey}.") }
                .onFailure { showStatusMessage(it.message ?: "Could not save EPF/EPS contribution.") }
        }
    }

    fun deleteEpfContribution(entry: com.example.data.local.entity.EpfContributionEntity) {
        viewModelScope.launch {
            repo.deleteEpfContributionSoft(entry)
            showStatusMessage("Contribution record removed.")
        }
    }

    fun syncFromSms() {
        viewModelScope.launch {
            val r = syncSms()
            showStatusMessage(
                if (r == null) "Allow SMS access to detect accounts, cards and EMIs"
                else "SMS sync: ${r.insights.accounts.size} accounts, ${r.insights.cards.size} cards, " +
                    "${r.insights.emis.size} EMIs, ${r.transactionsDetected} new transactions"
            )
        }
    }

    private val messageFlow = MutableStateFlow<String?>(null)
    private val pendingDriveRestoreFlow = MutableStateFlow<String?>(null)
    val pendingDriveRestoreEnvelope: StateFlow<String?> = pendingDriveRestoreFlow

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsRepo.preferences,
        repo.accounts,
        repo.categories,
        repo.transactions,
        repo.syncOutbox,
        messageFlow
    ) { values ->
        val prefs = values[0] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val acctList = values[1] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val cats = values[2] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val txList = values[3] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val outbox = values[4] as List<SyncOutboxEntity>
        val msg = values[5] as String?

        val summaries = acctList.map {
            AccountBalanceSummary(it, AccountingEngine.computeAccountBalancePaise(it, txList))
        }
        SettingsUiState(
            prefs = prefs,
            accountSummaries = summaries,
            categories = cats,
            syncOutbox = outbox,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicColorEnabled(enabled) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { prefsRepo.setAccentPalette(palette) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAmoledBlackEnabled(enabled) }
    }

    fun setAppFontChoice(choice: String) {
        viewModelScope.launch { prefsRepo.setAppFontChoice(choice) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setReduceMotionOverride(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
    }

    fun setHideBalances(hide: Boolean) {
        viewModelScope.launch { prefsRepo.setHideBalances(hide) }
    }

    fun setAutoPostHighConfidence(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoPostHighConfidence(enabled) }
    }

    fun toggleNotificationApp(pkg: String, enabled: Boolean) {
        viewModelScope.launch { prefsRepo.toggleNotificationPackage(pkg, enabled) }
    }

    fun setWhatsAppBalanceImportEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setWhatsAppBalanceImportEnabled(enabled) }
    }

    fun updateNotificationCategory(
        budget: Boolean? = null,
        emi: Boolean? = null,
        card: Boolean? = null,
        recurring: Boolean? = null,
        goal: Boolean? = null,
        salary: Boolean? = null
    ) {
        viewModelScope.launch {
            prefsRepo.updateNotificationSetting(budget, emi, card, recurring, goal, salary)
        }
    }

    fun setLowBalanceAlerts(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotifyLowBalanceAlerts(enabled) }
    }

    fun setLowBalanceThresholdPaise(paise: Long) {
        viewModelScope.launch { prefsRepo.setLowBalanceThresholdPaise(paise) }
    }

    fun setGmailCardAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGmailCardAlertsEnabled(enabled) }
    }

    fun saveAccount(account: AccountEntity, balancePaise: Long) {
        viewModelScope.launch {
            messageFlow.value = runCatching { repo.saveAccountWithBalance(account, balancePaise) }
                .fold({ "${account.name} saved." }, { it.message ?: "Could not save the account." })
        }
    }

    fun previewParseText(rawText: String): ParsedTransactionResult? =
        TransactionParserEngine.parseText(
            rawText = rawText,
            sourceLabel = "Parser Test Bench",
            categories = uiState.value.categories
        )

    fun queueTestedDetection(rawText: String) {
        viewModelScope.launch {
            val rec = repo.ingestRawTextDetection(
                rawSource = TransactionSource.SMS_PASTE,
                sourceLabel = "Parser Test Bench",
                rawText = rawText
            )
            messageFlow.value = if (rec == null) {
                "Ignored: OTP, promotional spam, or missing INR amount."
            } else {
                "Queued ${rec.merchant} (${rec.confidencePercent}% confidence) to Activity > Review."
            }
        }
    }

    fun importCsvText(csvContent: String) {
        viewModelScope.launch {
            val count = repo.importCsvText(csvContent)
            messageFlow.value = if (count > 0) {
                "Imported $count rows into Activity > Review Queue."
            } else {
                "No valid transactions detected in CSV."
            }
        }
    }

    suspend fun getAiKeys(): Map<com.example.data.preferences.AiProviderType, String> =
        prefsRepo.getAiKeys()

    fun saveAiConfig(u: AiSettingsUpdate) {
        viewModelScope.launch {
            try {
                prefsRepo.saveAiConfig(
                    u.enabled, u.primary, u.baseUrl, u.newKeys, u.removedKeys,
                    u.consent, u.shareCategories, u.shareBudgets, u.shareDebt
                )
                messageFlow.value = "AI settings saved; keys are encrypted with the Android Keystore."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                messageFlow.value = e.message ?: "Could not save AI settings."
            }
        }
    }

    fun disconnectAi() {
        viewModelScope.launch {
            prefsRepo.disconnectAi()
            messageFlow.value = "AI disconnected and API key wiped."
        }
    }

    fun setAppPin(pin: String?) {
        viewModelScope.launch {
            prefsRepo.setAppLockPin(pin)
            refreshWidgets()
            messageFlow.value = if (pin == null) "App Lock disabled." else "App Lock PIN enabled."
        }
    }

    fun setDecoyPin(pin: String?) {
        viewModelScope.launch {
            val saved = prefsRepo.setDecoyPin(pin)
            messageFlow.value = when {
                pin == null -> "Decoy PIN removed."
                saved -> "Decoy PIN set. Entering it opens a clean separate workspace."
                else -> "Decoy PIN must differ from your primary App Lock PIN."
            }
        }
    }

    fun setScreenshotBlockingEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setScreenshotBlockingEnabled(enabled) }
    }

    fun setSyncOutboxEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSyncOutboxEnabled(enabled) }
    }

    fun markOutboxSynced() {
        viewModelScope.launch {
            repo.processOutboxDryRun()
            messageFlow.value = "Local sync outbox marked synced."
        }
    }

    fun toggleDemoData(currentlyLoaded: Boolean) {
        viewModelScope.launch {
            if (currentlyLoaded) {
                repo.clearDemoData()
                messageFlow.value = "Demo data cleared. Personal records preserved."
            } else {
                repo.loadDemoData()
                messageFlow.value = "Realistic INR demo data loaded."
            }
        }
    }

    suspend fun exportEncryptedBackup(passphrase: String): String =
        repo.exportEncryptedBackup(passphrase)

    suspend fun exportOfbakArchive(passphrase: String): ByteArray =
        repo.exportOfbakArchive(passphrase, passphrase)

    suspend fun previewOfbakRestore(
        archiveBytes: ByteArray,
        passphrase: String
    ): Result<com.example.data.repository.BackupRestorePreview> = runCatching {
        repo.previewOfbakRestore(archiveBytes, passphrase)
    }

    fun restoreOfbakArchive(
        archiveBytes: ByteArray,
        passphrase: String,
        replaceExisting: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                repo.restoreFromOfbakArchive(archiveBytes, passphrase, replaceExisting = replaceExisting)
            }.onSuccess { summary ->
                messageFlow.value = when {
                    summary.replaced -> "Restored ${summary.addedOrUpdated} record(s) from .ofbak archive (replaced local data)."
                    summary.addedOrUpdated > 0 -> "Merged ${summary.addedOrUpdated} record(s) from .ofbak archive (${summary.skippedOlder} older skipped)."
                    else -> "Archive verified — local records are already up to date."
                }
            }.onFailure { err ->
                messageFlow.value = when (err) {
                    is com.example.core.security.OfbakException -> err.message ?: "Restore failed."
                    else -> "Restore failed: ${err.message ?: "invalid archive or password."}"
                }
            }
        }
    }

    fun setSmsConsentGranted(granted: Boolean) {
        viewModelScope.launch {
            prefsRepo.setSmsConsentGranted(granted)
            messageFlow.value = if (granted) {
                "SMS consent recorded."
            } else {
                "SMS consent withdrawn. Manual entry and file import remain available."
            }
        }
    }

    suspend fun exportJsonBackup(): String = repo.exportJsonBackupString(plainText = true)
    suspend fun exportCsv(): String = repo.exportCsvString()

    fun restoreEncryptedBackup(envelope: String, passphrase: String) {
        viewModelScope.launch {
            runCatching {
                repo.restoreFromEncryptedBackup(envelope, passphrase, replaceExisting = false)
            }.onSuccess { summary ->
                messageFlow.value = if (summary.addedOrUpdated > 0) {
                    "Merged ${summary.addedOrUpdated} record(s) from encrypted backup."
                } else {
                    "Backup verified — local records are already up to date."
                }
            }.onFailure {
                messageFlow.value = "Restore failed: incorrect passphrase or invalid backup file."
            }
        }
    }

    fun showStatusMessage(msg: String) {
        messageFlow.value = msg
    }

    val localMcpStatus: StateFlow<com.example.platform.mcp.LocalMcpStatus> =
        localMcpServer?.status ?: MutableStateFlow(com.example.platform.mcp.LocalMcpStatus())
    private val localMcpTokenFlow = MutableStateFlow("")
    val localMcpToken: StateFlow<String> = localMcpTokenFlow

    fun loadLocalMcpToken() {
        if (isDecoy) return
        viewModelScope.launch {
            localMcpTokenFlow.value = runCatching { prefsRepo.getLocalMcpToken().orEmpty() }.getOrDefault("")
        }
    }

    fun startLocalMcp() {
        val srv = localMcpServer ?: run { showStatusMessage("Not available in this profile."); return }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            srv.start().onSuccess { st ->
                localMcpTokenFlow.value = runCatching { prefsRepo.getLocalMcpToken().orEmpty() }.getOrDefault("")
                showStatusMessage("Local MCP server listening at ${st.endpointUrl}")
            }.onFailure { e ->
                showStatusMessage(e.message ?: "Could not start local MCP server.")
            }
        }
    }

    fun stopLocalMcp() {
        localMcpServer?.stop()
        showStatusMessage("Local MCP server stopped.")
    }

    fun rotateLocalMcpToken() {
        if (isDecoy) return
        viewModelScope.launch {
            runCatching { prefsRepo.rotateLocalMcpToken() }
                .onSuccess {
                    localMcpTokenFlow.value = it
                    showStatusMessage("Bearer token rotated.")
                }
                .onFailure { showStatusMessage(it.message ?: "Could not rotate token.") }
        }
    }

    fun setLocalMcpScopes(allowBalances: Boolean, allowTransactions: Boolean, allowBills: Boolean) {
        viewModelScope.launch { prefsRepo.setLocalMcpScopes(allowBalances, allowTransactions, allowBills) }
    }

    fun saveInsurancePolicy(policy: com.example.domain.engine.InsurancePolicy) {
        viewModelScope.launch {
            val current = com.example.domain.engine.InsuranceEngine.decodePolicies(uiState.value.prefs.insurancePoliciesJson)
            val updated = (current.filterNot { it.id == policy.id } + policy)
                .sortedWith(compareBy<com.example.domain.engine.InsurancePolicy> { it.renewalDateMillis ?: Long.MAX_VALUE }.thenBy { it.insurerName })
            prefsRepo.setInsurancePoliciesJson(com.example.domain.engine.InsuranceEngine.encodePolicies(updated))
            showStatusMessage("Policy saved on this device.")
        }
    }

    fun deleteInsurancePolicy(id: String) {
        viewModelScope.launch {
            val current = com.example.domain.engine.InsuranceEngine.decodePolicies(uiState.value.prefs.insurancePoliciesJson)
            val updated = current.filterNot { it.id == id }
            prefsRepo.setInsurancePoliciesJson(com.example.domain.engine.InsuranceEngine.encodePolicies(updated))
            showStatusMessage("Policy removed.")
        }
    }

    fun setNotifyInsuranceReminders(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotifyInsuranceReminders(enabled) }
    }

    fun setNotifyBankFeeAlerts(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotifyBankFeeAlerts(enabled) }
    }

    fun clearMessage() {
        messageFlow.value = null
    }
}

/** Salary is credited around this day of the month; credits outside the window are variable pay. */
const val SALARY_PAY_DAY = 3
private const val PAY_DAY_WINDOW = 3 // ponytail: fixed pay day, make it a setting if employers differ

internal fun isPayDay(millis: Long): Boolean {
    val day = java.util.Calendar.getInstance().apply { timeInMillis = millis }.get(java.util.Calendar.DAY_OF_MONTH)
    return kotlin.math.abs(day - SALARY_PAY_DAY) <= PAY_DAY_WINDOW
}

data class PayMonth(
    /** The month worked (yyyy-MM); its salary arrives around the 3rd of the next month. */
    val monthKey: String,
    val slip: com.example.platform.drive.SalarySlip?,
    val salaryPaise: Long?,
    val salaryAtMillis: Long?,
    /** Variable pay / bonus credits (amount to credited-at), attributed to the month before they arrived. */
    val variable: List<Pair<Long, Long>>
)

/**
 * Salary = credit on the pay day filed under Salary, or unfiled and within 20% of the expected
 * in-hand / that month's slip net. Salary-category credits on other days and Bonus & Side Income
 * are variable pay. Credits belong to the month before they arrive.
 */
internal fun payMonths(
    txs: List<com.example.data.local.entity.TransactionEntity>,
    expectedInHandPaise: Long,
    slips: List<com.example.platform.drive.SalarySlip>
): List<PayMonth> {
    val key = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT)
    fun workedMonth(millis: Long) = java.util.Calendar.getInstance().apply { timeInMillis = millis; add(java.util.Calendar.MONTH, -1) }
        .let { key.format(it.time) }
    val slipByMonth = slips.associateBy { it.monthKey }
    fun near(paise: Long, target: Long?) = target != null && target > 0 && kotlin.math.abs(paise - target) <= target / 5
    val credits = txs.filter { !it.isDeleted && it.type == com.example.data.local.entity.TransactionType.INCOME.name }
    val salary = credits.filter {
        isPayDay(it.timestampMillis) && (it.categoryId == "cat_salary" || (it.categoryId.isNullOrBlank() &&
            (near(it.amountPaise, expectedInHandPaise) || near(it.amountPaise, slipByMonth[workedMonth(it.timestampMillis)]?.netPaise))))
    }.groupBy { workedMonth(it.timestampMillis) }
    val variable = credits.filter {
        it.categoryId == "cat_freelance" || (it.categoryId == "cat_salary" && !isPayDay(it.timestampMillis))
    }.groupBy { workedMonth(it.timestampMillis) }
    return (slipByMonth.keys + salary.keys + variable.keys).sortedDescending().map { m ->
        val slip = slipByMonth[m]
        val credit = salary[m]?.minByOrNull { kotlin.math.abs(it.amountPaise - (slip?.netPaise ?: expectedInHandPaise)) }
        PayMonth(m, slip, credit?.amountPaise, credit?.timestampMillis, variable[m].orEmpty().map { it.amountPaise to it.timestampMillis })
    }
}
