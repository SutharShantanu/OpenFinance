package com.example.domain.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class PayFrequency(val label: String, val periodsPerYear: Int) {
    MONTHLY("Monthly", 12),
    ANNUAL("Annual", 1),
    BIWEEKLY("Biweekly", 26),
    CUSTOM("Custom", 12)
}

@Serializable
enum class SalaryComponentKind(val label: String, val group: SalaryComponentGroup) {
    BASIC("Basic Salary", SalaryComponentGroup.EARNING),
    HRA("House Rent Allowance", SalaryComponentGroup.EARNING),
    SPECIAL_ALLOWANCE("Special Allowance", SalaryComponentGroup.EARNING),
    CONVEYANCE("Conveyance Allowance", SalaryComponentGroup.EARNING),
    MEDICAL("Medical Allowance", SalaryComponentGroup.EARNING),
    OTHER_EARNING("Other Earnings", SalaryComponentGroup.EARNING),
    BONUS("Performance Bonus", SalaryComponentGroup.EARNING),
    VARIABLE_PAY("Variable Pay", SalaryComponentGroup.EARNING),
    REIMBURSEMENT("Reimbursement", SalaryComponentGroup.EARNING),
    EMPLOYER_CONTRIBUTION("Employer Contribution", SalaryComponentGroup.EMPLOYER_BENEFIT),
    EMPLOYER_EPF("Employer EPF", SalaryComponentGroup.EMPLOYER_BENEFIT),
    EPS("Employer EPS (Pension)", SalaryComponentGroup.EMPLOYER_BENEFIT),
    EMPLOYEE_EPF("Employee EPF", SalaryComponentGroup.DEDUCTION),
    EMPLOYEE_DEDUCTION("Employee Deduction", SalaryComponentGroup.DEDUCTION)
}

@Serializable
enum class SalaryComponentGroup {
    EARNING,
    DEDUCTION,
    EMPLOYER_BENEFIT
}

@Serializable
enum class SalaryComponentPeriod(val label: String) {
    MONTHLY("Monthly"),
    ANNUAL("Annual"),
    ONE_TIME("One-time")
}

@Serializable
data class SalaryComponent(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: SalaryComponentKind,
    val amountPaise: Long,
    val isFixed: Boolean = true,
    val isRecurring: Boolean = true,
    val period: SalaryComponentPeriod = SalaryComponentPeriod.MONTHLY
)

data class SalaryStructureBreakdown(
    val monthlyFixedEarningsPaise: Long,
    val monthlyVariableEarningsPaise: Long,
    val monthlyRecurringEarningsPaise: Long,
    val oneTimeEarningsPaise: Long,
    val monthlyGrossEarningsPaise: Long,
    val annualGrossEarningsPaise: Long,
    val monthlyOtherDeductionsPaise: Long,
    val monthlyEmployeeEpfPaise: Long,
    val monthlyEmployerEpfPaise: Long,
    val monthlyEpsPaise: Long,
    val monthlyOtherEmployerContribPaise: Long,
    val estimatedMonthlyNetPaise: Long,
    val annualCtcPaise: Long
) {
    val totalMonthlyDeductionsPaise: Long get() = monthlyOtherDeductionsPaise + monthlyEmployeeEpfPaise
    val totalMonthlyEmployerRetirementPaise: Long get() = monthlyEmployerEpfPaise + monthlyEpsPaise
}

data class SalaryRevisionComparison(
    val previousId: String,
    val currentId: String,
    val ctcDeltaPaise: Long,
    val ctcDeltaBps: Int,
    val grossDeltaPaise: Long,
    val inHandDeltaPaise: Long,
    val employeeEpfDeltaPaise: Long,
    val employerEpfDeltaPaise: Long,
    val epsDeltaPaise: Long
)

/**
 * Pure integer-paise / BigDecimal engine for flexible component-based salary structures,
 * revision comparisons, and JSON serialization. Never uses floating-point arithmetic.
 */
object SalaryEngine {

    private val componentJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeComponents(components: List<SalaryComponent>): String =
        componentJson.encodeToString(components)

    fun decodeComponents(raw: String): List<SalaryComponent> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching { componentJson.decodeFromString<List<SalaryComponent>>(raw) }
            .getOrDefault(emptyList())
    }

    fun monthlyEquivalentPaise(component: SalaryComponent): Long = when (component.period) {
        SalaryComponentPeriod.MONTHLY -> component.amountPaise
        SalaryComponentPeriod.ANNUAL -> divideRoundHalfUp(component.amountPaise, 12L)
        SalaryComponentPeriod.ONE_TIME -> 0L
    }

    fun annualEquivalentPaise(component: SalaryComponent): Long = when (component.period) {
        SalaryComponentPeriod.MONTHLY -> component.amountPaise * 12L
        SalaryComponentPeriod.ANNUAL -> component.amountPaise
        SalaryComponentPeriod.ONE_TIME -> component.amountPaise
    }

    fun validateComponents(components: List<SalaryComponent>): List<String> {
        val errors = mutableListOf<String>()
        components.forEach { c ->
            if (c.name.isBlank()) errors += "Salary component name is required."
            if (c.amountPaise < 0L) errors += "Component '${c.name}' amount cannot be negative."
        }
        return errors
    }

    fun computeStructureBreakdown(components: List<SalaryComponent>): SalaryStructureBreakdown {
        var monthlyFixed = 0L
        var monthlyVariable = 0L
        var monthlyRecurring = 0L
        var oneTime = 0L
        var annualEarnings = 0L
        var monthlyOtherDed = 0L
        var monthlyEmpEpf = 0L
        var monthlyEmprEpf = 0L
        var monthlyEps = 0L
        var monthlyOtherEmpr = 0L
        var annualEmprTotal = 0L

        for (c in components) {
            require(c.amountPaise >= 0L) { "Salary component '${c.name}' cannot be negative." }
            val m = monthlyEquivalentPaise(c)
            val a = annualEquivalentPaise(c)
            when (c.kind.group) {
                SalaryComponentGroup.EARNING -> {
                    annualEarnings += a
                    if (c.period == SalaryComponentPeriod.ONE_TIME || !c.isRecurring) {
                        if (c.period == SalaryComponentPeriod.ONE_TIME) {
                            oneTime += c.amountPaise
                        } else {
                            monthlyVariable += m
                        }
                    } else {
                        monthlyRecurring += m
                        if (c.isFixed) monthlyFixed += m else monthlyVariable += m
                    }
                }
                SalaryComponentGroup.DEDUCTION -> {
                    when (c.kind) {
                        SalaryComponentKind.EMPLOYEE_EPF -> monthlyEmpEpf += m
                        else -> monthlyOtherDed += m
                    }
                }
                SalaryComponentGroup.EMPLOYER_BENEFIT -> {
                    annualEmprTotal += a
                    when (c.kind) {
                        SalaryComponentKind.EMPLOYER_EPF -> monthlyEmprEpf += m
                        SalaryComponentKind.EPS -> monthlyEps += m
                        else -> monthlyOtherEmpr += m
                    }
                }
            }
        }

        val monthlyGross = monthlyFixed + monthlyVariable
        val net = (monthlyGross - monthlyOtherDed - monthlyEmpEpf).coerceAtLeast(0L)
        val ctc = annualEarnings + annualEmprTotal

        return SalaryStructureBreakdown(
            monthlyFixedEarningsPaise = monthlyFixed,
            monthlyVariableEarningsPaise = monthlyVariable,
            monthlyRecurringEarningsPaise = monthlyRecurring,
            oneTimeEarningsPaise = oneTime,
            monthlyGrossEarningsPaise = monthlyGross,
            annualGrossEarningsPaise = annualEarnings,
            monthlyOtherDeductionsPaise = monthlyOtherDed,
            monthlyEmployeeEpfPaise = monthlyEmpEpf,
            monthlyEmployerEpfPaise = monthlyEmprEpf,
            monthlyEpsPaise = monthlyEps,
            monthlyOtherEmployerContribPaise = monthlyOtherEmpr,
            estimatedMonthlyNetPaise = net,
            annualCtcPaise = ctc
        )
    }

    fun compareRevisions(
        previousId: String,
        previousCtcPaise: Long,
        previousGrossPaise: Long,
        previousInHandPaise: Long,
        previousEmpEpfPaise: Long,
        previousEmprEpfPaise: Long,
        previousEpsPaise: Long,
        currentId: String,
        currentCtcPaise: Long,
        currentGrossPaise: Long,
        currentInHandPaise: Long,
        currentEmpEpfPaise: Long,
        currentEmprEpfPaise: Long,
        currentEpsPaise: Long
    ): SalaryRevisionComparison {
        val ctcDelta = currentCtcPaise - previousCtcPaise
        val bps = computeChangeBps(previousCtcPaise, currentCtcPaise)
        return SalaryRevisionComparison(
            previousId = previousId,
            currentId = currentId,
            ctcDeltaPaise = ctcDelta,
            ctcDeltaBps = bps,
            grossDeltaPaise = currentGrossPaise - previousGrossPaise,
            inHandDeltaPaise = currentInHandPaise - previousInHandPaise,
            employeeEpfDeltaPaise = currentEmpEpfPaise - previousEmpEpfPaise,
            employerEpfDeltaPaise = currentEmprEpfPaise - previousEmprEpfPaise,
            epsDeltaPaise = currentEpsPaise - previousEpsPaise
        )
    }

    fun computeChangeBps(previousPaise: Long, currentPaise: Long): Int {
        if (previousPaise <= 0L) return 0
        val delta = BigDecimal.valueOf(currentPaise - previousPaise)
        val prev = BigDecimal.valueOf(previousPaise)
        return delta.multiply(BigDecimal.valueOf(10_000L))
            .divide(prev, 0, RoundingMode.HALF_UP)
            .toInt()
    }

    fun divideRoundHalfUp(numerator: Long, denominator: Long): Long {
        require(denominator != 0L) { "Division by zero." }
        return BigDecimal.valueOf(numerator)
            .divide(BigDecimal.valueOf(denominator), 0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun formatBpsPercent(bps: Int): String {
        val scaled = BigDecimal.valueOf(bps.toLong()).divide(BigDecimal.valueOf(100L), 1, RoundingMode.HALF_UP)
        val sign = if (bps > 0) "+" else ""
        return "$sign${scaled.stripTrailingZeros().toPlainString()}%"
    }

    /** BigDecimal compound growth projection with HALF_UP rounding. */
    fun projectCtcPaise(baseAnnualCtcPaise: Long, growthPercent: Int, years: Int): Long {
        if (baseAnnualCtcPaise <= 0L || years <= 0) return baseAnnualCtcPaise
        val factor = BigDecimal.ONE.add(
            BigDecimal.valueOf(growthPercent.toLong()).divide(BigDecimal.valueOf(100L), MathContext.DECIMAL128)
        )
        var current = BigDecimal.valueOf(baseAnnualCtcPaise)
        repeat(years) {
            current = current.multiply(factor, MathContext.DECIMAL128)
        }
        return current.setScale(0, RoundingMode.HALF_UP).toLong()
    }
}
