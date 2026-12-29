package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.max

data class SavingsGoalProjection(
    val goalId: String,
    val targetPaise: Long,
    val savedPaise: Long,
    val remainingPaise: Long,
    val progressPercent: Int,
    val isCompleted: Boolean,
    val monthsRemaining: Int,
    val requiredMonthlyContributionPaise: Long,
    val projectedShortfallPaise: Long,
    val estimatedCompletionDateMillis: Long?,
    val isEstimate: Boolean = true
)

data class AccountVirtualAllocation(
    val accountId: String,
    val ledgerBalancePaise: Long,
    val allocatedToGoalsPaise: Long,
    val unallocatedAvailablePaise: Long
)

/**
 * Pure-domain Savings Goals Engine.
 * INVARIANT: Savings goals are virtual envelopes over existing assets and NEVER add extra net-worth assets.
 */
object SavingsGoalsEngine {

    fun evaluateGoal(
        goal: SavingsGoalEntity,
        assumedMonthlyContributionPaise: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): SavingsGoalProjection {
        val target = max(0L, goal.targetAmountPaise)
        val saved = max(0L, goal.savedAmountPaise)
        val remaining = max(0L, target - saved)
        val progress = if (target > 0L) {
            BigDecimal(saved)
                .multiply(BigDecimal(100))
                .divide(BigDecimal(target), 0, RoundingMode.HALF_UP)
                .toInt()
                .coerceIn(0, 100)
        } else 0

        val isDone = target > 0L && saved >= target
        val monthsLeft = if (goal.deadlineMillis <= nowMillis) 0
        else max(1, ((goal.deadlineMillis - nowMillis) / (30L * DAY_MILLIS)).toInt())

        val requiredMonthly = when {
            isDone -> 0L
            monthsLeft <= 0 -> remaining
            else -> BigDecimal(remaining)
                .divide(BigDecimal(monthsLeft), 0, RoundingMode.CEILING)
                .longValueExact()
        }

        val projectedAtDeadline = if (monthsLeft > 0) {
            saved + max(0L, assumedMonthlyContributionPaise) * monthsLeft
        } else saved
        val shortfall = max(0L, target - projectedAtDeadline)

        val estCompletion = when {
            isDone -> goal.completedAtMillis ?: nowMillis
            assumedMonthlyContributionPaise > 0L -> {
                val neededMonths = BigDecimal(remaining)
                    .divide(BigDecimal(assumedMonthlyContributionPaise), 0, RoundingMode.CEILING)
                    .toInt()
                DateUtils.addMonths(nowMillis, neededMonths)
            }
            else -> null
        }

        return SavingsGoalProjection(
            goalId = goal.id,
            targetPaise = target,
            savedPaise = saved,
            remainingPaise = remaining,
            progressPercent = progress,
            isCompleted = isDone,
            monthsRemaining = monthsLeft,
            requiredMonthlyContributionPaise = requiredMonthly,
            projectedShortfallPaise = shortfall,
            estimatedCompletionDateMillis = estCompletion,
            isEstimate = !isDone
        )
    }

    /**
     * Distinguishes virtually allocated goal funds from unallocated available cash
     * on an account without mutating ledger balances or inflating net worth.
     */
    fun computeVirtualAllocation(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        allocatedToGoalsPaise: Long
    ): AccountVirtualAllocation {
        val ledgerBal = AccountingEngine.computeAccountBalancePaise(account, transactions)
        val allocated = allocatedToGoalsPaise.coerceAtLeast(0L)
        return AccountVirtualAllocation(
            accountId = account.id,
            ledgerBalancePaise = ledgerBal,
            allocatedToGoalsPaise = allocated,
            unallocatedAvailablePaise = ledgerBal - allocated
        )
    }
}
