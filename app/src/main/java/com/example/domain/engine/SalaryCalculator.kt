package com.example.domain.engine

import com.example.data.local.entity.SalaryRecordEntity
import kotlin.math.roundToInt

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
