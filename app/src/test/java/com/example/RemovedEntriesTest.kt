package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.RemovedEntries
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the old sync deleted can be found and brought back; what the user deleted is never claimed to be such a case. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class RemovedEntriesTest {
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository
    private val run = 1_798_000_000_123L // the time one faulty sync wrote everywhere
    private val day = 86_400_000L
    private val acc = java.util.UUID.randomUUID().toString() // the settings outlive a test

    @Before fun setUp(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        prefs.setRestoredEntries(emptyList())
        repo = FinanceRepository(db.dao(), prefs, db)
        db.dao().upsertAccount(AccountEntity(id = acc, name = "HDFC", openingBalancePaise = 10_000_00L, createdAt = run - 300 * day))
    }

    @After fun tearDown() = db.close()

    private fun gone(id: String, at: Long, description: String = "Car Loan EMI #3", amount: Long = 5_000_00L) = TransactionEntity(
        id = id, amountPaise = amount, timestampMillis = run - 10 * day, accountId = acc, merchant = "Car loan", description = description,
        paymentMethod = PaymentMethod.AUTO_DEBIT.name, updatedAt = at, revision = 2, isDeleted = true
    )
    private fun scanned(id: String, at: Long, deleted: Boolean = false) =
        TransactionEntity(id = id, amountPaise = 77_00L, timestampMillis = run - 90 * day, accountId = acc, merchant = "Shop", source = TransactionSource.SMS_INBOX.name, isReviewed = false, updatedAt = at, isDeleted = deleted)
    private fun loan(id: String, name: String, principal: Long = 9_000_00L, created: Long = 1L, updated: Long = 1L, deleted: Boolean = false) = LoanEntity(
        id = id, name = name, lender = "HDFC Bank ••8510", loanType = LoanType.CREDIT_CARD_EMI.name, originalPrincipalPaise = principal, interestRateBps = 0,
        emiAmountPaise = 1_000_00L, startDateMillis = run - 30 * day, tenureMonths = 9, createdAt = created, updatedAt = updated, isDeleted = deleted
    )

    @Test fun `only the time of a live scanned entry makes it certain`() {
        fun find(vararg t: TransactionEntity) = RemovedEntries.find(t.toList(), emptyList()).associate { it.id to it.certain }
        assertEquals(mapOf("a" to true), find(gone("a", run), scanned("s", run)))
        assertEquals("another time", mapOf("a" to false), find(gone("a", run), scanned("s", run + 1)))
        assertEquals("the user can delete both at once", mapOf("a" to false), find(gone("a", run), scanned("s", run, deleted = true)))
        assertEquals("so can two typed ones", mapOf("a" to false, "b" to false), find(gone("a", run), gone("b", run)))
    }

    @Test fun `deletions that can't be the fault are not listed`() {
        val rows = listOf(
            gone("live", run).copy(isDeleted = false), gone("words", run, "Groceries"), gone("upi", run).copy(paymentMethod = PaymentMethod.UPI.name),
            gone("demo", run).copy(isDemoData = true), gone("logged", run), gone("later", run + 5 * day), scanned("s", run)
        )
        assertEquals(emptyList<String>(), RemovedEntries.find(rows, emptyList(), deletedByUser = setOf("logged"), fixedAtMillis = run + day).map { it.id })
    }

    @Test fun `a typed loan is certain by the time of the plan, a copy by the scan never is`() {
        val plan = loan("ccemi-1", "Phone", created = run)
        val found = RemovedEntries.find(emptyList(), listOf(
            plan, loan("typed", "My phone", updated = run, deleted = true), loan("maybe", "Old phone", updated = run + 9, deleted = true),
            loan("copy", "HDFC Bank ••8510 EMI", updated = run, deleted = true), loan("other", "Fridge", principal = 20_000_00L, updated = run, deleted = true)
        )).associateBy { it.id }
        assertEquals(setOf("typed", "maybe", "copy"), found.keys)
        assertEquals(listOf(true, false, false), listOf("typed", "maybe", "copy").map { found.getValue(it).certain })
        assertEquals("Phone", found.getValue("typed").twin)
    }

    @Test fun `restore keeps the entry whole and moves the balance, undo puts everything back`() = runBlocking {
        val lost = gone("a", run).copy(receiptUri = "openfinance-receipt:///r1", tagsCsv = "car", notes = "mine", linkedTransactionId = "x")
        db.dao().upsertTransactions(listOf(lost, gone("b", run + 7), scanned("s", run)))
        db.dao().upsertTransactionSplits(listOf(TransactionSplitEntity(id = "sp", transactionId = "a", categoryId = "cat_emi", amountPaise = 5_000_00L)))
        suspend fun balance() = AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        val before = balance()

        assertEquals("ids that aren't listed do nothing", 1, repo.restoreRemoved(setOf("a", "s", "nobody")))
        val back = db.dao().getTransactionsOnce().single { it.id == "a" }
        assertEquals(lost.copy(isDeleted = false, updatedAt = back.updatedAt, revision = 3), back)
        assertEquals(1, db.dao().getTransactionSplitsOnce().count { it.transactionId == "a" && !it.isDeleted })
        assertEquals(before - 5_000_00L, balance())
        assertEquals(listOf("b"), repo.removedEntries().map { it.id })
        assertEquals("a second time does nothing", 0, repo.restoreRemoved(setOf("a")))
    }

    @Test fun `undo removes it again with its proof, but not once the user changed it`() = runBlocking {
        db.dao().upsertTransactions(listOf(gone("a", run), gone("b", run), scanned("s", run)))
        assertEquals(2, repo.restoreRemoved(setOf("a", "b")))
        repo.saveTransaction(db.dao().getTransactionsOnce().single { it.id == "b" }.copy(notes = "checked"))
        assertEquals(1 to 1, repo.undoRestoreRemoved())
        assertNull(db.dao().getTransactionsOnce().firstOrNull { it.id == "a" })
        assertEquals("checked", db.dao().getTransactionsOnce().single { it.id == "b" }.notes)
        assertTrue("still certain after the undo", repo.removedEntries().single().certain)
        assertEquals(0 to 0, repo.undoRestoreRemoved())
        assertTrue(prefs.restoredEntries.first().isEmpty())
    }

    @Test fun `a balance confirmed after the entry stays as it is`() = runBlocking {
        db.dao().upsertTransactions(listOf(gone("a", run), scanned("s", run)))
        prefs.recordConfirmedBalanceTimestamp(acc, run - day)
        suspend fun balance() = AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        val before = balance()
        repo.restoreRemoved(setOf("a"))
        assertEquals(before, balance())
        repo.undoRestoreRemoved()
        assertEquals(before, balance())
    }

    @Test fun `a balance the user corrected after the deletion stays, one from before moves back`() = runBlocking {
        db.dao().upsertTransactions(listOf(gone("a", run), scanned("s", run)))
        suspend fun balance() = AccountingEngine.computeAccountBalancePaise(db.dao().getAccountsOnce().single(), db.dao().getTransactionsOnce())
        fun correction(id: String, at: Long) = TransactionEntity(id = id, amountPaise = 100_00L, type = "ADJUSTMENT", timestampMillis = at, accountId = acc, merchant = "Correction")
        db.dao().upsertTransaction(correction("before", run - day))
        val first = balance()
        repo.restoreRemoved(setOf("a"))
        assertEquals(first - 5_000_00L, balance())
        repo.undoRestoreRemoved()
        assertEquals(first, balance())

        db.dao().upsertTransaction(correction("after", run + day))
        val second = balance()
        repo.restoreRemoved(setOf("a"))
        assertEquals(second, balance())
        repo.undoRestoreRemoved()
        assertEquals(second, balance())
    }

    @Test fun `a loan comes back beside the plan and a similar entry is pointed out`() = runBlocking {
        db.dao().upsertLoans(listOf(loan("ccemi-1", "Phone", created = run), loan("typed", "My phone", updated = run, deleted = true)))
        db.dao().upsertTransactions(listOf(gone("a", run), scanned("s", run).copy(amountPaise = 5_000_00L, timestampMillis = run - 9 * day)))
        assertEquals("Shop", repo.removedEntries().single { it.id == "a" }.twin)
        assertEquals(1, repo.restoreRemoved(setOf("typed")))
        assertFalse(db.dao().getAllLoansIncludingDeleted().single { it.id == "typed" }.isDeleted)
        assertFalse(db.dao().getAllLoansIncludingDeleted().single { it.id == "ccemi-1" }.isDeleted)
    }
}
