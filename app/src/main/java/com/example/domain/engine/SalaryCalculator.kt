package com.example.domain.engine

import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.SalaryRecordEntity
import kotlin.math.roundToInt

enum class VariablePayFrequency(val label: String, val periodsPerYear: Int) {
    QUARTERLY("Quarterly", 4),
    ANNUAL("Annual", 1),
    MONTHLY("Monthly", 12)
}

data class CtcBreakdown(
    val annualCtcPaise: Long,
    val fixedPercent: Int,
    val annualFixedPaise: Long,
    val annualVariablePaise: Long,
    val monthlyFixedGrossPaise: Long,
    val periodicVariablePaise: Long,
    val variableFrequency: VariablePayFrequency,
    val monthlyPfPaise: Long,
    val monthlyOtherDeductionsPaise: Long,
    val estimatedMonthlyInHandPaise: Long
)

data class SalaryProjectionItem(
    val yearIndex: Int,
    val projectedAnnualCtcPaise: Long,
    val projectedMonthlyInHandPaise: Long
)

data class SalaryAllocationBreakdown(
    val needsPaise: Long,
    val wantsPaise: Long,
    val savingsPaise: Long
)

object SalaryCalculator {

    /**
     * Parses a single rupee amount or `+`-delimited sum (e.g. "3600+2400") into paise.
     * Blank strings evaluate to 0L; any malformed token returns null.
     */
    fun parseSumExpressionRupeesToPaise(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L
        var total = 0L
        for (part in trimmed.split("+")) {
            val partVal = MoneyFormatter.parseNonNegativeRupeesToPaise(part.trim()) ?: return null
            total += partVal
        }
        return total
    }

    fun calculateFromAnnualCtc(
        annualCtcPaise: Long,
        fixedPercent: Int = 90,
        monthlyPfPaise: Long = 0L,
        monthlyOtherDeductionsPaise: Long = 0L,
        variableFrequency: VariablePayFrequency = VariablePayFrequency.QUARTERLY
    ): CtcBreakdown {
        val clampedPct = fixedPercent.coerceIn(0, 100)
        val annualFixed = (annualCtcPaise * clampedPct) / 100L
        val annualVar = annualCtcPaise - annualFixed
        val monthlyFixedGross = annualFixed / 12L
        val periodicVar = annualVar / variableFrequency.periodsPerYear
        val estInHand = (monthlyFixedGross - monthlyPfPaise - monthlyOtherDeductionsPaise).coerceAtLeast(0L)
        return CtcBreakdown(
            annualCtcPaise = annualCtcPaise,
            fixedPercent = clampedPct,
            annualFixedPaise = annualFixed,
            annualVariablePaise = annualVar,
            monthlyFixedGrossPaise = monthlyFixedGross,
            periodicVariablePaise = periodicVar,
            variableFrequency = variableFrequency,
            monthlyPfPaise = monthlyPfPaise,
            monthlyOtherDeductionsPaise = monthlyOtherDeductionsPaise,
            estimatedMonthlyInHandPaise = estInHand
        )
    }

    fun calculateIncrementPercentBps(previousCtcPaise: Long, newCtcPaise: Long): Int {
        if (previousCtcPaise <= 0L) return 0
        return (((newCtcPaise - previousCtcPaise) * 10000L) / previousCtcPaise).toInt()
    }

    fun calculateEstimatedMonthlyInHandPaise(
        monthlyGrossPaise: Long,
        deductionsPaise: Long,
        pfContributionPaise: Long
    ): Long {
        return (monthlyGrossPaise - deductionsPaise - pfContributionPaise).coerceAtLeast(0L)
    }

    fun calculateAllocation(
        inHandPaise: Long,
        needsPercent: Int = 50,
        wantsPercent: Int = 30,
        savingsPercent: Int = 20
    ): SalaryAllocationBreakdown {
        val total = (needsPercent + wantsPercent + savingsPercent).coerceAtLeast(1)
        val needs = (inHandPaise * needsPercent) / total
        val wants = (inHandPaise * wantsPercent) / total
        val savings = inHandPaise - needs - wants
        return SalaryAllocationBreakdown(needs, wants, savings)
    }

    fun projectFutureCompensation(
        latest: SalaryRecordEntity,
        assumedAnnualGrowthPercent: Int,
        years: Int = 5
    ): List<SalaryProjectionItem> {
        val inHandRatio = if (latest.annualCtcPaise > 0L) {
            (latest.actualInHandPaise * 12.0) / latest.annualCtcPaise.toDouble()
        } else {
            0.78
        }
        val list = mutableListOf<SalaryProjectionItem>()
        var ctc = latest.annualCtcPaise
        for (year in 1..years) {
            ctc = (ctc * (100 + assumedAnnualGrowthPercent)) / 100L
            val estAnnualInHand = (ctc * inHandRatio).toLong()
            list.add(
                SalaryProjectionItem(
                    yearIndex = year,
                    projectedAnnualCtcPaise = ctc,
                    projectedMonthlyInHandPaise = estAnnualInHand / 12L
                )
            )
        }
        return list
    }

    fun annualGrowthRatePercent(records: List<SalaryRecordEntity>): Double {
        if (records.size < 2) return 0.0
        val sorted = records.sortedBy { it.effectiveDateMillis }
        val first = sorted.first().annualCtcPaise
        val last = sorted.last().annualCtcPaise
        if (first <= 0L) return 0.0
        val raw = ((last - first).toDouble() / first.toDouble()) * 100.0
        return (raw * 10.0).roundToInt() / 10.0
    }
}
