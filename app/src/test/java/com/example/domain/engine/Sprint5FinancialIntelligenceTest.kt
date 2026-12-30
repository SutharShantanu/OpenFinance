package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Sprint5FinancialIntelligenceTest {

    private fun monthMillis(year: Int, month1Based: Int, day: Int = 10): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
        }.timeInMillis

    @Test
    fun emptyDatasetReturnsInsufficientDataInsteadOfMisleadingHealthScore() {
        val health = AnalyticsEngine.evaluateFinancialHealth(
            monthKey = "2026-12",
            accounts = emptyList(),
            transactions = emptyList(),
            cards = emptyList(),
            loans = emptyList(),
            budgets = emptyList(),
            salaryRecords = emptyList(),
            recurringPayments = emptyList()
        )
        assertFalse(health.hasSufficientData)
        assertEquals(0, health.overallScore)
        assertEquals("Insufficient data", health.gradeLabel)
        assertTrue(health.metrics.isEmpty())
    }

    @Test
    fun unusualSpendingAlertRequiresBaselineAndFlagsGenuineSpike() {
        val cats = listOf(CategoryEntity(id = "cat_food", name = "Food & Dining", type = "EXPENSE", iconName = "restaurant", colorHex = 0xFF0000L))
        // Only 1 prior month -> must NOT fire unusual spending alert
        val oneMonthHistory = listOf(
            TransactionEntity(id = "t1", amountPaise = 200_000L, type = TransactionType.EXPENSE.name, timestampMillis = monthMillis(2026, 11), categoryId = "cat_food", merchant = "Swiggy", description = ""),
            TransactionEntity(id = "t2", amountPaise = 900_000L, type = TransactionType.EXPENSE.name, timestampMillis = monthMillis(2026, 12), categoryId = "cat_food", merchant = "Swiggy", description = "")
        )
        val snapInsufficient = FinancialIntelligenceEngine.buildSnapshot(
            monthKey = "2026-12", accounts = emptyList(), cards = emptyList(), loans = emptyList(),
            transactions = oneMonthHistory, categories = cats, splits = emptyList(), goals = emptyList(),
            recurringPayments = emptyList(), salaryRecords = emptyList(), investments = emptyList(), personDebts = emptyList()
        )
        assertTrue(snapInsufficient.unusualSpendingAlerts.isEmpty())
        assertTrue(snapInsufficient.dataQualityNotes.any { it.contains("Insufficient history") })

        // 2 prior months avg = Rs. 2,000; current = Rs. 5,000 (250%, +Rs. 3,000) -> MUST alert!
        val fullHistory = listOf(
            TransactionEntity(id = "a1", amountPaise = 200_000L, type = TransactionType.EXPENSE.name, timestampMillis = monthMillis(2026, 10), categoryId = "cat_food", merchant = "Swiggy", description = ""),
            TransactionEntity(id = "a2", amountPaise = 200_000L, type = TransactionType.EXPENSE.name, timestampMillis = monthMillis(2026, 11), categoryId = "cat_food", merchant = "Swiggy", description = ""),
            TransactionEntity(id = "a3", amountPaise = 500_000L, type = TransactionType.EXPENSE.name, timestampMillis = monthMillis(2026, 12), categoryId = "cat_food", merchant = "Swiggy", description = "")
        )
        val snapAlert = FinancialIntelligenceEngine.buildSnapshot(
            monthKey = "2026-12", accounts = emptyList(), cards = emptyList(), loans = emptyList(),
            transactions = fullHistory, categories = cats, splits = emptyList(), goals = emptyList(),
            recurringPayments = emptyList(), salaryRecords = emptyList(), investments = emptyList(), personDebts = emptyList()
        )
        assertEquals(1, snapAlert.unusualSpendingAlerts.size)
        val alert = snapAlert.unusualSpendingAlerts.first()
        assertEquals("Food & Dining", alert.label)
        assertEquals(250, alert.multiplierPercent)
        assertEquals(300_000L, alert.excessPaise)
        assertTrue(snapAlert.merchantTrends.first().isRecurringCandidate)
    }

    @Test
    fun debtIntelligenceAndVirtualGoalsNeverDoubleCountNetWorth() {
        val acc = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 50_000_000L) // Rs. 5L
        val card = CreditCardEntity(id = "c1", bankName = "HDFC", nickname = "Millennia", lastFourDigits = "1234", creditLimitPaise = 20_000_000L, billingDayOfMonth = 15, dueDayOfMonth = 5, statementBalancePaise = 2_000_000L)
        val loan = LoanEntity(id = "l1", name = "Car", lender = "HDFC", originalPrincipalPaise = 10_000_000L, verifiedOutstandingPaise = 6_000_000L, interestRateBps = 1200, emiAmountPaise = 500_000L, startDateMillis = monthMillis(2026, 1), tenureMonths = 24, paidInstallments = 8)
        val goal = SavingsGoalEntity(id = "g1", name = "Emergency", targetAmountPaise = 10_000_000L, savedAmountPaise = 4_000_000L, deadlineMillis = monthMillis(2027, 12))
        val salary = SalaryRecordEntity(id = "s1", employerName = "Acme", designation = "SDE", effectiveDateMillis = monthMillis(2026, 1), monthlyGrossPaise = 12_000_000L, fixedCompensationPaise = 144_000_000L, variableCompensationPaise = 0L, annualCtcPaise = 144_000_000L, actualInHandPaise = 10_000_000L, deductionsPaise = 2_000_000L, pfContributionPaise = 0L)

        val snap = FinancialIntelligenceEngine.buildSnapshot(
            monthKey = "2026-12", accounts = listOf(acc), cards = listOf(card), loans = listOf(loan),
            transactions = emptyList(), categories = emptyList(), splits = emptyList(), goals = listOf(goal),
            recurringPayments = emptyList(), salaryRecords = listOf(salary), investments = emptyList(), personDebts = emptyList()
        )
        assertEquals(1000, snap.debtSummary.cardUtilizationBps) // 20k / 200k = 10%
        assertEquals(4000, snap.debtSummary.loanRepaymentProgressBps) // 40k / 100k = 40%
        assertEquals(60_000L, snap.debtSummary.estimatedMonthlyInterestBurdenPaise) // 60k * 12% / 12 = 600 INR
        assertEquals(500, snap.debtSummary.debtToIncomeBps) // 5k / 100k = 5%
        assertEquals(4_000_000L, snap.incomeSavings.virtualGoalsAllocatedPaise)
        assertTrue(snap.dataQualityNotes.any { it.contains("virtual allocations") })

        // Verify Net Worth does NOT include virtual goal as extra asset!
        val nw = InvestmentEngine.computeNetWorthBreakdown(listOf(acc), listOf(card), listOf(loan), emptyList(), emptyList(), emptyList())
        assertEquals(50_000_000L, nw.totalAssetsPaise)
        assertEquals(8_000_000L, nw.totalLiabilitiesPaise) // 20k card + 60k loan
        assertEquals(42_000_000L, nw.netWorthPaise)
    }

    @Test
    fun netWorthHistoryUsesRealBreakdownWithoutFabricatedEmiBurn() {
        val acc = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 10_000_000L)
        val loan = LoanEntity(id = "l1", name = "Car", lender = "HDFC", originalPrincipalPaise = 5_000_000L, verifiedOutstandingPaise = 5_000_000L, interestRateBps = 900, emiAmountPaise = 1_000_000L, startDateMillis = monthMillis(2026, 1), tenureMonths = 12)
        val history = AnalyticsEngine.netWorthHistory("2026-12", 4, listOf(acc), emptyList(), listOf(loan), emptyList())
        assertEquals(4, history.size)
        // Without fabricated principal burn, liabilities stay at verified snapshot 50k across all trailing points
        assertTrue(history.all { it.liabilitiesPaise == 5_000_000L })
        assertTrue(history.all { it.netWorthPaise == 5_000_000L })
    }

    @Test
    fun dateRangeReportAndRfc4180CsvExportHandleRefundsTransfersAndCommas() {
        val cats = listOf(CategoryEntity(id = "cat_shop", name = "Shopping, Online", type = "EXPENSE", iconName = "bag", colorHex = 0x112233L))
        val txs = listOf(
            TransactionEntity(id = "1", amountPaise = 100_000L, type = TransactionType.INCOME.name, timestampMillis = monthMillis(2026, 12, 2), merchant = "Employer", description = ""),
            TransactionEntity(id = "2", amountPaise = 50_000L, type = TransactionType.EXPENSE.name, timestampMillis = monthMillis(2026, 12, 5), categoryId = "cat_shop", merchant = "Amazon, \"Prime\"", description = "", notes = "Gift"),
            TransactionEntity(id = "3", amountPaise = 10_000L, type = TransactionType.REFUND.name, timestampMillis = monthMillis(2026, 12, 8), categoryId = "cat_shop", merchant = "Amazon", description = ""),
            TransactionEntity(id = "4", amountPaise = 30_000L, type = TransactionType.TRANSFER.name, timestampMillis = monthMillis(2026, 12, 9), merchant = "Self", description = "")
        )
        val (s, e) = DateUtils.monthBounds("2026-12")
        val report = ReportEngine.buildDateRangeReport(s, e, txs, cats)
        assertEquals(100_000L, report.incomePaise)
        assertEquals(40_000L, report.expensePaise) // 50k - 10k refund (transfer excluded!)
        assertEquals(60_000L, report.netSavingsPaise)
        assertEquals(30_000L, report.transferPaise)
        assertEquals(4, report.transactionCount)

        val csv = ReportEngine.exportDateRangeCsv(report, cats)
        assertTrue(csv.startsWith("Date,Type,Merchant,Category,AmountINR,Status,Notes"))
        assertTrue(csv.contains("\"Amazon, \"\"Prime\"\"\""))
        assertTrue(csv.contains("\"Shopping, Online\""))
        assertTrue(csv.contains("500.00"))
        assertNull(runCatching { ReportEngine.buildDateRangeReport(e, s, txs, cats) }.getOrNull()) // rejects invalid range
    }
}
