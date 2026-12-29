package com.example.domain.engine

import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.isSettled
import com.example.data.local.entity.remainingPaise

data class IouSummary(
    val totalReceivablePaise: Long,
    val totalPayablePaise: Long,
    val overdueCount: Int
) {
    val netPositionPaise: Long get() = totalReceivablePaise - totalPayablePaise
}

data class IouSettlementBreakdown(
    val principalAppliedPaise: Long,
    val interestOrFeePaise: Long,
    val remainingPrincipalAfterPaise: Long
)

/**
 * Pure-domain Money Lent & Borrowed (IOU) Engine.
 * INVARIANT: Money lent is a receivable (not an expense); money borrowed is a liability (not income).
 * Principal repayments never count as income or expenses; interest/fees remain separate.
 */
object IouEngine {

    fun summarize(
        debts: List<PersonDebtEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): IouSummary {
        val active = debts.filter { !it.isDeleted && !it.isSettled }
        val receivable = active
            .filter { it.direction == DebtDirection.LENT.name }
            .sumOf { it.remainingPaise }
        val payable = active
            .filter { it.direction == DebtDirection.BORROWED.name }
            .sumOf { it.remainingPaise }
        val overdue = active.count { it.dueMillis != null && it.dueMillis < nowMillis }
        return IouSummary(
            totalReceivablePaise = receivable,
            totalPayablePaise = payable,
            overdueCount = overdue
        )
    }

    /** Separates principal settlement from optional interest/fee charge. */
    fun computeSettlement(
        debt: PersonDebtEntity,
        principalRepaidPaise: Long,
        interestOrFeePaise: Long = 0L
    ): IouSettlementBreakdown {
        require(principalRepaidPaise >= 0L) { "Principal repayment cannot be negative." }
        require(interestOrFeePaise >= 0L) { "Interest/fee cannot be negative." }
        val remainingBefore = debt.remainingPaise
        val principalApplied = minOf(remainingBefore, principalRepaidPaise)
        return IouSettlementBreakdown(
            principalAppliedPaise = principalApplied,
            interestOrFeePaise = interestOrFeePaise,
            remainingPrincipalAfterPaise = (remainingBefore - principalApplied).coerceAtLeast(0L)
        )
    }
}
