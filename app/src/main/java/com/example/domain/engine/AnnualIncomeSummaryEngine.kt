package com.example.domain.engine

import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MonthlyIncomeBreakdown(
    val monthKey: String,
    val actualNetSalaryPaise: Long,
    val variableAndBonusPaise: Long,
    val reimbursementPaise: Long,
    val otherIncomePaise: Long,
    val grossFromPayslipsPaise: Long,
    val deductionsFromPayslipsPaise: Long,
    val expectedIncomePaise: Long,
    val employeeEpfPaise: Long,
    val employerEpfPaise: Long,
    val epsPaise: Long,
    val isEpfEstimated: Boolean
) {
    val totalCashReceivedPaise: Long
        get() = actualNetSalaryPaise + variableAndBonusPaise + reimbursementPaise + otherIncomePaise
}

data class AnnualIncomeSummary(
    val year: Int,
    val hasData: Boolean,
    val totalGrossSalaryPaise: Long,
    val totalNetSalaryReceivedPaise: Long,
    val totalVariableAndBonusPaise: Long,
    val totalReimbursementsPaise: Long,
    val totalOtherIncomePaise: Long,
    val totalCashReceivedPaise: Long,
    val totalExpectedPendingPaise: Long,
    val totalDeductionsPaise: Long,
    val totalEmployeeEpfPaise: Long,
    val totalEmployerEpfPaise: Long,
    val totalEpsPaise: Long,
    val hasEstimatedEpfValues: Boolean,
    val hasPayslipGrossData: Boolean,
    val monthlyBreakdown: List<MonthlyIncomeBreakdown>,
    /** Null when no prior-year data exists; never fabricated. */
    val priorYearCashReceivedPaise: Long?,
    val yoyChangePaise: Long?,
    val yoyChangeBps: Int?
)

/**
 * Builds an honest, actual-data-only Annual Income Summary without any tax/compliance logic.
 * - Employer EPF and EPS are NEVER counted as cash income received.
 * - Expected income entries are kept strictly separate from actual received cash.
 * - Empty datasets return zero totals and `hasData = false`.
 */
object AnnualIncomeSummaryEngine {

    fun buildAnnualSummary(
        year: Int,
        transactions: List<TransactionEntity>,
        payslips: List<PayslipRecordEntity>,
        incomeEntries: List<IncomeEntryEntity>,
        epfContributions: List<EpfContributionEntity>,
        includePriorYearComparison: Boolean = true
    ): AnnualIncomeSummary {
        fun calendarYear(y: Int) = (1..12).map { "%04d-%02d".format(y, it) }
        return summarize(year, calendarYear(year), calendarYear(year - 1), transactions, payslips, incomeEntries, epfContributions, includePriorYearComparison)
    }

    /**
     * April to March. Cash counts in the month it was credited, payslips and EPF in the month worked, so a
     * March salary paid in April is in the next year's cash but this year's payslips.
     */
    fun buildFinancialYearSummary(
        fy: FinancialYear,
        transactions: List<TransactionEntity>,
        payslips: List<PayslipRecordEntity>,
        incomeEntries: List<IncomeEntryEntity>,
        epfContributions: List<EpfContributionEntity>
    ): AnnualIncomeSummary = summarize(fy.startYear, fy.monthKeys, fy.previous.monthKeys, transactions, payslips, incomeEntries, epfContributions, true)

    private fun summarize(
        year: Int,
        monthKeys: List<String>,
        priorMonthKeys: List<String>,
        transactions: List<TransactionEntity>,
        payslips: List<PayslipRecordEntity>,
        incomeEntries: List<IncomeEntryEntity>,
        epfContributions: List<EpfContributionEntity>,
        includePriorYearComparison: Boolean
    ): AnnualIncomeSummary {
        val monthFmt = SimpleDateFormat("yyyy-MM", Locale.ROOT)
        val inYear = monthKeys.toSet()

        val yearIncomeTxs = transactions.filter {
            !it.isDeleted &&
                it.type == TransactionType.INCOME.name &&
                monthFmt.format(Date(it.timestampMillis)) in inYear
        }
        val yearPayslips = payslips.filter { !it.isDeleted && it.monthKey in inYear }
        val yearEntries = incomeEntries.filter {
            !it.isDeleted &&
                it.periodKey in inYear &&
                it.status != IncomeEntryStatus.CANCELLED.name
        }
        val yearEpf = epfContributions.filter { !it.isDeleted && it.monthKey in inYear }

        val txByMonth = yearIncomeTxs.groupBy { monthFmt.format(Date(it.timestampMillis)) }
        val slipByMonth = yearPayslips.groupBy { it.monthKey }
        val entriesByMonth = yearEntries.groupBy { it.periodKey }
        val epfByMonth = yearEpf.groupBy { it.monthKey }

        val months = monthKeys.map { mk ->
            val mtx = txByMonth[mk].orEmpty()
            val mSlips = slipByMonth[mk].orEmpty()
            val mEntries = entriesByMonth[mk].orEmpty()
            val mEpf = epfByMonth[mk].orEmpty()

            var salaryNet = 0L
            var varBonus = 0L
            var reimb = 0L
            var other = 0L
            for (tx in mtx) {
                when (tx.categoryId) {
                    "cat_salary" -> salaryNet += tx.amountPaise
                    "cat_freelance" -> varBonus += tx.amountPaise
                    "cat_refund" -> reimb += tx.amountPaise
                    else -> other += tx.amountPaise
                }
            }

            val slipGross = mSlips.sumOf { it.grossPaise ?: 0L }
            val slipDed = mSlips.sumOf { it.totalDeductionsPaise ?: 0L }
            val pendingExpected = mEntries.sumOf { (it.expectedAmountPaise - it.receivedAmountPaise).coerceAtLeast(0L) }

            MonthlyIncomeBreakdown(
                monthKey = mk,
                actualNetSalaryPaise = salaryNet,
                variableAndBonusPaise = varBonus,
                reimbursementPaise = reimb,
                otherIncomePaise = other,
                grossFromPayslipsPaise = slipGross,
                deductionsFromPayslipsPaise = slipDed,
                expectedIncomePaise = pendingExpected,
                employeeEpfPaise = mEpf.sumOf { it.employeeEpfPaise },
                employerEpfPaise = mEpf.sumOf { it.employerEpfPaise },
                epsPaise = mEpf.sumOf { it.epsPaise },
                isEpfEstimated = mEpf.any { it.isEstimated }
            )
        }

        val totalNet = months.sumOf { it.actualNetSalaryPaise }
        val totalVar = months.sumOf { it.variableAndBonusPaise }
        val totalReimb = months.sumOf { it.reimbursementPaise }
        val totalOther = months.sumOf { it.otherIncomePaise }
        val totalCash = totalNet + totalVar + totalReimb + totalOther
        val totalGross = months.sumOf { it.grossFromPayslipsPaise }
        val totalDed = months.sumOf { it.deductionsFromPayslipsPaise }
        val totalPending = months.sumOf { it.expectedIncomePaise }
        val totalEmpEpf = months.sumOf { it.employeeEpfPaise }
        val totalEmprEpf = months.sumOf { it.employerEpfPaise }
        val totalEps = months.sumOf { it.epsPaise }

        val priorCash = if (includePriorYearComparison) {
            val inPriorYear = priorMonthKeys.toSet()
            val prevTxs = transactions.filter {
                !it.isDeleted &&
                    it.type == TransactionType.INCOME.name &&
                    monthFmt.format(Date(it.timestampMillis)) in inPriorYear
            }
            if (prevTxs.isEmpty()) null else prevTxs.sumOf { it.amountPaise }
        } else null

        val yoyDelta = priorCash?.let { totalCash - it }
        val yoyBps = priorCash?.takeIf { it > 0L }?.let { SalaryEngine.computeChangeBps(it, totalCash) }

        val hasData = totalCash > 0L || totalGross > 0L || totalPending > 0L ||
            totalEmpEpf > 0L || totalEmprEpf > 0L || totalEps > 0L

        return AnnualIncomeSummary(
            year = year,
            hasData = hasData,
            totalGrossSalaryPaise = totalGross,
            totalNetSalaryReceivedPaise = totalNet,
            totalVariableAndBonusPaise = totalVar,
            totalReimbursementsPaise = totalReimb,
            totalOtherIncomePaise = totalOther,
            totalCashReceivedPaise = totalCash,
            totalExpectedPendingPaise = totalPending,
            totalDeductionsPaise = totalDed,
            totalEmployeeEpfPaise = totalEmpEpf,
            totalEmployerEpfPaise = totalEmprEpf,
            totalEpsPaise = totalEps,
            hasEstimatedEpfValues = months.any { it.isEpfEstimated },
            hasPayslipGrossData = yearPayslips.any { (it.grossPaise ?: 0L) > 0L },
            monthlyBreakdown = months,
            priorYearCashReceivedPaise = priorCash,
            yoyChangePaise = yoyDelta,
            yoyChangeBps = yoyBps
        )
    }
}
