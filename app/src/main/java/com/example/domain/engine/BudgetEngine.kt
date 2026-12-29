package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.UUID
import kotlin.math.max

enum class BudgetRolloverMode {
    NONE,
    POSITIVE_ONLY,
    POSITIVE_AND_OVERSPEND
}

data class BudgetEvaluation(
    val budget: BudgetEntity,
    val effectiveLimitPaise: Long,
    val actualSpentPaise: Long,
    val remainingPaise: Long,
    val consumedPercent: Int,
    val isOverspent: Boolean,
    val dailyPacePaise: Long,
    val projectedPeriodEndSpentPaise: Long,
    val isProjectionEstimate: Boolean = true,
    val triggeredThresholds: List<Int>
)

/**
 * Pure-domain Budget Engine with exact integer-paise math, rollover carry-forward,
 * spending pace, projected period-end estimates, and alert deduplication keys.
 */
object BudgetEngine {

    /**
     * Evaluates a budget against confirmed transactions in its period.
     * Excludes transfers, credit-card bill repayments, reversed, and pending transactions
     * via [AccountingEngine.computeMonthlyBudgetSpentPaise].
     */
    fun evaluateBudget(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        splits: List<TransactionSplitEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): BudgetEvaluation {
        val (startMillis, endMillis) = DateUtils.monthBounds(budget.monthKey)
        val periodTxs = transactions.filter { it.timestampMillis in startMillis..endMillis }
        val txById = transactions.associateBy { it.id }

        val actualSpent = AccountingEngine.computeMonthlyBudgetSpentPaise(
            budget = budget,
            monthTransactions = periodTxs,
            txById = txById,
            splits = splits
        )
        val effectiveLimit = max(0L, budget.limitPaise + budget.rolloverCarriedPaise)
        val remaining = effectiveLimit - actualSpent
        val consumedPct = if (effectiveLimit > 0L) {
            BigDecimal(actualSpent)
                .multiply(BigDecimal(100))
                .divide(BigDecimal(effectiveLimit), 0, RoundingMode.HALF_UP)
                .toInt()
        } else if (actualSpent > 0L) 100 else 0

        val totalDays = max(1L, ((endMillis - startMillis) / DAY_MILLIS) + 1L)
        val elapsedDays = when {
            nowMillis < startMillis -> 1L
            nowMillis > endMillis -> totalDays
            else -> max(1L, ((nowMillis - startMillis) / DAY_MILLIS) + 1L)
        }
        val dailyPace = actualSpent / elapsedDays
        val projectedEnd = if (nowMillis > endMillis) actualSpent else dailyPace * totalDays

        val triggered = buildList {
            if (budget.alert50 && consumedPct >= 50) add(50)
            if (budget.alert75 && consumedPct >= 75) add(75)
            if (budget.alert90 && consumedPct >= 90) add(90)
            if (budget.alert100 && consumedPct >= 100) add(100)
        }

        return BudgetEvaluation(
            budget = budget,
            effectiveLimitPaise = effectiveLimit,
            actualSpentPaise = actualSpent,
            remainingPaise = remaining,
            consumedPercent = consumedPct,
            isOverspent = actualSpent > effectiveLimit,
            dailyPacePaise = dailyPace,
            projectedPeriodEndSpentPaise = projectedEnd,
            isProjectionEstimate = true,
            triggeredThresholds = triggered
        )
    }

    /** Computes next period's carry-forward amount based on [mode]. */
    fun computeRolloverCarryForwardPaise(
        effectiveLimitPaise: Long,
        actualSpentPaise: Long,
        mode: BudgetRolloverMode
    ): Long {
        val diff = effectiveLimitPaise - actualSpentPaise
        return when (mode) {
            BudgetRolloverMode.NONE -> 0L
            BudgetRolloverMode.POSITIVE_ONLY -> diff.coerceAtLeast(0L)
            BudgetRolloverMode.POSITIVE_AND_OVERSPEND -> diff
        }
    }

    /** Duplicates a budget into [targetMonthKey] with optional rollover carry-forward. */
    fun duplicateForPeriod(
        source: BudgetEntity,
        targetMonthKey: String,
        rolloverCarriedPaise: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): BudgetEntity = source.copy(
        id = UUID.randomUUID().toString(),
        monthKey = targetMonthKey,
        rolloverCarriedPaise = rolloverCarriedPaise,
        createdAt = nowMillis,
        updatedAt = nowMillis,
        revision = 1,
        isDeleted = false
    )

    /** Deterministic alert deduplication key for a budget threshold in a period. */
    fun alertKey(budgetId: String, monthKey: String, thresholdPercent: Int): String =
        "budget:$budgetId:$monthKey:$thresholdPercent"

    /** Next month key (yyyy-MM) helper safe across year boundaries. */
    fun nextMonthKey(monthKey: String): String {
        val (start, _) = DateUtils.monthBounds(monthKey)
        val cal = Calendar.getInstance().apply {
            timeInMillis = start
            add(Calendar.MONTH, 1)
        }
        return DateUtils.currentMonthKey(cal.timeInMillis)
    }
}
