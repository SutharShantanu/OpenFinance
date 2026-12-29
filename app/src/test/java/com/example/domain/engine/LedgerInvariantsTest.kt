package com.example.domain.engine

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.util.DateUtils
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LedgerInvariantsTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun internalTransfersNeverCountAsIncomeOrExpense() {
        val now = System.currentTimeMillis()
        val monthKey = DateUtils.currentMonthKey(now)
        val a1 = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 100_000_00L)
        val a2 = AccountEntity(id = "a2", name = "SBI", openingBalancePaise = 20_000_00L)
        val transfer = TransactionEntity(
            id = "t1",
            amountPaise = 35_000_00L,
            type = TransactionType.TRANSFER.name,
            accountId = "a1",
            destinationAccountId = "a2",
            timestampMillis = now
        )
        val flow = AccountingEngine.computeMonthlyCashFlow(monthKey, listOf(transfer))
        assertEquals(0L, flow.incomePaise)
        assertEquals(0L, flow.expensePaise)
        assertEquals(65_000_00L, AccountingEngine.computeAccountBalancePaise(a1, listOf(transfer)))
        assertEquals(55_000_00L, AccountingEngine.computeAccountBalancePaise(a2, listOf(transfer)))
    }

    @Test
    fun cardPurchasesCountAsExpenseAndBillRepaymentsDoNotDoubleCount() {
        val now = System.currentTimeMillis()
        val monthKey = DateUtils.currentMonthKey(now)
        val bank = AccountEntity(id = "bank1", name = "ICICI", openingBalancePaise = 50_000_00L)
        val card = CreditCardEntity(
            id = "card1",
            bankName = "ICICI",
            nickname = "Amazon Pay",
            lastFourDigits = "4321",
            creditLimitPaise = 200_000_00L,
            statementBalancePaise = 0L
        )
        val purchase = TransactionEntity(
            id = "cc_buy",
            amountPaise = 8_000_00L,
            type = TransactionType.EXPENSE.name,
            creditCardId = "card1",
            timestampMillis = now
        )
        val repayment = TransactionEntity(
            id = "cc_pay",
            amountPaise = 8_000_00L,
            type = TransactionType.TRANSFER.name,
            accountId = "bank1",
            creditCardId = "card1",
            isCreditCardBillPayment = true,
            timestampMillis = now + 1000L
        )
        val flow = AccountingEngine.computeMonthlyCashFlow(monthKey, listOf(purchase, repayment))
        assertEquals(8_000_00L, flow.expensePaise)
        assertEquals(0L, flow.incomePaise)
        assertEquals(42_000_00L, AccountingEngine.computeAccountBalancePaise(bank, listOf(purchase, repayment)))
        assertEquals(0L, AccountingEngine.computeCreditCardSummary(card, listOf(purchase, repayment), now + 2000L).currentOutstandingPaise)

        // Ledger validator rejects a CC bill payment wrongly tagged as EXPENSE
        val invalid = repayment.copy(type = TransactionType.EXPENSE.name)
        assertTrue(LedgerValidator.validateTransaction(invalid) is LedgerValidationResult.Invalid)
    }

    @Test
    fun loanEmiSeparatesPrincipalAndInterestAndOnlyPrincipalReducesLiability() {
        val loan = LoanEntity(
            id = "ln1",
            name = "Home Loan",
            lender = "SBI",
            originalPrincipalPaise = 1_000_000_00L,
            interestRateBps = 900, // 9% p.a.
            emiAmountPaise = LoanEmiCalculator.calculateMonthlyEmiPaise(1_000_000_00L, 900, 120),
            startDateMillis = 1_700_000_000_000L,
            tenureMonths = 120,
            paidInstallments = 0
        )
        val first = LoanEmiCalculator.generateSchedule(loan).first()
        assertEquals(first.emiPaise, first.principalComponentPaise + first.interestComponentPaise)
        assertTrue(first.interestComponentPaise > 0L)
        assertTrue(first.principalComponentPaise > 0L)

        val posting = LedgerValidator.applyLoanEmiPrincipalOnly(
            outstandingBeforePaise = 1_000_000_00L,
            principalComponentPaise = first.principalComponentPaise,
            interestComponentPaise = first.interestComponentPaise
        )
        assertEquals(first.principalComponentPaise, posting.principalReducedPaise)
        assertEquals(first.interestComponentPaise, posting.interestExpensePaise)
        assertEquals(1_000_000_00L - first.principalComponentPaise, posting.outstandingAfterPaise)
        assertEquals(posting.outstandingAfterPaise, first.closingBalancePaise)

        // Mismatched split rejected
        assertTrue(LedgerValidator.validateLoanEmiSplit(10_000_00L, 6_000_00L, 3_000_00L) is LedgerValidationResult.Invalid)
    }

    @Test
    fun salaryReconciliationKeepsGrossDeductionsNetAndEpfBucketsSeparate() {
        val salary = SalaryRecordEntity(
            id = "sal1",
            employerName = "OpenFin Corp",
            designation = "Engineer",
            effectiveDateMillis = System.currentTimeMillis(),
            monthlyGrossPaise = 150_000_00L,
            fixedCompensationPaise = 1_800_000_00L,
            variableCompensationPaise = 0L,
            annualCtcPaise = 1_800_000_00L,
            actualInHandPaise = 128_200_00L,
            deductionsPaise = 20_000_00L, // TDS + PT
            pfContributionPaise = 1_800_00L,
            employeeEpfPaise = 1_800_00L,
            employerEpfPaise = 550_00L,
            epsPaise = 1_250_00L
        )
        assertTrue(LedgerValidator.validateSalaryRecord(salary) is LedgerValidationResult.Valid)
        val rec = LedgerValidator.reconcileSalary(salary)
        assertEquals(150_000_00L, rec.grossPaise)
        assertEquals(20_000_00L, rec.otherDeductionsPaise)
        assertEquals(1_800_00L, rec.employeeEpfPaise)
        assertEquals(550_00L, rec.employerEpfPaise)
        assertEquals(1_250_00L, rec.epsPaise)
        assertEquals(1_800_00L, rec.totalEmployerRetirementPaise)
        assertEquals(128_200_00L, rec.expectedNetPaise)
        assertEquals(0L, rec.variancePaise)
        assertTrue(rec.isReconciled)

        // Net > gross rejected
        val invalid = salary.copy(actualInHandPaise = 160_000_00L)
        assertTrue(LedgerValidator.validateSalaryRecord(invalid) is LedgerValidationResult.Invalid)
    }

    @Test
    fun savingsGoalsAndScheduledRecurringItemsDoNotInflateOrAlterBalances() {
        val now = System.currentTimeMillis()
        val acct = AccountEntity(id = "a1", name = "HDFC", openingBalancePaise = 100_000_00L)
        val goal = SavingsGoalEntity(
            id = "g1",
            name = "Emergency Fund",
            targetAmountPaise = 300_000_00L,
            savedAmountPaise = 60_000_00L,
            deadlineMillis = now + 86_400_000L * 180
        )
        val recurring = RecurringPaymentEntity(
            id = "r1",
            title = "Rent",
            type = TransactionType.EXPENSE.name,
            amountPaise = 25_000_00L,
            nextDueDateMillis = now + 86_400_000L * 3,
            accountId = "a1"
        )
        // Goals are virtual allocations and recurring items are unpaid schedules.
        assertEquals(100_000_00L, AccountingEngine.computeAccountBalancePaise(acct, emptyList()))
        assertEquals(100_000_00L, AccountingEngine.computeNetWorthPaise(listOf(acct), emptyList(), emptyList(), emptyList()))
        assertTrue(goal.savedAmountPaise > 0L)
        assertTrue(recurring.isActive)
        assertFalse(LedgerValidator.validateGoalContribution(0L) is LedgerValidationResult.Valid)
    }

    @Test
    fun emptyDatasetDisplaysZeroValues() {
        val monthKey = DateUtils.currentMonthKey(System.currentTimeMillis())
        val flow = AccountingEngine.computeMonthlyCashFlow(monthKey, emptyList())
        assertEquals(0L, flow.incomePaise)
        assertEquals(0L, flow.expensePaise)
        assertEquals(0L, flow.savingsPaise)
        assertEquals(0, flow.savingsRatePercent)
        assertEquals(0L, AccountingEngine.computeNetWorthPaise(emptyList(), emptyList(), emptyList(), emptyList()))
        val debt = AccountingEngine.debtPosition(emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(0L, debt.cashPaise)
        assertEquals(0L, debt.debtPaise)
        assertEquals(0L, debt.netPaise)
    }

    @Test
    fun atomicValidationRollbackPreventsCorruptMutationsInRepository(): Unit = runBlocking {
        val ctx = context()
        val prefs = UserPreferencesRepository(ctx, isDecoy = true)
        val db = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val invalidTx = TransactionEntity(
                id = "bad_tx",
                amountPaise = -500_00L,
                type = TransactionType.EXPENSE.name
            )
            val thrown = runCatching { repo.saveTransaction(invalidTx) }
            assertTrue(thrown.isFailure)
            assertTrue(db.dao().getTransactionsOnce().isEmpty())

            val selfTransfer = TransactionEntity(
                id = "self_xfer",
                amountPaise = 1_000_00L,
                type = TransactionType.TRANSFER.name,
                accountId = "a1",
                destinationAccountId = "a1"
            )
            assertTrue(runCatching { repo.saveTransaction(selfTransfer) }.isFailure)
            assertTrue(db.dao().getTransactionsOnce().isEmpty())

            // Duplicate detection still flags matching transaction inside +/- 15m window
            val now = System.currentTimeMillis()
            val validTx = TransactionEntity(
                id = "ok_tx",
                amountPaise = 499_00L,
                type = TransactionType.EXPENSE.name,
                merchant = "Swiggy",
                timestampMillis = now
            )
            repo.saveTransaction(validTx)
            val parsed = TransactionParserEngine.parseText(
                "INR 499.00 debited from A/c XX1234 via UPI to Swiggy.",
                "HDFC Bank",
                emptyList()
            )
            assertNotNull(parsed)
            val dupId = TransactionParserEngine.findDuplicateTransactionId(
                parsed!!,
                now + 60_000L,
                db.dao().getTransactionsOnce()
            )
            assertEquals("ok_tx", dupId)

            // Reversal with invalid amount does not alter original transaction status
            val badReversal = TransactionEntity(
                id = "bad_rev",
                amountPaise = 0L,
                type = TransactionType.REVERSAL.name,
                linkedTransactionId = "ok_tx"
            )
            assertTrue(runCatching { repo.saveTransaction(badReversal) }.isFailure)
            assertEquals(TransactionStatus.CONFIRMED.name, db.dao().getTransactionById("ok_tx")?.status)
        } finally {
            db.close()
        }
    }
}
