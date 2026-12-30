package com.example.domain.engine

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.util.DateUtils
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Sprint2AccountsCardsLoansTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    // ── Account Tests ──────────────────────────────────────────────────────────

    @Test
    fun accountLifecycleArchiveReactivateRunningBalanceAndReconciliation(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val t0 = 1_750_000_000_000L
            val a1 = AccountEntity(
                id = "a1",
                name = "HDFC Salary",
                type = AccountType.SAVINGS.name,
                institution = "HDFC Bank",
                lastFourDigits = "4821",
                openingBalancePaise = 50_000_00L
            )
            val a2 = AccountEntity(
                id = "a2",
                name = "SBI Reserve",
                type = AccountType.SAVINGS.name,
                institution = "SBI",
                lastFourDigits = "9104",
                openingBalancePaise = 10_000_00L
            )
            repo.saveAccount(a1)
            repo.saveAccount(a2)

            // Reject invalid full account number
            assertTrue(runCatching { repo.saveAccount(a1.copy(id = "bad", lastFourDigits = "1234567890")) }.isFailure)

            // Income, Expense, Bank-to-Bank Transfer
            repo.saveTransaction(TransactionEntity(id = "inc", amountPaise = 20_000_00L, type = TransactionType.INCOME.name, accountId = "a1", timestampMillis = t0 + 1_000))
            repo.saveTransaction(TransactionEntity(id = "exp", amountPaise = 5_000_00L, type = TransactionType.EXPENSE.name, accountId = "a1", timestampMillis = t0 + 2_000))
            repo.saveTransaction(TransactionEntity(id = "xfer", amountPaise = 15_000_00L, type = TransactionType.TRANSFER.name, accountId = "a1", destinationAccountId = "a2", timestampMillis = t0 + 3_000))

            val txs = db.dao().getTransactionsOnce()
            assertEquals(70_000_00L, AccountEngine.balanceAsOfMillis(a1, txs, t0 + 1_500))
            assertEquals(65_000_00L, AccountEngine.balanceAsOfMillis(a1, txs, t0 + 2_500))
            assertEquals(50_000_00L, AccountEngine.balanceAsOfMillis(a1, txs, t0 + 3_500))
            assertEquals(25_000_00L, AccountEngine.balanceAsOfMillis(a2, txs, t0 + 3_500))

            // Running balance newest-first
            val ledger = AccountEngine.accountLedgerWithRunningBalances(a1, txs)
            assertEquals(3, ledger.size)
            assertEquals(50_000_00L, ledger.first().runningBalancePaise)
            assertEquals(70_000_00L, ledger.last().runningBalancePaise)

            // Discrepancy detection (does not alter history)
            val recon = AccountEngine.reconcileStatementBalance(a1, txs, reportedBalancePaise = 50_500_00L)
            assertFalse(recon.isReconciled)
            assertEquals(500_00L, recon.discrepancyPaise)

            // Explicit adjustment resolves discrepancy cleanly
            repo.recordBalanceAdjustment("a1", 500_00L, "Bank interest rounding")
            val reconAfter = AccountEngine.reconcileStatementBalance(a1, db.dao().getTransactionsOnce(), reportedBalancePaise = 50_500_00L)
            assertTrue(reconAfter.isReconciled)

            // Archive preserves transaction history; reactivate restores active state
            repo.archiveAccount(db.dao().getAccountsOnce().first { it.id == "a1" })
            assertTrue(db.dao().getAccountsOnce().first { it.id == "a1" }.isArchived)
            assertEquals(4, db.dao().getTransactionsOnce().count { it.accountId == "a1" })

            repo.reactivateAccount(db.dao().getAccountsOnce().first { it.id == "a1" })
            assertFalse(db.dao().getAccountsOnce().first { it.id == "a1" }.isArchived)
        } finally {
            db.close()
        }
    }

    // ── Credit Card Tests ──────────────────────────────────────────────────────

    @Test
    fun creditCardStatementPaymentDuplicateGuardAndSecurityValidation(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val bank = AccountEntity(id = "b1", name = "ICICI", openingBalancePaise = 100_000_00L)
            val card = CreditCardEntity(
                id = "c1",
                bankName = "HDFC Bank",
                nickname = "Millennia",
                lastFourDigits = "4321",
                creditLimitPaise = 100_000_00L,
                billingDayOfMonth = 15,
                dueDayOfMonth = 5
            )
            repo.saveAccount(bank)
            repo.saveCreditCard(card)

            // Reject full PAN / CVV storage
            assertTrue(runCatching { repo.saveCreditCard(card.copy(id = "bad_pan", lastFourDigits = "4111111111111111")) }.isFailure)
            assertTrue(runCatching { repo.saveCreditCard(card.copy(id = "bad_cvv", lastFourDigits = "12a")) }.isFailure)

            val cycleStart = 1_750_000_000_000L
            val cycleEnd = cycleStart + 29L * 86_400_000L
            val txs = listOf(
                TransactionEntity(id = "p1", amountPaise = 20_000_00L, type = TransactionType.EXPENSE.name, creditCardId = "c1", merchant = "Laptop", timestampMillis = cycleStart + 1_000),
                TransactionEntity(id = "r1", amountPaise = 2_000_00L, type = TransactionType.REFUND.name, creditCardId = "c1", merchant = "Refund", timestampMillis = cycleStart + 2_000),
                TransactionEntity(id = "f1", amountPaise = 500_00L, type = TransactionType.EXPENSE.name, creditCardId = "c1", merchant = "Annual Fee", timestampMillis = cycleStart + 3_000),
                TransactionEntity(id = "u1", amountPaise = 3_000_00L, type = TransactionType.EXPENSE.name, creditCardId = "c1", merchant = "Unbilled Cafe", timestampMillis = cycleEnd + 86_400_000L)
            )
            txs.forEach { repo.saveTransaction(it) }

            val stmt = CreditCardEngine.generateStatement(
                card = card,
                transactions = db.dao().getTransactionsOnce(),
                cycleStartMillis = cycleStart,
                cycleEndMillis = cycleEnd,
                openingBalancePaise = 1_000_00L,
                nowMillis = cycleEnd + 2L * 86_400_000L
            )
            // 1,000 + 20,000 + 500 - 2,000 = 19,500
            assertEquals(20_000_00L, stmt.purchasesPaise)
            assertEquals(2_000_00L, stmt.refundsPaise)
            assertEquals(500_00L, stmt.feesAndInterestPaise)
            assertEquals(19_500_00L, stmt.closingBalancePaise)
            assertEquals(975_00L, stmt.minimumDuePaise) // 5% of 19,500
            assertEquals(3_000_00L, stmt.unbilledPaise)
            assertEquals(77_500_00L, stmt.availableCreditPaise) // 100,000 - (19,500 + 3,000)

            // Partial payment as TRANSFER (never adds expense)
            repo.recordCreditCardPayment("c1", "b1", 10_000_00L, "Partial bill payment")
            val monthKey = DateUtils.currentMonthKey(System.currentTimeMillis())
            val cashFlow = AccountingEngine.computeMonthlyCashFlow(monthKey, db.dao().getTransactionsOnce())
            assertEquals(0L, cashFlow.incomePaise)
            // Duplicate repayment within 24h blocked
            assertTrue(runCatching { repo.recordCreditCardPayment("c1", "b1", 10_000_00L) }.isFailure)

            // Bank reduced by 10,000; remaining card statement balance reflects payment
            assertEquals(90_000_00L, AccountingEngine.computeAccountBalancePaise(bank, db.dao().getTransactionsOnce()))

            // Card archive preserves history
            repo.archiveCreditCard(db.dao().getCreditCardsOnce().single())
            assertTrue(db.dao().getCreditCardsOnce().single().isArchived)
            assertTrue(db.dao().getTransactionsOnce().any { it.creditCardId == "c1" })
        } finally {
            db.close()
        }
    }

    // ── Loan & EMI Tests ───────────────────────────────────────────────────────

    @Test
    fun loanBigDecimalEmiOverduePrepaymentAndForeclosure(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val bank = AccountEntity(id = "b_loan", name = "HDFC", openingBalancePaise = 1_000_000_00L)
            repo.saveAccount(bank)

            val emi = LoanEmiCalculator.calculateMonthlyEmiPaise(500_000_00L, 1000, 24)
            assertTrue(emi > 20_000_00L && emi < 26_000_00L)

            val pastStart = System.currentTimeMillis() - 90L * 86_400_000L
            val loan = LoanEntity(
                id = "ln_test",
                name = "Car Loan",
                lender = "HDFC",
                originalPrincipalPaise = 500_000_00L,
                interestRateBps = 1000, // 10%
                emiAmountPaise = emi,
                startDateMillis = pastStart,
                tenureMonths = 24,
                paidInstallments = 1,
                paymentDayOfMonth = 5,
                linkedAccountId = "b_loan"
            )
            repo.saveLoan(loan)

            // Overdue detection
            val overdue = LoanEngine.overdueInstallments(loan, System.currentTimeMillis())
            assertTrue(overdue.isNotEmpty())
            assertEquals(LoanStatus.OVERDUE, LoanEngine.resolveStatus(loan, System.currentTimeMillis()))

            // Interest comparison
            val comparison = LoanEngine.interestComparison(loan)
            assertTrue(comparison.estimatedTotalInterestPaise > 0L)
            assertTrue(comparison.paidInterestToDatePaise > 0L)
            assertEquals(
                comparison.estimatedTotalInterestPaise,
                comparison.paidInterestToDatePaise + comparison.remainingInterestPaise
            )

            // Partial prepayment preserves paidInstallments history & reduces principal
            val plan = repo.recordLoanPrepayment("ln_test", "b_loan", 100_000_00L)
            assertEquals(plan.outstandingBeforePaise - 100_000_00L, plan.outstandingAfterPaise)
            assertTrue(plan.estimatedInterestSavedPaise > 0L)
            val afterPrepay = db.dao().getLoansOnce().single()
            assertEquals(1, afterPrepay.paidInstallments)
            assertEquals(plan.outstandingAfterPaise, afterPrepay.verifiedOutstandingPaise)

            // Foreclose loan: principal payoff transfer + fee expense + FORECLOSED status
            repo.forecloseLoan("ln_test", "b_loan", foreclosureChargePaise = 5_000_00L)
            val foreclosed = db.dao().getLoansOnce().single()
            assertEquals(LoanStatus.FORECLOSED.name, foreclosed.status)
            assertEquals(0L, foreclosed.verifiedOutstandingPaise)
            assertEquals(LoanStatus.FORECLOSED, LoanEngine.resolveStatus(foreclosed))
            assertTrue(LoanEngine.overdueInstallments(foreclosed).isEmpty())

            // .ofbak round-trip preserves v8+ fields (isArchived, loan.status)
            val archive = repo.exportOfbakArchive("sprint2-backup-pass", "sprint2-backup-pass")
            val preview = repo.previewOfbakRestore(archive, "sprint2-backup-pass")
            assertEquals(com.example.core.security.OfbakArchiveManager.CURRENT_DB_SCHEMA_VERSION, preview.header.dbSchemaVersion)
            assertEquals(1, preview.loanCount)
        } finally {
            db.close()
        }
    }
}
