package com.example

import android.app.Application
import android.content.Context
import com.example.BuildConfig
import com.example.core.security.ReceiptCryptoManager
import com.example.data.ai.ByokAiService
import com.example.data.local.OpenFinanceDatabase
import com.example.data.network.SplitupException
import com.example.data.network.SplitupMcp
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.data.repository.SmsSyncResult
import com.example.domain.engine.SmsMessage
import com.example.platform.detection.SmsInbox
import com.example.platform.email.GmailAuthException
import com.example.platform.email.GmailStatements
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.example.data.local.DatabaseState
import com.example.platform.notifications.AlertNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class SmsSyncStatus(
    val running: Boolean = false,
    val lastResult: SmsSyncResult? = null,
    val lastSyncMillis: Long? = null,
    val error: String? = null
)

class AppContainer(
    context: Context,
    val isDecoy: Boolean = false,
    databaseOverride: OpenFinanceDatabase? = null
) {
    val appContext: Context = context.applicationContext
    private val smsMutex = Mutex()
    internal val gmailMutex = Mutex()
    private val _smsSyncStatus = MutableStateFlow(SmsSyncStatus())
    val smsSyncStatus: StateFlow<SmsSyncStatus> = _smsSyncStatus

    val database: OpenFinanceDatabase = databaseOverride ?: if (isDecoy) {
        OpenFinanceDatabase.buildInMemory(context)
    } else {
        OpenFinanceDatabase.getInstance(context)
    }
    val localBackups by lazy { com.example.platform.backup.LocalBackups(appContext, financeRepository, preferencesRepository) }
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(context, isDecoy = isDecoy)
    val financeRepository: FinanceRepository = FinanceRepository(
        dao = database.dao(),
        prefsRepo = preferencesRepository,
        database = database
    )
    val byokAiService: ByokAiService = ByokAiService()
    val localMcpServer = com.example.platform.mcp.LocalMcpServerController(financeRepository, preferencesRepository)

    suspend fun ensureDecoySeeded() {
        if (isDecoy) financeRepository.seedDecoyWorkspace()
    }

    /** Reads bank SMS and mirrors accounts, cards, bills, EMIs and recent transactions. No-op without READ_SMS or in decoy mode. */
    suspend fun syncSmsNow(): SmsSyncResult? = syncSmsMessages(emptyList())

    /** Checks Gmail for new statements if connected and not checked within [minAgeMillis]. */
    suspend fun refreshGmail(minAgeMillis: Long) {
        if (isDecoy) return
        val p = preferencesRepository.preferences.first()
        if (!p.gmailConnected || System.currentTimeMillis() - p.gmailCheckedMillis in 0 until minAgeMillis) return
        syncEmailStatementsNow(appContext)
    }

    /** Re-reads Splitup balances if connected. On failure the last balances stay; Settings shows the reason. */
    suspend fun refreshSplitup(minAgeMillis: Long = 0L) {
        if (isDecoy) return
        val last = preferencesRepository.preferences.first().splitup.updatedMillis
        if (System.currentTimeMillis() - last in 0 until minAgeMillis) return
        val token = preferencesRepository.getSplitupToken() ?: return
        try {
            val totals = SplitupMcp.fetch(token).inrTotals()
            if (preferencesRepository.getSplitupToken() != token) return
            preferencesRepository.saveSplitupTotals(totals)
            com.example.platform.widgets.OpenFinanceWidgets.updateAll(appContext)
        } catch (e: SplitupException) {
            android.util.Log.w("OpenFinance", "Splitup refresh failed: ${e.message}")
        }
    }

    /**
     * Serializes SMS + Gmail statement sync under [smsMutex] so background broadcasts, workers, and UI
     * triggers cannot interleave Room updates.
     */
    suspend fun syncSmsMessages(extraMessages: List<SmsMessage>): SmsSyncResult? = withContext(Dispatchers.IO) {
        // Without SMS access the Google Play build still has Gmail statements to add.
        if (isDecoy || (BuildConfig.DIRECT && !SmsInbox.hasPermission(appContext) && extraMessages.isEmpty())) return@withContext null
        smsMutex.withLock {
            _smsSyncStatus.value = _smsSyncStatus.value.copy(running = true, error = null)
            try {
                val inboxMessages = if (SmsInbox.hasPermission(appContext)) {
                    SmsInbox.readBankMessages(appContext)
                } else {
                    emptyList()
                }
                val prefs = preferencesRepository.preferences.first()
                val emailAlerts = if (prefs.gmailCardAlertsEnabled) {
                    GmailStatements.deduplicateCardAlerts(
                        GmailStatements.cachedCardAlerts(appContext),
                        inboxMessages + extraMessages
                    )
                } else {
                    emptyList()
                }
                val result = financeRepository.syncFromSms(
                    inboxMessages + GmailStatements.cachedMessages(appContext) + emailAlerts + extraMessages
                )
                runCatching { financeRepository.syncCardEmis(GmailStatements.cardEmis(appContext)) }
                    .onFailure { android.util.Log.w("OpenFinance", "Card EMI sync failed", it) }
                _smsSyncStatus.value = SmsSyncStatus(lastResult = result, lastSyncMillis = System.currentTimeMillis())
                com.example.platform.widgets.OpenFinanceWidgets.updateAll(appContext)
                result
            } catch (e: CancellationException) {
                _smsSyncStatus.value = _smsSyncStatus.value.copy(running = false)
                throw e
            } catch (e: Exception) {
                android.util.Log.e("OpenFinance", "SMS sync failed", e)
                _smsSyncStatus.value = _smsSyncStatus.value.copy(running = false, error = e.message ?: "SMS sync failed")
                null
            }
        }
    }
}

/** Fetches card statements from Gmail (if connected), then re-syncs. Returns a short status line. */
suspend fun AppContainer.syncEmailStatementsNow(context: Context): String = withContext(Dispatchers.IO) {
    if (isDecoy) return@withContext "Not available in this profile."
    val prefs = preferencesRepository
    prefs.setGmailChecked(System.currentTimeMillis())
    val status = try {
        val identity = prefs.getStatementIdentity()
        val token = GmailStatements.silentToken(context)
        when {
            token == null -> "Gmail access needs renewing. Tap Connect Gmail."
            else -> {
                val cards = database.dao().getCreditCardsOnce().filter { !it.isDeleted }.map { it.lastFourDigits }
                val accounts = database.dao().getAccountsOnce().map { it.lastFourDigits.takeLast(4) }
                val templates = prefs.getStatementTemplates().entries
                    .groupBy({ it.key.substringBefore('_') }, { it.value })
                // One at a time: each fetch rewrites the statement cache.
                val r = gmailMutex.withLock {
                    val stmtResult = GmailStatements.fetch(
                        context, token, identity?.first.orEmpty(), identity?.second.orEmpty(), cards, accounts, templates
                    )
                    if (prefs.preferences.first().gmailCardAlertsEnabled) {
                        runCatching { GmailStatements.fetchCardAlertMessages(context, token) }
                            .onFailure { android.util.Log.w("OpenFinance", "Card alert email sync failed", it) }
                    }
                    stmtResult
                }
                prefs.setLockedStatementBanks(r.lockedBanks)
                prefs.setStatementBanksSeen(r.seenBanks)
                val added = syncSmsNow() != null
                buildString {
                    append("${r.parsed} of ${r.found} statements read")
                    if (r.locked > 0) append(", ${r.locked} locked (${if (identity == null) "add name/DOB" else "check name/DOB"})")
                    if (r.unreadable > 0) append(", ${r.unreadable} unreadable")
                    // Statements reach the records through the message sync, which the direct app runs only with SMS access.
                    if (!added && r.parsed > 0) append(
                        if (BuildConfig.DIRECT && !SmsInbox.hasPermission(appContext)) ", but not added to your records. Allow SMS access to add them"
                        else ", but not added to your records. Try again"
                    )
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GmailAuthException) {
        "Gmail access expired. Tap Connect Gmail."
    } catch (e: Exception) {
        android.util.Log.e("OpenFinance", "Email statement sync failed", e)
        "Email sync failed: ${e.message ?: e.javaClass.simpleName}"
    }
    val stamped = "$status · ${java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}"
    prefs.setGmailStatus(stamped)
    stamped
}

class OpenFinanceApp : Application() {
    lateinit var container: AppContainer
        internal set

    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AlertNotificationHelper.ensureChannel(this)
        appScope.launch {
            runCatching { com.example.platform.schedule.TaskScheduler(this@OpenFinanceApp, container.preferencesRepository).ensureAll() }
                .onFailure { android.util.Log.w("OpenFinance", "Could not schedule background tasks", it) }
        }
        appScope.launch { ReceiptCryptoManager.clearPreviewCache(this@OpenFinanceApp) }
        openDatabase()
    }

    private val _databaseState = MutableStateFlow<DatabaseState>(DatabaseState.Opening)
    /** The shell waits for [DatabaseState.Ready]; otherwise the user is told what is wrong instead of a crash at every start. */
    val databaseState: StateFlow<DatabaseState> = _databaseState

    /** Opens the records, off the main thread. Also the "Try again" of the page that says it failed. */
    fun openDatabase() {
        _databaseState.value = DatabaseState.Opening
        appScope.launch {
            try {
                container.database.openHelper.writableDatabase
                container.financeRepository.ensureDefaultCategories()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("OpenFinance", "Could not open the database: ${e.javaClass.simpleName}")
                _databaseState.value = DatabaseState.of(e)
                return@launch
            }
            _databaseState.value = DatabaseState.Ready
            runCatching { container.preferencesRepository.markSyncFixed() }
            runCatching { container.syncSmsNow() }.onFailure { if (it is CancellationException) throw it; android.util.Log.w("OpenFinance", "SMS sync at start failed: ${it.javaClass.simpleName}") }
        }
    }
}
