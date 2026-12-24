package com.example.domain.engine

import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.CompoundingFrequency
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.FdPayoutMode
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TaxRegime
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class P1EnginesTest {

    private val dayMs = 86_400_000L

    @Test
    fun fdCumulativeVsQuarterlyPayoutAndEpfAndNpsNav() {
        val now = 1_780_000_000_000L
        val oneYearAgo = now - (365.25 * dayMs).toLong()

        val cumulativeFd = InvestmentEntity(
            id = "fd-cum",
            kind = InvestmentKind.FD.name,
            name = "HDFC FD",
            principalPaise = 100_000_00L, // Rs 1,00,000
            interestRateBps = 725, // 7.25%
            compounding = CompoundingFrequency.QUARTERLY.name,
            payoutMode = FdPayoutMode.CUMULATIVE.name,
            startMillis = oneYearAgo,
            maturityMillis = now + (365.25 * dayMs).toLong()
        )
        val cumEval = InvestmentEngine.evaluateInvestment(cumulativeFd, now)
        assertTrue(cumEval.currentValuePaise > 107_250_00L) // quarterly compounding beats simple 7.25%
        assertTrue(cumEval.gainOrAccruedPaise in 7_400_00L..7_500_00L)
        assertNotNull(cumEval.projectedMaturityPaise)
        assertTrue((cumEval.projectedMaturityPaise ?: 0L) > cumEval.currentValuePaise)

        val payoutFd = cumulativeFd.copy(
            id = "fd-pay",
            payoutMode = FdPayoutMode.QUARTERLY_PAYOUT.name
        )
        val payEval = InvestmentEngine.evaluateInvestment(payoutFd, now)
        assertEquals(100_000_00L, payEval.currentValuePaise)
        assertEquals(1_812_50L, payEval.periodicPayoutPaise) // 1L * 7.25% / 4 = Rs 1,812.50

        val epf = InvestmentEntity(
            id = "epf-1",
            kind = InvestmentKind.EPF.name,
            name = "EPF Corpus",
            principalPaise = 500_000_00L,
            interestRateBps = 825,
            startMillis = oneYearAgo,
            monthlyContributionPaise = 6_000_00L,
            employerContributionPaise = 3_600_00L
        )
        val epfEval = InvestmentEngine.evaluateInvestment(epf, now)
        assertTrue(epfEval.currentValuePaise > epfEval.investedPaise)

        val npsNav = InvestmentEngine.parseNavResponsePaise("""{"data":[{"date":"01-12-2026","nav":"48.55"}]}""")
        assertEquals(4855L, npsNav)
        val nps = InvestmentEntity(
            id = "nps-1",
            kind = InvestmentKind.NPS.name,
            name = "NPS Tier-I",
            principalPaise = 100_000_00L,
            units = 2500.0,
            navPaise = npsNav!!
        )
        val npsEval = InvestmentEngine.evaluateInvestment(nps, now)
        assertEquals(12_137_500L, npsEval.currentValuePaise) // Rs 1,21,375
        assertEquals(2_137_500L, npsEval.gainOrAccruedPaise)
    }

    @Test
    fun savingsInterestAndNetWorthBreakdownWithPersonDebts() {
        val acc = AccountEntity(id = "a1", name = "IDFC", institution = "IDFC FIRST Bank", openingBalancePaise = 200_000_00L)
        val fd = InvestmentEntity(
            id = "fd-1",
            kind = InvestmentKind.FD.name,
            name = "FD",
            principalPaise = 50_000_00L,
            currentValuePaise = 50_000_00L,
            interestRateBps = 700,
            startMillis = 1_000_000L
        )
        val lent = PersonDebtEntity(id = "d1", personName = "Rohan", direction = DebtDirection.LENT.name, amountPaise = 5_000_00L, settledPaise = 1_000_00L)
        val borrowed = PersonDebtEntity(id = "d2", personName = "Neha", direction = DebtDirection.BORROWED.name, amountPaise = 2_000_00L, settledPaise = 0L)

        val nw = InvestmentEngine.computeNetWorthBreakdown(
            accounts = listOf(acc),
            cards = emptyList(),
            loans = emptyList(),
            transactions = emptyList(),
            investments = listOf(fd),
            personDebts = listOf(lent, borrowed),
            nowMillis = 1_000_000L
        )
        assertEquals(200_000_00L, nw.liquidBankAndCashPaise)
        assertEquals(50_000_00L, nw.fixedDepositsPaise)
        assertEquals(4_000_00L, nw.lentReceivablesPaise)
        assertEquals(2_000_00L, nw.borrowedPayablesPaise)
        assertEquals(252_000_00L, nw.netWorthPaise)
        // IDFC preset = 5.00% -> 5% of Rs 2,00,000 = Rs 10,000/yr
        assertEquals(10_000_00L, nw.annualSavingsInterestPaise)
    }

    @Test
    fun taxEngineComparesNewRebateAndOldDeductionsAccurately() {
        val report12L = TaxEngine.compareRegimes(
            inputs = TaxProfileInputs(extra80cPaise = 15_000_000L, health80dPaise = 2_500_000L),
            latestSalary = SalaryRecordEntity(
                employerName = "Acme",
                designation = "Eng",
                effectiveDateMillis = 0L,
                monthlyGrossPaise = 10_000_000L,
                fixedCompensationPaise = 120_000_000L,
                variableCompensationPaise = 0L,
                annualCtcPaise = 120_000_000L, // Rs 12L
                actualInHandPaise = 8_500_000L,
                deductionsPaise = 0L,
                pfContributionPaise = 360_000L // Rs 3,600/mo -> 43,200/yr
            ),
            investments = emptyList(),
            loans = emptyList(),
            savingsInterestPaise = 800_000L // Rs 8,000 -> covered by 80TTA
        )
        // New regime taxable = 12.08L - 0.75L = 11.33L <= 12L => zero tax via 87A!
        assertEquals(0L, report12L.newRegime.totalTaxPaise)
        assertTrue(report12L.oldRegime.totalTaxPaise > 0L)
        assertEquals(TaxRegime.NEW, report12L.recommendedRegime)

        // High deductions + Home loan 24b can tip Old Regime ahead at higher income
        val highDedReport = TaxEngine.compareRegimes(
            inputs = TaxProfileInputs(
                annualIncomeOverridePaise = 180_000_000L, // Rs 18L
                extra80cPaise = 15_000_000L,
                nps80ccd1bPaise = 5_000_000L,
                health80dPaise = 5_000_000L,
                homeLoan24bPaise = 20_000_000L
            ),
            latestSalary = null,
            investments = emptyList(),
            loans = listOf(
                LoanEntity(
                    name = "Home",
                    lender = "SBI",
                    loanType = LoanType.HOME.name,
                    originalPrincipalPaise = 300_000_000L,
                    interestRateBps = 850,
                    emiAmountPaise = 2_600_000L,
                    startDateMillis = 0L,
                    tenureMonths = 240
                )
            ),
            savingsInterestPaise = 1_000_000L
        )
        assertEquals(15_000_000L, highDedReport.oldRegime.deductions.first { it.section == "80C" }.claimedPaise)
        assertEquals(5_000_000L, highDedReport.oldRegime.deductions.first { it.section == "80CCD(1B)" }.claimedPaise)
        assertEquals(20_000_000L, highDedReport.oldRegime.deductions.first { it.section == "24(b)" }.claimedPaise)
        assertTrue(highDedReport.oldRegime.totalDeductionsPaise > highDedReport.newRegime.totalDeductionsPaise)
    }

    @Test
    fun safeToSpendMonteCarloAndGoalSaveVsLoan() {
        val now = 1_780_000_000_000L
        val acc = AccountEntity(id = "s1", name = "SBI", type = AccountType.SAVINGS.name, openingBalancePaise = 50_000_00L)
        val bill = RecurringPaymentEntity(
            title = "Internet",
            amountPaise = 1_000_00L,
            nextDueDateMillis = now + dayMs
        )
        val safe = PlanningEngine.computeSafeToSpend(
            accounts = listOf(acc),
            transactions = emptyList(),
            recurring = listOf(bill),
            cards = emptyList(),
            loans = emptyList(),
            nowMillis = now
        )
        assertEquals(50_000_00L, safe.liquidBalancePaise)
        assertEquals(1_000_00L, safe.upcomingBillsThisMonthPaise)
        assertEquals(49_000_00L, safe.safeToSpendPaise)
        assertEquals(safe.safeToSpendPaise / safe.daysRemainingInMonth, safe.dailyAllowancePaise)

        val goal = SavingsGoalEntity(
            name = "Emergency Fund",
            targetAmountPaise = 300_000_00L,
            savedAmountPaise = 100_000_00L,
            deadlineMillis = now + 24L * 30L * dayMs
        )
        val highContrib = PlanningEngine.simulateGoalMonteCarlo(goal, monthlyContributionPaise = 12_000_00L, nowMillis = now)
        val lowContrib = PlanningEngine.simulateGoalMonteCarlo(goal, monthlyContributionPaise = 2_000_00L, nowMillis = now)
        assertTrue(highContrib.probabilityPercent > lowContrib.probabilityPercent)
        assertTrue(highContrib.p90OptimisticPaise >= highContrib.medianFinalPaise)
        assertTrue(highContrib.medianFinalPaise >= highContrib.p10ConservativePaise)

        val saveVsLoan = PlanningEngine.compareGoalSaveVsLoan(goal, loanInterestRateBps = 1200, tenureMonths = 24)
        assertEquals(200_000_00L, saveVsLoan.shortfallPaise)
        assertTrue(saveVsLoan.totalLoanInterestPaise > 0L)
        assertTrue(saveVsLoan.netSaveAdvantagePaise > saveVsLoan.totalLoanInterestPaise)
    }

    @Test
    fun recurringDetectionAndPriceChangeAlertsWork() {
        val now = 1_780_000_000_000L
        val txs = listOf(
            TransactionEntity(id = "n1", amountPaise = 649_00L, merchant = "NETFLIX COM", timestampMillis = now - 60L * dayMs),
            TransactionEntity(id = "n2", amountPaise = 649_00L, merchant = "NETFLIX COM", timestampMillis = now - 30L * dayMs),
            TransactionEntity(id = "s1", amountPaise = 199_00L, merchant = "Spotify", timestampMillis = now - 32L * dayMs),
            TransactionEntity(id = "s2", amountPaise = 249_00L, merchant = "Spotify", timestampMillis = now - 2L * dayMs)
        )
        val tracked = listOf(
            RecurringPaymentEntity(id = "rec-spot", title = "Spotify", amountPaise = 199_00L, nextDueDateMillis = now + 28L * dayMs)
        )
        val candidates = RecurringDetectionEngine.detectRecurringCandidates(txs, tracked, nowMillis = now)
        assertEquals(1, candidates.size)
        assertEquals("NETFLIX COM", candidates.single().title)
        assertEquals(RecurrenceFrequency.MONTHLY, candidates.single().frequency)

        val priceAlerts = RecurringDetectionEngine.detectPriceChanges(txs, tracked, nowMillis = now)
        assertEquals(1, priceAlerts.size)
        assertEquals("Spotify", priceAlerts.single().title)
        assertEquals(50_00L, priceAlerts.single().deltaPaise)
        assertEquals(25, priceAlerts.single().percentChange)
    }

    @Test
    fun priceAlertsIgnorePaymentsThatVaryEachTime() {
        val now = 1_780_000_000_000L
        fun charges(name: String, vararg rupees: Long, gap: Long = 30L) = rupees.mapIndexed { i, r ->
            TransactionEntity(id = "$name$i", amountPaise = r * 100, merchant = name, timestampMillis = now - (rupees.size - i) * gap * dayMs)
        }
        val rides = charges("UBER INDIA SYST", 120, 75, 93, gap = 7)
        assertTrue(RecurringDetectionEngine.detectPriceChanges(rides, emptyList(), nowMillis = now).isEmpty())
        val trackedRide = RecurringPaymentEntity(id = "r", title = "Uber India Syst", amountPaise = 75_00L, nextDueDateMillis = now)
        assertTrue(RecurringDetectionEngine.detectPriceChanges(rides, listOf(trackedRide), nowMillis = now).isEmpty())
        val twoRides = charges("UBER INDIA SYST", 75, 93, gap = 7)
        assertTrue(RecurringDetectionEngine.detectPriceChanges(twoRides, emptyList(), nowMillis = now).isEmpty())
        assertEquals(1, RecurringDetectionEngine.detectPriceChanges(charges("Netflix", 199, 199, 249), emptyList(), nowMillis = now).size)
    }

    @Test
    fun salaryDateComesFromPastCredits() {
        fun at(month: Int, day: Int) = Calendar.getInstance().apply { clear(); set(2026, month, day, 11, 0) }.timeInMillis
        fun pay(month: Int, day: Int) = TransactionEntity(
            amountPaise = 46_700_00L, type = TransactionType.INCOME.name, categoryId = "cat_salary", merchant = "Acme", timestampMillis = at(month, day)
        )
        val paid = listOf(pay(Calendar.OCTOBER, 7), pay(Calendar.NOVEMBER, 6), pay(Calendar.DECEMBER, 7))
        val next = CareerEngine.nextSalaryMillis(46_700_00L, paid, at(Calendar.DECEMBER, 24))!!
        assertEquals(7, com.example.core.util.DateUtils.dayOfMonth(next))
        assertTrue(next > at(Calendar.DECEMBER, 31))
        // Arrived a day early: no reminder for the same payday.
        assertEquals(null, CareerEngine.nextSalaryMillis(46_700_00L, paid.take(2), at(Calendar.NOVEMBER, 6)))
        assertEquals(null, CareerEngine.nextSalaryMillis(46_700_00L, emptyList(), at(Calendar.DECEMBER, 24)))
    }

    @Test
    fun splitTransactionsDistributeAcrossBudgetAndCategoryBreakdown() {
        val cal = Calendar.getInstance()
        val now = cal.timeInMillis
        val monthKey = com.example.core.util.DateUtils.currentMonthKey(now)
        val tx = TransactionEntity(
            id = "tx-amazon",
            amountPaise = 1_000_00L,
            type = TransactionType.EXPENSE.name,
            timestampMillis = now,
            categoryId = "cat_shopping",
            merchant = "Amazon"
        )
        val splits = listOf(
            TransactionSplitEntity(transactionId = "tx-amazon", categoryId = "cat_groceries", amountPaise = 600_00L),
            TransactionSplitEntity(transactionId = "tx-amazon", categoryId = "cat_shopping", amountPaise = 400_00L)
        )
        val categories = listOf(
            CategoryEntity(id = "cat_groceries", name = "Groceries"),
            CategoryEntity(id = "cat_shopping", name = "Shopping")
        )
        val breakdown = AnalyticsEngine.categoryBreakdown(monthKey, listOf(tx), categories, splits)
            .associateBy { it.categoryId }
        assertEquals(600_00L, breakdown["cat_groceries"]?.amountPaise)
        assertEquals(400_00L, breakdown["cat_shopping"]?.amountPaise)

        val groceryBudget = BudgetEntity(id = "b1", name = "Groceries", categoryId = "cat_groceries", monthKey = monthKey, limitPaise = 5_000_00L)
        val spent = AccountingEngine.computeMonthlyBudgetSpentPaise(groceryBudget, listOf(tx), mapOf(tx.id to tx), splits)
        assertEquals(600_00L, spent)
    }
}
