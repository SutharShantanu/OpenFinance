package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.AppContainer
import com.example.syncEmailStatementsNow
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.data.DataViewModel
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.screens.settings.SettingsViewModel
import kotlinx.coroutines.launch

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
                syncSms = {
                    kotlinx.coroutines.coroutineScope {
                        launch { container.refreshSplitup() }
                        launch { container.refreshGmail(minAgeMillis = 60_000L) }
                        container.syncSmsNow()
                    }
                }
            ) as T
            modelClass.isAssignableFrom(ActivityViewModel::class.java) -> ActivityViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                syncSms = container::syncSmsNow
            ) as T
            modelClass.isAssignableFrom(InsightsViewModel::class.java) -> InsightsViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                aiService = container.byokAiService,
                readEpfo = {
                    if (container.isDecoy) null
                    else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.example.platform.detection.EpfoSms.read(container.appContext)
                    }
                }
            ) as T
            modelClass.isAssignableFrom(PlanningViewModel::class.java) -> PlanningViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository
            ) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                repo = container.financeRepository,
                prefsRepo = container.preferencesRepository,
                syncSms = { if (container.isDecoy) null else container.syncSmsNow() },
                syncEmail = {
                    if (container.isDecoy) "Not available in this profile."
                    else container.syncEmailStatementsNow(container.appContext)
                },
                disconnectEmail = {
                    if (!container.isDecoy) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.platform.email.GmailStatements.disconnect(container.appContext)
                        }
                    }
                },
                refreshWidgets = {
                    if (!container.isDecoy) {
                        com.example.platform.widgets.OpenFinanceWidgets.updateAll(container.appContext)
                    }
                },
                isDecoy = container.isDecoy,
                scheduler = if (container.isDecoy) null else com.example.platform.schedule.TaskScheduler(container.appContext, container.preferencesRepository),
                localMcpServer = if (container.isDecoy) null else container.localMcpServer
            ) as T
            modelClass.isAssignableFrom(com.example.ui.screens.guide.GuideViewModel::class.java) -> com.example.ui.screens.guide.GuideViewModel(
                repo = container.financeRepository,
                prefs = container.preferencesRepository,
                syncMessages = { if (!container.isDecoy) container.syncSmsNow() },
                refreshWidgets = { if (!container.isDecoy) com.example.platform.widgets.OpenFinanceWidgets.updateAll(container.appContext) }
            ) as T
            modelClass.isAssignableFrom(com.example.ui.screens.data.ReportsViewModel::class.java) -> com.example.ui.screens.data.ReportsViewModel(container.financeRepository, container.preferencesRepository) as T
            modelClass.isAssignableFrom(DataViewModel::class.java) -> DataViewModel(
                repo = container.financeRepository,
                prefs = container.preferencesRepository,
                backups = container.localBackups,
                storage = com.example.platform.files.AppStorage(container.appContext, container.financeRepository, container.database, container.localBackups, container.isDecoy),
                scheduler = if (container.isDecoy) null else com.example.platform.schedule.TaskScheduler(container.appContext, container.preferencesRepository),
                refreshWidgets = { if (!container.isDecoy) com.example.platform.widgets.OpenFinanceWidgets.updateAll(container.appContext) }
            ) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
