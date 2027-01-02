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
import com.example.domain.engine.CareerEngine
import com.example.domain.engine.CareerReport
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
import com.example.platform.drive.SalarySlip
import com.example.platform.files.DocumentText
import com.example.platform.files.EpfoPassbookData
import com.example.platform.files.EpfoPassbookParser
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
    /** April up to the selected month. */
    val financialYearTrend: List<MonthlyCashFlowSummary> = emptyList(),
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
    /** The PF page balance is in net worth, so EPF entries under Investments are not added again. */
    val pfPageCounts: Boolean = false,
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
    /** Up to thirteen months, oldest first, none before the first record. */
    val netWorthHistory: List<NetWorthPoint> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val splits: List<TransactionSplitEntity> = emptyList(),
    val cards: List<CreditCardEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<SavingsGoalEntity> = emptyList(),
    /** What net worth adds up, with PF from its own page. */
    val countedInvestments: List<InvestmentEntity> = emptyList(),
    val forecast: List<CashFlowForecastItem> = emptyList(),
    val latestSalary: SalaryRecordEntity? = null,
    val careerReport: CareerReport = CareerEngine.buildReport(
        DateUtils.currentMonthKey(), emptyList(), emptyList(), emptyList()
    ),
    val healthReport: FinancialHealthReport = FinancialHealthReport(0, "Insufficient data", emptyList(), hasSufficientData = false),
    val intelligence: com.example.domain.engine.FinancialIntelligenceSnapshot? = null,
    val opportunities: List<com.example.domain.engine.Opportunity> = emptyList(),
    val hasLoadedData: Boolean = false,
    val aiLoading: Boolean = false,
    val aiChat: List<AiChatTurn> = emptyList(),
    val aiThreads: List<AiChatThread> = emptyList(),
    val activeAiThreadId: String? = null,
    val pendingAiActions: Map<Long, List<com.example.data.ai.AiProposedAction>> = emptyMap()
)

/** One question and its answer (or error) in the AI chat. */
data class AiChatTurn(
    val question: String, val answer: String, val isError: Boolean, val modelUsed: String, val atMillis: Long,
    /** Name of a document attached to this question, if any (its text isn't kept). */
    val attachmentName: String = ""
)

/** One saved AI conversation thread, newest activity first. */
data class AiChatThread(
    val id: String,
    val title: String,
    val updatedAtMillis: Long,
    val turns: List<AiChatTurn>
)

internal data class AiChatStore(
    val activeThreadId: String? = null,
    val threads: List<AiChatThread> = emptyList()
) {
    val activeTurns: List<AiChatTurn>
        get() = threads.firstOrNull { it.id == activeThreadId }?.turns.orEmpty()
}

private const val MAX_AI_THREADS = 25
private const val MAX_TURNS_PER_THREAD = 40

private fun chatTitleFrom(question: String): String {
    val clean = question.trim().replace(Regex("""\s+"""), " ")
    if (clean.isBlank()) return "New chat"
    return if (clean.length <= 44) clean else clean.take(43).trimEnd() + "…"
}

internal fun decodeAiChatStore(raw: String): AiChatStore {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return AiChatStore()
    return runCatching {
        if (trimmed.startsWith("[")) {
            val arr = org.json.JSONArray(trimmed)
            val turns = (0 until arr.length()).map { i ->
                arr.getJSONObject(i).let { o ->
                    AiChatTurn(o.getString("q"), o.getString("a"), o.optBoolean("e"), o.optString("m"), o.optLong("t"), o.optString("f"))
                }
            }
            if (turns.isEmpty()) return@runCatching AiChatStore()
            val thread = AiChatThread(
                id = "legacy",
                title = chatTitleFrom(turns.first().question),
                updatedAtMillis = turns.last().atMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
                turns = turns.takeLast(MAX_TURNS_PER_THREAD)
            )
            AiChatStore(activeThreadId = thread.id, threads = listOf(thread))
        } else {
            val obj = org.json.JSONObject(trimmed)
            val arr = obj.optJSONArray("threads") ?: org.json.JSONArray()
            val threads = (0 until arr.length()).mapNotNull { i ->
                val to = arr.optJSONObject(i) ?: return@mapNotNull null
                val ta = to.optJSONArray("turns") ?: org.json.JSONArray()
                val turns = (0 until ta.length()).mapNotNull { j ->
                    val o = ta.optJSONObject(j) ?: return@mapNotNull null
                    AiChatTurn(o.getString("q"), o.getString("a"), o.optBoolean("e"), o.optString("m"), o.optLong("t"), o.optString("f"))
                }
                if (turns.isEmpty()) return@mapNotNull null
                AiChatThread(
                    id = to.optString("id").ifBlank { "t-$i" },
                    title = to.optString("title").ifBlank { chatTitleFrom(turns.first().question) },
                    updatedAtMillis = to.optLong("updatedAt", turns.last().atMillis),
                    turns = turns.takeLast(MAX_TURNS_PER_THREAD)
                )
            }.sortedByDescending { it.updatedAtMillis }.take(MAX_AI_THREADS)
            val activeId = obj.optString("activeId").takeIf { id -> id.isNotBlank() && threads.any { it.id == id } }
            AiChatStore(activeThreadId = activeId, threads = threads)
        }
    }.getOrDefault(AiChatStore())
}

internal fun encodeAiChatStore(store: AiChatStore): String {
    val kept = store.threads.filter { it.turns.isNotEmpty() }
        .sortedByDescending { it.updatedAtMillis }
        .take(MAX_AI_THREADS)
    if (kept.isEmpty()) return ""
    val threadsArr = org.json.JSONArray()
    kept.forEach { thread ->
        val turnsArr = org.json.JSONArray()
        thread.turns.takeLast(MAX_TURNS_PER_THREAD).forEach { t ->
            turnsArr.put(
                org.json.JSONObject()
                    .put("q", t.question).put("a", t.answer).put("e", t.isError)
                    .put("m", t.modelUsed).put("t", t.atMillis).put("f", t.attachmentName)
            )
        }
        threadsArr.put(
            org.json.JSONObject()
                .put("id", thread.id)
                .put("title", thread.title)
                .put("updatedAt", thread.updatedAtMillis)
                .put("turns", turnsArr)
        )
    }
    val active = store.activeThreadId?.takeIf { id -> kept.any { it.id == id } }.orEmpty()
    return org.json.JSONObject()
        .put("activeId", active)
        .put("threads", threadsArr)
        .toString()
}

class InsightsViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val aiService: ByokAiService,
    private val readEpfo: suspend () -> PfSnapshot? = { null }
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateUtils.currentMonthKey())
    private val aiLoadingFlow = MutableStateFlow(false)
    private val aiStoreFlow = MutableStateFlow(AiChatStore())
    private val pendingAiActionsFlow = MutableStateFlow<Map<Long, List<com.example.data.ai.AiProposedAction>>>(emptyMap())
    private val navRefreshingFlow = MutableStateFlow<String?>(null)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val pfSnapshotFlow = MutableStateFlow<PfSnapshot?>(null)
    private val salarySlipsFlow = MutableStateFlow<List<SalarySlip>>(emptyList())
    private val epfoPassbookFlow = MutableStateFlow<EpfoPassbookData?>(null)

    init {
        // Restore saved conversation threads (auto-migrating legacy single-thread JSON).
        viewModelScope.launch {
            aiStoreFlow.value = decodeAiChatStore(runCatching { prefsRepo.loadAiChat() }.getOrDefault(""))
        }
        viewModelScope.launch {
            pfSnapshotFlow.value = runCatching { readEpfo() }.getOrNull()
        }
    }

    fun loadCachedSlips(context: android.content.Context) {
        if (prefsRepo.isDecoy) return // these files belong to the real session
        if (salarySlipsFlow.value.isEmpty()) {
            viewModelScope.launch {
                salarySlipsFlow.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        com.example.platform.drive.SalarySlips.cached(context.applicationContext)
                    }.getOrDefault(emptyList())
                }
            }
        }
        if (epfoPassbookFlow.value == null) {
            viewModelScope.launch {
                epfoPassbookFlow.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { EpfoPassbookParser.load(context.applicationContext) }.getOrNull()
                }
            }
        }
    }

    fun importEpfoPassbook(context: android.content.Context, uri: android.net.Uri) {
        if (prefsRepo.isDecoy) return // it would replace the real passbook
        viewModelScope.launch {
            val appCtx = context.applicationContext
            val parsed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val doc = DocumentText.read(appCtx, uri)
                    EpfoPassbookParser.parse(doc.text)
                }.getOrNull()
            }
            if (parsed == null) {
                statusMessageFlow.value = "Couldn't read EPFO passbook fields from that PDF."
                return@launch
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { EpfoPassbookParser.save(appCtx, parsed) }
            }
            epfoPassbookFlow.value = parsed
            val existingEpf = repo.investments.first().firstOrNull { !it.isDeleted && it.kind == InvestmentKind.EPF.name }
            val updated = if (existingEpf != null) {
                existingEpf.copy(
                    name = parsed.employerName.takeIf { it.isNotBlank() }?.let { "$it EPF" } ?: existingEpf.name,
                    principalPaise = parsed.epfCorpusPaise,
                    currentValuePaise = parsed.epfCorpusPaise,
                    monthlyContributionPaise = parsed.latestMonthlyEmployeePaise.takeIf { it > 0L } ?: existingEpf.monthlyContributionPaise,
                    employerContributionPaise = parsed.latestMonthlyEmployerPaise.takeIf { it > 0L } ?: existingEpf.employerContributionPaise,
                    startMillis = System.currentTimeMillis(),
                    isTaxSaving = true
                )
            } else {
                InvestmentEntity(
                    kind = InvestmentKind.EPF.name,
                    name = parsed.employerName.takeIf { it.isNotBlank() }?.let { "$it EPF" } ?: "EPF Passbook",
                    institution = "EPFO",
                    principalPaise = parsed.epfCorpusPaise,
                    currentValuePaise = parsed.epfCorpusPaise,
                    interestRateBps = InvestmentEngine.DEFAULT_EPF_RATE_BPS,
                    compounding = com.example.data.local.entity.CompoundingFrequency.YEARLY.name,
                    startMillis = System.currentTimeMillis(),
                    monthlyContributionPaise = parsed.latestMonthlyEmployeePaise,
                    employerContributionPaise = parsed.latestMonthlyEmployerPaise,
                    isTaxSaving = true
                )
            }
            repo.saveInvestment(updated)
            statusMessageFlow.value = "Imported EPFO passbook (${parsed.entries.size} entries)."
        }
    }

    private suspend fun persistStore(store: AiChatStore) {
        val encoded = encodeAiChatStore(store)
        runCatching { prefsRepo.saveAiChat(encoded) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    fun startNewAiChat() {
        viewModelScope.launch {
            val updated = aiStoreFlow.value.copy(activeThreadId = null)
            aiStoreFlow.value = updated
            persistStore(updated)
        }
    }

    fun selectAiThread(threadId: String) {
        viewModelScope.launch {
            val cur = aiStoreFlow.value
            if (cur.threads.none { it.id == threadId }) return@launch
            val updated = cur.copy(activeThreadId = threadId)
            aiStoreFlow.value = updated
            persistStore(updated)
        }
    }

    fun deleteAiThread(threadId: String) {
        viewModelScope.launch {
            val cur = aiStoreFlow.value
            val remaining = cur.threads.filterNot { it.id == threadId }
            val nextActive = if (cur.activeThreadId == threadId) remaining.firstOrNull()?.id else cur.activeThreadId
            val updated = AiChatStore(activeThreadId = nextActive, threads = remaining)
            aiStoreFlow.value = updated
            persistStore(updated)
        }
    }

    fun clearAiChat() {
        val activeId = aiStoreFlow.value.activeThreadId ?: return
        deleteAiThread(activeId)
    }

    fun deleteAiTurn(atMillis: Long) {
        viewModelScope.launch {
            val cur = aiStoreFlow.value
            val activeId = cur.activeThreadId ?: return@launch
            val nextThreads = cur.threads.mapNotNull { thread ->
                if (thread.id != activeId) thread
                else {
                    val turns = thread.turns.filterNot { it.atMillis == atMillis }
                    if (turns.isEmpty()) null else thread.copy(turns = turns)
                }
            }
            val nextActive = activeId.takeIf { id -> nextThreads.any { it.id == id } }
            val updated = AiChatStore(activeThreadId = nextActive, threads = nextThreads)
            aiStoreFlow.value = updated
            persistStore(updated)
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
        aiStoreFlow,
        navRefreshingFlow,
        statusMessageFlow,
        pfSnapshotFlow,
        salarySlipsFlow,
        epfoPassbookFlow,
        repo.netWorthInvestments,
        repo.payslipRecords
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val payslips = values[22] as List<com.example.data.local.entity.PayslipRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val netWorthInvestments = values[21] as List<InvestmentEntity>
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
        val aiStore = values[15] as AiChatStore
        val navRefreshingId = values[16] as String?
        val statusMsg = values[17] as String?
        val pfSnapshot = values[18] as PfSnapshot?
        @Suppress("UNCHECKED_CAST")
        val salarySlips = values[19] as List<SalarySlip>
        val epfoPassbook = values[20] as EpfoPassbookData?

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
            investments = netWorthInvestments,
            personDebts = personDebts,
            nowMillis = now,
            splitup = prefs.splitup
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
            investments = netWorthInvestments,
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
            investments = netWorthInvestments,
            personDebts = personDebts
        )

        val intelligence = com.example.domain.engine.FinancialIntelligenceEngine.buildSnapshot(
            monthKey = monthKey,
            accounts = accounts,
            cards = cards,
            loans = loans,
            transactions = txs,
            categories = categories,
            splits = splits,
            goals = goals,
            recurringPayments = recurring,
            salaryRecords = salaryRecords,
            investments = netWorthInvestments,
            personDebts = personDebts,
            splitup = prefs.splitup
        )

        InsightsUiState(
            selectedMonthKey = monthKey,
            prefs = prefs,
            monthlyTrend = AnalyticsEngine.multiMonthTrend(monthKey, 6, txs),
            financialYearTrend = AnalyticsEngine.multiMonthTrend(monthKey, monthsIntoFinancialYear(monthKey), txs),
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
            pfPageCounts = netWorthInvestments.any { it.id == InvestmentEngine.PF_PAGE_ID },
            savingsInterestEstimates = savingsEstimates,
            taxInputs = taxInputs,
            taxReport = taxReport,
            navRefreshingId = navRefreshingId,
            statusMessage = statusMsg,
            monthlyReport = monthlyReport,
            yearInReview = yearReview,
            netWorthHistory = AnalyticsEngine.netWorthHistory(monthKey, 13, accounts, cards, loans, txs, netWorthInvestments, personDebts, prefs.splitup, now).let { all ->
                val first = txs.filter { !it.isDeleted }.minOfOrNull { it.timestampMillis }?.let(DateUtils::monthKeyFromMillis) ?: monthKey
                all.filter { it.monthKey >= first }.ifEmpty { all.takeLast(1) }
            },
            transactions = txs, categories = categories, splits = splits, cards = cards.filter { !it.isDeleted }, loans = loans.filter { !it.isDeleted }, budgets = budgets, goals = goals,
            countedInvestments = netWorthInvestments.filter { !it.isDeleted },
            forecast = AnalyticsEngine.cashFlowForecast(monthKey, 3, txs, loans, recurring, salaryRecords),
            latestSalary = latestSalary,
            careerReport = CareerEngine.buildReport(
                selectedMonthKey = monthKey,
                salaryRecords = salaryRecords,
                transactions = txs,
                investments = investments,
                slips = salarySlips,
                pfSnapshot = pfSnapshot,
                epfoPassbook = epfoPassbook,
                nowMillis = now
            ),
            healthReport = AnalyticsEngine.evaluateFinancialHealth(
                monthKey = monthKey,
                accounts = accounts,
                transactions = txs,
                cards = cards,
                loans = loans,
                budgets = budgets,
                salaryRecords = salaryRecords,
                recurringPayments = recurring,
                splitup = prefs.splitup,
                personDebts = personDebts
            ),
            intelligence = intelligence,
            opportunities = com.example.domain.engine.OpportunityEngine.find(monthKey, accounts, cards, loans, txs, splits, budgets, salaryRecords, payslips, intelligence.unusualSpendingAlerts, now),
            hasLoadedData = true,
            aiLoading = aiLoading,
            aiChat = aiStore.activeTurns,
            aiThreads = aiStore.threads,
            activeAiThreadId = aiStore.activeThreadId,
            pendingAiActions = pendingAiActionsFlow.value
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
            pfSnapshotFlow.value = pfSnap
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

    /** Reads current Splitup balances to attach to a question. Throws with a message fit to show. */
    suspend fun splitupAttachment(): com.example.platform.files.AttachedDocument {
        val token = prefsRepo.getSplitupToken() ?: error("Splitup's saved token can't be read. Reconnect it in Settings.")
        return com.example.platform.files.AttachedDocument("Splitup balances", com.example.data.network.SplitupMcp.fetch(token).describe())
    }

    fun askAi(question: String, document: com.example.platform.files.AttachedDocument? = null) {
        viewModelScope.launch {
            aiLoadingFlow.value = true
            try {
                val curStore = aiStoreFlow.value
                val targetThreadId = curStore.activeThreadId
                val history = curStore.threads.firstOrNull { it.id == targetThreadId }
                    ?.turns.orEmpty()
                    .filter { !it.isError }
                    .map { it.question to it.answer }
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
                    investments = repo.netWorthInvestments.first(),
                    history = history,
                    document = document?.takeIf { it.imageJpeg == null }?.let { it.name to it.text },
                    imageJpeg = document?.imageJpeg
                )
                val now = System.currentTimeMillis()
                val cats = repo.categories.first().filter { !it.isDeleted }
                val catIds = cats.map { it.id }.toSet()
                val catNames = cats.associate { it.id to it.name }
                val turn = when (result) {
                    is AiInsightResult.Success -> {
                        val parsed = com.example.data.ai.parseAiReplyWithActions(result.answer, catIds, catNames)
                        if (parsed.actions.isNotEmpty()) {
                            pendingAiActionsFlow.value = pendingAiActionsFlow.value + (now to parsed.actions)
                        }
                        AiChatTurn(question, parsed.cleanMarkdown, false, result.modelUsed, now, document?.name.orEmpty())
                    }
                    is AiInsightResult.Failure -> AiChatTurn(question, result.message, true, "", now, document?.name.orEmpty())
                }
                val latest = aiStoreFlow.value
                val existing = targetThreadId?.let { id -> latest.threads.firstOrNull { it.id == id } }
                val nextThread = if (existing != null) {
                    existing.copy(
                        updatedAtMillis = now,
                        turns = (existing.turns + turn).takeLast(MAX_TURNS_PER_THREAD)
                    )
                } else {
                    AiChatThread(
                        id = java.util.UUID.randomUUID().toString(),
                        title = chatTitleFrom(question),
                        updatedAtMillis = now,
                        turns = listOf(turn)
                    )
                }
                val nextThreads = (listOf(nextThread) + latest.threads.filterNot { it.id == nextThread.id })
                    .sortedByDescending { it.updatedAtMillis }
                    .take(MAX_AI_THREADS)
                val updatedStore = AiChatStore(activeThreadId = nextThread.id, threads = nextThreads)
                aiStoreFlow.value = updatedStore
                persistStore(updatedStore)
            } finally {
                aiLoadingFlow.value = false
            }
        }
    }

    fun dismissAiAction(turnAtMillis: Long, action: com.example.data.ai.AiProposedAction) {
        val current = pendingAiActionsFlow.value[turnAtMillis].orEmpty()
        val remaining = current.filterNot { it == action }
        pendingAiActionsFlow.value = if (remaining.isEmpty()) pendingAiActionsFlow.value - turnAtMillis
        else pendingAiActionsFlow.value + (turnAtMillis to remaining)
    }

    fun applyAiAction(turnAtMillis: Long, action: com.example.data.ai.AiProposedAction) {
        viewModelScope.launch {
            when (action) {
                is com.example.data.ai.AiProposedAction.CategorizeMerchant -> {
                    val q = action.merchantQuery.lowercase()
                    val matches = repo.transactions.first().filter {
                        !it.isDeleted && it.merchant.lowercase().contains(q)
                    }
                    matches.forEach { repo.saveTransaction(it.copy(categoryId = action.categoryId)) }
                    statusMessageFlow.value = "Updated ${matches.size} transaction(s) to ${action.categoryName}."
                }
                is com.example.data.ai.AiProposedAction.CreateOrUpdateBudget -> {
                    val monthKey = selectedMonth.value
                    val existing = repo.budgets.first().firstOrNull {
                        !it.isDeleted && it.monthKey == monthKey &&
                            (it.categoryId == action.categoryId || it.name.equals(action.name, ignoreCase = true))
                    }
                    val budget = existing?.copy(limitPaise = action.limitPaise) ?: BudgetEntity(
                        name = action.name,
                        monthKey = monthKey,
                        limitPaise = action.limitPaise,
                        categoryId = action.categoryId
                    )
                    repo.saveBudget(budget)
                    statusMessageFlow.value = "Budget \"${budget.name}\" set."
                }
                is com.example.data.ai.AiProposedAction.AddExpense -> {
                    repo.saveTransaction(
                        TransactionEntity(
                            type = com.example.data.local.entity.TransactionType.EXPENSE.name,
                            amountPaise = action.amountPaise,
                            merchant = action.merchant,
                            categoryId = action.categoryId,
                            notes = action.note,
                            source = com.example.data.local.entity.TransactionSource.MANUAL.name
                        )
                    )
                    statusMessageFlow.value = "Added expense at ${action.merchant}."
                }
                is com.example.data.ai.AiProposedAction.PauseBill -> {
                    val target = repo.recurringPayments.first().firstOrNull {
                        !it.isDeleted && it.isActive && it.title.contains(action.billTitle, ignoreCase = true)
                    }
                    if (target != null) {
                        repo.saveRecurringPayment(target.copy(isActive = false))
                        statusMessageFlow.value = "Paused bill \"${target.title}\"."
                    } else {
                        statusMessageFlow.value = "Couldn't find an active bill matching \"${action.billTitle}\"."
                    }
                }
                is com.example.data.ai.AiProposedAction.TagTransactions -> {
                    val bounds = action.monthKey?.let { com.example.core.util.DateUtils.monthBounds(it) }
                    val matches = repo.transactions.first().filter { tx ->
                        !tx.isDeleted &&
                            com.example.domain.engine.PayeeRuleEngine.matchesPayee(tx.merchant, tx.notes, action.merchantQuery) &&
                            (bounds == null || tx.timestampMillis in bounds.first..bounds.second)
                    }
                    matches.forEach { tx ->
                        val merged = com.example.domain.engine.PayeeRuleEngine.mergeTagsCsv(tx.tagsCsv, action.tags)
                        if (merged != tx.tagsCsv) repo.saveTransaction(tx.copy(tagsCsv = merged))
                    }
                    statusMessageFlow.value = "Tagged ${matches.size} transaction(s) with ${action.tags.joinToString(" ") { "#$it" }}."
                }
                is com.example.data.ai.AiProposedAction.RenameMerchant -> {
                    val matches = repo.transactions.first().filter {
                        !it.isDeleted && com.example.domain.engine.PayeeRuleEngine.matchesPayee(it.merchant, it.notes, action.merchantQuery)
                    }
                    matches.forEach { tx ->
                        repo.saveTransaction(tx.copy(merchant = action.newName))
                    }
                    val sample = matches.firstOrNull()
                    if (sample != null) {
                        repo.learnPayeeRule(
                            merchant = action.merchantQuery,
                            notes = sample.notes,
                            displayName = action.newName
                        )
                    }
                    statusMessageFlow.value = "Renamed ${matches.size} transaction(s) to \"${action.newName}\"."
                }
                is com.example.data.ai.AiProposedAction.RememberUpiRule -> {
                    repo.savePayeeRule(
                        com.example.domain.engine.PayeeRule(
                            key = action.key,
                            categoryId = action.categoryId,
                            tags = action.tags,
                            displayName = action.displayName,
                            source = com.example.domain.engine.PayeeRule.SOURCE_USER
                        )
                    )
                    statusMessageFlow.value = "Saved rule for ${action.key.removePrefix("upi:").removePrefix("stem:")}."
                }
                is com.example.data.ai.AiProposedAction.SplitTransaction -> {
                    // Parts must add up to the payment, or category totals would no longer match it.
                    val total = action.splits.sumOf { it.amountPaise }
                    val target = repo.transactions.first()
                        .filter {
                            !it.isDeleted && it.type == com.example.data.local.entity.TransactionType.EXPENSE.name && it.amountPaise == total &&
                                com.example.domain.engine.PayeeRuleEngine.matchesPayee(it.merchant, it.notes, action.merchantQuery)
                        }
                        .maxByOrNull { it.timestampMillis }
                    if (target != null) {
                        val splitEntities = action.splits.map { line ->
                            com.example.data.local.entity.TransactionSplitEntity(
                                transactionId = target.id,
                                categoryId = line.categoryId,
                                amountPaise = line.amountPaise
                            )
                        }
                        repo.replaceTransactionSplits(target.id, splitEntities)
                        statusMessageFlow.value = "Split \"${target.merchant}\" into ${splitEntities.size} parts."
                    } else {
                        statusMessageFlow.value = "No \"${action.merchantQuery}\" payment of ${com.example.core.util.MoneyFormatter.formatPaise(total)} found, so nothing was split."
                    }
                }
                is com.example.data.ai.AiProposedAction.GroupTransactions -> {
                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
                    val startMs = action.startDate?.let { runCatching { fmt.parse(it)?.time }.getOrNull() }
                    val endMs = action.endDate?.let { runCatching { fmt.parse(it)?.time?.plus(86_399_999L) }.getOrNull() }
                    val matches = repo.transactions.first().filter { tx ->
                        !tx.isDeleted &&
                            (startMs == null || tx.timestampMillis >= startMs) &&
                            (endMs == null || tx.timestampMillis <= endMs) &&
                            (action.merchantQuery == null || com.example.domain.engine.PayeeRuleEngine.matchesPayee(tx.merchant, tx.notes, action.merchantQuery))
                    }
                    matches.forEach { tx ->
                        val merged = com.example.domain.engine.PayeeRuleEngine.mergeTagsCsv(tx.tagsCsv, listOf(action.tag))
                        if (merged != tx.tagsCsv) repo.saveTransaction(tx.copy(tagsCsv = merged))
                    }
                    statusMessageFlow.value = "Grouped ${matches.size} transaction(s) under #${action.tag}."
                }
            }
            dismissAiAction(turnAtMillis, action)
        }
    }

    suspend fun generateCsvReport(): String = repo.exportCsvString()
    suspend fun generateJsonReport(): String = repo.exportJsonBackupString(plainText = true)

    suspend fun generateMonthlyPdfBytes(context: android.content.Context): ByteArray =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val data = uiState.value.monthlyReport ?: ReportEngine.buildMonthlyReport(
                selectedMonth.value, repo.accounts.first(), repo.creditCards.first(),
                repo.loans.first(), repo.transactions.first(), repo.categories.first(),
                repo.transactionSplits.first(), repo.netWorthInvestments.first(), repo.personDebts.first(),
                splitup = prefsRepo.preferences.first().splitup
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
                repo.netWorthInvestments.first(), repo.personDebts.first(),
                splitup = prefsRepo.preferences.first().splitup
            )
            PdfReportGenerator.generateAnnualPdfBytes(context, review)
        }
}
