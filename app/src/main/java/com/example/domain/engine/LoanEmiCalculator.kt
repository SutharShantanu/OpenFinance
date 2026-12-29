package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.LoanEntity
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.pow

data class AmortizationRow(
    val installmentNumber: Int,
    val dueDateMillis: Long,
    val emiPaise: Long,
    val principalComponentPaise: Long,
    val interestComponentPaise: Long,
    val closingBalancePaise: Long,
    val isPaid: Boolean
)

data class EarlyRepaymentResult(
    val monthsSaved: Int,
    val interestSavedPaise: Long,
    val newCompletionDateMillis: Long
)

object LoanEmiCalculator {

    fun calculateMonthlyEmiPaise(
        principalPaise: Long,
        annualRateBps: Int,
        tenureMonths: Int
    ): Long {
        if (principalPaise <= 0L || tenureMonths <= 0) return 0L
        if (annualRateBps <= 0) return BigDecimal(principalPaise)
            .divide(BigDecimal(tenureMonths), 0, RoundingMode.HALF_UP)
            .longValueExact()
        val mc = MathContext.DECIMAL128
        val monthlyRate = BigDecimal(annualRateBps)
            .divide(BigDecimal(120_000), mc)
        val onePlusR = BigDecimal.ONE.add(monthlyRate, mc)
        val factor = onePlusR.pow(tenureMonths, mc)
        val numerator = BigDecimal(principalPaise).multiply(monthlyRate, mc).multiply(factor, mc)
        val denominator = factor.subtract(BigDecimal.ONE, mc)
        return numerator.divide(denominator, 0, RoundingMode.HALF_UP).longValueExact()
    }

    fun generateSchedule(loan: LoanEntity): List<AmortizationRow> {
        if (loan.tenureMonths <= 0 || loan.originalPrincipalPaise <= 0L) return emptyList()
        val rows = mutableListOf<AmortizationRow>()
        var remaining = loan.originalPrincipalPaise
        val monthlyRate = BigDecimal(loan.interestRateBps)
            .divide(BigDecimal(10000), 10, RoundingMode.HALF_UP)
            .divide(BigDecimal(12), 10, RoundingMode.HALF_UP)
        val emi = if (loan.emiAmountPaise > 0L) {
            loan.emiAmountPaise
        } else {
            calculateMonthlyEmiPaise(loan.originalPrincipalPaise, loan.interestRateBps, loan.tenureMonths)
        }

        for (i in 1..loan.tenureMonths) {
            if (remaining <= 0L) break
            val interest = BigDecimal(remaining)
                .multiply(monthlyRate, MathContext.DECIMAL128)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            val principalComp = if (i == loan.tenureMonths || remaining + interest <= emi) {
                remaining
            } else {
                max(0L, emi - interest)
            }
            val actualEmi = principalComp + interest
            remaining = max(0L, remaining - principalComp)
            rows.add(
                AmortizationRow(
                    installmentNumber = i,
                    dueDateMillis = loan.installmentDate(i),
                    emiPaise = actualEmi,
                    principalComponentPaise = principalComp,
                    interestComponentPaise = interest,
                    closingBalancePaise = remaining,
                    isPaid = loan.isInstallmentPaid(i)
                )
            )
        }
        return rows
    }

    fun estimatedOutstandingPaise(loan: LoanEntity): Long {
        val schedule = generateSchedule(loan)
        if (schedule.isEmpty()) return loan.originalPrincipalPaise
        if (loan.paidInstallments <= 0) return loan.originalPrincipalPaise
        return (loan.originalPrincipalPaise - schedule.filter { it.isPaid }.sumOf { it.principalComponentPaise }).coerceAtLeast(0L)
    }

    fun effectiveOutstandingPaise(loan: LoanEntity): Long {
        var balance = loan.verifiedOutstandingPaise ?: return estimatedOutstandingPaise(loan)
        val payments = loan.installmentPayments ?: return balance
        val asOf = loan.verifiedAsOfMillis ?: loan.updatedAt
        // A lender balance already includes every payment before the snapshot.
        for (tx in payments.values.filter { it.timestampMillis >= asOf }.sortedBy { it.timestampMillis }) {
            val interest = BigDecimal(balance).multiply(BigDecimal(loan.interestRateBps))
                .divide(BigDecimal(120_000), 0, RoundingMode.HALF_UP).longValueExact()
            balance = (balance - (tx.amountPaise - interest).coerceAtLeast(0L)).coerceAtLeast(0L)
        }
        return balance
    }

    fun totalInterestRemainingPaise(loan: LoanEntity): Long {
        return generateSchedule(loan)
            .filter { !it.isPaid }
            .sumOf { it.interestComponentPaise }
    }

    fun completionDateMillis(loan: LoanEntity): Long {
        return DateUtils.addMonths(loan.startDateMillis, max(0, loan.tenureMonths - 1))
    }

    /**
     * Returns the principal component (in paise) of the next EMI based on either the lender-verified
     * outstanding balance (if set) or the amortization schedule.
     */
    fun nextInstallmentPrincipalPaise(loan: LoanEntity): Long {
        val verified = loan.verifiedOutstandingPaise
        if (verified != null) {
            if (verified <= 0L) return 0L
            val monthlyRate = BigDecimal(loan.interestRateBps)
                .divide(BigDecimal(10000), 10, RoundingMode.HALF_UP)
                .divide(BigDecimal(12), 10, RoundingMode.HALF_UP)
            val interest = BigDecimal(verified)
                .multiply(monthlyRate, MathContext.DECIMAL128)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            val emi = if (loan.emiAmountPaise > 0L) {
                loan.emiAmountPaise
            } else {
                calculateMonthlyEmiPaise(loan.originalPrincipalPaise, loan.interestRateBps, loan.tenureMonths)
            }
            return minOf(verified, max(0L, emi - interest))
        }
        return generateSchedule(loan).getOrNull(loan.paidInstallments)?.principalComponentPaise ?: 0L
    }

    fun simulateEarlyRepayment(
        loan: LoanEntity,
        extraMonthlyPaise: Long,
        lumpSumPrepaymentPaise: Long
    ): EarlyRepaymentResult {
        val outstanding = effectiveOutstandingPaise(loan)
        val remainingMonths = max(1, loan.tenureMonths - loan.paidInstallments)
        val baselineInterest = totalInterestRemainingPaise(loan)

        var bal = max(0L, outstanding - max(0L, lumpSumPrepaymentPaise))
        val monthlyRate = BigDecimal(loan.interestRateBps)
            .divide(BigDecimal(10000), 10, RoundingMode.HALF_UP)
            .divide(BigDecimal(12), 10, RoundingMode.HALF_UP)
        val newMonthlyPay = max(1L, loan.emiAmountPaise + max(0L, extraMonthlyPaise))

        var months = 0
        var newInterest = 0L
        while (bal > 0L && months < 600) {
            months++
            val interest = BigDecimal(bal)
                .multiply(monthlyRate, MathContext.DECIMAL128)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            if (newMonthlyPay <= interest) {
                // Payment does not exceed monthly interest; cannot amortize further
                newInterest = baselineInterest
                months = remainingMonths
                break
            }
            newInterest += interest
            val principal = minOf(bal, newMonthlyPay - interest)
            bal = max(0L, bal - principal)
        }

        return EarlyRepaymentResult(
            monthsSaved = max(0, remainingMonths - months),
            interestSavedPaise = max(0L, baselineInterest - newInterest),
            newCompletionDateMillis = DateUtils.addMonths(System.currentTimeMillis(), months)
        )
    }
}
