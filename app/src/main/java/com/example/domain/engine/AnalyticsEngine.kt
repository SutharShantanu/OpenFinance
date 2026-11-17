package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionEntity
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
    val netWorthPaise: Long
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
    val metrics: List<HealthMetricScore>
)

data class HealthWeightConfig(
    val savingsRateWeight: Int = 25,
    val debtToIncomeWeight: Int = 20,
    val emergencyFundWeight: Int = 20,
    val creditUtilizationWeight: Int = 15,
    val budgetAdherenceWeight: Int = 10,
    val paymentDisciplineWeight: Int = 10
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
        categories: List<CategoryEntity>
    ): List<CategoryBreakdownItem> {
        val (start, end) = DateUtils.monthBounds(monthKey)
        val categoryMap = categories.associateBy { it.id }
        val txById = transactions.filter { !it.isDeleted }.associateBy { it.id }
        val totals = mutableMapOf<String?, Long>()

        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
            if (tx.type == TransactionType.EXPENSE.name) {
                totals[tx.categoryId] = (totals[tx.categoryId] ?: 0L) + tx.amountPaise
            }
        }
        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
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
        transactions: List<TransactionEntity>
    ): List<NetWorthPoint> {
        val currentAssets = accounts.filter { !it.isDeleted && !it.isArchived }
            .sumOf { AccountingEngine.computeAccountBalancePaise(it, transactions) }
        val currentLiabilities =
            cards.filter { !it.isDeleted }.sumOf {
                AccountingEngine.computeCreditCardSummary(it, transactions).currentOutstandingPaise
            } + loans.filter { !it.isDeleted }.sumOf {
                LoanEmiCalculator.effectiveOutstandingPaise(it)
            }

        // Reconstruct trailing monthly trajectory backward from current snapshot using monthly net savings
        val points = mutableListOf<NetWorthPoint>()
        var rollingAssets = currentAssets
        val monthlyPrincipalBurn = loans.filter { !it.isDeleted }.sumOf { it.emiAmountPaise / 2L }

        for (i in 0 until monthsCount) {
            val key = DateUtils.shiftMonthKey(anchorMonthKey, -i)
            val liabilitiesAtPoint = currentLiabilities + (i * monthlyPrincipalBurn)
            points.add(
                NetWorthPoint(
                    label = DateUtils.formatShortMonth(key).substringBefore(" "),
                    assetsPaise = rollingAssets,
                    liabilitiesPaise = liabilitiesAtPoint,
                    netWorthPaise = rollingAssets - liabilitiesAtPoint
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
        recurringPayments: List<RecurringPaymentEntity>
    ): List<CashFlowForecastItem> {
        val trailing = multiMonthTrend(anchorMonthKey, 3, transactions)
        val avgIncome = trailing.map { it.incomePaise }.filter { it > 0L }
            .takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0L
        val avgDiscretionary = trailing.map { it.expensePaise }.filter { it > 0L }
            .takeIf { it.isNotEmpty() }?.average()?.toLong() ?: 0L

        val monthlyEmiTotal = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
            .sumOf { it.emiAmountPaise }
        val monthlyRecurringTotal = recurringPayments
            .filter { !it.isDeleted && it.isActive && it.isConfirmed && it.type == TransactionType.EXPENSE.name }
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

    fun evaluateFinancialHealth(
        monthKey: String,
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        budgets: List<BudgetEntity>,
        weights: HealthWeightConfig = HealthWeightConfig()
    ): FinancialHealthReport {
        val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, transactions)
        val totalLiquidAssets = accounts.filter { !it.isDeleted && !it.isArchived }
            .sumOf { AccountingEngine.computeAccountBalancePaise(it, transactions) }
            .coerceAtLeast(0L)

        // 1. Savings Rate
        val savingsRateScore = when {
            cashFlow.incomePaise <= 0L -> 50
            cashFlow.savingsRatePercent >= 30 -> 100
            cashFlow.savingsRatePercent >= 20 -> 85
            cashFlow.savingsRatePercent >= 10 -> 68
            cashFlow.savingsRatePercent >= 0 -> 45
            else -> 20
        }

        // 2. Debt-to-Income
        val monthlyEmis = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
            .sumOf { it.emiAmountPaise }
        val dtiPercent = if (cashFlow.incomePaise > 0L) {
            ((monthlyEmis * 100L) / cashFlow.incomePaise).toInt()
        } else {
            if (monthlyEmis == 0L) 0 else 50
        }
        val dtiScore = when {
            dtiPercent <= 15 -> 100
            dtiPercent <= 30 -> 82
            dtiPercent <= 45 -> 60
            else -> 32
        }

        // 3. Emergency Fund Coverage (months of expenses)
        val baselineExpense = max(1L, cashFlow.expensePaise)
        val emergencyMonths = if (cashFlow.expensePaise > 0L) {
            totalLiquidAssets.toDouble() / baselineExpense.toDouble()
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

        // 4. Credit Utilization
        val cardSummaries = cards.filter { !it.isDeleted }
            .map { AccountingEngine.computeCreditCardSummary(it, transactions) }
        val totalLimit = cardSummaries.sumOf { it.card.creditLimitPaise }
        val totalCardOut = cardSummaries.sumOf { it.currentOutstandingPaise }
        val utilPct = if (totalLimit > 0L) ((totalCardOut * 100L) / totalLimit).toInt() else 0
        val utilScore = when {
            totalLimit == 0L -> 90
            utilPct <= 10 -> 100
            utilPct <= 30 -> 85
            utilPct <= 50 -> 60
            else -> 28
        }

        // 5. Budget Adherence
        val monthBudgets = budgets.filter { !it.isDeleted && it.monthKey == monthKey }
        val budgetAdherencePct = if (monthBudgets.isEmpty()) {
            75
        } else {
            val (start, end) = DateUtils.monthBounds(monthKey)
            val txById = transactions.filter { !it.isDeleted }.associateBy { it.id }
            val monthTx = transactions.filter { !it.isDeleted && it.timestampMillis in start..end }
            val within = monthBudgets.count { b ->
                val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(b, monthTx, txById)
                spent <= (b.limitPaise + b.rolloverCarriedPaise)
            }
            (within * 100) / monthBudgets.size
        }

        // 6. Payment Discipline (proportion of reviewed confirmed entries + absence of pending backlog)
        val activeTxs = transactions.filter { !it.isDeleted }
        val disciplineScore = if (activeTxs.isEmpty()) {
            80
        } else {
            val reviewedCount = activeTxs.count { it.isReviewed }
            val pendingCount = activeTxs.count { it.status == TransactionStatus.PENDING.name }
            val reviewedPct = ((reviewedCount * 100.0) / activeTxs.size).roundToInt()
            val pendingPenalty = (pendingCount * 5).coerceAtMost(25)
            (reviewedPct - pendingPenalty).coerceIn(40, 100)
        }

        val metrics = listOf(
            HealthMetricScore(
                id = "savings_rate",
                title = "Savings Rate",
                valueLabel = "${cashFlow.savingsRatePercent}%",
                score = savingsRateScore,
                weightPercent = weights.savingsRateWeight,
                explanation = "Share of monthly income retained after confirmed spending."
            ),
            HealthMetricScore(
                id = "dti",
                title = "Debt-to-Income Ratio",
                valueLabel = "$dtiPercent%",
                score = dtiScore,
                weightPercent = weights.debtToIncomeWeight,
                explanation = "Monthly EMI obligations relative to monthly income (healthy <= 30%)."
            ),
            HealthMetricScore(
                id = "emergency_fund",
                title = "Emergency Fund Coverage",
                valueLabel = "${(emergencyMonths * 10).roundToInt() / 10.0} mo",
                score = emergencyScore,
                weightPercent = weights.emergencyFundWeight,
                explanation = "Liquid account balances divided by monthly spending (target >= 6 mo)."
            ),
            HealthMetricScore(
                id = "credit_util",
                title = "Credit Utilization",
                valueLabel = if (totalLimit == 0L) "No Cards" else "$utilPct%",
                score = utilScore,
                weightPercent = weights.creditUtilizationWeight,
                explanation = "Credit card outstanding divided by combined limit (ideal <= 30%)."
            ),
            HealthMetricScore(
                id = "budget_adherence",
                title = "Budget Adherence",
                valueLabel = "$budgetAdherencePct%",
                score = budgetAdherencePct,
                weightPercent = weights.budgetAdherenceWeight,
                explanation = "Percentage of active monthly budgets staying within limit."
            ),
            HealthMetricScore(
                id = "payment_discipline",
                title = "Payment Discipline",
                valueLabel = "$disciplineScore%",
                score = disciplineScore,
                weightPercent = weights.paymentDisciplineWeight,
                explanation = "Consistent account reviews and timely obligation tracking."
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
            metrics = metrics
        )
    }
}
