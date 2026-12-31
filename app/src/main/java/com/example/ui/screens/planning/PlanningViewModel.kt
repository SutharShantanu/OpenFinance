package com.example.ui.screens.planning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.GoalContributionEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.domain.engine.installmentDate
import com.example.domain.engine.canLinkPayment
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.CreditCardSummary
import com.example.domain.engine.DetectedRecurringCandidate
import com.example.domain.engine.EnvelopeBudgetSummary
import com.example.domain.engine.PlanningEngine
import com.example.domain.engine.RecurringDetectionEngine
import com.example.domain.engine.SafeToSpendSummary
import com.example.domain.engine.SalaryCalculator
import com.example.domain.engine.SalaryProjectionItem
import com.example.domain.engine.SubscriptionPriceAlert
import com.example.ui.screens.home.BudgetProgressUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CalendarEventUi(
    val id: String,
    val dayOfMonth: Int,
    val title: String,
    val kind: String,
    val amountPaise: Long,
    /** The card, loan or bill behind this event. */
    val sourceId: String? = null
)

/** What all budgets of a month allowed and what was spent against them. */
data class BudgetMonthUi(val monthKey: String, val spentPaise: Long, val limitPaise: Long)

data class PlanningUiState(
    val selectedMonthKey: String = DateUtils.currentMonthKey(),
    val prefs: UserPreferences = UserPreferences(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val budgets: List<BudgetProgressUi> = emptyList(),
    val cardSummaries: List<CreditCardSummary> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val salaryRecords: List<SalaryRecordEntity> = emptyList(),
    val salaryGrowthPercent: Double = 0.0,
    val salaryProjections: List<SalaryProjectionItem> = emptyList(),
    val goals: List<SavingsGoalEntity> = emptyList(),
    val contributions: List<GoalContributionEntity> = emptyList(),
    val recurringPayments: List<RecurringPaymentEntity> = emptyList(),
    val calendarEvents: List<CalendarEventUi> = emptyList(),
    val safeToSpend: SafeToSpendSummary = SafeToSpendSummary(0L, 0L, 0L, 30, 0L, 0),
    val envelopeSummary: EnvelopeBudgetSummary = EnvelopeBudgetSummary(0L, 0L, 0L, 0L, 0),
    val detectedRecurring: List<DetectedRecurringCandidate> = emptyList(),
    val subscriptionPriceAlerts: List<SubscriptionPriceAlert> = emptyList(),
    val monthTransactions: List<TransactionEntity> = emptyList(),
    val splits: List<TransactionSplitEntity> = emptyList(),
    /** Months with a budget up to this one, newest first. */
    val budgetHistory: List<BudgetMonthUi> = emptyList()
)

class PlanningViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateUtils.currentMonthKey())

    val uiState: StateFlow<PlanningUiState> = combine(
        selectedMonth,
        prefsRepo.preferences,
        repo.accounts,
        repo.categories,
        repo.transactions,
        repo.budgets,
        repo.creditCards,
        repo.loans,
        repo.salaryRecords,
        repo.savingsGoals,
        repo.goalContributions,
        repo.recurringPayments,
        repo.transactionSplits
    ) { values ->
        val monthKey = values[0] as String
        val prefs = values[1] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val accounts = values[2] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val categories = values[3] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val txs = values[4] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[5] as List<BudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val cards = values[6] as List<CreditCardEntity>
        @Suppress("UNCHECKED_CAST")
        val loans = values[7] as List<LoanEntity>
        @Suppress("UNCHECKED_CAST")
        val salaries = values[8] as List<SalaryRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val goals = values[9] as List<SavingsGoalEntity>
        @Suppress("UNCHECKED_CAST")
        val contribs = values[10] as List<GoalContributionEntity>
        @Suppress("UNCHECKED_CAST")
        val recurring = values[11] as List<RecurringPaymentEntity>
        @Suppress("UNCHECKED_CAST")
        val splits = values[12] as List<TransactionSplitEntity>

        val (start, end) = DateUtils.monthBounds(monthKey)
        val monthTx = txs.filter { it.timestampMillis in start..end }
        val txById = txs.filter { !it.isDeleted }.associateBy { it.id }
        fun progress(b: BudgetEntity, inMonth: List<TransactionEntity>): BudgetProgressUi {
            val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(b, inMonth, txById, splits)
            val limit = (b.limitPaise + b.rolloverCarriedPaise).coerceAtLeast(1L)
            return BudgetProgressUi(b, spent, limit, ((spent * 100L) / limit).toInt())
        }
        val budgetUi = budgets.filter { it.monthKey == monthKey }.map { progress(it, monthTx) }
        val thisMonth = DateUtils.currentMonthKey()
        val budgetHistory = budgets.filter { it.monthKey <= thisMonth }.groupBy { it.monthKey }.toSortedMap(reverseOrder()).entries.take(12).map { (month, own) ->
            val (from, to) = DateUtils.monthBounds(month)
            val inMonth = txs.filter { it.timestampMillis in from..to }
            val (spent, limit) = budgetTotals(own.map { progress(it, inMonth) })
            BudgetMonthUi(month, spent, limit)
        }

        val cardSummaries = cards.map { AccountingEngine.computeCreditCardSummary(it, txs) }
        val latestSalary = salaries.firstOrNull()
        val projections = latestSalary?.let {
            SalaryCalculator.projectFutureCompensation(it, assumedAnnualGrowthPercent = 10, years = 5)
        } ?: emptyList()
        val now = System.currentTimeMillis()
        val safeToSpend = PlanningEngine.computeSafeToSpend(
            accounts = accounts,
            transactions = txs,
            recurring = recurring,
            cards = cardSummaries,
            loans = loans,
            nowMillis = now
        )
        val envelopeSummary = PlanningEngine.computeEnvelopeSummary(
            monthKey = monthKey,
            budgets = budgets,
            monthTransactions = monthTx,
            txById = txById,
            splits = splits,
            latestSalary = latestSalary
        )
        val detectedRecurring = RecurringDetectionEngine.detectRecurringCandidates(
            transactions = txs,
            existingRecurring = recurring,
            dismissedKeys = prefs.dismissedRecurringKeys,
            nowMillis = now
        )
        val priceAlerts = RecurringDetectionEngine.detectPriceChanges(
            transactions = txs,
            existingRecurring = recurring,
            dismissedAlertKeys = prefs.dismissedPriceAlertKeys,
            nowMillis = now
        )

        val daysInMonth = DateUtils.daysInMonth(monthKey)
        val calendarEvents = buildList {
            // What a card will owe is only known for its next due date, so other months don't guess.
            cardSummaries.filter {
                !it.card.isArchived && it.statementDuePaise > 0L && DateUtils.monthKeyFromMillis(it.nextDueDateMillis) == monthKey
            }.forEach { cs ->
                add(
                    CalendarEventUi(
                        id = "cal_cc_${cs.card.id}",
                        dayOfMonth = DateUtils.dayOfMonth(cs.nextDueDateMillis),
                        title = "${cs.displayName} bill",
                        kind = "Card",
                        amountPaise = cs.statementDuePaise,
                        sourceId = cs.card.id
                    )
                )
            }
            loans.filter { it.isRunning() }.forEach { loan ->
                val due = (1..loan.tenureMonths).firstOrNull {
                    !loan.isInstallmentPaid(it) && DateUtils.monthKeyFromMillis(loan.installmentDate(it)) == monthKey
                } ?: return@forEach
                add(
                    CalendarEventUi(
                        id = "cal_loan_${loan.id}",
                        dayOfMonth = DateUtils.dayOfMonth(loan.installmentDate(due)),
                        title = if (loan.name.contains("EMI", ignoreCase = true)) loan.name else "${loan.name} EMI",
                        kind = "EMI",
                        amountPaise = loan.emiAmountPaise,
                        sourceId = loan.id
                    )
                )
            }
            recurring.filter { it.isActive }.forEach { rec ->
                billDaysInMonth(rec, monthKey).forEach { day ->
                    add(
                        CalendarEventUi(
                            id = "cal_rec_${rec.id}_$day",
                            dayOfMonth = day,
                            title = rec.title,
                            kind = "Bill",
                            amountPaise = rec.amountPaise,
                            sourceId = rec.id
                        )
                    )
                }
            }
            latestSalary?.let { sal ->
                val salDay = DateUtils.dayOfMonth(sal.effectiveDateMillis).coerceIn(1, daysInMonth)
                add(
                    CalendarEventUi(
                        id = "cal_sal",
                        dayOfMonth = salDay,
                        title = "Salary credit (${sal.employerName})",
                        kind = "Salary",
                        amountPaise = sal.actualInHandPaise
                    )
                )
            }
        }.sortedBy { it.dayOfMonth }

        PlanningUiState(
            selectedMonthKey = monthKey,
            prefs = prefs,
            accounts = accounts.filter { !it.isArchived },
            categories = categories,
            budgets = budgetUi,
            cardSummaries = cardSummaries,
            loans = loans,
            salaryRecords = salaries,
            salaryGrowthPercent = SalaryCalculator.annualGrowthRatePercent(salaries),
            salaryProjections = projections,
            goals = goals,
            contributions = contribs,
            recurringPayments = recurring,
            calendarEvents = calendarEvents,
            safeToSpend = safeToSpend,
            envelopeSummary = envelopeSummary,
            detectedRecurring = detectedRecurring,
            subscriptionPriceAlerts = priceAlerts,
            monthTransactions = monthTx,
            splits = splits,
            budgetHistory = budgetHistory
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlanningUiState()
    )

    fun shiftMonth(offset: Int) {
        val target = DateUtils.shiftMonthKey(selectedMonth.value, offset)
        // A year ahead is enough to see copied budgets and upcoming due dates.
        if (offset > 0 && target > DateUtils.shiftMonthKey(DateUtils.currentMonthKey(), 12)) return
        selectedMonth.value = target
    }

    fun toggleHideBalances() {
        viewModelScope.launch { prefsRepo.setHideBalances(!uiState.value.prefs.hideBalances) }
    }

    fun saveBudget(budget: BudgetEntity) {
        viewModelScope.launch { repo.saveBudget(budget) }
    }

    fun deleteBudget(budget: BudgetEntity) {
        viewModelScope.launch { repo.deleteBudgetSoft(budget) }
    }

    fun duplicateBudget(
        budget: BudgetEntity,
        rolloverMode: com.example.domain.engine.BudgetRolloverMode =
            if (budget.rolloverEnabled) com.example.domain.engine.BudgetRolloverMode.POSITIVE_ONLY
            else com.example.domain.engine.BudgetRolloverMode.NONE
    ) {
        viewModelScope.launch { repo.duplicateBudget(budget, rolloverMode = rolloverMode) }
    }

    fun saveCreditCard(card: CreditCardEntity) {
        viewModelScope.launch { repo.saveCreditCard(card) }
    }

    fun setCardBillUpiId(cardId: String, upiId: String) {
        viewModelScope.launch { prefsRepo.setCardBillUpiId(cardId, upiId) }
    }

    fun addCreditScoreEntry(entry: com.example.domain.engine.CreditScoreEntry) {
        viewModelScope.launch {
            val current = com.example.domain.engine.CreditScoreEngine.decodeEntries(uiState.value.prefs.creditScoreJson)
            prefsRepo.setCreditScoreJson(
                com.example.domain.engine.CreditScoreEngine.encodeEntries(listOf(entry) + current)
            )
        }
    }

    fun deleteCreditScoreEntry(id: String) {
        viewModelScope.launch {
            val current = com.example.domain.engine.CreditScoreEngine.decodeEntries(uiState.value.prefs.creditScoreJson)
            prefsRepo.setCreditScoreJson(
                com.example.domain.engine.CreditScoreEngine.encodeEntries(current.filterNot { it.id == id })
            )
        }
    }

    val personDebts: StateFlow<List<com.example.data.local.entity.PersonDebtEntity>> = repo.personDebts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All transactions, for a loan's payment history. */
    val transactions: StateFlow<List<TransactionEntity>> = repo.transactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Candidates for manual bill/EMI linking: all non-deleted transactions up to now (no restriction
     * on amount, type, or prior flags), with likely unlinked debits sorted first.
     */
    val paymentCandidates: StateFlow<List<TransactionEntity>> = repo.transactions
        .map { list ->
            val now = System.currentTimeMillis()
            list.filter { !it.isDeleted && it.amountPaise > 0L && it.timestampMillis <= now }
                .sortedWith(
                    compareBy<TransactionEntity> { !it.canLinkPayment() }
                        .thenByDescending { it.timestampMillis }
                )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun linkCardBillPayment(card: CreditCardEntity, tx: TransactionEntity): Boolean =
        repo.linkCardBillPayment(card.id, "${card.bankName} ••${card.lastFourDigits}", tx)

    fun deleteCreditCard(card: CreditCardEntity) {
        viewModelScope.launch { repo.deleteCreditCardSoft(card) }
    }

    fun archiveCreditCard(card: CreditCardEntity) {
        viewModelScope.launch { repo.archiveCreditCard(card) }
    }

    fun reactivateCreditCard(card: CreditCardEntity) {
        viewModelScope.launch { repo.reactivateCreditCard(card) }
    }

    suspend fun recordCardPayment(
        cardId: String,
        fromAccountId: String,
        amountPaise: Long,
        notes: String = "Credit card bill payment"
    ): Result<Unit> = runCatching {
        repo.recordCreditCardPayment(cardId, fromAccountId, amountPaise, notes)
    }

    suspend fun recordLoanPrepayment(
        loanId: String,
        fromAccountId: String?,
        prepaymentPaise: Long,
        notes: String = "Loan principal prepayment"
    ): Result<com.example.domain.engine.LoanPrepaymentPlan> = runCatching {
        repo.recordLoanPrepayment(loanId, fromAccountId, prepaymentPaise, notes = notes)
    }

    suspend fun forecloseLoan(
        loanId: String,
        fromAccountId: String?,
        foreclosureChargePaise: Long = 0L,
        notes: String = "Loan foreclosure"
    ): Result<Unit> = runCatching {
        repo.forecloseLoan(loanId, fromAccountId, foreclosureChargePaise, notes = notes)
    }

    fun saveLoan(loan: LoanEntity) {
        viewModelScope.launch { repo.saveLoan(loan) }
    }

    suspend fun linkEmiPayment(loan: LoanEntity, tx: TransactionEntity, number: Int): Boolean =
        repo.markNextEmiPaid(loan, tx, number)

    fun unlinkLoanPayment(loanId: String, transactionId: String) {
        viewModelScope.launch { repo.unlinkLoanPayment(loanId, transactionId) }
    }

    fun deleteLoan(loan: LoanEntity) {
        viewModelScope.launch { repo.deleteLoanSoft(loan) }
    }

    fun saveSalary(record: SalaryRecordEntity) {
        viewModelScope.launch { repo.saveSalaryRecord(record) }
    }

    fun deleteSalary(record: SalaryRecordEntity) {
        viewModelScope.launch { repo.deleteSalaryRecordSoft(record) }
    }

    fun saveGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch { repo.saveSavingsGoal(goal) }
    }

    fun setBudgetAlerts(on: Boolean) {
        viewModelScope.launch { prefsRepo.updateNotificationSetting(budget = on) }
    }

    fun addGoalContribution(goal: SavingsGoalEntity, amountPaise: Long, accountId: String?, notes: String, dateMillis: Long = System.currentTimeMillis()) {
        viewModelScope.launch { repo.addGoalContribution(goal, amountPaise, accountId, notes, dateMillis) }
    }

    fun withdrawGoalContribution(goal: SavingsGoalEntity, amountPaise: Long, accountId: String?, notes: String) {
        viewModelScope.launch {
            runCatching { repo.withdrawGoalContribution(goal, amountPaise, accountId, notes) }
        }
    }

    suspend fun executeRecurringPayment(payment: RecurringPaymentEntity): TransactionEntity? =
        repo.executeRecurringPayment(payment)

    fun deleteGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch { repo.deleteGoalSoft(goal) }
    }

    fun saveRecurring(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.saveRecurringPayment(payment) }
    }

    fun confirmRecurring(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.saveRecurringPayment(payment.copy(isConfirmed = true)) }
    }

    fun toggleRecurringActive(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.saveRecurringPayment(payment.copy(isActive = !payment.isActive)) }
    }

    private fun nextOccurrence(payment: RecurringPaymentEntity): Long {
        val freq = runCatching { RecurrenceFrequency.valueOf(payment.frequency) }
            .getOrDefault(RecurrenceFrequency.MONTHLY)
        return if (freq == RecurrenceFrequency.WEEKLY) {
            payment.nextDueDateMillis + 7L * 24L * 60L * 60L * 1000L
        } else {
            DateUtils.addMonths(payment.nextDueDateMillis, freq.monthsInterval)
        }
    }

    fun skipRecurringCycle(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.saveRecurringPayment(payment.copy(nextDueDateMillis = nextOccurrence(payment))) }
    }

    suspend fun markRecurringPaid(payment: RecurringPaymentEntity, paidWith: TransactionEntity): Boolean =
        repo.linkRecurringPayment(payment, nextOccurrence(payment), paidWith)

    fun deleteRecurring(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.deleteRecurringSoft(payment) }
    }

    fun acceptDetectedRecurring(candidate: DetectedRecurringCandidate) {
        viewModelScope.launch {
            repo.saveRecurringPayment(
                RecurringPaymentEntity(
                    title = candidate.title,
                    type = TransactionType.EXPENSE.name,
                    amountPaise = candidate.estimatedAmountPaise,
                    frequency = candidate.frequency.name,
                    nextDueDateMillis = candidate.nextDueMillis,
                    accountId = candidate.accountId,
                    categoryId = candidate.categoryId,
                    isConfirmed = true,
                    isActive = true
                )
            )
        }
    }

    fun dismissDetectedRecurring(key: String) {
        viewModelScope.launch { prefsRepo.dismissRecurringSuggestion(key) }
    }

    fun dismissPriceAlert(key: String) {
        viewModelScope.launch { prefsRepo.dismissPriceAlert(key) }
    }
}
