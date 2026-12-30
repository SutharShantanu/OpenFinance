package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.EpfContributionEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.TransactionEntity

data class EpfEpsEmployerBreakdown(
    val employerName: String,
    val monthCount: Int,
    val employeeEpfPaise: Long,
    val employerEpfPaise: Long,
    val epsPaise: Long
)

data class EpfEpsAnnualSummary(
    val year: Int,
    val recordedMonths: List<String>,
    val missingMonths: List<String>,
    val totalEmployeeEpfPaise: Long,
    val totalEmployerEpfPaise: Long,
    val totalEpsPaise: Long,
    val estimatedEntryCount: Int,
    val employerBreakdown: List<EpfEpsEmployerBreakdown>
) {
    /**
     * Only EPF (employee + employer) accrues into the withdrawable EPF corpus;
     * EPS is a separate pension bucket and must NEVER be merged into EPF.
     */
    val totalEpfOnlyPaise: Long get() = totalEmployeeEpfPaise + totalEmployerEpfPaise
    val hasAnyRecords: Boolean get() = recordedMonths.isNotEmpty()
    val hasEstimatedValues: Boolean get() = estimatedEntryCount > 0
}

data class PfBalance(
    val openingPaise: Long,
    val openingDate: String,
    val employeePaise: Long,
    val employerPaise: Long,
    val withdrawnPaise: Long,
    /** Recorded months before the opening date: part of the opening balance, so not added again. */
    val monthsInsideOpening: List<String>
) {
    val totalPaise: Long get() = openingPaise + employeePaise + employerPaise - withdrawnPaise
}

/**
 * Pure domain engine for strictly separated Employee EPF, Employer EPF, and EPS tracking.
 *
 * Financial invariants:
 * 1. Never combines EPS with EPF.
 * 2. Never counts employer EPF or EPS as bank cash income.
 * 3. Never fabricates balances, interest rates, or missing contribution rows.
 */
object EpfEpsEngine {

    fun validateContribution(entry: EpfContributionEntity): List<String> {
        val errors = mutableListOf<String>()
        if (!Regex("""^\d{4}-\d{2}$""").matches(entry.monthKey)) {
            errors += "Contribution month must be in yyyy-MM format."
        }
        if (entry.employeeEpfPaise < 0L) errors += "Employee EPF cannot be negative."
        if (entry.employerEpfPaise < 0L) errors += "Employer EPF cannot be negative."
        if (entry.epsPaise < 0L) errors += "EPS contribution cannot be negative."
        if (entry.epfWagePaise < 0L) errors += "EPF wage cannot be negative."
        if (entry.epsWagePaise < 0L) errors += "EPS wage cannot be negative."
        return errors
    }

    fun validatePfAccount(account: PfAccountEntity, todayIso: String = DateUtils.isoDay(System.currentTimeMillis())): List<String> {
        val errors = mutableListOf<String>()
        if (account.uanLastFour != null && !Regex("[0-9]{4}").matches(account.uanLastFour)) errors += "Enter exactly the last 4 UAN digits, or leave it empty."
        if ((account.openingBalancePaise ?: 0L) < 0L) errors += "Opening balance cannot be negative."
        if ((account.openingBalancePaise == null) != (account.openingBalanceDate == null)) errors += "An opening balance needs its date."
        account.openingBalanceDate?.let { day ->
            if (DateUtils.isoDayToMillis(day) == null) errors += "Opening balance date is not a valid day."
            else if (day > todayIso) errors += "Opening balance date can't be in the future."
        }
        return errors
    }

    /**
     * EPF balance worked out from the opening balance. Contributions for the opening month and later are added;
     * earlier months are taken as already inside the opening balance, so they are reported but not added again.
     * EPS is pension and never part of it. No interest is assumed.
     */
    fun pfBalance(
        account: PfAccountEntity?,
        contributions: List<EpfContributionEntity>,
        withdrawals: List<TransactionEntity>
    ): PfBalance? {
        val opening = account?.openingBalancePaise ?: return null
        val day = account.openingBalanceDate ?: return null
        val (added, included) = contributions.filter { !it.isDeleted }.partition { it.monthKey >= day.take(7) }
        return PfBalance(
            openingPaise = opening,
            openingDate = day,
            employeePaise = added.sumOf { it.employeeEpfPaise },
            employerPaise = added.sumOf { it.employerEpfPaise },
            withdrawnPaise = withdrawals.filter { !it.isDeleted && DateUtils.isoDay(it.timestampMillis) >= day }.sumOf { it.amountPaise },
            monthsInsideOpening = included.map { it.monthKey }.distinct().sorted()
        )
    }

    fun summarizeYear(
        year: Int,
        contributions: List<EpfContributionEntity>,
        expectedUpToMonth: Int = 12
    ): EpfEpsAnnualSummary {
        val months = (1..12).map { "%04d-%02d".format(year, it) }
        return summarizeMonths(year, months, months.take(expectedUpToMonth.coerceIn(1, 12)), contributions)
    }

    /**
     * April to March. A month counts as missing only from the first month ever recorded up to last month:
     * earlier months may predate the job, and this month's contribution isn't due yet.
     */
    fun summarizeFinancialYear(
        fy: FinancialYear,
        contributions: List<EpfContributionEntity>,
        currentMonthKey: String
    ): EpfEpsAnnualSummary {
        val first = contributions.filter { !it.isDeleted }.minOfOrNull { it.monthKey }
        val expected = fy.monthKeys.filter { first != null && it >= first && it < currentMonthKey }
        return summarizeMonths(fy.startYear, fy.monthKeys, expected, contributions)
    }

    private fun summarizeMonths(
        year: Int,
        months: List<String>,
        expectedMonths: List<String>,
        contributions: List<EpfContributionEntity>
    ): EpfEpsAnnualSummary {
        val active = contributions.filter { !it.isDeleted && it.monthKey in months }
        val recordedMonths = active.map { it.monthKey }.distinct().sorted()
        val missingMonths = if (recordedMonths.isEmpty()) emptyList() else expectedMonths.filterNot { it in recordedMonths }

        val empTotal = active.sumOf { it.employeeEpfPaise }
        val emprTotal = active.sumOf { it.employerEpfPaise }
        val epsTotal = active.sumOf { it.epsPaise }
        val estimatedCount = active.count { it.isEstimated }

        val byEmployer = active.groupBy { it.employerName.ifBlank { "Unspecified employer" } }
            .map { (name, rows) ->
                EpfEpsEmployerBreakdown(
                    employerName = name,
                    monthCount = rows.map { it.monthKey }.distinct().size,
                    employeeEpfPaise = rows.sumOf { it.employeeEpfPaise },
                    employerEpfPaise = rows.sumOf { it.employerEpfPaise },
                    epsPaise = rows.sumOf { it.epsPaise }
                )
            }
            .sortedByDescending { it.employeeEpfPaise + it.employerEpfPaise + it.epsPaise }

        return EpfEpsAnnualSummary(
            year = year,
            recordedMonths = recordedMonths,
            missingMonths = missingMonths,
            totalEmployeeEpfPaise = empTotal,
            totalEmployerEpfPaise = emprTotal,
            totalEpsPaise = epsTotal,
            estimatedEntryCount = estimatedCount,
            employerBreakdown = byEmployer
        )
    }

    /** True only when comparing an explicit correction audit note against previous values. */
    fun hasContributionChanged(previous: EpfContributionEntity, updated: EpfContributionEntity): Boolean =
        previous.employeeEpfPaise != updated.employeeEpfPaise ||
            previous.employerEpfPaise != updated.employerEpfPaise ||
            previous.epsPaise != updated.epsPaise ||
            previous.epfWagePaise != updated.epfWagePaise ||
            previous.epsWagePaise != updated.epsWagePaise
}
