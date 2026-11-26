package com.example

import android.app.Application
import android.content.Context
import com.example.data.ai.ByokAiService
import com.example.data.local.OpenFinanceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.data.repository.SmsSyncResult
import com.example.platform.detection.SmsInbox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.example.platform.notifications.AlertNotificationHelper
import com.example.platform.notifications.AlertWorker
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

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val smsMutex = Mutex()
    private val _smsSyncStatus = MutableStateFlow(SmsSyncStatus())
    val smsSyncStatus: StateFlow<SmsSyncStatus> = _smsSyncStatus

    val database: OpenFinanceDatabase = OpenFinanceDatabase.getInstance(context)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(context)
    val financeRepository: FinanceRepository = FinanceRepository(
        dao = database.dao(),
        prefsRepo = preferencesRepository,
        database = database
    )
    val byokAiService: ByokAiService = ByokAiService()

    /** Reads bank SMS and mirrors accounts, cards, bills, EMIs and recent transactions. No-op without READ_SMS. */
    suspend fun syncSmsNow(): SmsSyncResult? = withContext(Dispatchers.IO) {
        if (!SmsInbox.hasPermission(appContext)) return@withContext null
        smsMutex.withLock {
            _smsSyncStatus.value = _smsSyncStatus.value.copy(running = true, error = null)
            try {
                val result = financeRepository.syncFromSms(SmsInbox.readBankMessages(appContext))
                _smsSyncStatus.value = SmsSyncStatus(lastResult = result, lastSyncMillis = System.currentTimeMillis())
                result
            } catch (e: Exception) {
                _smsSyncStatus.value = _smsSyncStatus.value.copy(running = false, error = e.message ?: "SMS sync failed")
                null
            }
        }
    }
}

class OpenFinanceApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AlertNotificationHelper.ensureChannel(this)
        AlertWorker.schedule(this)
        appScope.launch {
            container.financeRepository.ensureDefaultCategories()
            container.syncSmsNow()
        }
    }
}
