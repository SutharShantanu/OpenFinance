package com.example.ui.screens.salary

import com.example.core.util.DateUtils
import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.FinancialYear
import com.example.domain.engine.PaySchedule
import com.example.domain.engine.ReconciliationStatus
import com.example.domain.engine.SalaryPeriodReconciliation
import com.example.platform.drive.SalarySlip
import kotlin.math.abs

/** One month worked: its payslip, bank credits and the salary setup that applied. When its salary arrives is set per salary record. */
internal data class SalaryMonth(
    val rec: SalaryPeriodReconciliation,
    val slip: PayslipRecordEntity?,
    val driveSlip: SalarySlip?,
    val record: SalaryRecordEntity?,
    val credits: List<TransactionEntity>,
    /** More payslips for the same month, such as from a second employer. Only [slip] is compared with the bank. */
    val otherSlips: List<PayslipRecordEntity> = emptyList()
) {
    val key: String get() = rec.monthKey
    val hasSlip: Boolean get() = slip != null || driveSlip != null
    val grossPaise: Long? get() = rec.payslipGrossPaise ?: rec.expectedGrossPaise
    val netPaise: Long? get() = rec.payslipNetPaise ?: rec.actualBankTotalPaise.takeIf { it > 0L }
    val deductionsPaise: Long?
        get() = slip?.totalDeductionsPaise
            ?: rec.payslipGrossPaise?.let { g -> rec.payslipNetPaise?.let { n -> (g - n).takeIf { it >= 0L } } }
            ?: rec.expectedDeductionsPaise

    /** The salary setup stands in only for a month without a payslip; a payslip that omits a figure stays without it. */
    private val setup: SalaryRecordEntity? get() = record.takeIf { !hasSlip }
    val employeeEpfPaise: Long? get() = slip?.employeeEpfPaise ?: driveSlip?.pfPaise ?: setup?.employeeEpf()?.takeIf { it > 0L }
    val employerEpfPaise: Long? get() = slip?.employerEpfPaise ?: setup?.employerEpfPaise?.takeIf { it > 0L }
    val epsPaise: Long? get() = slip?.epsPaise ?: setup?.epsPaise?.takeIf { it > 0L }

    /** The user accepted this month's difference, and nothing changed since. */
    val confirmed: Boolean get() = !rec.isReconciled && slip != null && slip.reconciliationStatus == confirmationOf(rec)
    val needsReview: Boolean get() = !rec.isReconciled && !confirmed
}

internal fun SalaryRecordEntity.employeeEpf(): Long = if (employeeEpfPaise > 0L) employeeEpfPaise else pfContributionPaise

/** Ties a confirmation to the exact status and difference, so a later change asks again. */
internal fun confirmationOf(rec: SalaryPeriodReconciliation): String = "CONFIRMED_${rec.status.name}_${rec.discrepancyPaise}"

internal fun salaryMonths(
    reconciliations: List<SalaryPeriodReconciliation>,
    slips: List<PayslipRecordEntity>,
    driveSlips: List<SalarySlip>,
    records: List<SalaryRecordEntity>,
    transactions: List<TransactionEntity>
): List<SalaryMonth> {
    val slipByMonth = slips.filter { !it.isDeleted }.groupBy { it.monthKey }
    val driveByMonth = driveSlips.associateBy { it.monthKey }
    val txById = transactions.associateBy { it.id }
    val active = records.filter { !it.isDeleted && !it.isArchived }.sortedBy { it.effectiveDateMillis }
    return reconciliations.sortedByDescending { it.monthKey }.map { rec ->
        SalaryMonth(
            rec = rec,
            slip = slipByMonth[rec.monthKey]?.first(),
            driveSlip = driveByMonth[rec.monthKey],
            record = active.lastOrNull { DateUtils.monthKeyFromMillis(it.effectiveDateMillis) <= rec.monthKey } ?: active.lastOrNull(),
            otherSlips = slipByMonth[rec.monthKey].orEmpty().drop(1),
            credits = rec.matchedTransactionIds.mapNotNull(txById::get).sortedBy { it.timestampMillis }
        )
    }
}

internal data class YearTotals(val net: Long, val gross: Long, val deductions: Long, val slips: Int, val months: Int)

/** Adds up what payslips and bank credits show. Months with neither add nothing. */
internal fun yearTotals(fy: FinancialYear, months: List<SalaryMonth>): YearTotals {
    val inYear = months.filter { it.key in fy }
    return YearTotals(
        net = inYear.sumOf { it.netPaise ?: 0L },
        gross = inYear.sumOf { it.rec.payslipGrossPaise ?: 0L },
        deductions = inYear.filter { it.hasSlip }.sumOf { it.deductionsPaise ?: 0L },
        slips = inYear.count { it.hasSlip },
        months = inYear.size
    )
}

/**
 * Bank credits the user could file as this month's salary: income near the pay date and within a fifth of the
 * expected amount that isn't counted for any month yet. Only a suggestion; nothing changes until the user picks one.
 */
internal fun salaryCreditCandidates(month: SalaryMonth, transactions: List<TransactionEntity>, alreadyCounted: Set<String>, schedule: PaySchedule = PaySchedule()): List<TransactionEntity> {
    val target = month.rec.payslipNetPaise ?: month.rec.expectedNetPaise ?: return emptyList()
    val due = schedule.expectedPayDateMillis(month.key) ?: return emptyList()
    val day = 86_400_000L
    return transactions.filter {
        !it.isDeleted && it.type == TransactionType.INCOME.name && it.id !in alreadyCounted && it.categoryId != "cat_salary" &&
            it.timestampMillis in (due - 10 * day)..(due + 25 * day) && abs(it.amountPaise - target) <= target / 5
    }.sortedBy { abs(it.amountPaise - target) }
}

/** Why the app put this month in its state, in words. */
internal fun explain(month: SalaryMonth, masked: Boolean, schedule: PaySchedule = PaySchedule()): String {
    val rec = month.rec
    val reference = if (rec.payslipNetPaise != null) "the payslip" else "your salary setup"
    val gap = MoneyFormatter.formatPaise(abs(rec.discrepancyPaise), masked)
    val credits = if (month.credits.size == 1) "one bank credit" else "${month.credits.size} bank credits"
    val main = when (rec.status) {
        ReconciliationStatus.EXACT_MATCH -> "One bank credit equals the amount in $reference."
        ReconciliationStatus.MULTIPLE_CREDITS_MATCHED -> "${month.credits.size} bank credits together equal the amount in $reference."
        ReconciliationStatus.PARTIAL_CREDIT -> "Only part of the pay has arrived: $credits, $gap less than $reference."
        ReconciliationStatus.SHORTFALL -> "The credit is $gap less than $reference. A deduction or a second payment could explain it."
        ReconciliationStatus.OVERPAID -> "The credit is $gap more than $reference. A bonus, arrears or a reimbursement could be included."
        ReconciliationStatus.DELAYED -> "The amount equals $reference, but it arrived more than 5 days after payday."
        ReconciliationStatus.PENDING_CREDIT -> "No bank credit is filed as salary for this month yet."
        ReconciliationStatus.NO_REFERENCE -> "There is a credit, but no payslip or salary setup to compare it with."
    }
    return "$main Credits count when they are filed under Salary, or arrive unfiled ${schedule.describe(month.key)}."
}

internal fun monthName(key: String): String = DateUtils.formatMonthLabel(key)

internal fun creditDate(tx: TransactionEntity): String = DateUtils.formatShortDate(tx.timestampMillis)

/** Shown instead of the stored digits: only the last two, to recognise the account. */
internal fun maskedUan(lastFour: String?): String = if (lastFour?.length == 4) "•••• •••• ••${lastFour.takeLast(2)}" else "Not added"
