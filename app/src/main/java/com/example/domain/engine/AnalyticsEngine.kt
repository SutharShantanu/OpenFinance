package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import kotlin.math.max
import kotlin.math.roundToInt

data class CategoryBreakdownItem(
    val categoryId: String?,
    val categoryName: String,
    val colorHex: Long,
    val amountPaise: Long,
    val sharePercent: Int
)

data class PaymentMethodBreakdownItem(
    val method: PaymentMethod,
    val amountPaise: Long,
    val count: Int
)

data class NetWorthPoint(
    val label: String,
    val assetsPaise: Long,
    val liabilitiesPaise: Long,
    val netWorthPaise: Long,
    val monthKey: String = ""
)

data class CashFlowForecastItem(
    val monthLabel: String,
    val projectedIncomePaise: Long,
    val committedEmisAndBillsPaise: Long,
    val estimatedDiscretionaryPaise: Long,
    val projectedNetCashFlowPaise: Long
)

data class HealthMetricScore(
    val id: String,
    val title: String,
    val valueLabel: String,
    val score: Int,
    val weightPercent: Int,
    val explanation: String
)

data class FinancialHealthReport(
    val overallScore: Int,
    val gradeLabel: String,
    val metrics: List<HealthMetricScore>,
    val monthlySalaryBaselinePaise: Long = 0L,
    val monthlyExpensesPaise: Long = 0L,
    val totalCardDebtPaise: Long = 0L,
    val monthlyEmiPaise: Long = 0L,
    val totalLoanDebtPaise: Long = 0L,
    val totalRepaidPaise: Long = 0L,
    val hasSalaryRecord: Boolean = false,
    /** False when there is no real account/transaction/salary/debt history — prevents misleading scores. */
    val hasSufficientData: Boolean = true
)

object AnalyticsEngine {

    fun dailySpendingSeries(
        monthKey: String,
        transactions: List<TransactionEntity>
    ): List<Pair<Int, Long>> {
        val daysCount = DateUtils.daysInMonth(monthKey)
        val (start, end) = DateUtils.monthBounds(monthKey)
        val dailyTotals = LongArray(daysCount + 1)

        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
            if (tx.categoryId in AccountingEngine.TRANSFER_ONLY_CATEGORIES) continue // as in the monthly cash flow
            if (tx.type == TransactionType.EXPENSE.name) {
                val day = DateUtils.dayOfMonth(tx.timestampMillis).coerceIn(1, daysCount)
                dailyTotals[day] += tx.amountPaise
            }
        }
        return (1..daysCount).map { it to dailyTotals[it] }
    }

    fun categoryBreakdown(
        monthKey: String,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        splits: List<TransactionSplitEntity> = emptyList()
    ): List<CategoryBreakdownItem> {
        val (start, end) = DateUtils.monthBounds(monthKey)
        val categoryMap = categories.associateBy { it.id }
        val txById = transactions.filter { !it.isDeleted }.associateBy { it.id }
        val splitsByTxId = if (splits.isEmpty()) emptyMap() else splits.filter { !it.isDeleted }.groupBy { it.transactionId }
        val totals = mutableMapOf<String?, Long>()

        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
            if (tx.categoryId in AccountingEngine.TRANSFER_ONLY_CATEGORIES) continue // as in the monthly cash flow
            if (tx.type == TransactionType.EXPENSE.name) {
                for ((catId, amt) in AccountingEngine.expenseAllocations(tx, splitsByTxId)) {
                    totals[catId] = (totals[catId] ?: 0L) + amt
                }
            }
        }
        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
            if (tx.categoryId in AccountingEngine.TRANSFER_ONLY_CATEGORIES) continue // as in the monthly cash flow
            if (tx.type == TransactionType.REFUND.name) {
                val targetCat = AccountingEngine.effectiveRefundCategoryId(tx, txById)
                val existing = totals[targetCat]
                if (existing != null) {
                    totals[targetCat] = max(0L, existing - tx.amountPaise)
                }
            }
        }
        val nonZero = totals.filterValues { it > 0L }
        val grandTotal = nonZero.values.sum().coerceAtLeast(1L)
        return nonZero.entries
            .sortedByDescending { it.value }
            .map { (catId, amount) ->
                val cat = catId?.let { categoryMap[it] }
                CategoryBreakdownItem(
                    categoryId = catId,
                    categoryName = cat?.name ?: "Uncategorized",
                    colorHex = cat?.colorHex ?: 0xFF64748B,
                    amountPaise = amount,
                    sharePercent = ((amount * 100L) / grandTotal).toInt()
                )
            }
    }

    fun paymentMethodBreakdown(
        monthKey: String,
        transactions: List<TransactionEntity>
    ): List<PaymentMethodBreakdownItem> {
        val (start, end) = DateUtils.monthBounds(monthKey)
        val sums = mutableMapOf<PaymentMethod, Pair<Long, Int>>()
        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
            if (tx.categoryId in AccountingEngine.TRANSFER_ONLY_CATEGORIES) continue // as in the monthly cash flow
            if (tx.type != TransactionType.EXPENSE.name) continue
            val method = runCatching { PaymentMethod.valueOf(tx.paymentMethod) }
                .getOrDefault(PaymentMethod.OTHER)
            val prev = sums[method] ?: (0L to 0)
            sums[method] = (prev.first + tx.amountPaise) to (prev.second + 1)
        }
        return sums.entries
            .sortedByDescending { it.value.first }
            .map { PaymentMethodBreakdownItem(it.key, it.value.first, it.value.second) }
    }

    fun multiMonthTrend(
        anchorMonthKey: String,
        monthsBack: Int,
        transactions: List<TransactionEntity>
    ): List<MonthlyCashFlowSummary> {
        return (monthsBack - 1 downTo 0).map { back ->
            val key = DateUtils.shiftMonthKey(anchorMonthKey, -back)
            AccountingEngine.computeMonthlyCashFlow(key, transactions)
        }
    }

    fun netWorthHistory(
        anchorMonthKey: String,
        monthsCount: Int,
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        investments: List<com.example.data.local.entity.InvestmentEntity> = emptyList(),
        personDebts: List<com.example.data.local.entity.PersonDebtEntity> = emptyList(),
        splitup: SplitupTotals = SplitupTotals(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<NetWorthPoint> {
        val currentSnapshot = InvestmentEngine.computeNetWorthBreakdown(
            accounts = accounts,
            cards = cards,
            loans = loans,
            transactions = transactions,
            investments = investments,
            personDebts = personDebts,
            splitup = splitup
        )
        // Reconstruct trailing monthly trajectory backward strictly from confirmed monthly cash-flow savings.
        // Does NOT invent synthetic loan principal burn rates (liabilities held at current verified snapshot).
        val points = mutableListOf<NetWorthPoint>()
        var rollingAssets = currentSnapshot.totalAssetsPaise
        val liabilities = currentSnapshot.totalLiabilitiesPaise
        // The snapshot is today's. Looking at an earlier month, everything since then comes off first.
        var later = DateUtils.currentMonthKey(nowMillis)
        while (later > anchorMonthKey) {
            rollingAssets = max(0L, rollingAssets - AccountingEngine.computeMonthlyCashFlow(later, transactions).savingsPaise)
            later = DateUtils.shiftMonthKey(later, -1)
        }

        for (i in 0 until monthsCount) {
            val key = DateUtils.shiftMonthKey(anchorMonthKey, -i)
            points.add(
                NetWorthPoint(
                    label = DateUtils.formatShortMonth(key).substringBefore(" "),
                    assetsPaise = rollingAssets,
                    liabilitiesPaise = liabilities,
                    netWorthPaise = rollingAssets - liabilities,
                    monthKey = key
                )
            )
            val flow = AccountingEngine.computeMonthlyCashFlow(key, transactions)
            rollingAssets = max(0L, rollingAssets - flow.savingsPaise)
        }
        return points.reversed()
    }

    fun cashFlowForecast(
        anchorMonthKey: String,
        monthsAhead: Int,
        transactions: List<TransactionEntity>,
        loans: List<LoanEntity>,
        recurringPayments: List<RecurringPaymentEntity>,
        salaryRecords: List<SalaryRecordEntity> = emptyList()
    ): List<CashFlowForecastItem> {
        val trailing = multiMonthTrend(anchorMonthKey, 3, transactions)
        val latestSalaryInHand = salaryRecords.filter { !it.isDeleted }
            .maxByOrNull { it.effectiveDateMillis }?.actualInHandPaise ?: 0L
        val avgCreditedIncome = trailing.map { it.incomePaise }.filter { it > 0L }
            .takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0L
        val avgIncome = if (latestSalaryInHand > 0L) latestSalaryInHand else avgCreditedIncome
        val avgDiscretionary = trailing.map { it.expensePaise }.filter { it > 0L }
            .takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0L

        val activeLoans = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
        val monthlyEmiTotal = activeLoans.sumOf { it.emiAmountPaise }
        val monthlyRecurringTotal = recurringPayments
            .filter { !it.isDeleted && it.isActive && it.isConfirmed && it.type == TransactionType.EXPENSE.name }
            .filter { rec ->
                val isEmi = rec.categoryId == "cat_emi" || rec.title.contains("EMI", ignoreCase = true)
                !isEmi || activeLoans.none { kotlin.math.abs(it.emiAmountPaise - rec.amountPaise) <= 100L }
            }
            .sumOf { payment ->
                when (payment.frequency) {
                    "WEEKLY" -> payment.amountPaise * 4L
                    "QUARTERLY" -> payment.amountPaise / 3L
                    "YEARLY" -> payment.amountPaise / 12L
                    else -> payment.amountPaise
                }
            }
        val committed = monthlyEmiTotal + monthlyRecurringTotal
        val discretionaryEst = max(0L, avgDiscretionary - committed)

        return (1..monthsAhead).map { ahead ->
            val key = DateUtils.shiftMonthKey(anchorMonthKey, ahead)
            val net = avgIncome - committed - discretionaryEst
            CashFlowForecastItem(
                monthLabel = DateUtils.formatShortMonth(key),
                projectedIncomePaise = avgIncome,
                committedEmisAndBillsPaise = committed,
                estimatedDiscretionaryPaise = discretionaryEst,
                projectedNetCashFlowPaise = net
            )
        }
    }

    /**
     * Evaluates objective financial health from salary baseline (fixed in-hand after PF/deductions,
     * falling back to credited income), net monthly spending, credit card debt, running loans/EMIs,
     * and actual debt repayments — no tunable manual weight overrides.
     */
    fun evaluateFinancialHealth(
        monthKey: String,
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        budgets: List<BudgetEntity>,
        salaryRecords: List<SalaryRecordEntity> = emptyList(),
        recurringPayments: List<RecurringPaymentEntity> = emptyList(),
        splitup: SplitupTotals = SplitupTotals(),
        personDebts: List<PersonDebtEntity> = emptyList()
    ): FinancialHealthReport {
        val hasAnyRealData = accounts.any { !it.isDeleted && !it.isArchived } ||
            transactions.any { !it.isDeleted } ||
            cards.any { !it.isDeleted } ||
            loans.any { !it.isDeleted } ||
            salaryRecords.any { !it.isDeleted }
        if (!hasAnyRealData) {
            return FinancialHealthReport(
                overallScore = 0,
                gradeLabel = "Insufficient data",
                metrics = emptyList(),
                hasSalaryRecord = false,
                hasSufficientData = false
            )
        }

        val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, transactions)
        val totalLiquidAssets = accounts.filter { !it.isDeleted && !it.isArchived }
            .sumOf { AccountingEngine.computeAccountBalancePaise(it, transactions) }
            .coerceAtLeast(0L)

        val latestSalary = salaryRecords.filter { !it.isDeleted }
            .maxByOrNull { it.effectiveDateMillis }
        val trailingIncomeAvg = multiMonthTrend(monthKey, 3, transactions)
            .map { it.incomePaise }.filter { it > 0L }
            .takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0L
        val effectiveIncome = when {
            latestSalary != null && latestSalary.actualInHandPaise > 0L -> latestSalary.actualInHandPaise
            cashFlow.incomePaise > 0L -> cashFlow.incomePaise
            else -> trailingIncomeAvg
        }

        // 1. Salary vs Expenses (30% fixed weight)
        val retainedPct = if (effectiveIncome > 0L) {
            (((effectiveIncome - cashFlow.expensePaise) * 100.0) / effectiveIncome).roundToInt()
        } else 0
        val salaryVsExpenseScore = when {
            effectiveIncome <= 0L -> if (cashFlow.expensePaise == 0L) 60 else 35
            retainedPct >= 35 -> 100
            retainedPct >= 25 -> 88
            retainedPct >= 15 -> 72
            retainedPct >= 5 -> 55
            retainedPct >= 0 -> 42
            else -> (30 + (retainedPct / 4)).coerceIn(10, 30)
        }

        // 2. Running Loans & EMIs vs Salary (25% fixed weight)
        val activeLoans = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
        val loanEmis = activeLoans.sumOf { it.emiAmountPaise }
        val recurringEmis = recurringPayments.filter { rec ->
            !rec.isDeleted && rec.isActive && rec.isConfirmed &&
                (rec.categoryId == "cat_emi" || rec.title.contains("EMI", ignoreCase = true)) &&
                activeLoans.none { kotlin.math.abs(it.emiAmountPaise - rec.amountPaise) <= 100L }
        }.sumOf { rec ->
            when (rec.frequency) {
                "WEEKLY" -> rec.amountPaise * 4L
                "QUARTERLY" -> rec.amountPaise / 3L
                "YEARLY" -> rec.amountPaise / 12L
                else -> rec.amountPaise
            }
        }
        val monthlyEmis = loanEmis + recurringEmis
        val totalLoanDebt = loans.filter { !it.isDeleted }
            .sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
        val dtiPercent = if (effectiveIncome > 0L) {
            ((monthlyEmis * 100.0) / effectiveIncome).roundToInt()
        } else {
            if (monthlyEmis == 0L) 0 else 65
        }
        val dtiScore = when {
            monthlyEmis == 0L -> 100
            dtiPercent <= 15 -> 95
            dtiPercent <= 25 -> 82
            dtiPercent <= 35 -> 65
            dtiPercent <= 50 -> 42
            else -> 22
        }

        // 3. Credit Card Debt & Utilization vs Salary (20% fixed weight)
        val cardSummaries = cards.filter { !it.isDeleted }
            .map { AccountingEngine.computeCreditCardSummary(it, transactions) }
        val totalLimit = cardSummaries.sumOf { it.card.creditLimitPaise }
        val totalCardDebt = cardSummaries.sumOf { it.currentOutstandingPaise }
        val utilPct = if (totalLimit > 0L) ((totalCardDebt * 100L) / totalLimit).toInt() else 0
        val utilScore = when {
            totalLimit == 0L -> if (totalCardDebt == 0L) 100 else 45
            utilPct <= 10 -> 100
            utilPct <= 30 -> 84
            utilPct <= 50 -> 58
            else -> 26
        }
        val cardDebtToSalaryPct = if (effectiveIncome > 0L) {
            ((totalCardDebt * 100L) / effectiveIncome).toInt()
        } else if (totalCardDebt == 0L) 0 else 150
        val debtCoverageScore = when {
            totalCardDebt == 0L -> 100
            cardDebtToSalaryPct <= 25 -> 90
            cardDebtToSalaryPct <= 60 -> 70
            cardDebtToSalaryPct <= 120 -> 48
            cardDebtToSalaryPct <= 200 -> 30
            else -> 15
        }
        val cardScore = if (totalCardDebt == 0L && totalLimit == 0L) {
            95
        } else {
            ((utilScore * 0.45) + (debtCoverageScore * 0.55)).roundToInt()
        }

        // 4. Repayments, Loan Progress & Discipline (15% fixed weight)
        val (monthStart, monthEnd) = DateUtils.monthBounds(monthKey)
        val ccRepaidThisMonth = transactions.filter {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.timestampMillis in monthStart..monthEnd &&
                it.type == TransactionType.TRANSFER.name &&
                (it.isCreditCardBillPayment || it.creditCardId != null)
        }.sumOf { it.amountPaise }
        val totalStatementDue = cards.filter { !it.isDeleted }.sumOf { it.statementBalancePaise }
        val cardRepayScore = if (totalStatementDue <= 0L) {
            100
        } else {
            (((ccRepaidThisMonth.toDouble() / totalStatementDue.toDouble()) * 100.0).roundToInt()).coerceIn(35, 100)
        }
        val loanProgressScore = if (activeLoans.isEmpty()) {
            95
        } else {
            val avgPaidRatio = activeLoans.map {
                (it.paidInstallments.toDouble() / it.tenureMonths.coerceAtLeast(1).toDouble())
            }.average()
            (55 + (avgPaidRatio * 45.0)).roundToInt().coerceIn(55, 100)
        }
        val activeTxs = transactions.filter { !it.isDeleted }
        val uncategorizedCount = activeTxs.count {
            it.status == TransactionStatus.CONFIRMED.name &&
                it.categoryId == null &&
                it.type != TransactionType.TRANSFER.name &&
                it.type != TransactionType.REVERSAL.name
        }
        val backlogPenalty = (uncategorizedCount.coerceAtMost(10))
        val emiRepaidThisMonth = transactions.filter {
            !it.isDeleted &&
                it.status == TransactionStatus.CONFIRMED.name &&
                it.timestampMillis in monthStart..monthEnd &&
                it.categoryId == "cat_emi"
        }.sumOf { it.amountPaise }
        val totalRepaid = ccRepaidThisMonth + emiRepaidThisMonth
        val repaymentScore = (((cardRepayScore * 0.5) + (loanProgressScore * 0.5)).roundToInt() - backlogPenalty)
            .coerceIn(25, 100)

        // 5. Emergency Cash Coverage (10% fixed weight)
        val monthlyBurn = max(cashFlow.expensePaise, monthlyEmis).coerceAtLeast(1L)
        val emergencyMonths = if (cashFlow.expensePaise > 0L || monthlyEmis > 0L) {
            totalLiquidAssets.toDouble() / monthlyBurn.toDouble()
        } else {
            if (totalLiquidAssets > 0L) 6.0 else 0.0
        }
        val emergencyScore = when {
            emergencyMonths >= 6.0 -> 100
            emergencyMonths >= 3.0 -> 80
            emergencyMonths >= 1.5 -> 58
            emergencyMonths >= 0.5 -> 35
            else -> 15
        }

        // 6. Savings vs Debt: bank + cash + money lent out, against card debt, loans left and money borrowed.
        val position = AccountingEngine.debtPosition(accounts, cards, loans, transactions, splitup, personDebts)
        val coverage = position.coveragePercent
        val savingsVsDebtScore = when {
            position.debtPaise == 0L -> 100
            coverage >= 100 -> 100
            coverage >= 60 -> 82
            coverage >= 35 -> 65
            coverage >= 15 -> 45
            coverage >= 5 -> 28
            else -> 12
        }

        val incomeSourceHint = if (latestSalary != null) "fixed in-hand salary" else "monthly credited income"
        val metrics = listOf(
            HealthMetricScore(
                id = "salary_vs_expenses",
                title = "Salary vs Expenses",
                valueLabel = if (effectiveIncome > 0L) "$retainedPct% retained" else "No income baseline",
                score = salaryVsExpenseScore,
                weightPercent = 20,
                explanation = "Confirmed monthly expenses compared against $incomeSourceHint."
            ),
            HealthMetricScore(
                id = "dti",
                title = "Loans & EMIs Burden",
                valueLabel = if (monthlyEmis == 0L) "No EMIs" else "$dtiPercent% of income",
                score = dtiScore,
                weightPercent = 20,
                explanation = "Active loans plus recurring EMIs relative to monthly income (healthy <= 25%)."
            ),
            HealthMetricScore(
                id = "credit_debt",
                title = "Credit Card Debt",
                valueLabel = if (totalCardDebt == 0L && totalLimit == 0L) {
                    "No card debt"
                } else {
                    val salaryMult = if (effectiveIncome > 0L) totalCardDebt.toDouble() / effectiveIncome.toDouble() else 0.0
                    "$utilPct% util · ${"%.1f".format(salaryMult)}x mo"
                },
                score = cardScore,
                weightPercent = 15,
                explanation = "Card outstanding against combined credit limit and monthly income."
            ),
            HealthMetricScore(
                id = "repayments",
                title = "Repayments & EMI Progress",
                valueLabel = "$repaymentScore% on track",
                score = repaymentScore,
                weightPercent = 10,
                explanation = "Card bill payments, loan EMI completion, and categorized entries."
            ),
            HealthMetricScore(
                id = "emergency_fund",
                title = "Emergency Buffer",
                valueLabel = "${(emergencyMonths * 10).roundToInt() / 10.0} mo",
                score = emergencyScore,
                weightPercent = 5,
                explanation = "Liquid account balance divided by monthly expenses & EMIs (target >= 6 mo)."
            ),
            HealthMetricScore(
                id = "savings_vs_debt",
                title = "Savings vs Debt",
                valueLabel = if (position.debtPaise == 0L) "No debt" else "$coverage% of debt covered",
                score = savingsVsDebtScore,
                weightPercent = 30,
                explanation = "Bank and cash plus money lent out, against card debt, loans left (education, CRED, card EMIs) and money borrowed."
            )
        )

        val totalWeight = metrics.sumOf { it.weightPercent }.coerceAtLeast(1)
        val weightedSum = metrics.sumOf { it.score * it.weightPercent }
        val overall = (weightedSum.toDouble() / totalWeight.toDouble()).roundToInt().coerceIn(0, 100)
        val grade = when {
            overall >= 85 -> "Excellent"
            overall >= 70 -> "Strong"
            overall >= 55 -> "Fair"
            else -> "Needs Attention"
        }
        return FinancialHealthReport(
            overallScore = overall,
            gradeLabel = grade,
            metrics = metrics,
            monthlySalaryBaselinePaise = effectiveIncome,
            monthlyExpensesPaise = cashFlow.expensePaise,
            totalCardDebtPaise = totalCardDebt,
            monthlyEmiPaise = monthlyEmis,
            totalLoanDebtPaise = totalLoanDebt,
            totalRepaidPaise = totalRepaid,
            hasSalaryRecord = latestSalary != null
        )
    }
}
