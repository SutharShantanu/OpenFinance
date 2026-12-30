package com.example.domain.engine

import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import java.util.Calendar
import kotlin.math.abs

enum class ReconciliationStatus(val label: String) {
    EXACT_MATCH("Reconciled"),
    MULTIPLE_CREDITS_MATCHED("Matched (split credits)"),
    PARTIAL_CREDIT("Partial credit"),
    SHORTFALL("Shortfall"),
    OVERPAID("Overpaid"),
    DELAYED("Delayed credit"),
    PENDING_CREDIT("Awaiting credit"),
    NO_REFERENCE("No reference")
}

data class SalaryPeriodReconciliation(
    val monthKey: String,
    val expectedGrossPaise: Long?,
    val expectedDeductionsPaise: Long?,
    val expectedNetPaise: Long?,
    val payslipGrossPaise: Long?,
    val payslipDeductionsPaise: Long?,
    val payslipNetPaise: Long?,
    val actualBankTotalPaise: Long,
    val bonusAndReimbursementPaise: Long,
    val matchedTransactionIds: List<String>,
    val matchedAccountIds: Set<String>,
    val earliestCreditMillis: Long?,
    val latestCreditMillis: Long?,
    val status: ReconciliationStatus,
    val discrepancyPaise: Long,
    val discrepancyReason: String?
) {
    val isReconciled: Boolean
        get() = status == ReconciliationStatus.EXACT_MATCH ||
            status == ReconciliationStatus.MULTIPLE_CREDITS_MATCHED

    val distinctAccountCount: Int get() = matchedAccountIds.size
}

/**
 * Repeatable, idempotent salary reconciliation engine comparing:
 *   Expected salary vs Payslip (gross, deductions, net) vs Actual bank credit(s).
 * Never mutates the database or creates duplicate transactions.
 */
object SalaryReconciliationEngine {

    private const val DELAY_THRESHOLD_MILLIS = 5L * 86_400_000L

    fun reconcilePeriod(
        monthKey: String,
        expectedGrossPaise: Long?,
        expectedDeductionsPaise: Long?,
        expectedNetPaise: Long?,
        payslipGrossPaise: Long?,
        payslipDeductionsPaise: Long?,
        payslipNetPaise: Long?,
        bankSalaryCredits: List<TransactionEntity>,
        bonusOrReimbursementCredits: List<TransactionEntity> = emptyList(),
        expectedPayDateMillis: Long? = null
    ): SalaryPeriodReconciliation {
        val validCredits = bankSalaryCredits
            .filter { !it.isDeleted && it.type == TransactionType.INCOME.name && it.amountPaise > 0L }
            .distinctBy { it.id }

        val validBonus = bonusOrReimbursementCredits
            .filter { !it.isDeleted && it.type == TransactionType.INCOME.name && it.amountPaise > 0L }
            .distinctBy { it.id }

        val actualTotal = validCredits.sumOf { it.amountPaise }
        val bonusTotal = validBonus.sumOf { it.amountPaise }
        val accountIds = validCredits.mapNotNull { it.accountId?.takeIf(String::isNotBlank) }.toSet()
        val earliest = validCredits.minOfOrNull { it.timestampMillis }
        val latest = validCredits.maxOfOrNull { it.timestampMillis }

        val referenceNet = payslipNetPaise ?: expectedNetPaise
        val referenceLabel = if (payslipNetPaise != null) "payslip net" else "expected net"

        if (referenceNet == null || referenceNet <= 0L) {
            return SalaryPeriodReconciliation(
                monthKey = monthKey,
                expectedGrossPaise = expectedGrossPaise,
                expectedDeductionsPaise = expectedDeductionsPaise,
                expectedNetPaise = expectedNetPaise,
                payslipGrossPaise = payslipGrossPaise,
                payslipDeductionsPaise = payslipDeductionsPaise,
                payslipNetPaise = payslipNetPaise,
                actualBankTotalPaise = actualTotal,
                bonusAndReimbursementPaise = bonusTotal,
                matchedTransactionIds = validCredits.map { it.id },
                matchedAccountIds = accountIds,
                earliestCreditMillis = earliest,
                latestCreditMillis = latest,
                status = if (actualTotal > 0L) ReconciliationStatus.NO_REFERENCE else ReconciliationStatus.PENDING_CREDIT,
                discrepancyPaise = 0L,
                discrepancyReason = if (actualTotal > 0L) "No salary record or payslip net to compare against." else null
            )
        }

        val discrepancy = actualTotal - referenceNet
        val isDelayed = expectedPayDateMillis != null && earliest != null &&
            earliest - expectedPayDateMillis > DELAY_THRESHOLD_MILLIS

        val (status, reason) = when {
            actualTotal == 0L -> ReconciliationStatus.PENDING_CREDIT to "No matching bank credit recorded for $monthKey."
            discrepancy == 0L && validCredits.size > 1 -> {
                val acctSuffix = if (accountIds.size > 1) " across ${accountIds.size} accounts" else ""
                ReconciliationStatus.MULTIPLE_CREDITS_MATCHED to
                    "Matched $referenceLabel via ${validCredits.size} credits$acctSuffix."
            }
            discrepancy == 0L && isDelayed -> ReconciliationStatus.DELAYED to
                "Amount matches $referenceLabel, but credited more than 5 days after expected payday."
            discrepancy == 0L -> ReconciliationStatus.EXACT_MATCH to null
            discrepancy < 0L && validCredits.size >= 1 && abs(discrepancy) < referenceNet -> {
                val partialHint = if (actualTotal * 100L / referenceNet <= 85L) {
                    ReconciliationStatus.PARTIAL_CREDIT
                } else {
                    ReconciliationStatus.SHORTFALL
                }
                partialHint to "Bank credit is ${abs(discrepancy) / 100} INR less than $referenceLabel (check TDS/deductions or pending split credit)."
            }
            discrepancy > 0L -> ReconciliationStatus.OVERPAID to
                "Bank credit is ${discrepancy / 100} INR more than $referenceLabel (possible bonus, arrear, or reimbursement bundled in credit)."
            else -> ReconciliationStatus.SHORTFALL to "Bank credit does not match $referenceLabel."
        }

        // Check internal payslip math mismatch if both gross & deductions exist.
        val slipMathReason = if (payslipGrossPaise != null && payslipDeductionsPaise != null && payslipNetPaise != null) {
            val expectedSlipNet = (payslipGrossPaise - payslipDeductionsPaise).coerceAtLeast(0L)
            if (expectedSlipNet != payslipNetPaise) {
                "Note: payslip gross minus deductions differs from payslip net by ${abs(payslipNetPaise - expectedSlipNet) / 100} INR."
            } else null
        } else null

        val combinedReason = listOfNotNull(reason, slipMathReason).joinToString(" ").ifBlank { null }

        return SalaryPeriodReconciliation(
            monthKey = monthKey,
            expectedGrossPaise = expectedGrossPaise,
            expectedDeductionsPaise = expectedDeductionsPaise,
            expectedNetPaise = expectedNetPaise,
            payslipGrossPaise = payslipGrossPaise,
            payslipDeductionsPaise = payslipDeductionsPaise,
            payslipNetPaise = payslipNetPaise,
            actualBankTotalPaise = actualTotal,
            bonusAndReimbursementPaise = bonusTotal,
            matchedTransactionIds = validCredits.map { it.id },
            matchedAccountIds = accountIds,
            earliestCreditMillis = earliest,
            latestCreditMillis = latest,
            status = status,
            discrepancyPaise = discrepancy,
            discrepancyReason = combinedReason
        )
    }

    /** Expected pay date on [payDayOfMonth], in the month after [workedMonthKey] or, with [sameMonth], in that month. */
    fun expectedPayDateMillis(workedMonthKey: String, payDayOfMonth: Int, sameMonth: Boolean = false): Long? = runCatching {
        val parts = workedMonthKey.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt() - 1
        Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            if (!sameMonth) add(Calendar.MONTH, 1)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, payDayOfMonth.coerceIn(1, maxDay))
            set(Calendar.HOUR_OF_DAY, 12)
        }.timeInMillis
    }.getOrNull()
}
