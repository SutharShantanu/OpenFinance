package com.example.ui.screens.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Setup steps, ticked from real records and settings, never from "the page was opened". */
internal enum class SetupStep(val page: String, val title: String, val detail: String) {
    ACCOUNT("account", "Add your first account", "Bank account, cash or wallet"),
    ENTRY("entry", "Record your first transaction", "An expense or some income"),
    BUDGET("budget", "Create a monthly budget", "A limit for one category"),
    GOAL("goal", "Set a savings goal", "Emergency fund, travel or a big buy"),
    LOCK("lock", "Set up app lock", "A PIN, and your fingerprint if you like")
}

internal fun stepsDone(accounts: List<AccountEntity>, entries: List<TransactionEntity>, budgets: List<BudgetEntity>, goals: List<SavingsGoalEntity>, prefs: UserPreferences): Set<SetupStep> = buildSet {
    if (accounts.any { !it.isDeleted && !it.isArchived }) add(SetupStep.ACCOUNT)
    if (entries.any { !it.isDeleted }) add(SetupStep.ENTRY)
    if (budgets.any { !it.isDeleted }) add(SetupStep.BUDGET)
    if (goals.any { !it.isDeleted }) add(SetupStep.GOAL)
    if (prefs.hasAppPin) add(SetupStep.LOCK)
}

data class GuideState internal constructor(
    val prefs: UserPreferences = UserPreferences(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    internal val done: Set<SetupStep> = emptySet(),
    val loaded: Boolean = false
) {
    internal val open: List<SetupStep> get() = SetupStep.entries.filter { it !in done }
    internal val checklist: List<SetupStep> get() = SetupStep.entries - SetupStep.LOCK
}

class GuideViewModel(
    private val repo: FinanceRepository,
    private val prefs: UserPreferencesRepository,
    private val syncMessages: suspend () -> Unit = {},
    private val refreshWidgets: suspend () -> Unit = {}
) : ViewModel() {
    val message = MutableStateFlow<String?>(null)
    val state: StateFlow<GuideState> = combine(prefs.preferences, repo.accounts, repo.categories, repo.transactions, combine(repo.budgets, repo.savingsGoals, ::Pair)) { p, accounts, categories, entries, (budgets, goals) ->
        GuideState(p, accounts.filter { !it.isDeleted && !it.isArchived }, categories.filter { !it.isDeleted && !it.isArchived }, stepsDone(accounts, entries, budgets, goals, p), loaded = true)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GuideState())

    /** Saves, then calls [next]. A failure is shown and nothing moves on. */
    private fun save(next: () -> Unit, work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                withNonCancellable(work)
                runCatching { refreshWidgets() }
                next()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { message.value = "Not saved. ${e.message ?: "Try again."}" }
        }
    }

    private suspend fun withNonCancellable(work: suspend () -> Unit) = kotlinx.coroutines.withContext(NonCancellable) { work() }

    fun addAccount(name: String, type: String, balancePaise: Long, next: () -> Unit) = save(next) {
        repo.saveAccountWithBalance(AccountEntity(name = name.trim(), type = type, balanceProvenance = BalanceProvenance.MANUAL.name), balancePaise)
    }

    fun addEntry(income: Boolean, paise: Long, categoryId: String?, accountId: String?, note: String, next: () -> Unit) = save(next) {
        val category = state.value.categories.firstOrNull { it.id == categoryId }?.name
        repo.saveTransaction(TransactionEntity(amountPaise = paise, type = if (income) "INCOME" else "EXPENSE", accountId = accountId, categoryId = categoryId, merchant = note.trim().ifEmpty { category ?: if (income) "Income" else "Expense" }))
    }

    fun addBudget(category: CategoryEntity, limitPaise: Long, next: () -> Unit) = save(next) {
        repo.saveBudget(BudgetEntity(name = category.name, categoryId = category.id, monthKey = DateUtils.currentMonthKey(), limitPaise = limitPaise))
    }

    fun addGoal(name: String, targetPaise: Long, deadlineMillis: Long, next: () -> Unit) = save(next) {
        repo.saveSavingsGoal(SavingsGoalEntity(name = name.trim(), targetAmountPaise = targetPaise, deadlineMillis = deadlineMillis))
    }

    private fun set(work: suspend () -> Unit) { viewModelScope.launch { withNonCancellable(work) } }

    fun setPin(pin: String?, next: () -> Unit) = save(next) { prefs.setAppLockPin(pin) }
    fun setBiometric(on: Boolean) = set { prefs.setBiometricEnabled(on) }
    fun setTheme(mode: ThemeMode) = set { prefs.setThemeMode(mode) }
    fun setHideBalances(on: Boolean) = set { prefs.setHideBalances(on) }
    fun setBlockScreenshots(on: Boolean) = set { prefs.setScreenshotBlockingEnabled(on) }
    fun setHideNotificationAmounts(on: Boolean) = set { prefs.setHideNotificationAmounts(on) }
    fun setMessageConsent(on: Boolean) = set { prefs.setSmsConsentGranted(on) }
    fun readMessages() { viewModelScope.launch { runCatching { syncMessages() } } }
    fun rememberPage(page: String) = set { prefs.setSetupPage(page) }
    fun dismissReminder() = set { prefs.setSetupReminder(false) }

    /** Skipping leaves the open steps on Home; with everything done there is nothing to remind of. */
    fun finishFirstRun() = set { prefs.finishFirstRun(reminder = state.value.open.isNotEmpty()) }
}
