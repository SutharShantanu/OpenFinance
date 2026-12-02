package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class SafeToSpendSummary(
    val liquidBalancePaise: Long,
    val upcomingBillsThisMonthPaise: Long,
    val safeToSpendPaise: Long,
    val daysRemainingInMonth: Int,
    val dailyAllowancePaise: Long,
    val upcomingItemsCount: Int
)

data class EnvelopeBudgetSummary(
    val monthlyIncomeBaselinePaise: Long,
    val totalAllocatedPaise: Long,
    val totalSpentPaise: Long,
    val unallocatedPaise: Long,
    val envelopesCount: Int
)

data class GoalMonteCarloResult(
    val probabilityPercent: Int,
    val monthsRemaining: Int,
    val medianFinalPaise: Long,
    val p10ConservativePaise: Long,
    val p90OptimisticPaise: Long,
    val suggestedMonthlyPaise: Long
)

data class GoalSaveVsLoanComparison(
    val goalName: String,
    val shortfallPaise: Long,
    val tenureMonths: Int,
    val loanInterestRateBps: Int,
    val loanEmiPaise: Long,
    val totalLoanRepaymentPaise: Long,
    val totalLoanInterestPaise: Long,
    val saveMonthlyRequiredPaise: Long,
    val expectedSavingsInterestEarnedPaise: Long,
    val netSaveAdvantagePaise: Long
)

object PlanningEngine {

    private val LIQUID_TYPES = setOf(
        AccountType.SAVINGS.name,
        AccountType.CURRENT.name,
        AccountType.CASH.name,
        AccountType.DIGITAL_WALLET.name
    )

    /**
     * Liquid money left after reserving unpaid bills, card dues, and loan EMIs due this month.
     */
    fun computeSafeToSpend(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        recurring: List<RecurringPaymentEntity>,
        cards: List<CreditCardSummary>,
        loans: List<LoanEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): SafeToSpendSummary {
        val liquid = accounts
            .filter { !it.isDeleted && !it.isArchived && it.type in LIQUID_TYPES }
            .sumOf { AccountingEngine.computeAccountBalancePaise(it, transactions) }

        val billsThisMonth = BillPlanner.group(recurring, cards, loans, nowMillis).thisMonth
        val unpaidTotal = billsThisMonth.sumOf { it.amountPaise }
        val safe = (liquid - unpaidTotal).coerceAtLeast(0L)

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val daysLeft = (maxDay - today + 1).coerceAtLeast(1)

        return SafeToSpendSummary(
            liquidBalancePaise = liquid,
            upcomingBillsThisMonthPaise = unpaidTotal,
            safeToSpendPaise = safe,
            daysRemainingInMonth = daysLeft,
            dailyAllowancePaise = safe / daysLeft,
            upcomingItemsCount = billsThisMonth.size
        )
    }

    /** Envelope budgeting view: income assigned into category envelopes vs unallocated cash. */
    fun computeEnvelopeSummary(
        monthKey: String,
        budgets: List<BudgetEntity>,
        monthTransactions: List<TransactionEntity>,
        txById: Map<String, TransactionEntity>,
        splits: List<com.example.data.local.entity.TransactionSplitEntity>,
        latestSalary: SalaryRecordEntity?
    ): EnvelopeBudgetSummary {
        val monthBudgets = budgets.filter { !it.isDeleted && it.monthKey == monthKey }
        val totalAllocated = monthBudgets.sumOf { it.limitPaise + it.rolloverCarriedPaise }
        val totalSpent = monthBudgets.sumOf { b ->
            AccountingEngine.computeMonthlyBudgetSpentPaise(b, monthTransactions, txById, splits)
        }
        val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, monthTransactions)
        val incomeBaseline = when {
            latestSalary != null && latestSalary.actualInHandPaise > 0L -> latestSalary.actualInHandPaise
            cashFlow.incomePaise > 0L -> cashFlow.incomePaise
            else -> totalAllocated
        }
        return EnvelopeBudgetSummary(
            monthlyIncomeBaselinePaise = incomeBaseline,
            totalAllocatedPaise = totalAllocated,
            totalSpentPaise = totalSpent,
            unallocatedPaise = incomeBaseline - totalAllocated,
            envelopesCount = monthBudgets.size
        )
    }

    /**
     * Runs a 1,000-path log-normal Monte Carlo simulation to estimate the probability of reaching
     * [goal] by its deadline given [monthlyContributionPaise], [expectedAnnualReturnPct], and [annualVolatilityPct].
     */
    fun simulateGoalMonteCarlo(
        goal: SavingsGoalEntity,
        monthlyContributionPaise: Long,
        expectedAnnualReturnPct: Double = 8.0,
        annualVolatilityPct: Double = 10.0,
        nowMillis: Long = System.currentTimeMillis(),
        iterations: Int = 1_000,
        seed: Long = 42L
    ): GoalMonteCarloResult {
        val target = goal.targetAmountPaise.coerceAtLeast(1L)
        val saved = goal.savedAmountPaise.coerceAtLeast(0L)
        if (saved >= target) {
            return GoalMonteCarloResult(
                probabilityPercent = 100,
                monthsRemaining = 0,
                medianFinalPaise = saved,
                p10ConservativePaise = saved,
                p90OptimisticPaise = saved,
                suggestedMonthlyPaise = 0L
            )
        }
        val monthsLeft = max(
            1,
            ((goal.deadlineMillis - nowMillis).coerceAtLeast(0L) / (30.4375 * 86_400_000.0)).roundToInt()
        )
        val monthlyMean = (expectedAnnualReturnPct / 100.0) / 12.0
        val monthlyVol = ((annualVolatilityPct / 100.0) / sqrt(12.0)).coerceAtLeast(0.0)
        val drift = monthlyMean - 0.5 * monthlyVol * monthlyVol

        val rng = Random(seed)
        val finals = LongArray(iterations)
        var hits = 0

        for (i in 0 until iterations) {
            var wealth = saved.toDouble()
            for (m in 0 until monthsLeft) {
                val u1 = rng.nextDouble().coerceIn(1e-9, 1.0 - 1e-9)
                val u2 = rng.nextDouble()
                val z = sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
                val factor = kotlin.math.exp(drift + monthlyVol * z)
                wealth = wealth * factor + monthlyContributionPaise.coerceAtLeast(0L)
            }
            val finalVal = wealth.roundToLong().coerceAtLeast(0L)
            finals[i] = finalVal
            if (finalVal >= target) hits++
        }

        finals.sort()
        val p10 = finals[(iterations * 0.10).toInt().coerceIn(0, iterations - 1)]
        val median = finals[iterations / 2]
        val p90 = finals[(iterations * 0.90).toInt().coerceIn(0, iterations - 1)]

        // Deterministic monthly contribution needed at conservative return (mean - 0.5*vol) for ~85% success.
        val conservativeMonthly = max(0.0, monthlyMean - 0.5 * monthlyVol)
        val futureSaved = saved * (1.0 + conservativeMonthly).let { f ->
            var p = 1.0; repeat(monthsLeft) { p *= f }; p
        }
        val shortfall = (target - futureSaved).coerceAtLeast(0.0)
        val annuityFactor = if (conservativeMonthly > 1e-6) {
            var p = 1.0; repeat(monthsLeft) { p *= (1.0 + conservativeMonthly) }
            (p - 1.0) / conservativeMonthly
        } else {
            monthsLeft.toDouble()
        }
        val suggested = (shortfall / annuityFactor.coerceAtLeast(1.0)).roundToLong()

        return GoalMonteCarloResult(
            probabilityPercent = ((hits * 100.0) / iterations).roundToInt().coerceIn(0, 100),
            monthsRemaining = monthsLeft,
            medianFinalPaise = median,
            p10ConservativePaise = p10,
            p90OptimisticPaise = p90,
            suggestedMonthlyPaise = suggested
        )
    }

    /** Compares buying now with an installment loan vs saving monthly until the goal target is reached. */
    fun compareGoalSaveVsLoan(
        goal: SavingsGoalEntity,
        loanInterestRateBps: Int = 1150,
        tenureMonths: Int = 24,
        expectedSavingsReturnBps: Int = 700
    ): GoalSaveVsLoanComparison {
        val shortfall = (goal.targetAmountPaise - goal.savedAmountPaise).coerceAtLeast(0L)
        val safeMonths = tenureMonths.coerceIn(3, 120)
        val emi = LoanEmiCalculator.calculateMonthlyEmiPaise(shortfall, loanInterestRateBps, safeMonths)
        val totalRepayment = emi * safeMonths
        val totalInterest = (totalRepayment - shortfall).coerceAtLeast(0L)

        val r = (expectedSavingsReturnBps / 10_000.0) / 12.0
        val factor = if (r > 1e-6) {
            var p = 1.0; repeat(safeMonths) { p *= (1.0 + r) }
            (p - 1.0) / r
        } else {
            safeMonths.toDouble()
        }
        val saveMonthly = (shortfall / factor.coerceAtLeast(1.0)).roundToLong()
        val interestEarned = (shortfall - saveMonthly * safeMonths).coerceAtLeast(0L)

        return GoalSaveVsLoanComparison(
            goalName = goal.name,
            shortfallPaise = shortfall,
            tenureMonths = safeMonths,
            loanInterestRateBps = loanInterestRateBps,
            loanEmiPaise = emi,
            totalLoanRepaymentPaise = totalRepayment,
            totalLoanInterestPaise = totalInterest,
            saveMonthlyRequiredPaise = saveMonthly,
            expectedSavingsInterestEarnedPaise = interestEarned,
            netSaveAdvantagePaise = totalInterest + interestEarned
        )
    }
}
