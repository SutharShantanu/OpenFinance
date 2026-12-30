package com.example.platform.files

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.EncryptedReceiptMeta
import com.example.core.security.ReceiptCryptoManager
import com.example.data.local.DatabaseHealthStatus
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DeleteGroup
import com.example.data.local.entity.IncomeEntryEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.PfAccountEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsMessage
import com.example.platform.backup.LocalBackups
import java.io.File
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AppStorageTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var storage: AppStorage
    private val slip get() = File(context.filesDir, "payslips_local/p.pdf")
    private val receipt get() = File(context.filesDir, "encrypted_receipts/r1.enc")

    @Before
    fun setup(): Unit = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        prefs.setIgnoreMessagesUntil(0)
        repo = FinanceRepository(db.dao(), prefs, db)
        storage = AppStorage(context, repo, db, LocalBackups(context, repo, prefs, { it }, { it }))
        repo.ensureDefaultCategories()
        db.dao().upsertAccounts(listOf(AccountEntity(id = "a", name = "Main", type = "SAVINGS", openingBalancePaise = 1_000_00L, reconciliationOffsetPaise = 7L)))
        db.dao().upsertCreditCards(listOf(CreditCardEntity(id = "c", bankName = "ICICI", nickname = "Card", lastFourDigits = "9999", creditLimitPaise = 1_00_000_00L, statementBalancePaise = 500_00L, lastStatementMillis = 1_000L)))
        db.dao().upsertLoans(listOf(LoanEntity(id = "l", name = "Car", lender = "Bank", originalPrincipalPaise = 100_000_00L, interestRateBps = 0, emiAmountPaise = 1_000_00L, tenureMonths = 12, startDateMillis = 1L)))
        ReceiptCryptoManager.storeWithId(context, "r1", EncryptedReceiptMeta("b.jpg", "image/jpeg"), byteArrayOf(1, 2, 3)) { it }
        repo.saveTransaction(TransactionEntity(id = "t", amountPaise = 250_25L, accountId = "a", merchant = "Shop", timestampMillis = 5_000L, receiptUri = ReceiptCryptoManager.SCHEME_PREFIX + "r1", paymentTarget = "loan:l"))
        repo.saveTransaction(TransactionEntity(id = "k", amountPaise = 90_00L, creditCardId = "c", merchant = "Card shop", timestampMillis = 5_000L))
        repo.saveTransaction(TransactionEntity(id = "w", amountPaise = 40_00L, type = "INCOME", accountId = "a", categoryId = "cat_pf", merchant = "EPFO", timestampMillis = 1_790_000_000_000L))
        db.dao().upsertPfAccounts(listOf(PfAccountEntity(openingBalancePaise = 5_000_00L, openingBalanceDate = "2026-01-01")))
        db.dao().upsertIncomeEntries(listOf(IncomeEntryEntity(id = "e", sourceId = "s", periodKey = "2026-12", expectedAmountPaise = 1, expectedDateMillis = 1L, linkedTransactionId = "t")))
        slip.parentFile!!.mkdirs(); slip.writeText("pdf")
        db.dao().upsertPayslipRecord(PayslipRecordEntity(id = "p", monthKey = "2026-11", employerName = "Acme", localFilePath = slip.path))
    }

    @After
    fun tearDown() {
        db.close()
        context.filesDir.deleteRecursively()
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private suspend fun owed() = AccountingEngine.computeCreditCardSummary(db.dao().getCreditCardsOnce().single(), db.dao().getTransactionsOnce()).currentOutstandingPaise

    @Test
    fun `deleting transactions leaves every balance as it was`(): Unit = runBlocking {
        val balance = repo.accountBalances(); val owed = owed(); val pf = repo.pfBalance.first()!!.totalPaise
        storage.delete(setOf(DeleteGroup.TRANSACTIONS))
        assertEquals(0, db.dao().getAllTransactionsIncludingDeleted().size)
        assertEquals(balance, repo.accountBalances())
        assertEquals(owed, owed())
        assertEquals(pf, repo.pfBalance.first()!!.totalPaise)
        assertNull(db.dao().getIncomeEntriesOnce().single().linkedTransactionId)
        assertFalse("receipts go with their transactions", receipt.exists())
        assertTrue(slip.exists())
        assertEquals("no copies left in the outbox", 0, db.dao().observeSyncOutbox().first().size)
        assertEquals(1, db.dao().getLoansOnce().size)
    }

    @Test
    fun `deleted entries don't come back from old bank messages, new ones still arrive`(): Unit = runBlocking {
        fun sms(at: Long) = SmsMessage("AD-HDFCBK", "Rs.321.45 debited from A/c XX4821 to VPA food@okaxis (UPI Ref 612345678901).", at)
        storage.delete(setOf(DeleteGroup.ACCOUNTS))
        assertEquals(0, db.dao().getAccountsOnce().size)
        assertEquals("transactions go with their accounts", 0, db.dao().getTransactionsOnce().size)
        val now = System.currentTimeMillis()
        repo.syncFromSms(listOf(sms(now - 86_400_000L)), now)
        assertEquals(0, db.dao().getTransactionsOnce().size)
        repo.syncFromSms(listOf(sms(now + 60_000L)), now + 61_000L)
        assertEquals(1, db.dao().getTransactionsOnce().size)
    }

    @Test
    fun `other groups delete only their own records and files`(): Unit = runBlocking {
        val balance = repo.accountBalances()
        storage.delete(setOf(DeleteGroup.PLANS))
        assertEquals(0, db.dao().getLoansOnce().size)
        assertNull("a payment no longer points to a deleted loan", db.dao().getTransactionById("t")!!.paymentTarget)
        storage.delete(setOf(DeleteGroup.SALARY))
        assertEquals(0, db.dao().getAllPayslipRecordsIncludingDeleted().size)
        assertFalse(slip.exists())
        assertTrue(receipt.exists())
        storage.delete(setOf(DeleteGroup.DOCUMENTS))
        assertFalse(receipt.exists())
        assertNull(db.dao().getTransactionById("t")!!.receiptUri)
        assertEquals(3, db.dao().getTransactionsOnce().size)
        assertEquals(balance, repo.accountBalances())
        assertEquals("only deleting transactions ignores old messages", 0L, prefs.preferences.first().ignoreMessagesUntilMillis)
    }

    @Test
    fun `cleanup removes only files no record uses`(): Unit = runBlocking {
        val old = System.currentTimeMillis() - 3 * 86_400_000L
        val stray = File(slip.parentFile, "stray.pdf").apply { writeText("12345"); setLastModified(old) }
        val fresh = File(slip.parentFile, "fresh.pdf").apply { writeText("draft") }
        slip.setLastModified(old); receipt.setLastModified(old)
        db.dao().upsertTransactions(listOf(db.dao().getTransactionById("t")!!.copy(isDeleted = true)))
        File(context.cacheDir, "receipt_preview").apply { mkdirs() }.resolve("x").writeText("1234567890")
        val u = storage.usage()
        assertEquals(listOf(stray), u.leftovers)
        assertTrue(u.cache >= 10 && u.documents > 0)
        assertEquals(5L, storage.deleteLeftovers())
        assertTrue(slip.exists() && receipt.exists() && fresh.exists())
        assertTrue(storage.clearCache() >= 10)
        assertEquals(0L, storage.usage().cache)
        assertTrue(storage.checkDatabase() is DatabaseHealthStatus.Healthy)
    }
}
