package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.AppContainer
import com.example.syncEmailStatementsNow
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.screens.settings.SettingsViewModel

class OpenFinanceViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                smsSyncStatus = container.smsSyncStatus,
                syncSms = container::syncSmsNow
            ) as T
            modelClass.isAssignableFrom(ActivityViewModel::class.java) -> ActivityViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                syncSms = container::syncSmsNow
            ) as T
            modelClass.isAssignableFrom(InsightsViewModel::class.java) -> InsightsViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                aiService = container.byokAiService
            ) as T
            modelClass.isAssignableFrom(PlanningViewModel::class.java) -> PlanningViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository
            ) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                syncSms = container::syncSmsNow,
                syncEmail = { container.syncEmailStatementsNow(container.appContext) },
                disconnectEmail = {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.example.platform.email.GmailStatements.disconnect(container.appContext)
                    }
                }
            ) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
