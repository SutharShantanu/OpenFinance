package com.example.ui.screens.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.DateUtils
import com.example.data.ai.AiInsightResult
import com.example.data.ai.ByokAiService
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AnalyticsEngine
import com.example.domain.engine.CashFlowForecastItem
import com.example.domain.engine.CategoryBreakdownItem
import com.example.domain.engine.FinancialHealthReport
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.domain.engine.NetWorthPoint
import com.example.domain.engine.PaymentMethodBreakdownItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InsightsUiState(
    val selectedMonthKey: String = DateUtils.currentMonthKey(),
    val prefs: UserPreferences = UserPreferences(),
    val monthlyTrend: List<MonthlyCashFlowSummary> = emptyList(),
    val dailySeries: List<Pair<Int, Long>> = emptyList(),
    val categoryBreakdown: List<CategoryBreakdownItem> = emptyList(),
    val paymentBreakdown: List<PaymentMethodBreakdownItem> = emptyList(),
    val accountSummaries: List<AccountBalanceSummary> = emptyList(),
    val totalAssetsPaise: Long = 0L,
    val totalCardDebtPaise: Long = 0L,
    val totalLoanDebtPaise: Long = 0L,
    val netWorthPaise: Long = 0L,
    val netWorthHistory: List<NetWorthPoint> = emptyList(),
    val forecast: List<CashFlowForecastItem> = emptyList(),
    val latestSalary: SalaryRecordEntity? = null,
    val healthReport: FinancialHealthReport = FinancialHealthReport(0, "Fair", emptyList()),
    val aiLoading: Boolean = false,
    val aiChat: List<AiChatTurn> = emptyList()
)

/** One question and its answer (or error) in the AI chat. */
data class AiChatTurn(
    val question: String, val answer: String, val isError: Boolean, val modelUsed: String, val atMillis: Long,
    /** Name of a document attached to this question, if any (its text isn't kept). */
    val attachmentName: String = ""
)

class InsightsViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val aiService: ByokAiService
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateUtils.currentMonthKey())
    private val aiLoadingFlow = MutableStateFlow(false)
    private val aiResultFlow = MutableStateFlow<List<AiChatTurn>>(emptyList())

    init {
        // Restore the saved conversation so follow-ups keep their context across launches.
        viewModelScope.launch {
            aiResultFlow.value = runCatching {
                val arr = org.json.JSONArray(prefsRepo.loadAiChat().ifBlank { "[]" })
                (0 until arr.length()).map { i ->
                    arr.getJSONObject(i).let { o ->
                        AiChatTurn(o.getString("q"), o.getString("a"), o.optBoolean("e"), o.optString("m"), o.optLong("t"), o.optString("f"))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    private suspend fun persistChat(turns: List<AiChatTurn>) {
        val arr = org.json.JSONArray()
        turns.takeLast(20).forEach { t ->
            arr.put(org.json.JSONObject().put("q", t.question).put("a", t.answer).put("e", t.isError).put("m", t.modelUsed).put("t", t.atMillis).put("f", t.attachmentName))
        }
        prefsRepo.saveAiChat(arr.toString())
    }

    fun clearAiChat() {
        viewModelScope.launch {
            aiResultFlow.value = emptyList()
            prefsRepo.saveAiChat("")
        }
    }

    val uiState: StateFlow<InsightsUiState> = combine(
        selectedMonth,
        prefsRepo.preferences,
        repo.accounts,
        repo.transactions,
        repo.categories,
        repo.creditCards,
        repo.loans,
        repo.budgets,
        repo.recurringPayments,
        repo.salaryRecords,
        aiLoadingFlow,
        aiResultFlow
    ) { values ->
        val monthKey = values[0] as String
        val prefs = values[1] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val accounts = values[2] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val txs = values[3] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val categories = values[4] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val cards = values[5] as List<CreditCardEntity>
        @Suppress("UNCHECKED_CAST")
        val loans = values[6] as List<LoanEntity>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[7] as List<BudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val recurring = values[8] as List<RecurringPaymentEntity>
        @Suppress("UNCHECKED_CAST")
        val salaryRecords = values[9] as List<SalaryRecordEntity>
        val aiLoading = values[10] as Boolean
        @Suppress("UNCHECKED_CAST")
        val aiChat = values[11] as List<AiChatTurn>

        val acctSummaries = accounts.filter { !it.isArchived }.map {
            AccountBalanceSummary(it, AccountingEngine.computeAccountBalancePaise(it, txs))
        }
        val totalAssets = acctSummaries.sumOf { it.balancePaise }
        val cardDebt = cards.sumOf { AccountingEngine.computeCreditCardSummary(it, txs).currentOutstandingPaise }
        val loanDebt = loans.sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
        val latestSalary = salaryRecords.filter { !it.isDeleted }.maxByOrNull { it.effectiveDateMillis }

        InsightsUiState(
            selectedMonthKey = monthKey,
            prefs = prefs,
            monthlyTrend = AnalyticsEngine.multiMonthTrend(monthKey, 6, txs),
            dailySeries = AnalyticsEngine.dailySpendingSeries(monthKey, txs),
            categoryBreakdown = AnalyticsEngine.categoryBreakdown(monthKey, txs, categories),
            paymentBreakdown = AnalyticsEngine.paymentMethodBreakdown(monthKey, txs),
            accountSummaries = acctSummaries,
            totalAssetsPaise = totalAssets,
            totalCardDebtPaise = cardDebt,
            totalLoanDebtPaise = loanDebt,
            netWorthPaise = totalAssets - cardDebt - loanDebt,
            netWorthHistory = AnalyticsEngine.netWorthHistory(monthKey, 6, accounts, cards, loans, txs),
            forecast = AnalyticsEngine.cashFlowForecast(monthKey, 3, txs, loans, recurring, salaryRecords),
            latestSalary = latestSalary,
            healthReport = AnalyticsEngine.evaluateFinancialHealth(
                monthKey = monthKey,
                accounts = accounts,
                transactions = txs,
                cards = cards,
                loans = loans,
                budgets = budgets,
                salaryRecords = salaryRecords,
                recurringPayments = recurring
            ),
            aiLoading = aiLoading,
            aiChat = aiChat
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InsightsUiState()
    )

    fun shiftMonth(offset: Int) {
        val target = DateUtils.shiftMonthKey(selectedMonth.value, offset)
        if (offset > 0 && target > DateUtils.currentMonthKey()) return
        selectedMonth.value = target
    }

    fun toggleHideBalances() {
        viewModelScope.launch {
            prefsRepo.setHideBalances(!uiState.value.prefs.hideBalances)
        }
    }

    fun askAi(question: String, document: com.example.platform.files.AttachedDocument? = null) {
        viewModelScope.launch {
            aiLoadingFlow.value = true
            val history = aiResultFlow.value.filter { !it.isError }.map { it.question to it.answer }
            val prefs = prefsRepo.preferences.first()
            val keys = prefsRepo.getAiKeys()
            val result = aiService.askFinancialQuestion(
                question = question,
                monthKey = selectedMonth.value,
                prefs = prefs,
                keys = keys,
                transactions = repo.transactions.first(),
                categories = repo.categories.first(),
                budgets = repo.budgets.first(),
                cards = repo.creditCards.first(),
                loans = repo.loans.first(),
                goals = repo.savingsGoals.first(),
                salaryRecords = repo.salaryRecords.first(),
                recurringPayments = repo.recurringPayments.first(),
                history = history,
                document = document?.let { it.name to it.text }
            )
            val turn = when (result) {
                is AiInsightResult.Success -> AiChatTurn(question, result.answer, false, result.modelUsed, System.currentTimeMillis(), document?.name.orEmpty())
                is AiInsightResult.Failure -> AiChatTurn(question, result.message, true, "", System.currentTimeMillis(), document?.name.orEmpty())
            }
            aiResultFlow.value = (aiResultFlow.value + turn).takeLast(20)
            persistChat(aiResultFlow.value)
            aiLoadingFlow.value = false
        }
    }

    suspend fun generateCsvReport(): String = repo.exportCsvString()
    suspend fun generateJsonReport(): String = repo.exportJsonBackupString()
}
