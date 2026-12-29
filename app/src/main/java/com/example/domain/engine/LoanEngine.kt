package com.example.domain.engine

import com.example.data.local.entity.LoanEntity
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.max

enum class LoanStatus(val label: String) {
    ACTIVE("Active"),
    OVERDUE("Overdue"),
    CLOSED("Closed"),
    FORECLOSED("Foreclosed")
}

data class LoanPrepaymentPlan(
    val outstandingBeforePaise: Long,
    val prepaymentPrincipalPaise: Long,
    val outstandingAfterPaise: Long,
    val remainingTenureMonths: Int,
    val updatedSchedule: List<AmortizationRow>,
    val estimatedInterestSavedPaise: Long
)

data class LoanInterestComparison(
    val estimatedTotalInterestPaise: Long,
    val paidInterestToDatePaise: Long,
    val remainingInterestPaise: Long
)

/**
 * Pure-domain Loan Lifecycle Engine using exact integer paise & BigDecimal arithmetic.
 * Never modifies previously recorded payment history when recalculating schedules after prepayments.
 */
object LoanEngine {

    /** Returns installment numbers whose due date has passed and are not marked paid. */
    fun overdueInstallments(loan: LoanEntity, nowMillis: Long = System.currentTimeMillis()): List<Int> {
        if (loan.status == LoanStatus.CLOSED.name || loan.status == LoanStatus.FORECLOSED.name) {
            return emptyList()
        }
        return (1..loan.tenureMonths).filter { number ->
            !loan.isInstallmentPaid(number) && loan.installmentDate(number) < nowMillis
        }
    }

    /** Derives the effective lifecycle status for display and overdue alerting. */
    fun resolveStatus(loan: LoanEntity, nowMillis: Long = System.currentTimeMillis()): LoanStatus {
        val outstanding = LoanEmiCalculator.effectiveOutstandingPaise(loan)
        return when {
            loan.status == LoanStatus.FORECLOSED.name -> LoanStatus.FORECLOSED
            loan.status == LoanStatus.CLOSED.name || outstanding <= 0L || loan.paidInstallments >= loan.tenureMonths ->
                LoanStatus.CLOSED
            overdueInstallments(loan, nowMillis).isNotEmpty() -> LoanStatus.OVERDUE
            else -> LoanStatus.ACTIVE
        }
    }

    /**
     * Computes an updated repayment plan after a partial principal prepayment without altering
     * already-recorded installments.
     */
    fun planPartialPrepayment(
        loan: LoanEntity,
        prepaymentPaise: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): LoanPrepaymentPlan {
        require(prepaymentPaise > 0L) { "Prepayment amount must be positive." }
        val before = LoanEmiCalculator.effectiveOutstandingPaise(loan)
        require(prepaymentPaise <= before) { "Prepayment cannot exceed outstanding principal ($before paise)." }
        val after = max(0L, before - prepaymentPaise)
        val remainingMonths = max(0, loan.tenureMonths - loan.paidInstallments)
        val baselineRemainingInterest = LoanEmiCalculator.totalInterestRemainingPaise(loan)

        val updatedSchedule = mutableListOf<AmortizationRow>()
        var bal = after
        var newInterest = 0L
        val monthlyRate = BigDecimal(loan.interestRateBps)
            .divide(BigDecimal(10000), 12, RoundingMode.HALF_UP)
            .divide(BigDecimal(12), 12, RoundingMode.HALF_UP)
        val emi = if (loan.emiAmountPaise > 0L) {
            loan.emiAmountPaise
        } else {
            LoanEmiCalculator.calculateMonthlyEmiPaise(loan.originalPrincipalPaise, loan.interestRateBps, loan.tenureMonths)
        }

        var idx = 0
        while (bal > 0L && idx < remainingMonths.coerceAtLeast(1) + 60) {
            idx++
            val interest = BigDecimal(bal)
                .multiply(monthlyRate, MathContext.DECIMAL128)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            val principalComp = if (bal + interest <= emi || idx == remainingMonths && remainingMonths > 0 && bal <= emi - interest) {
                bal
            } else {
                minOf(bal, max(0L, emi - interest))
            }
            if (principalComp == 0L && bal > 0L) break
            newInterest += interest
            bal = max(0L, bal - principalComp)
            updatedSchedule += AmortizationRow(
                installmentNumber = loan.paidInstallments + idx,
                dueDateMillis = loan.installmentDate((loan.paidInstallments + idx).coerceAtMost(loan.tenureMonths)),
                emiPaise = principalComp + interest,
                principalComponentPaise = principalComp,
                interestComponentPaise = interest,
                closingBalancePaise = bal,
                isPaid = false
            )
        }

        return LoanPrepaymentPlan(
            outstandingBeforePaise = before,
            prepaymentPrincipalPaise = prepaymentPaise,
            outstandingAfterPaise = after,
            remainingTenureMonths = updatedSchedule.size,
            updatedSchedule = updatedSchedule,
            estimatedInterestSavedPaise = max(0L, baselineRemainingInterest - newInterest)
        )
    }

    /** Compares full-tenure estimated interest vs interest already paid and remaining. */
    fun interestComparison(loan: LoanEntity): LoanInterestComparison {
        val schedule = LoanEmiCalculator.generateSchedule(loan)
        val estimatedTotal = schedule.sumOf { it.interestComponentPaise }
        val paidInterest = schedule.filter { it.isPaid }.sumOf { it.interestComponentPaise }
        val remaining = schedule.filter { !it.isPaid }.sumOf { it.interestComponentPaise }
        return LoanInterestComparison(
            estimatedTotalInterestPaise = estimatedTotal,
            paidInterestToDatePaise = paidInterest,
            remainingInterestPaise = remaining
        )
    }
}
