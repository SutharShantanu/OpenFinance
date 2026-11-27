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

class SettingsViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val syncSms: suspend () -> com.example.data.repository.SmsSyncResult? = { null },
    private val syncEmail: suspend () -> String = { "" },
    private val disconnectEmail: suspend () -> Unit = {}
) : ViewModel() {

    fun onGmailAuthorized() {
        viewModelScope.launch {
            prefsRepo.setGmailConnected(true)
            showStatusMessage("Gmail connected. Reading statements…")
            showStatusMessage(syncEmail())
        }
    }

    fun syncEmailStatements() {
        viewModelScope.launch {
            showStatusMessage("Checking Gmail for statements…")
            showStatusMessage(syncEmail())
        }
    }

    fun saveStatementIdentity(name: String, dobDdMmYyyy: String) {
        viewModelScope.launch {
            prefsRepo.saveStatementIdentity(name, dobDdMmYyyy)
            if (uiState.value.prefs.gmailConnected) showStatusMessage(syncEmail())
            else showStatusMessage("Saved. Connect Gmail to read statements.")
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
        viewModelScope.launch {
            disconnectEmail()
            prefsRepo.setGmailConnected(false)
            prefsRepo.setGmailStatus("")
            syncSms()
            showStatusMessage("Gmail disconnected and cached statements removed.")
        }
    }

    /** Cards as detected from SMS / statements, with live outstanding for the Accounts section. */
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

    /** Uploads the full local backup to Drive (hidden app folder) and turns on daily auto-backup. */
    fun backupToDrive(token: String?) {
        if (token == null) { showStatusMessage("Google Drive access was not granted."); return }
        viewModelScope.launch {
            runCatching {
                val json = repo.exportJsonBackupString()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.platform.backup.DriveBackup.upload(token, json) }
            }.onSuccess { stamp ->
                prefsRepo.setDriveBackupEnabled(true)
                prefsRepo.setLastDriveBackup(stamp)
                showStatusMessage("Backed up to Google Drive. Daily backups are on.")
            }.onFailure { showStatusMessage("Drive backup failed: ${it.message}") }
        }
    }

    fun restoreFromDrive(token: String?) {
        if (token == null) { showStatusMessage("Google Drive access was not granted."); return }
        viewModelScope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.platform.backup.DriveBackup.download(token) }
            }.onSuccess { json ->
                if (json == null) showStatusMessage("No OpenFinance backup in this Google account yet.")
                else {
                    repo.restoreFromJsonPayload(json)
                    showStatusMessage("Restored your data from Google Drive.")
                }
            }.onFailure { showStatusMessage("Drive restore failed: ${it.message}") }
        }
    }

    fun setDriveBackupEnabled(on: Boolean) { viewModelScope.launch { prefsRepo.setDriveBackupEnabled(on) } }

    /** Salary and variable pay that actually reached the bank, per month (latest 6), from categorised credits. */
    data class ReceivedMonth(val monthLabel: String, val salaryPaise: Long, val variablePaise: Long)

    val salaryReceived: StateFlow<List<ReceivedMonth>> = combine(repo.transactions, repo.salaryRecords) { txs, recs ->
        val expected = recs.filter { !it.isDeleted }.maxByOrNull { it.effectiveDateMillis }?.actualInHandPaise ?: 0L
        receivedByMonth(txs, expected)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pfWithdrawals: StateFlow<List<com.example.data.local.entity.TransactionEntity>> = repo.transactions.map { txs ->
        txs.filter { !it.isDeleted && it.categoryId == "cat_pf" }.sortedByDescending { it.timestampMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val aiService = com.example.data.ai.ByokAiService()

    /** Live model list for the chosen provider; uses the stored key when no new key was typed. */
    suspend fun loadAiModels(provider: AiProviderType, baseUrl: String, typedKey: String): List<String> {
        val key = typedKey.trim().ifBlank { prefsRepo.getDecryptedAiKey() }
        require(key.isNotBlank()) { "Enter your API key first" }
        return aiService.listModels(provider, baseUrl.ifBlank { provider.defaultBaseUrl }, key)
    }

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

    fun saveAccount(account: AccountEntity) {
        viewModelScope.launch {
            repo.saveAccount(account)
            messageFlow.value = "${account.name} saved."
        }
    }

    fun deleteAccount(account: AccountEntity) {
        viewModelScope.launch {
            repo.deleteAccountSoft(account)
            messageFlow.value = "${account.name} removed."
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

    fun saveAiConfig(
        enabled: Boolean,
        provider: AiProviderType,
        modelName: String,
        baseUrl: String,
        rawApiKey: String?,
        consentGranted: Boolean,
        shareCategories: Boolean,
        shareBudgets: Boolean,
        shareDebt: Boolean
    ) {
        viewModelScope.launch {
            prefsRepo.saveAiConfig(
                enabled, provider, modelName, baseUrl, rawApiKey,
                consentGranted, shareCategories, shareBudgets, shareDebt
            )
            messageFlow.value = "AI configuration saved securely via Android Keystore."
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
            messageFlow.value = if (pin == null) "App Lock disabled." else "App Lock PIN enabled."
        }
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

    suspend fun exportJsonBackup(): String = repo.exportJsonBackupString()
    suspend fun exportCsv(): String = repo.exportCsvString()

    fun restoreEncryptedBackup(envelope: String, passphrase: String) {
        viewModelScope.launch {
            runCatching {
                repo.restoreFromEncryptedBackup(envelope, passphrase)
            }.onSuccess {
                messageFlow.value = "Encrypted backup restored successfully."
            }.onFailure {
                messageFlow.value = "Restore failed: incorrect passphrase or invalid backup file."
            }
        }
    }

    fun showStatusMessage(msg: String) {
        messageFlow.value = msg
    }

    fun clearMessage() {
        messageFlow.value = null
    }
}

/** Salary is credited around this day of the month; credits outside the window are variable pay. */
const val SALARY_PAY_DAY = 3
private const val PAY_DAY_WINDOW = 3 // ponytail: fixed pay day, make it a setting if employers differ

private fun isPayDay(millis: Long): Boolean {
    val day = java.util.Calendar.getInstance().apply { timeInMillis = millis }.get(java.util.Calendar.DAY_OF_MONTH)
    return kotlin.math.abs(day - SALARY_PAY_DAY) <= PAY_DAY_WINDOW
}

/**
 * Salary = credit filed under Salary on the pay day (or an unfiled credit there within 20% of the
 * expected in-hand). Salary-category credits on other days and Bonus & Side Income are variable pay.
 */
internal fun receivedByMonth(
    txs: List<com.example.data.local.entity.TransactionEntity>,
    expectedInHandPaise: Long
): List<SettingsViewModel.ReceivedMonth> {
    val fmt = java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault())
    val key = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT)
    fun looksLikeSalary(paise: Long) =
        expectedInHandPaise > 0 && kotlin.math.abs(paise - expectedInHandPaise) <= expectedInHandPaise / 5
    val credits = txs.filter { !it.isDeleted && it.type == com.example.data.local.entity.TransactionType.INCOME.name }
    val salary = credits.filter {
        isPayDay(it.timestampMillis) &&
            (it.categoryId == "cat_salary" || (it.categoryId.isNullOrBlank() && looksLikeSalary(it.amountPaise)))
    }
    val variable = credits.filter {
        it.categoryId == "cat_freelance" || (it.categoryId == "cat_salary" && !isPayDay(it.timestampMillis))
    }
    val salaryIds = salary.map { it.id }.toSet()
    return (salary + variable).groupBy { key.format(java.util.Date(it.timestampMillis)) }
        .toSortedMap(compareByDescending { it })
        .entries.take(6)
        .map { (_, list) ->
            SettingsViewModel.ReceivedMonth(
                fmt.format(java.util.Date(list.first().timestampMillis)),
                list.filter { it.id in salaryIds }.sumOf { it.amountPaise },
                list.filter { it.id !in salaryIds }.sumOf { it.amountPaise }
            )
        }
}
