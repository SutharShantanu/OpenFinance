package com.example.core.security

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.InvestmentEntity
import com.example.data.local.entity.InvestmentKind
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import kotlinx.coroutines.flow.first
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
class BackupAndSecurityTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun restoreMergePreservesNewerLocalEditsAndAddsMissingRows(): Unit = runBlocking {
        val ctx = context()
        val prefs = UserPreferencesRepository(ctx, isDecoy = false)
        val sourceDb = Room.inMemoryDatabaseBuilder(ctx, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val targetDb = Room.inMemoryDatabaseBuilder(ctx, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val sourceRepo = FinanceRepository(sourceDb.dao(), prefs, sourceDb)
            val targetRepo = FinanceRepository(targetDb.dao(), prefs, targetDb)

            sourceDb.dao().upsertAccounts(
                listOf(
                    AccountEntity(
                        id = "acc-shared",
                        name = "Old Backup Name",
                        openingBalancePaise = 100_00L,
                        createdAt = 100L,
                        updatedAt = 100L,
                        revision = 1
                    ),
                    AccountEntity(
                        id = "acc-backup-only",
                        name = "Backup Wallet",
                        openingBalancePaise = 500_00L,
                        createdAt = 200L,
                        updatedAt = 200L,
                        revision = 1
                    ),
                    AccountEntity(
                        id = "acc-stale-local",
                        name = "Updated In Backup",
                        openingBalancePaise = 900_00L,
                        createdAt = 100L,
                        updatedAt = 800L,
                        revision = 4
                    )
                )
            )
            sourceDb.dao().upsertTransaction(
                TransactionEntity(
                    id = "tx-backup",
                    amountPaise = 250_00L,
                    accountId = "acc-backup-only",
                    merchant = "Metro",
                    tagsCsv = "travel",
                    updatedAt = 200L,
                    revision = 1
                )
            )
            sourceDb.dao().upsertTransactionSplits(
                listOf(TransactionSplitEntity(id = "sp-1", transactionId = "tx-backup", categoryId = "cat_travel", amountPaise = 250_00L, updatedAt = 200L, revision = 1))
            )
            sourceDb.dao().upsertInvestment(
                InvestmentEntity(id = "inv-1", kind = InvestmentKind.FD.name, name = "Backup FD", principalPaise = 50_000_00L, currentValuePaise = 50_000_00L, updatedAt = 200L, revision = 1)
            )
            sourceDb.dao().upsertPersonDebt(
                PersonDebtEntity(id = "iou-1", personName = "Karan", direction = DebtDirection.LENT.name, amountPaise = 1_500_00L, updatedAt = 200L, revision = 1)
            )
            val oldPayment = TransactionEntity(id = "deleted-payment", amountPaise = 500, updatedAt = 10, revision = 1)
            targetDb.dao().upsertTransaction(oldPayment)
            sourceDb.dao().upsertTransaction(oldPayment.copy(isDeleted = true, updatedAt = 20, revision = 2))
            val backupJson = sourceRepo.exportJsonBackupString()

            targetDb.dao().upsertAccounts(
                listOf(
                    AccountEntity(
                        id = "acc-shared",
                        name = "Newer Local Edit",
                        openingBalancePaise = 300_00L,
                        createdAt = 100L,
                        updatedAt = 500L,
                        revision = 3
                    ),
                    AccountEntity(
                        id = "acc-local-only",
                        name = "Local Only Account",
                        openingBalancePaise = 700_00L,
                        createdAt = 300L,
                        updatedAt = 300L,
                        revision = 1
                    ),
                    AccountEntity(
                        id = "acc-stale-local",
                        name = "Stale Local Name",
                        openingBalancePaise = 100_00L,
                        createdAt = 100L,
                        updatedAt = 150L,
                        revision = 1
                    )
                )
            )

            val summary = targetRepo.restoreFromJsonPayload(backupJson, replaceExisting = false)
            assertFalse(targetDb.dao().getTransactionsOnce().any { it.id == oldPayment.id })
            assertFalse(summary.replaced)
            assertTrue(summary.skippedOlder >= 1)
            assertTrue(summary.addedOrUpdated >= 3)

            val mergedAccounts = targetDb.dao().getAccountsOnce().associateBy { it.id }
            assertEquals("Newer Local Edit", mergedAccounts["acc-shared"]?.name)
            assertEquals(300_00L, mergedAccounts["acc-shared"]?.openingBalancePaise)
            assertEquals("Local Only Account", mergedAccounts["acc-local-only"]?.name)
            assertEquals("Backup Wallet", mergedAccounts["acc-backup-only"]?.name)
            assertEquals("Updated In Backup", mergedAccounts["acc-stale-local"]?.name)
            assertNotNull(targetDb.dao().getTransactionById("tx-backup"))
            assertEquals("travel", targetDb.dao().getTransactionById("tx-backup")?.tagsCsv)
            assertEquals(1, targetDb.dao().getTransactionSplitsOnce().size)
            assertEquals(1, targetDb.dao().getInvestmentsOnce().size)
            assertEquals(1, targetDb.dao().getPersonDebtsOnce().size)
        } finally {
            sourceDb.close()
            targetDb.close()
        }
    }

    @Test
    fun decoyPinRejectsDuplicateAndDistinguishesFromPrimary(): Unit = runBlocking {
        val ctx = context()
        val prefsRepo = UserPreferencesRepository(ctx, isDecoy = false)
        prefsRepo.setAppLockPin("1357")

        assertFalse(prefsRepo.setDecoyPin("1357"))
        assertTrue(prefsRepo.setDecoyPin("2468"))

        val prefs = prefsRepo.preferences.first()
        assertTrue(prefs.hasAppPin)
        assertTrue(prefs.hasDecoyPin)

        val primaryResult = prefsRepo.verifyPinDetailed("1357")
        assertTrue(primaryResult is PinVerification.Success && !primaryResult.isDecoy)

        val decoyResult = prefsRepo.verifyPinDetailed("2468")
        assertTrue(decoyResult is PinVerification.Success && decoyResult.isDecoy)

        val wrongResult = prefsRepo.verifyPinDetailed("0000")
        assertTrue(wrongResult is PinVerification.Failure)

        // Screenshot blocking follows App Lock by default until explicitly toggled off.
        assertTrue(prefsRepo.preferences.first().screenshotBlockingEnabled)
        prefsRepo.setScreenshotBlockingEnabled(false)
        val afterDisable = prefsRepo.preferences.first()
        assertTrue(afterDisable.appLockEnabled)
        assertFalse(afterDisable.screenshotBlockingEnabled)

        // Cleanup so subsequent runs stay independent.
        prefsRepo.setAppLockPin(null)
    }

    @Test
    fun decoyWorkspaceStaysIsolatedInMemory(): Unit = runBlocking {
        val ctx = context()
        val realPrefs = UserPreferencesRepository(ctx, isDecoy = false)
        val decoyPrefs = UserPreferencesRepository(ctx, isDecoy = true)
        val realDb = OpenFinanceDatabase.buildInMemory(ctx)
        val decoyDb = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val decoyRepo = FinanceRepository(decoyDb.dao(), decoyPrefs, decoyDb)
            decoyRepo.seedDecoyWorkspace()

            assertTrue(decoyDb.dao().getAccountsOnce().isNotEmpty())
            assertTrue(realDb.dao().getAccountsOnce().isEmpty())

            decoyPrefs.setScreenshotBlockingEnabled(true)
            assertTrue(decoyPrefs.preferences.first().screenshotBlockingEnabled)
            assertNull(realDb.dao().getTransactionById(decoyDb.dao().getTransactionsOnce().first().id))
        } finally {
            decoyPrefs.setScreenshotBlockingEnabled(false)
            decoyDb.close()
            realDb.close()
        }
    }

    @Test
    fun manualPaymentLinkingRejectsActiveCrossTargetAndClearsInstallmentOnRelink(): Unit = runBlocking {
        val ctx = context()
        val prefsRepo = UserPreferencesRepository(ctx, isDecoy = true)
        val db = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val repo = FinanceRepository(db.dao(), prefsRepo, db)
            val now = System.currentTimeMillis()
            val card = CreditCardEntity(id = "c1", bankName = "HDFC", nickname = "Millennia", lastFourDigits = "1234", creditLimitPaise = 100_000_00L)
            val loan = LoanEntity(id = "l1", name = "Home Loan", lender = "SBI", originalPrincipalPaise = 500_000_00L, interestRateBps = 850, emiAmountPaise = 10_000_00L, startDateMillis = now - 30L * 86_400_000L, tenureMonths = 24)
            val bill = RecurringPaymentEntity(id = "r1", title = "Fiber", amountPaise = 999_00L, nextDueDateMillis = now)
            val tx = TransactionEntity(id = "tx1", amountPaise = 10_000_00L, merchant = "EMI", timestampMillis = now - 1_000L)

            repo.saveCreditCard(card)
            repo.saveLoan(loan)
            repo.saveRecurringPayment(bill)
            repo.saveTransaction(tx)

            assertTrue(repo.markNextEmiPaid(loan, tx, number = 1))
            assertEquals("loan:l1", db.dao().getTransactionById("tx1")?.paymentTarget)
            assertEquals(1, db.dao().getTransactionById("tx1")?.paymentInstallment)

            // Attempting to claim an already-linked loan payment as a card or recurring bill fails.
            assertFalse(repo.linkCardBillPayment(card.id, "HDFC ••1234", tx))
            assertFalse(repo.linkRecurringPayment(bill, now + 30L * 86_400_000L, tx))
            assertEquals("loan:l1", db.dao().getTransactionById("tx1")?.paymentTarget)

            // Once unlinked cleanly, re-linking to card clears old paymentInstallment cleanly.
            repo.unlinkLoanPayment(loan.id, tx.id)
            assertTrue(repo.linkCardBillPayment(card.id, "HDFC ••1234", tx))
            val cardLinked = db.dao().getTransactionById("tx1")!!
            assertEquals("card:c1", cardLinked.paymentTarget)
            assertNull(cardLinked.paymentInstallment)
            assertFalse(repo.markNextEmiPaid(loan, cardLinked, number = 1))
        } finally {
            db.close()
        }
    }

    @Test
    fun softDeletesAndSavesIncrementRevisionAndEmitOutbox(): Unit = runBlocking {
        val ctx = context()
        val prefsRepo = UserPreferencesRepository(ctx, isDecoy = true)
        prefsRepo.setSyncOutboxEnabled(true)
        val db = OpenFinanceDatabase.buildInMemory(ctx)
        try {
            val repo = FinanceRepository(db.dao(), prefsRepo, db)
            val now = System.currentTimeMillis()
            val card = CreditCardEntity(id = "c-rev", bankName = "ICICI", nickname = "Amazon", lastFourDigits = "4321", creditLimitPaise = 50_000_00L)
            val loan = LoanEntity(id = "l-rev", name = "Car", lender = "HDFC", originalPrincipalPaise = 300_000_00L, interestRateBps = 900, emiAmountPaise = 8_000_00L, startDateMillis = now, tenureMonths = 36)
            val salary = SalaryRecordEntity(id = "s-rev", employerName = "Acme", designation = "Eng", effectiveDateMillis = now, monthlyGrossPaise = 100_000_00L, fixedCompensationPaise = 100_000_00L, variableCompensationPaise = 0L, annualCtcPaise = 1_200_000_00L, actualInHandPaise = 85_000_00L, deductionsPaise = 15_000_00L, pfContributionPaise = 5_000_00L)
            val budget = BudgetEntity(id = "b-rev", name = "Food", monthKey = "2026-12", limitPaise = 5_000_00L)
            val goal = SavingsGoalEntity(id = "g-rev", name = "Trip", targetAmountPaise = 50_000_00L, deadlineMillis = now + 86_400_000L)
            val rec = RecurringPaymentEntity(id = "r-rev", title = "Gym", amountPaise = 1_500_00L, nextDueDateMillis = now)

            repo.saveCreditCard(card)
            repo.saveLoan(loan)
            repo.saveSalaryRecord(salary)
            repo.saveBudget(budget)
            repo.saveSavingsGoal(goal)
            repo.saveRecurringPayment(rec)

            repo.deleteCreditCardSoft(db.dao().getAllCreditCardsIncludingDeleted().single { it.id == card.id })
            repo.deleteLoanSoft(db.dao().getAllLoansIncludingDeleted().single { it.id == loan.id })
            repo.deleteSalaryRecordSoft(db.dao().getAllSalaryRecordsIncludingDeleted().single { it.id == salary.id })
            repo.deleteBudgetSoft(db.dao().getAllBudgetsIncludingDeleted().single { it.id == budget.id })
            repo.deleteGoalSoft(db.dao().getAllSavingsGoalsIncludingDeleted().single { it.id == goal.id })
            repo.deleteRecurringSoft(db.dao().getAllRecurringPaymentsIncludingDeleted().single { it.id == rec.id })

            assertEquals(3, db.dao().getAllCreditCardsIncludingDeleted().single().revision)
            assertEquals(3, db.dao().getAllLoansIncludingDeleted().single().revision)
            assertEquals(3, db.dao().getAllSalaryRecordsIncludingDeleted().single().revision)
            assertEquals(3, db.dao().getAllBudgetsIncludingDeleted().single().revision)
            assertEquals(3, db.dao().getAllSavingsGoalsIncludingDeleted().single().revision)
            assertEquals(3, db.dao().getAllRecurringPaymentsIncludingDeleted().single().revision)

            val outbox = db.dao().observeSyncOutbox().first()
            assertEquals(6, outbox.count { it.operation == "DELETE" })
        } finally {
            prefsRepo.setSyncOutboxEnabled(false)
            db.close()
        }
    }
}
