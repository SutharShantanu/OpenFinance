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
    val aiAnswer: String? = null,
    val aiDisclaimer: String? = null,
    val aiError: String? = null
)

class InsightsViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val aiService: ByokAiService
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateUtils.currentMonthKey())
    private val aiLoadingFlow = MutableStateFlow(false)
    private val aiResultFlow = MutableStateFlow<AiInsightResult?>(null)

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
        val aiRes = values[11] as AiInsightResult?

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
            aiAnswer = (aiRes as? AiInsightResult.Success)?.answer,
            aiDisclaimer = (aiRes as? AiInsightResult.Success)?.disclaimer,
            aiError = (aiRes as? AiInsightResult.Failure)?.message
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

    fun askAi(question: String) {
        viewModelScope.launch {
            aiLoadingFlow.value = true
            aiResultFlow.value = null
            val prefs = prefsRepo.preferences.first()
            val key = prefsRepo.getDecryptedAiKey()
            val result = aiService.askFinancialQuestion(
                question = question,
                monthKey = selectedMonth.value,
                prefs = prefs,
                apiKey = key,
                transactions = repo.transactions.first(),
                categories = repo.categories.first(),
                budgets = repo.budgets.first(),
                cards = repo.creditCards.first(),
                loans = repo.loans.first(),
                goals = repo.savingsGoals.first(),
                salaryRecords = repo.salaryRecords.first(),
                recurringPayments = repo.recurringPayments.first()
            )
            aiResultFlow.value = result
            aiLoadingFlow.value = false
        }
    }

    suspend fun generateCsvReport(): String = repo.exportCsvString()
    suspend fun generateJsonReport(): String = repo.exportJsonBackupString()
}
