package com.example

import android.app.Application
import android.content.Context
import com.example.data.ai.ByokAiService
import com.example.data.local.PaisaWiseDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.platform.notifications.AlertNotificationHelper
import com.example.platform.notifications.AlertWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database: PaisaWiseDatabase = PaisaWiseDatabase.getInstance(context)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(context)
    val financeRepository: FinanceRepository = FinanceRepository(
        dao = database.dao(),
        prefsRepo = preferencesRepository,
        database = database
    )
    val byokAiService: ByokAiService = ByokAiService()
}

class PaisaWiseApp : Application() {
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
        }
    }
}
