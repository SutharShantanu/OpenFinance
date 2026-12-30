package com.example.domain.engine

import com.example.data.local.entity.EpfContributionEntity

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

    fun summarizeYear(
        year: Int,
        contributions: List<EpfContributionEntity>,
        expectedUpToMonth: Int = 12
    ): EpfEpsAnnualSummary {
        val yearPrefix = "%04d-".format(year)
        val active = contributions.filter { !it.isDeleted && it.monthKey.startsWith(yearPrefix) }
        val recordedMonths = active.map { it.monthKey }.distinct().sorted()
        val expectedMonths = (1..expectedUpToMonth.coerceIn(1, 12)).map { "%04d-%02d".format(year, it) }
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
