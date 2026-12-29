package com.example.domain.engine

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.util.DateUtils
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.remainingPaise
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Sprint3PlanningEngineTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun budgetEvaluationRolloverRefundsTransfersCardPurchasesAndPending(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val now = System.currentTimeMillis()
            val monthKey = DateUtils.currentMonthKey(now)
            val budget = BudgetEntity(
                id = "b_food",
                name = "Food",
                categoryId = "cat_food",
                monthKey = monthKey,
                limitPaise = 10_000_00L,
                rolloverEnabled = true
            )
            repo.saveBudget(budget)

            val txs = listOf(
                // Regular debit expense: ₹4,000
                TransactionEntity(id = "e1", amountPaise = 4_000_00L, type = TransactionType.EXPENSE.name, categoryId = "cat_food", timestampMillis = now),
                // Credit card purchase: ₹3,000 (counts!)
                TransactionEntity(id = "e2", amountPaise = 3_000_00L, type = TransactionType.EXPENSE.name, creditCardId = "c1", categoryId = "cat_food", timestampMillis = now),
                // Linked refund: ₹1,000 (reduces!)
                TransactionEntity(id = "r1", amountPaise = 1_000_00L, type = TransactionType.REFUND.name, linkedTransactionId = "e1", categoryId = "cat_food", timestampMillis = now),
                // Transfer & CC repayment (excluded!)
                TransactionEntity(id = "x1", amountPaise = 5_000_00L, type = TransactionType.TRANSFER.name, categoryId = "cat_food", timestampMillis = now),
                TransactionEntity(id = "x2", amountPaise = 3_000_00L, type = TransactionType.TRANSFER.name, creditCardId = "c1", isCreditCardBillPayment = true, timestampMillis = now),
                // Pending transaction (excluded!)
                TransactionEntity(id = "p1", amountPaise = 9_000_00L, type = TransactionType.EXPENSE.name, categoryId = "cat_food", status = TransactionStatus.PENDING.name, timestampMillis = now)
            )
            txs.forEach { repo.saveTransaction(it) }

            val eval = BudgetEngine.evaluateBudget(budget, db.dao().getTransactionsOnce(), nowMillis = now)
            assertEquals(6_000_00L, eval.actualSpentPaise) // 4000 + 3000 - 1000
            assertEquals(4_000_00L, eval.remainingPaise)
            assertEquals(60, eval.consumedPercent)
            assertFalse(eval.isOverspent)
            assertTrue(eval.isProjectionEstimate)
            assertTrue(50 in eval.triggeredThresholds)

            // Rollover duplicate carries positive ₹4,000 into next month
            val nextBudget = repo.duplicateBudget(budget, rolloverMode = BudgetRolloverMode.POSITIVE_ONLY)
            assertEquals(BudgetEngine.nextMonthKey(monthKey), nextBudget.monthKey)
            assertEquals(4_000_00L, nextBudget.rolloverCarriedPaise)

            // Overspending rollover carries negative delta
            assertEquals(-2_000_00L, BudgetEngine.computeRolloverCarryForwardPaise(10_000_00L, 12_000_00L, BudgetRolloverMode.POSITIVE_AND_OVERSPEND))
            assertEquals(0L, BudgetEngine.computeRolloverCarryForwardPaise(10_000_00L, 12_000_00L, BudgetRolloverMode.POSITIVE_ONLY))
            assertEquals(0L, BudgetEngine.computeRolloverCarryForwardPaise(10_000_00L, 5_000_00L, BudgetRolloverMode.NONE))
        } finally {
            db.close()
        }
    }

    @Test
    fun savingsGoalsContributionsWithdrawalsAndVirtualNetWorthInvariant(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val acct = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 100_000_00L)
            val goal = SavingsGoalEntity(
                id = "g1",
                name = "Emergency",
                targetAmountPaise = 50_000_00L,
                savedAmountPaise = 0L,
                deadlineMillis = System.currentTimeMillis() + 180L * 86_400_000L
            )
            repo.saveAccount(acct)
            repo.saveSavingsGoal(goal)
            repo.addGoalContribution(goal, 20_000_00L, "a1", "First deposit")

            val savedGoal = db.dao().getSavingsGoalsOnce().single()
            assertEquals(20_000_00L, savedGoal.savedAmountPaise)

            // Virtual allocation never adds to net worth
            assertEquals(100_000_00L, AccountingEngine.computeNetWorthPaise(listOf(acct), emptyList(), emptyList(), emptyList()))
            val alloc = SavingsGoalsEngine.computeVirtualAllocation(acct, emptyList(), savedGoal.savedAmountPaise)
            assertEquals(20_000_00L, alloc.allocatedToGoalsPaise)
            assertEquals(80_000_00L, alloc.unallocatedAvailablePaise)

            // Withdraw ₹5,000 safely
            repo.withdrawGoalContribution(savedGoal, 5_000_00L, "a1", "Partial pull")
            val afterWithdraw = db.dao().getSavingsGoalsOnce().single()
            assertEquals(15_000_00L, afterWithdraw.savedAmountPaise)

            // Reject over-withdrawal
            assertTrue(runCatching { repo.withdrawGoalContribution(afterWithdraw, 99_000_00L, "a1") }.isFailure)

            val proj = SavingsGoalsEngine.evaluateGoal(afterWithdraw, assumedMonthlyContributionPaise = 5_000_00L)
            assertEquals(30, proj.progressPercent)
            assertEquals(35_000_00L, proj.remainingPaise)
            assertTrue(proj.isEstimate)
        } finally {
            db.close()
        }
    }

    @Test
    fun recurringMonthEndLeapYearAndIdempotentExecution(): Unit = runBlocking {
        // Jan 31, 2024 (leap year) -> Feb 29, 2024 -> Mar 31, 2024
        val jan31Leap = Calendar.getInstance().apply {
            set(2024, Calendar.JANUARY, 31, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val feb29 = RecurringPaymentsEngine.advanceDueDate(jan31Leap, RecurrenceFrequency.MONTHLY, anchorDayOfMonth = 31)
        val febCal = Calendar.getInstance().apply { timeInMillis = feb29 }
        assertEquals(Calendar.FEBRUARY, febCal.get(Calendar.MONTH))
        assertEquals(29, febCal.get(Calendar.DAY_OF_MONTH))
        val mar31 = RecurringPaymentsEngine.advanceDueDate(feb29, RecurrenceFrequency.MONTHLY, anchorDayOfMonth = 31)
        val marCal = Calendar.getInstance().apply { timeInMillis = mar31 }
        assertEquals(Calendar.MARCH, marCal.get(Calendar.MONTH))
        assertEquals(31, marCal.get(Calendar.DAY_OF_MONTH))

        // Idempotent atomic execution prevents duplicate transactions
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val acct = AccountEntity(id = "a_rec", name = "SBI", openingBalancePaise = 50_000_00L)
            repo.saveAccount(acct)
            val schedule = RecurringPaymentEntity(
                id = "rec_rent",
                title = "Rent",
                type = TransactionType.EXPENSE.name,
                amountPaise = 15_000_00L,
                frequency = RecurrenceFrequency.MONTHLY.name,
                nextDueDateMillis = jan31Leap,
                accountId = "a_rec"
            )
            repo.saveRecurringPayment(schedule)

            // Unexecuted schedule does not affect balance
            assertEquals(50_000_00L, AccountingEngine.computeAccountBalancePaise(acct, db.dao().getTransactionsOnce()))

            val exec1 = repo.executeRecurringPayment(schedule, nowMillis = jan31Leap)
            assertNotNull(exec1)
            assertEquals(35_000_00L, AccountingEngine.computeAccountBalancePaise(acct, db.dao().getTransactionsOnce()))

            // Duplicate call with same stale schedule object MUST return null
            val execDup = repo.executeRecurringPayment(schedule, nowMillis = jan31Leap + 1_000L)
            assertNull(execDup)
            assertEquals(1, db.dao().getTransactionsOnce().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun financialCalendarDeduplicatesAndIouSeparatesPrincipalAndInterest(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val now = System.currentTimeMillis()
            val acct = AccountEntity(id = "a_iou", name = "ICICI", openingBalancePaise = 50_000_00L)
            repo.saveAccount(acct)

            val loan = LoanEntity(id = "l1", name = "Home Loan", lender = "SBI", originalPrincipalPaise = 500_000_00L, interestRateBps = 900, emiAmountPaise = 10_000_00L, startDateMillis = now + 86_400_000L, tenureMonths = 60)
            val card = CreditCardEntity(id = "c1", bankName = "HDFC", nickname = "Visa", lastFourDigits = "1234", creditLimitPaise = 100_000_00L, statementBalancePaise = 5_000_00L)
            val cardSum = AccountingEngine.computeCreditCardSummary(card, emptyList(), now)
            val debt = PersonDebtEntity(id = "d1", personName = "Karan", direction = DebtDirection.LENT.name, amountPaise = 10_000_00L, dueMillis = now + 5L * 86_400_000L)
            repo.saveLoan(loan)
            repo.saveCreditCard(card)
            repo.savePersonDebt(debt)

            // Calendar deduplicates repeated source entries
            val events = FinancialCalendarEngine.buildEvents(
                loans = listOf(loan, loan),
                cards = listOf(cardSum, cardSum),
                personDebts = listOf(debt, debt),
                nowMillis = now,
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            )
            assertEquals(3, events.size)
            assertEquals(1, events.count { it.kind == CalendarEventKind.EMI })
            assertEquals(1, events.count { it.kind == CalendarEventKind.CREDIT_CARD_DUE })
            assertEquals(1, events.count { it.kind == CalendarEventKind.IOU_DUE })

            // IOU principal settlement is a TRANSFER (non-income); interest is separate INCOME
            repo.settlePersonDebtWithInterest(debt, principalPaise = 4_000_00L, interestOrFeePaise = 200_00L, accountId = "a_iou", nowMillis = now)
            val updated = db.dao().getPersonDebtsOnce().single()
            assertEquals(6_000_00L, updated.remainingPaise)
            val flow = AccountingEngine.computeMonthlyCashFlow(DateUtils.currentMonthKey(now), db.dao().getTransactionsOnce())
            assertEquals(200_00L, flow.incomePaise) // Only interest counts as income, never principal!
            assertEquals(0L, flow.expensePaise)

            val summary = IouEngine.summarize(db.dao().getPersonDebtsOnce(), now)
            assertEquals(6_000_00L, summary.totalReceivablePaise)
            assertEquals(0L, summary.totalPayablePaise)
        } finally {
            db.close()
        }
    }
}
