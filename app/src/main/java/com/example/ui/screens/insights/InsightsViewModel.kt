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
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.network.NavLookupService
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.AccountInterestEstimate
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.AnalyticsEngine
import com.example.domain.engine.CashFlowForecastItem
import com.example.domain.engine.CategoryBreakdownItem
import com.example.domain.engine.FinancialHealthReport
import com.example.domain.engine.InvestmentEngine
import com.example.domain.engine.InvestmentValuation
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.domain.engine.MonthlyReportData
import com.example.domain.engine.NetWorthBreakdown
import com.example.domain.engine.NetWorthPoint
import com.example.domain.engine.PaymentMethodBreakdownItem
import com.example.domain.engine.ReportEngine
import com.example.domain.engine.TaxComparisonReport
import com.example.domain.engine.TaxEngine
import com.example.domain.engine.TaxProfileInputs
import com.example.domain.engine.YearInReviewReport
import com.example.platform.detection.PfSnapshot
import com.example.platform.files.PdfReportGenerator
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
    val netWorthBreakdown: NetWorthBreakdown = InvestmentEngine.computeNetWorthBreakdown(
        emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()
    ),
    val investmentValuations: List<InvestmentValuation> = emptyList(),
    val savingsInterestEstimates: List<AccountInterestEstimate> = emptyList(),
    val taxInputs: TaxProfileInputs = TaxProfileInputs(),
    val taxReport: TaxComparisonReport = TaxEngine.compareRegimes(
        TaxProfileInputs(), null, emptyList(), emptyList(), 0L
    ),
    val navRefreshingId: String? = null,
    val statusMessage: String? = null,
    val monthlyReport: MonthlyReportData? = null,
    val yearInReview: YearInReviewReport? = null,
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
    private val aiService: ByokAiService,
    private val readEpfo: suspend () -> PfSnapshot? = { null }
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateUtils.currentMonthKey())
    private val aiLoadingFlow = MutableStateFlow(false)
    private val aiResultFlow = MutableStateFlow<List<AiChatTurn>>(emptyList())
    private val navRefreshingFlow = MutableStateFlow<String?>(null)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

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
        runCatching { prefsRepo.saveAiChat(arr.toString()) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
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
        repo.transactionSplits,
        repo.investments,
        repo.personDebts,
        repo.savingsGoals,
        aiLoadingFlow,
        aiResultFlow,
        navRefreshingFlow,
        statusMessageFlow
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
        @Suppress("UNCHECKED_CAST")
        val splits = values[10] as List<TransactionSplitEntity>
        @Suppress("UNCHECKED_CAST")
        val investments = values[11] as List<InvestmentEntity>
        @Suppress("UNCHECKED_CAST")
        val personDebts = values[12] as List<PersonDebtEntity>
        @Suppress("UNCHECKED_CAST")
        val goals = values[13] as List<SavingsGoalEntity>
        val aiLoading = values[14] as Boolean
        @Suppress("UNCHECKED_CAST")
        val aiChat = values[15] as List<AiChatTurn>
        val navRefreshingId = values[16] as String?
        val statusMsg = values[17] as String?

        val acctSummaries = accounts.filter { !it.isArchived }.map {
            AccountBalanceSummary(it, AccountingEngine.computeAccountBalancePaise(it, txs))
        }
        val latestSalary = salaryRecords.filter { !it.isDeleted }.maxByOrNull { it.effectiveDateMillis }
        val now = System.currentTimeMillis()
        val breakdown = InvestmentEngine.computeNetWorthBreakdown(
            accounts = accounts,
            cards = cards,
            loans = loans,
            transactions = txs,
            investments = investments,
            personDebts = personDebts,
            nowMillis = now
        )
        val valuations = investments.filter { !it.isDeleted }
            .map { InvestmentEngine.evaluateInvestment(it, now) }
        val savingsEstimates = InvestmentEngine.estimateSavingsInterest(accounts, txs)
        val taxInputs = TaxEngine.decodeInputs(prefs.taxProfileJson)
        val taxReport = TaxEngine.compareRegimes(
            inputs = taxInputs,
            latestSalary = latestSalary,
            investments = investments,
            loans = loans,
            savingsInterestPaise = breakdown.annualSavingsInterestPaise
        )
        val monthlyReport = ReportEngine.buildMonthlyReport(
            monthKey = monthKey,
            accounts = accounts,
            cards = cards,
            loans = loans,
            transactions = txs,
            categories = categories,
            splits = splits,
            investments = investments,
            personDebts = personDebts
        )
        val yearInt = monthKey.take(4).toIntOrNull() ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val yearReview = ReportEngine.buildYearInReview(
            year = yearInt,
            accounts = accounts,
            cards = cards,
            loans = loans,
            transactions = txs,
            categories = categories,
            splits = splits,
            goals = goals,
            investments = investments,
            personDebts = personDebts
        )

        InsightsUiState(
            selectedMonthKey = monthKey,
            prefs = prefs,
            monthlyTrend = AnalyticsEngine.multiMonthTrend(monthKey, 6, txs),
            dailySeries = AnalyticsEngine.dailySpendingSeries(monthKey, txs),
            categoryBreakdown = AnalyticsEngine.categoryBreakdown(monthKey, txs, categories, splits),
            paymentBreakdown = AnalyticsEngine.paymentMethodBreakdown(monthKey, txs),
            accountSummaries = acctSummaries,
            totalAssetsPaise = breakdown.totalAssetsPaise,
            totalCardDebtPaise = breakdown.cardDebtPaise,
            totalLoanDebtPaise = breakdown.loanDebtPaise,
            netWorthPaise = breakdown.netWorthPaise,
            netWorthBreakdown = breakdown,
            investmentValuations = valuations,
            savingsInterestEstimates = savingsEstimates,
            taxInputs = taxInputs,
            taxReport = taxReport,
            navRefreshingId = navRefreshingId,
            statusMessage = statusMsg,
            monthlyReport = monthlyReport,
            yearInReview = yearReview,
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

    fun saveInvestment(investment: InvestmentEntity) {
        viewModelScope.launch {
            repo.saveInvestment(investment)
            statusMessageFlow.value = "Saved ${investment.name}."
        }
    }

    fun deleteInvestment(investment: InvestmentEntity) {
        viewModelScope.launch {
            repo.deleteInvestmentSoft(investment)
            statusMessageFlow.value = "Removed ${investment.name}."
        }
    }

    fun refreshInvestmentNav(investment: InvestmentEntity) {
        if (investment.schemeCode.isBlank()) {
            statusMessageFlow.value = "Add a scheme code to fetch NAV."
            return
        }
        viewModelScope.launch {
            navRefreshingFlow.value = investment.id
            val navPaise = NavLookupService.fetchLatestNavPaise(investment.schemeCode)
            navRefreshingFlow.value = null
            if (navPaise == null) {
                statusMessageFlow.value = "Could not fetch NAV for scheme ${investment.schemeCode}."
            } else {
                val updatedVal = if (investment.units > 0.0) {
                    (investment.units * navPaise).toLong()
                } else {
                    investment.currentValuePaise
                }
                repo.saveInvestment(
                    investment.copy(
                        navPaise = navPaise,
                        currentValuePaise = updatedVal,
                        lastNavUpdatedMillis = System.currentTimeMillis()
                    )
                )
                statusMessageFlow.value = "Updated NAV to ₹${"%.2f".format(navPaise / 100.0)}."
            }
        }
    }

    fun importEpfFromSalaryOrSms() {
        viewModelScope.launch {
            val pfSnap = runCatching { readEpfo() }.getOrNull()
            val seed = InvestmentEngine.buildEpfSeedFromSmsAndSalary(
                existing = repo.investments.first(),
                pfSnapshot = pfSnap,
                latestSalary = uiState.value.latestSalary
            )
            if (seed == null) {
                statusMessageFlow.value = "EPF tracker already exists or no PF record found."
            } else {
                repo.saveInvestment(seed)
                statusMessageFlow.value = "Added ${seed.name} (${InvestmentKind.EPF.label})."
            }
        }
    }

    fun updateAccountInterestRate(account: AccountEntity, rateBps: Int) {
        viewModelScope.launch {
            repo.saveAccount(account.copy(interestRateBps = rateBps.coerceIn(0, 2500)))
            statusMessageFlow.value = "Updated ${account.name} interest rate."
        }
    }

    fun updateTaxInputs(inputs: TaxProfileInputs) {
        viewModelScope.launch {
            prefsRepo.setTaxProfileJson(TaxEngine.encodeInputs(inputs))
            statusMessageFlow.value = "Tax calculation updated."
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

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
            try {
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
            } finally {
                aiLoadingFlow.value = false
            }
        }
    }

    suspend fun generateCsvReport(): String = repo.exportCsvString()
    suspend fun generateJsonReport(): String = repo.exportJsonBackupString()

    suspend fun generateMonthlyPdfBytes(context: android.content.Context): ByteArray =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val data = uiState.value.monthlyReport ?: ReportEngine.buildMonthlyReport(
                selectedMonth.value, repo.accounts.first(), repo.creditCards.first(),
                repo.loans.first(), repo.transactions.first(), repo.categories.first(),
                repo.transactionSplits.first(), repo.investments.first(), repo.personDebts.first()
            )
            PdfReportGenerator.generateMonthlyPdfBytes(context, data)
        }

    suspend fun generateAnnualPdfBytes(context: android.content.Context): ByteArray =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val yearInt = selectedMonth.value.take(4).toIntOrNull()
                ?: java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            val review = uiState.value.yearInReview ?: ReportEngine.buildYearInReview(
                yearInt, repo.accounts.first(), repo.creditCards.first(),
                repo.loans.first(), repo.transactions.first(), repo.categories.first(),
                repo.transactionSplits.first(), repo.savingsGoals.first(),
                repo.investments.first(), repo.personDebts.first()
            )
            PdfReportGenerator.generateAnnualPdfBytes(context, review)
        }
}
