package com.example.domain.engine

import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.platform.detection.PfContribution
import com.example.platform.detection.PfSnapshot
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CareerEngineTest {

    @Test
    fun buildReportComputesInHandVsCtcEpfoAndMilestones() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val olderEffective = Calendar.getInstance().apply {
            set(2025, Calendar.JANUARY, 1, 0, 0, 0)
        }.timeInMillis
        val newerEffective = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 1, 0, 0, 0)
        }.timeInMillis

        val salaries = listOf(
            SalaryRecordEntity(
                id = "sal_1",
                employerName = "Acme Corp",
                designation = "SDE I",
                effectiveDateMillis = olderEffective,
                monthlyGrossPaise = 80_000_00L,
                fixedCompensationPaise = 9_60_000_00L,
                variableCompensationPaise = 0L,
                annualCtcPaise = 10_00_000_00L,
                actualInHandPaise = 72_000_00L,
                deductionsPaise = 4_000_00L,
                pfContributionPaise = 4_000_00L,
                incrementPercentBps = 0
            ),
            SalaryRecordEntity(
                id = "sal_2",
                employerName = "Acme Corp",
                designation = "SDE II",
                effectiveDateMillis = newerEffective,
                monthlyGrossPaise = 1_00_000_00L,
                fixedCompensationPaise = 12_00_000_00L,
                variableCompensationPaise = 0L,
                annualCtcPaise = 12_00_000_00L,
                actualInHandPaise = 85_000_00L,
                deductionsPaise = 9_000_00L,
                pfContributionPaise = 6_000_00L,
                incrementPercentBps = 2000
            )
        )

        val payDecMillis = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 3, 9, 0, 0)
        }.timeInMillis
        val payNovMillis = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 3, 9, 0, 0)
        }.timeInMillis
        val bonusMillis = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 18, 12, 0, 0)
        }.timeInMillis

        val txs = listOf(
            TransactionEntity(
                id = "tx_sal_nov",
                type = TransactionType.INCOME.name,
                amountPaise = 84_000_00L,
                accountId = "acc_1",
                categoryId = "cat_salary",
                merchant = "ACME SALARY",
                timestampMillis = payDecMillis
            ),
            TransactionEntity(
                id = "tx_sal_oct",
                type = TransactionType.INCOME.name,
                amountPaise = 86_000_00L,
                accountId = "acc_1",
                categoryId = "cat_salary",
                merchant = "ACME SALARY",
                timestampMillis = payNovMillis
            ),
            TransactionEntity(
                id = "tx_bonus_oct",
                type = TransactionType.INCOME.name,
                amountPaise = 20_000_00L,
                accountId = "acc_1",
                categoryId = "cat_freelance",
                merchant = "ACME BONUS",
                timestampMillis = bonusMillis
            )
        )

        val epf = InvestmentEntity(
            id = "inv_epf",
            kind = InvestmentKind.EPF.name,
            name = "Acme EPF",
            institution = "EPFO",
            principalPaise = 2_00_000_00L,
            currentValuePaise = 2_00_000_00L,
            interestRateBps = 825,
            startMillis = now,
            monthlyContributionPaise = 6_000_00L,
            employerContributionPaise = 6_000_00L,
            isTaxSaving = true
        )

        val pfSnapshot = PfSnapshot(
            balancePaise = 2_00_000_00L,
            balanceAtMillis = now,
            contributions = listOf(PfContribution("2026-11", 12_000_00L, now))
        )

        val report = CareerEngine.buildReport(
            selectedMonthKey = "2026-12",
            salaryRecords = salaries,
            transactions = txs,
            investments = listOf(epf),
            pfSnapshot = pfSnapshot,
            nowMillis = now
        )

        assertTrue(report.hasData)
        assertEquals(12_00_000_00L, report.currentAnnualCtcPaise)
        assertEquals(1_00_000_00L, report.currentMonthlyCtcPaise)
        assertEquals(2, report.monthsWithBankCredits)
        assertEquals(85_000_00L, report.avgBankInHandPaise)
        assertEquals(85, report.actualTakeHomeRatioPercent)
        assertEquals(20_000_00L, report.totalVariable12mPaise)
        assertEquals(20.0, report.totalHikePercent, 0.01)
        assertEquals(2, report.milestones.size)
        assertEquals("SDE II", report.milestones.first().record.designation)
        assertTrue(report.epfo.hasTrackedEpf)
        assertEquals(12_000_00L, report.epfo.monthlyTotalPfPaise)
        assertTrue(report.epfo.projected1YrPaise > 2_00_000_00L)
        assertTrue(report.epfo.projected5YrPaise > report.epfo.projected1YrPaise)
        assertEquals(97, report.ctcToBankAndEpfoPercent)
    }

    @Test
    fun buildReportHandlesEmptyInputsGracefully() {
        val report = CareerEngine.buildReport(
            selectedMonthKey = "2026-12",
            salaryRecords = emptyList(),
            transactions = emptyList(),
            investments = emptyList()
        )
        assertEquals(false, report.hasData)
        assertEquals(0L, report.currentAnnualCtcPaise)
        assertTrue(report.monthlyTrend.isEmpty())
    }
}
