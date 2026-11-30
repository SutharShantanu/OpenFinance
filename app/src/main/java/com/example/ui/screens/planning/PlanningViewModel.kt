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
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.CreditCardSummary
import com.example.domain.engine.LoanEmiCalculator
import com.example.domain.engine.SalaryCalculator
import com.example.domain.engine.SalaryProjectionItem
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
    val amountPaise: Long
)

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
    val calendarEvents: List<CalendarEventUi> = emptyList()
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
        repo.recurringPayments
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

        val (start, end) = DateUtils.monthBounds(monthKey)
        val monthTx = txs.filter { it.timestampMillis in start..end }
        val txById = txs.filter { !it.isDeleted }.associateBy { it.id }
        val budgetUi = budgets.filter { it.monthKey == monthKey }.map { b ->
            val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(b, monthTx, txById)
            val limit = (b.limitPaise + b.rolloverCarriedPaise).coerceAtLeast(1L)
            BudgetProgressUi(b, spent, limit, ((spent * 100L) / limit).toInt())
        }

        val cardSummaries = cards.map { AccountingEngine.computeCreditCardSummary(it, txs) }
        val latestSalary = salaries.firstOrNull()
        val projections = latestSalary?.let {
            SalaryCalculator.projectFutureCompensation(it, assumedAnnualGrowthPercent = 10, years = 5)
        } ?: emptyList()

        val daysInMonth = DateUtils.daysInMonth(monthKey)
        val calendarEvents = buildList {
            cards.forEach { card ->
                add(
                    CalendarEventUi(
                        id = "cal_cc_${card.id}",
                        dayOfMonth = card.dueDayOfMonth.coerceIn(1, daysInMonth),
                        title = "${card.nickname} Card Due",
                        kind = "Card",
                        amountPaise = AccountingEngine.computeCreditCardSummary(card, txs).currentOutstandingPaise
                    )
                )
            }
            loans.filter { it.paidInstallments < it.tenureMonths }.forEach { loan ->
                add(
                    CalendarEventUi(
                        id = "cal_loan_${loan.id}",
                        dayOfMonth = loan.paymentDayOfMonth.coerceIn(1, daysInMonth),
                        title = "${loan.name} EMI",
                        kind = "EMI",
                        amountPaise = loan.emiAmountPaise
                    )
                )
            }
            recurring.filter { it.isActive }.forEach { rec ->
                if (rec.frequency == RecurrenceFrequency.WEEKLY.name) {
                    val anchorDay = DateUtils.dayOfMonth(rec.nextDueDateMillis).coerceIn(1, daysInMonth)
                    var d = ((anchorDay - 1) % 7) + 1
                    var idx = 0
                    while (d <= daysInMonth) {
                        add(
                            CalendarEventUi(
                                id = "cal_rec_${rec.id}_$idx",
                                dayOfMonth = d,
                                title = rec.title,
                                kind = "Bill",
                                amountPaise = rec.amountPaise
                            )
                        )
                        d += 7
                        idx++
                    }
                } else {
                    add(
                        CalendarEventUi(
                            id = "cal_rec_${rec.id}",
                            dayOfMonth = DateUtils.dayOfMonth(rec.nextDueDateMillis).coerceIn(1, daysInMonth),
                            title = rec.title,
                            kind = "Bill",
                            amountPaise = rec.amountPaise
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
            calendarEvents = calendarEvents
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlanningUiState()
    )

    fun shiftMonth(offset: Int) {
        val target = DateUtils.shiftMonthKey(selectedMonth.value, offset)
        if (offset > 0 && target > DateUtils.currentMonthKey()) return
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

    fun saveCreditCard(card: CreditCardEntity) {
        viewModelScope.launch { repo.saveCreditCard(card) }
    }

    /** All transactions, for a loan's payment history. */
    val transactions: StateFlow<List<TransactionEntity>> = repo.transactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Candidates for "mark paid": recent money-out transactions not already linked to a payment,
     * closest to the expected amount first.
     */
    val paymentCandidates: StateFlow<List<TransactionEntity>> = repo.transactions
        .map { list ->
            val since = System.currentTimeMillis() - 75L * 86_400_000L
            list.filter {
                !it.isDeleted && it.timestampMillis >= since && it.creditCardId == null &&
                    (it.type == TransactionType.EXPENSE.name || it.type == TransactionType.TRANSFER.name) &&
                    !it.notes.contains(com.example.data.repository.LINKED_PAYMENT_PREFIX)
            }.sortedByDescending { it.timestampMillis }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun linkCardBillPayment(card: CreditCardEntity, tx: TransactionEntity) {
        viewModelScope.launch { repo.linkCardBillPayment(card.id, "${card.bankName} ••${card.lastFourDigits}", tx) }
    }

    fun deleteCreditCard(card: CreditCardEntity) {
        viewModelScope.launch { repo.deleteCreditCardSoft(card) }
    }

    fun saveLoan(loan: LoanEntity) {
        viewModelScope.launch { repo.saveLoan(loan) }
    }

    fun markNextEmiPaid(loan: LoanEntity, paidWith: TransactionEntity) {
        viewModelScope.launch { repo.markNextEmiPaid(loan, paidWith) }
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

    fun addGoalContribution(goal: SavingsGoalEntity, amountPaise: Long, accountId: String?, notes: String) {
        viewModelScope.launch { repo.addGoalContribution(goal, amountPaise, accountId, notes) }
    }

    fun deleteGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch { repo.deleteGoalSoft(goal) }
    }

    fun saveRecurring(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.saveRecurringPayment(payment) }
    }

    fun confirmRecurring(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.saveRecurringPayment(payment.copy(isConfirmed = true)) }
    }

    fun markRecurringPaid(payment: RecurringPaymentEntity, paidWith: TransactionEntity) {
        viewModelScope.launch {
            val freq = runCatching { RecurrenceFrequency.valueOf(payment.frequency) }
                .getOrDefault(RecurrenceFrequency.MONTHLY)
            val nextMillis = if (freq == RecurrenceFrequency.WEEKLY) {
                payment.nextDueDateMillis + 7L * 24L * 60L * 60L * 1000L
            } else {
                DateUtils.addMonths(payment.nextDueDateMillis, freq.monthsInterval)
            }
            repo.linkRecurringPayment(payment, nextMillis, paidWith)
        }
    }

    fun deleteRecurring(payment: RecurringPaymentEntity) {
        viewModelScope.launch { repo.deleteRecurringSoft(payment) }
    }
}
