package com.example.ui.screens.home

import com.example.domain.engine.installmentDate
import com.example.domain.engine.upcomingInstallments
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountBalanceSummary
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.InvestmentEngine
import com.example.domain.engine.MonthlyCashFlowSummary
import com.example.domain.engine.PlanningEngine
import com.example.domain.engine.RecurringDetectionEngine
import com.example.domain.engine.SafeToSpendSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UpcomingObligationUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val amountPaise: Long,
    val dueDateMillis: Long,
    val kind: String
)

data class BudgetProgressUi(
    val budget: BudgetEntity,
    val spentPaise: Long,
    val effectiveLimitPaise: Long,
    val progressPercent: Int
)

data class FinancialAlertUi(
    val id: String,
    val title: String,
    val message: String,
    val isWarning: Boolean
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val isEmptyState: Boolean = false,
    val selectedMonthKey: String = DateUtils.currentMonthKey(),
    val prefs: UserPreferences = UserPreferences(),
    val totalAvailableBalancePaise: Long = 0L,
    val netWorthPaise: Long = 0L,
    val netWorthBreakdown: com.example.domain.engine.NetWorthBreakdown? = null,
    val monthlyTrend: List<MonthlyCashFlowSummary> = emptyList(),
    val monthlyCashFlow: MonthlyCashFlowSummary = MonthlyCashFlowSummary(DateUtils.currentMonthKey(), 0L, 0L, 0L, 0),
    val totalCardDebtPaise: Long = 0L,
    val debtPosition: com.example.domain.engine.DebtPosition = com.example.domain.engine.DebtPosition(0, 0, 0, 0, 0),
    val upcomingEmiTotalPaise: Long = 0L,
    val accountSummaries: List<AccountBalanceSummary> = emptyList(),
    val creditCards: List<CreditCardEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val budgetProgress: List<BudgetProgressUi> = emptyList(),
    val upcomingObligations: List<UpcomingObligationUi> = emptyList(),
    val activeGoals: List<SavingsGoalEntity> = emptyList(),
    val recentTransactions: List<TransactionEntity> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val pendingDetectionCount: Int = 0,
    val uncategorizedCount: Int = 0,
    val safeToSpend: SafeToSpendSummary = SafeToSpendSummary(0L, 0L, 0L, 30, 0L, 0),
    val alerts: List<FinancialAlertUi> = emptyList()
)

/** Quiet reminders above the figures. */
data class HomeNotices(val backup: String? = null, val stepsLeft: Int = 0, val stepsDone: Int = 0, val resumeSetup: Boolean = false, val removed: Int = 0)

class HomeViewModel(
    private val repo: FinanceRepository,
    private val prefsRepo: UserPreferencesRepository,
    val smsSyncStatus: kotlinx.coroutines.flow.StateFlow<com.example.SmsSyncStatus> =
        kotlinx.coroutines.flow.MutableStateFlow(com.example.SmsSyncStatus()),
    private val syncSms: suspend () -> com.example.data.repository.SmsSyncResult? = { null }
) : ViewModel() {

    fun syncFromSms() {
        viewModelScope.launch { syncSms() }
    }


    private val selectedMonth = MutableStateFlow(DateUtils.currentMonthKey())

    val notices: StateFlow<HomeNotices> = combine(
        prefsRepo.preferences, prefsRepo.backupConfig, repo.transactions, repo.payslipRecords, combine(repo.accounts, repo.budgets, repo.savingsGoals, ::Triple)
    ) { p, backups, entries, payslips, (accounts, budgets, goals) ->
        val done = com.example.ui.screens.guide.stepsDone(accounts, entries, budgets, goals, p).size
        val left = com.example.ui.screens.guide.SetupStep.entries.size - done
        HomeNotices(com.example.platform.backup.BackupReminder.reason(backups, p.lastDriveBackup, entries, payslips), left, done, p.setupReminder && left > 0)
    }.combine(combine(prefsRepo.removedEntriesSeen, repo.transactions, repo.loans) { seen, _, _ -> if (seen) 0 else repo.removedEntries().size }) { n, removed -> n.copy(removed = removed) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeNotices())

    val uiState: StateFlow<HomeUiState> = combine(
        selectedMonth,
        prefsRepo.preferences,
        repo.accounts,
        repo.transactions,
        repo.categories,
        repo.creditCards,
        repo.loans,
        repo.budgets,
        repo.savingsGoals,
        repo.recurringPayments,
        repo.detections,
        repo.transactionSplits,
        repo.netWorthInvestments,
        repo.personDebts
    ) { values ->
        val monthKey = values[0] as String
        val prefs = values[1] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val accounts = values[2] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val transactions = values[3] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val categories = values[4] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val cards = values[5] as List<CreditCardEntity>
        @Suppress("UNCHECKED_CAST")
        val loans = values[6] as List<LoanEntity>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[7] as List<BudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val goals = values[8] as List<SavingsGoalEntity>
        @Suppress("UNCHECKED_CAST")
        val recurring = values[9] as List<RecurringPaymentEntity>
        @Suppress("UNCHECKED_CAST")
        val detections = values[10] as List<com.example.data.local.entity.DetectionRecordEntity>
        @Suppress("UNCHECKED_CAST")
        val splits = values[11] as List<TransactionSplitEntity>
        @Suppress("UNCHECKED_CAST")
        val investments = values[12] as List<InvestmentEntity>
        @Suppress("UNCHECKED_CAST")
        val personDebts = values[13] as List<PersonDebtEntity>

        val now = System.currentTimeMillis()
        val activeAccounts = accounts.filter { !it.isArchived }
        val accountSummaries = activeAccounts.map { acct ->
            AccountBalanceSummary(acct, AccountingEngine.computeAccountBalancePaise(acct, transactions))
        }
        val totalBalance = accountSummaries.sumOf { it.balancePaise }
        val nwBreakdown = InvestmentEngine.computeNetWorthBreakdown(
            accounts = accounts,
            cards = cards,
            loans = loans,
            transactions = transactions,
            investments = investments,
            personDebts = personDebts,
            nowMillis = now,
            splitup = prefs.splitup
        )
        val netWorth = nwBreakdown.netWorthPaise
        val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, transactions)
        val monthlyTrend = (5 downTo 0).map { offset ->
            AccountingEngine.computeMonthlyCashFlow(DateUtils.shiftMonthKey(monthKey, -offset), transactions)
        }

        val cardSummaries = cards.map { AccountingEngine.computeCreditCardSummary(it, transactions) }
        val totalCardDebt = cardSummaries.sumOf { it.currentOutstandingPaise }
        val safeToSpend = PlanningEngine.computeSafeToSpend(
            accounts = accounts,
            transactions = transactions,
            recurring = recurring,
            cards = cardSummaries,
            loans = loans,
            nowMillis = now
        )

        val activeLoans = loans.filter { it.paidInstallments < it.tenureMonths }
        val loanEmis = activeLoans.sumOf { it.emiAmountPaise }
        val recurringEmis = recurring.filter { rec ->
            rec.isActive && rec.isConfirmed &&
                (rec.categoryId == "cat_emi" || rec.title.contains("EMI", ignoreCase = true)) &&
                activeLoans.none { kotlin.math.abs(it.emiAmountPaise - rec.amountPaise) <= 100L }
        }.sumOf { it.amountPaise }
        val upcomingEmiTotal = loanEmis + recurringEmis

        val (start, end) = DateUtils.monthBounds(monthKey)
        val monthTransactions = transactions.filter { it.timestampMillis in start..end }
        val txById = transactions.filter { !it.isDeleted }.associateBy { it.id }

        val budgetProgress = budgets.filter { it.monthKey == monthKey }.map { b ->
            val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(b, monthTransactions, txById, splits)
            val limit = (b.limitPaise + b.rolloverCarriedPaise).coerceAtLeast(1L)
            val pct = ((spent * 100L) / limit).toInt()
            BudgetProgressUi(b, spent, limit, pct)
        }
        val upcomingObligations = buildList {
            // Card EMIs are paid inside the card bill listed below, so they aren't separate obligations.
            activeLoans.filter { it.loanType != com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name }.forEach { loan ->
                val nextNumber = if (loan.installmentPayments == null) loan.paidInstallments + 1
                    else loan.upcomingInstallments(now).firstOrNull() ?: return@forEach
                val nextDue = if (loan.installmentPayments == null) DateUtils.nextOccurrenceForDayOfMonth(loan.paymentDayOfMonth, now)
                    else loan.installmentDate(nextNumber)
                add(
                    UpcomingObligationUi(
                        id = "emi_${loan.id}",
                        title = loan.name,
                        subtitle = "EMI #$nextNumber/${loan.tenureMonths} • ${loan.lender}",
                        amountPaise = loan.emiAmountPaise,
                        dueDateMillis = nextDue,
                        kind = "EMI"
                    )
                )
            }
            cardSummaries.filter { it.currentOutstandingPaise > 0L }.forEach { cs ->
                add(
                    UpcomingObligationUi(
                        id = "cc_${cs.card.id}",
                        title = "${cs.card.bankName} ${cs.card.nickname}",
                        subtitle = "Card bill ••${cs.card.lastFourDigits}",
                        amountPaise = cs.currentOutstandingPaise,
                        dueDateMillis = cs.nextDueDateMillis,
                        kind = "Card"
                    )
                )
            }
            recurring.filter { it.isActive && it.isConfirmed }.forEach { rec ->
                add(
                    UpcomingObligationUi(
                        id = "rec_${rec.id}",
                        title = rec.title,
                        subtitle = "Recurring • ${rec.frequency.lowercase().replaceFirstChar { it.uppercase() }}",
                        amountPaise = rec.amountPaise,
                        dueDateMillis = rec.nextDueDateMillis,
                        kind = "Bill"
                    )
                )
            }
        }.sortedBy { it.dueDateMillis }.take(5)

        val pendingDetCount = detections.count { it.status == DetectionStatus.PENDING.name }
        val uncategorizedCount = transactions.count {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.categoryId == null &&
                it.type != TransactionType.TRANSFER.name &&
                it.type != TransactionType.REVERSAL.name &&
                it.type != TransactionType.ADJUSTMENT.name
        }
        val alerts = buildList {
            if (pendingDetCount > 0) {
                add(
                    FinancialAlertUi(
                        id = "alert_pending_det",
                        title = "$pendingDetCount Detected Transaction(s) Awaiting Review",
                        message = "Review and confirm parsed alerts in Activity.",
                        isWarning = false
                    )
                )
            }
            if (uncategorizedCount > 0) {
                add(
                    FinancialAlertUi(
                        id = "alert_uncategorized",
                        title = "$uncategorizedCount Transaction(s) Need Your Category",
                        message = "System left unclear debits/credits uncategorized — pick a category in Activity.",
                        isWarning = false
                    )
                )
            }
            budgetProgress.filter { it.progressPercent >= 75 }.forEach { bp ->
                add(
                    FinancialAlertUi(
                        id = "alert_budget_${bp.budget.id}",
                        title = "${bp.budget.name} at ${bp.progressPercent}% of budget",
                        message = "${MoneyFormatter.formatPaise(bp.spentPaise)} of ${MoneyFormatter.formatPaise(bp.effectiveLimitPaise)} used.",
                        isWarning = bp.progressPercent >= 90
                    )
                )
            }
            cardSummaries.filter { it.utilizationPercent >= 30 }.forEach { cs ->
                add(
                    FinancialAlertUi(
                        id = "alert_cc_${cs.card.id}",
                        title = "${cs.card.nickname} utilization at ${cs.utilizationPercent}%",
                        message = "Keeping credit utilization under 30% supports a healthy credit profile.",
                        isWarning = cs.utilizationPercent >= 50
                    )
                )
            }
            RecurringDetectionEngine.detectPriceChanges(
                transactions = transactions,
                existingRecurring = recurring,
                dismissedAlertKeys = prefs.dismissedPriceAlertKeys,
                nowMillis = now
            ).take(2).forEach { alert ->
                add(
                    FinancialAlertUi(
                        id = "alert_price_${alert.key}",
                        title = "${alert.title} subscription up +${alert.percentChange}%",
                        message = "${MoneyFormatter.formatPaise(alert.previousAmountPaise)} -> ${MoneyFormatter.formatPaise(alert.latestAmountPaise)}",
                        isWarning = true
                    )
                )
            }
            transactions.filter { !it.isDeleted && it.warrantyUntilMillis != null }.forEach { tx ->
                val until = tx.warrantyUntilMillis ?: return@forEach
                val daysLeft = DateUtils.daysUntil(until, now)
                if (daysLeft in 0..14) {
                    add(
                        FinancialAlertUi(
                            id = "alert_warranty_${tx.id}",
                            title = "Warranty expiring: ${tx.merchant}",
                            message = if (daysLeft == 0) "Expires today." else "Expires in $daysLeft day(s).",
                            isWarning = true
                        )
                    )
                }
            }
        }

        val isEmpty = accounts.isEmpty() && transactions.isEmpty() && cards.isEmpty() && loans.isEmpty()

        HomeUiState(
            isLoading = false,
            isEmptyState = isEmpty,
            selectedMonthKey = monthKey,
            prefs = prefs,
            totalAvailableBalancePaise = totalBalance,
            netWorthPaise = netWorth,
            netWorthBreakdown = nwBreakdown,
            monthlyTrend = monthlyTrend,
            monthlyCashFlow = cashFlow,
            totalCardDebtPaise = totalCardDebt,
            debtPosition = AccountingEngine.debtPosition(accounts, cards, loans, transactions, prefs.splitup, personDebts),
            upcomingEmiTotalPaise = upcomingEmiTotal,
            accountSummaries = accountSummaries,
            creditCards = cards,
            categories = categories,
            budgetProgress = budgetProgress,
            upcomingObligations = upcomingObligations,
            activeGoals = goals.filter { !it.isCompleted }.take(3),
            recentTransactions = monthTransactions.take(6),
            allTransactions = transactions,
            pendingDetectionCount = pendingDetCount,
            uncategorizedCount = uncategorizedCount,
            safeToSpend = safeToSpend,
            alerts = alerts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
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

    fun loadDemoData() {
        viewModelScope.launch {
            repo.loadDemoData()
        }
    }

    fun saveTransaction(tx: TransactionEntity, splits: List<com.example.data.local.entity.TransactionSplitEntity> = emptyList()) {
        viewModelScope.launch {
            repo.saveTransaction(tx, splits)
        }
    }
}
