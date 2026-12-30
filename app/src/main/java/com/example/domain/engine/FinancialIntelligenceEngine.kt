package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

data class CategoryTrendComparison(
    val categoryId: String?,
    val categoryName: String,
    val currentPaise: Long,
    val previousPaise: Long,
    val deltaPaise: Long,
    val deltaBps: Int?
)

data class MerchantTrendItem(
    val merchant: String,
    val currentMonthPaise: Long,
    val currentMonthCount: Int,
    val trailingAvgMonthlyPaise: Long,
    val deltaPaise: Long,
    val isRecurringCandidate: Boolean
)

data class UnusualSpendingAlert(
    val scope: String, // "Category" or "Merchant"
    val label: String,
    val currentPaise: Long,
    val baselineAvgPaise: Long,
    val excessPaise: Long,
    val multiplierPercent: Int,
    val reason: String
)

data class DebtIntelligenceSummary(
    val totalCardLimitPaise: Long,
    val totalCardOutstandingPaise: Long,
    val cardUtilizationBps: Int,
    val totalLoanOutstandingPaise: Long,
    val totalOriginalLoanPrincipalPaise: Long,
    val loanRepaymentProgressBps: Int,
    val monthlyEmiTotalPaise: Long,
    val estimatedMonthlyInterestBurdenPaise: Long,
    val debtToIncomeBps: Int?,
    val totalLiabilitiesPaise: Long
)

data class IncomeSavingsIntelligence(
    val actualIncomePaise: Long,
    val actualExpensePaise: Long,
    val netSavingsPaise: Long,
    val savingsRateBps: Int?,
    val virtualGoalsAllocatedPaise: Long,
    val virtualGoalsTargetPaise: Long,
    val virtualGoalsProgressBps: Int?,
    val completedGoalsCount: Int,
    val activeGoalsCount: Int
)

data class FinancialIntelligenceSnapshot(
    val monthKey: String,
    val hasTransactionsThisMonth: Boolean,
    val trailingMonthsWithData: Int,
    val categoryTrends: List<CategoryTrendComparison>,
    val merchantTrends: List<MerchantTrendItem>,
    val unusualSpendingAlerts: List<UnusualSpendingAlert>,
    val debtSummary: DebtIntelligenceSummary,
    val incomeSavings: IncomeSavingsIntelligence,
    val recurringCommittedMonthlyPaise: Long,
    val dataQualityNotes: List<String>
)

/**
 * Interconnected financial intelligence layer built on top of existing OpenFinance engines
 * (`AccountingEngine`, `AnalyticsEngine`, `InvestmentEngine`, `LoanEmiCalculator`).
 *
 * Guarantees:
 * - Zero parallel ledger math (single source of truth).
 * - Pure integer paise / BigDecimal HALF_UP arithmetic.
 * - Honest empty/insufficient-history reporting (never flags spikes without >= 2 baseline months).
 * - Savings goals are strictly labeled as virtual allocations, never extra assets.
 */
object FinancialIntelligenceEngine {

    private const val MIN_SPIKE_EXCESS_PAISE = 100_000L // Rs. 1,000
    private const val SPIKE_RATIO_PERCENT = 150 // >= 1.5x trailing average

    fun buildSnapshot(
        monthKey: String,
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        splits: List<TransactionSplitEntity>,
        goals: List<SavingsGoalEntity>,
        recurringPayments: List<RecurringPaymentEntity>,
        salaryRecords: List<SalaryRecordEntity>,
        investments: List<InvestmentEntity>,
        personDebts: List<PersonDebtEntity>,
        splitup: SplitupTotals = SplitupTotals()
    ): FinancialIntelligenceSnapshot {
        val activeTxs = transactions.filter { !it.isDeleted && it.status == TransactionStatus.CONFIRMED.name }
        val prevKey = DateUtils.shiftMonthKey(monthKey, -1)
        val baselineKeys = listOf(-1, -2, -3).map { DateUtils.shiftMonthKey(monthKey, it) }

        val currentCats = AnalyticsEngine.categoryBreakdown(monthKey, activeTxs, categories, splits)
        val prevCats = AnalyticsEngine.categoryBreakdown(prevKey, activeTxs, categories, splits)
        val baselineCatLists = baselineKeys.map { k -> AnalyticsEngine.categoryBreakdown(k, activeTxs, categories, splits) }
        val baselineMonthsWithExpenses = baselineKeys.count { k ->
            AccountingEngine.computeMonthlyCashFlow(k, activeTxs).expensePaise > 0L
        }

        val currentMap = currentCats.associateBy { it.categoryId }
        val prevMap = prevCats.associateBy { it.categoryId }
        val allCatIds = (currentMap.keys + prevMap.keys).distinct()
        val catTrends = allCatIds.map { cid ->
            val cur = currentMap[cid]?.amountPaise ?: 0L
            val prev = prevMap[cid]?.amountPaise ?: 0L
            val name = currentMap[cid]?.categoryName ?: prevMap[cid]?.categoryName ?: "Uncategorized"
            CategoryTrendComparison(
                categoryId = cid,
                categoryName = name,
                currentPaise = cur,
                previousPaise = prev,
                deltaPaise = cur - prev,
                deltaBps = changeBps(prev, cur)
            )
        }.sortedByDescending { kotlin.math.abs(it.deltaPaise) }

        // Unusual category spikes (requires >= 2 baseline months with data)
        val alerts = mutableListOf<UnusualSpendingAlert>()
        if (baselineMonthsWithExpenses >= 2) {
            for (item in currentCats) {
                val baseSum = baselineCatLists.sumOf { list -> list.firstOrNull { it.categoryId == item.categoryId }?.amountPaise ?: 0L }
                val baseAvg = divideHalfUp(baseSum, baselineMonthsWithExpenses.toLong())
                if (baseAvg > 0L) {
                    val excess = item.amountPaise - baseAvg
                    val multPct = ((item.amountPaise * 100L) / baseAvg).toInt()
                    if (excess >= MIN_SPIKE_EXCESS_PAISE && multPct >= SPIKE_RATIO_PERCENT) {
                        alerts += UnusualSpendingAlert(
                            scope = "Category",
                            label = item.categoryName,
                            currentPaise = item.amountPaise,
                            baselineAvgPaise = baseAvg,
                            excessPaise = excess,
                            multiplierPercent = multPct,
                            reason = "${item.categoryName} is ${multPct}% of your ${baselineMonthsWithExpenses}-month average (+₹${excess / 100L})."
                        )
                    }
                }
            }
        }

        // Merchant trends (current month vs trailing 3-month average)
        val curBounds = DateUtils.monthBounds(monthKey)
        val curExpenses = activeTxs.filter { it.type == TransactionType.EXPENSE.name && it.timestampMillis in curBounds.first..curBounds.second }
        val baseMerchantTotals = mutableMapOf<String, Long>()
        val baseMerchantMonths = mutableMapOf<String, MutableSet<String>>()
        for (bk in baselineKeys) {
            val (bs, be) = DateUtils.monthBounds(bk)
            activeTxs.filter { it.type == TransactionType.EXPENSE.name && it.timestampMillis in bs..be }
                .forEach { tx ->
                    val m = tx.merchant.trim().ifBlank { "Unknown" }
                    baseMerchantTotals[m] = (baseMerchantTotals[m] ?: 0L) + tx.amountPaise
                    baseMerchantMonths.getOrPut(m) { mutableSetOf() }.add(bk)
                }
        }
        val merchantTrends = curExpenses.groupBy { it.merchant.trim().ifBlank { "Unknown" } }
            .map { (merchant, list) ->
                val curTotal = list.sumOf { it.amountPaise }
                val baseSum = baseMerchantTotals[merchant] ?: 0L
                val monthsSeen = baseMerchantMonths[merchant]?.size ?: 0
                val avg = if (monthsSeen > 0) divideHalfUp(baseSum, monthsSeen.toLong()) else 0L
                MerchantTrendItem(
                    merchant = merchant,
                    currentMonthPaise = curTotal,
                    currentMonthCount = list.size,
                    trailingAvgMonthlyPaise = avg,
                    deltaPaise = curTotal - avg,
                    isRecurringCandidate = monthsSeen >= 2 || list.size >= 3
                )
            }
            .sortedByDescending { it.currentMonthPaise }
            .take(10)

        // Debt intelligence
        val activeCards = cards.filter { !it.isDeleted && !it.isArchived }
        val totalCardLimit = activeCards.sumOf { it.creditLimitPaise }
        val totalCardOut = activeCards.sumOf { AccountingEngine.computeCreditCardSummary(it, transactions).currentOutstandingPaise }
        val utilBps = if (totalCardLimit > 0L) bpsOf(totalCardOut, totalCardLimit) else 0

        val activeLoans = loans.filter { !it.isDeleted && it.status != LoanStatus.FORECLOSED.name && it.status != LoanStatus.CLOSED.name }
        val totalLoanOut = activeLoans.sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
        val totalLoanOrig = activeLoans.sumOf { it.originalPrincipalPaise }
        val repaidPrincipal = (totalLoanOrig - totalLoanOut).coerceAtLeast(0L)
        val loanProgressBps = if (totalLoanOrig > 0L) bpsOf(repaidPrincipal, totalLoanOrig) else 0
        val monthlyEmi = activeLoans.filter { it.paidInstallments < it.tenureMonths }.sumOf { it.emiAmountPaise }
        val estMonthlyInterest = activeLoans.sumOf { loan ->
            val out = LoanEmiCalculator.effectiveOutstandingPaise(loan)
            if (out <= 0L || loan.interestRateBps <= 0) 0L
            else BigDecimal.valueOf(out)
                .multiply(BigDecimal.valueOf(loan.interestRateBps.toLong()))
                .divide(BigDecimal.valueOf(120_000L), 0, RoundingMode.HALF_UP)
                .toLong()
        }

        val nw = InvestmentEngine.computeNetWorthBreakdown(accounts, cards, loans, transactions, investments, personDebts, splitup = splitup)
        val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, activeTxs)
        val latestSalaryInHand = salaryRecords.filter { !it.isDeleted && !it.isArchived }.maxByOrNull { it.effectiveDateMillis }?.actualInHandPaise ?: 0L
        val effectiveIncome = if (latestSalaryInHand > 0L) latestSalaryInHand else cashFlow.incomePaise
        val dtiBps = if (effectiveIncome > 0L) bpsOf(monthlyEmi, effectiveIncome) else null

        // Income & savings (goals strictly marked virtual!)
        val activeGoals = goals.filter { !it.isDeleted }
        val allocTotal = activeGoals.sumOf { it.savedAmountPaise }
        val targetTotal = activeGoals.sumOf { it.targetAmountPaise }
        val savingsRateBps = if (cashFlow.incomePaise > 0L) {
            bpsOf(cashFlow.savingsPaise, cashFlow.incomePaise)
        } else null

        val recurringMonthly = recurringPayments
            .filter { !it.isDeleted && it.isActive && it.isConfirmed && it.type == TransactionType.EXPENSE.name }
            .sumOf { r ->
                when (r.frequency) {
                    "WEEKLY" -> r.amountPaise * 4L
                    "QUARTERLY" -> divideHalfUp(r.amountPaise, 3L)
                    "YEARLY" -> divideHalfUp(r.amountPaise, 12L)
                    else -> r.amountPaise
                }
            }

        val qualityNotes = buildList {
            if (activeTxs.isEmpty()) add("No confirmed transactions recorded yet.")
            if (baselineMonthsWithExpenses < 2) add("Insufficient history (${baselineMonthsWithExpenses} baseline mo) — unusual spending alerts require at least 2 prior months.")
            if (latestSalaryInHand == 0L && cashFlow.incomePaise == 0L) add("Add a salary record or record income to enable debt-to-income and savings-rate calculations.")
            if (allocTotal > 0L) add("Savings goals are virtual allocations within existing cash — not added again to net worth.")
        }

        val curMonthTxCount = activeTxs.count { it.timestampMillis in curBounds.first..curBounds.second }

        return FinancialIntelligenceSnapshot(
            monthKey = monthKey,
            hasTransactionsThisMonth = curMonthTxCount > 0,
            trailingMonthsWithData = baselineMonthsWithExpenses,
            categoryTrends = catTrends,
            merchantTrends = merchantTrends,
            unusualSpendingAlerts = alerts.sortedByDescending { it.excessPaise },
            debtSummary = DebtIntelligenceSummary(
                totalCardLimitPaise = totalCardLimit,
                totalCardOutstandingPaise = totalCardOut,
                cardUtilizationBps = utilBps,
                totalLoanOutstandingPaise = totalLoanOut,
                totalOriginalLoanPrincipalPaise = totalLoanOrig,
                loanRepaymentProgressBps = loanProgressBps,
                monthlyEmiTotalPaise = monthlyEmi,
                estimatedMonthlyInterestBurdenPaise = estMonthlyInterest,
                debtToIncomeBps = dtiBps,
                totalLiabilitiesPaise = nw.totalLiabilitiesPaise
            ),
            incomeSavings = IncomeSavingsIntelligence(
                actualIncomePaise = cashFlow.incomePaise,
                actualExpensePaise = cashFlow.expensePaise,
                netSavingsPaise = cashFlow.savingsPaise,
                savingsRateBps = savingsRateBps,
                virtualGoalsAllocatedPaise = allocTotal,
                virtualGoalsTargetPaise = targetTotal,
                virtualGoalsProgressBps = if (targetTotal > 0L) bpsOf(allocTotal, targetTotal) else null,
                completedGoalsCount = activeGoals.count { it.isCompleted },
                activeGoalsCount = activeGoals.count { !it.isCompleted }
            ),
            recurringCommittedMonthlyPaise = recurringMonthly,
            dataQualityNotes = qualityNotes
        )
    }

    private fun bpsOf(part: Long, whole: Long): Int {
        if (whole <= 0L) return 0
        return BigDecimal.valueOf(part)
            .multiply(BigDecimal.valueOf(10_000L))
            .divide(BigDecimal.valueOf(whole), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    private fun changeBps(previous: Long, current: Long): Int? {
        if (previous <= 0L) return null
        return BigDecimal.valueOf(current - previous)
            .multiply(BigDecimal.valueOf(10_000L))
            .divide(BigDecimal.valueOf(previous), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    private fun divideHalfUp(num: Long, den: Long): Long =
        BigDecimal.valueOf(num).divide(BigDecimal.valueOf(den), 0, RoundingMode.HALF_UP).toLong()
}
