package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which messages may change which account's balance. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AccountBalanceSourceTest {
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private val hour = 3_600_000L
    private val now = System.currentTimeMillis()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        repo = FinanceRepository(db.dao(), UserPreferencesRepository(context), db)
    }

    /** An account typed in by the user one day ago with ₹54,000. Ids are unique: preferences outlive a test. */
    private suspend fun typed(id: String, bank: String = "HDFC Bank", digits: String = "4821", provenance: BalanceProvenance = BalanceProvenance.CALCULATED) =
        repo.saveAccountWithBalance(
            AccountEntity(id = id, name = id, institution = bank, lastFourDigits = digits, balanceProvenance = provenance.name, createdAt = now - 24 * hour), 54_000_00L
        )

    private suspend fun account(id: String) = db.dao().getAccountsOnce().first { it.id == id }
    private suspend fun balance(id: String) = AccountingEngine.computeAccountBalancePaise(account(id), db.dao().getTransactionsOnce())
    private fun hdfcBalance(rupees: String, at: Long, digits: String = "4821") = SmsMessage("AD-HDFCBK-S", "Avl Bal in A/c XX$digits is INR $rupees", at)
    private fun sbiBalance(rupees: String, at: Long, digits: String = "4821") = SmsMessage("AD-SBIINB-S", "Avl Bal in A/c XX$digits is INR $rupees", at)
    private fun hdfcCredit(at: Long) = SmsMessage(
        "JX-HDFCBK-S", "HDFC Bank: Rs. 750.00 credited to a/c XXXXXX4821 on 02-12-26 by a/c linked to VPA test@oksbi (UPI Ref No 333380587986).", at
    )

    @Test
    fun `newer SMS from the same bank and digits updates a linked account`() = runBlocking {
        typed("m1")
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - hour)), now)
        assertEquals(48_000_00L, balance("m1"))
        assertEquals(BalanceProvenance.DISCOVERED.name, account("m1").balanceProvenance)
        assertEquals(1, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `another bank with the same digits never touches the account`() = runBlocking {
        typed("m2")
        val before = account("m2")
        repo.syncFromSms(listOf(sbiBalance("9,999.00", now - hour)), now)
        assertEquals(before, account("m2"))
        assertEquals(54_000_00L, balance("m2"))
        val sbi = db.dao().getAccountsOnce().single { it.id != "m2" }
        assertEquals(9_999_00L, balance(sbi.id))
    }

    @Test
    fun `two banks sharing digits are kept apart and never merged`() = runBlocking {
        typed("m3h")
        typed("m3s", bank = "SBI")
        db.dao().upsertTransaction(TransactionEntity(id = "own", amountPaise = 100_00L, accountId = "m3s", merchant = "Shop"))
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - 2 * hour), sbiBalance("1,000.00", now - hour)), now)
        assertEquals(setOf("m3h", "m3s"), db.dao().getAccountsOnce().map { it.id }.toSet())
        assertEquals(48_000_00L, balance("m3h"))
        assertEquals("m3s", db.dao().getTransactionById("own")!!.accountId)
        assertEquals(900_00L, balance("m3s"))
    }

    @Test
    fun `digits that only share the last three are different accounts`() = runBlocking {
        typed("m4")
        repo.syncFromSms(listOf(hdfcBalance("100.00", now - hour, digits = "9821")), now)
        assertEquals(54_000_00L, balance("m4"))
        assertEquals(2, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `two accounts at one bank keep their own balances`() = runBlocking {
        typed("m8a")
        typed("m8b", digits = "9821")
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - 3 * hour), hdfcBalance("7,000.00", now - 2 * hour, digits = "9821"), hdfcBalance("1.00", now - hour, digits = "821")), now)
        assertEquals(48_000_00L, balance("m8a"))
        assertEquals(7_000_00L, balance("m8b"))
        assertEquals(2, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `SMS older than the typed balance is ignored, and older entries don't shift it`() = runBlocking {
        typed("m5")
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - 48 * hour), hdfcCredit(now - 47 * hour)), now)
        assertEquals("m5", db.dao().getTransactionsOnce().single().accountId)
        assertEquals(54_000_00L, balance("m5"))
        // An entry after the typed balance still moves it.
        repo.syncFromSms(listOf(hdfcCredit(now - hour)), now)
        assertEquals(54_750_00L, balance("m5"))
    }

    @Test
    fun `a balance kept manual is never replaced by SMS or WhatsApp`() = runBlocking {
        typed("m6", provenance = BalanceProvenance.MANUAL)
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - hour)), now)
        assertNull(repo.applyConfirmedBalance("m6", 48_000_00L, now))
        assertEquals(54_000_00L, balance("m6"))
        assertEquals(1, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `correcting an SMS account holds until a newer bank message arrives`() = runBlocking {
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - 3 * hour)), now)
        val id = db.dao().getAccountsOnce().single().id
        assertEquals(48_000_00L, balance(id))
        repo.saveAccountWithBalance(account(id), 47_500_00L)
        val afterEdit = System.currentTimeMillis()
        // Same SMS again, plus one that was sent before the correction but read only now.
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - 3 * hour), hdfcBalance("48,200.00", now - hour)), afterEdit)
        assertEquals(47_500_00L, balance(id))
        repo.syncFromSms(listOf(hdfcBalance("46,000.00", afterEdit + hour)), afterEdit + 2 * hour)
        assertEquals(46_000_00L, balance(id))
    }

    @Test
    fun `account without a bank name is never matched`() = runBlocking {
        typed("m7", bank = "")
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - hour)), now)
        assertNull(repo.matchAccountForWhatsAppBalance("HDFC Bank", "4821")?.takeIf { it.id == "m7" })
        assertEquals(54_000_00L, balance("m7"))
        assertNotEquals(1, db.dao().getAccountsOnce().size)
    }

    @Test
    fun `duplicate rows made by SMS are still folded together`() = runBlocking {
        listOf("d1", "d2").forEach {
            db.dao().upsertAccount(AccountEntity(id = it, name = it, institution = "HDFC Bank", lastFourDigits = "4821", balanceProvenance = BalanceProvenance.DISCOVERED.name))
        }
        db.dao().upsertTransaction(TransactionEntity(id = "t", amountPaise = 100_00L, accountId = "d2", merchant = "Shop", timestampMillis = now - 5 * hour))
        repo.syncFromSms(listOf(hdfcBalance("48,000.00", now - hour)), now)
        val left = db.dao().getAccountsOnce().single()
        assertEquals(left.id, db.dao().getTransactionById("t")!!.accountId)
        assertEquals(48_000_00L, balance(left.id))
    }

    @Test
    fun `a detected entry only goes to an account it clearly belongs to`() {
        fun acct(id: String, bank: String, digits: String, source: BalanceProvenance) =
            AccountEntity(id = id, name = id, institution = bank, lastFourDigits = digits, balanceProvenance = source.name)
        val typed = acct("typed", "HDFC Bank", "4821", BalanceProvenance.CALCULATED)
        val linked = acct("linked", "HDFC Bank", "4821", BalanceProvenance.DISCOVERED)
        fun match(hint: String, source: String, vararg accounts: AccountEntity) =
            com.example.domain.engine.AccountMatcher.matchEntry(hint, source, accounts.toList(), emptyList()).first
        assertEquals("typed", match("XX4821", "HDFC Bank", typed))
        assertNull(match("XX4821", "State Bank of India", typed))
        assertEquals("a payment app names no bank", "typed", match("XX4821", "Google Pay (GPay)", typed))
        assertEquals("another bank's UPI app reports this account", "linked", match("X4821", "State Bank of India", linked))
        assertNull("no hint, no guess", match("", "HDFC Bank", typed))
        assertNull("two fit", match("XX821", "HDFC Bank", typed, acct("b", "HDFC Bank", "9821", BalanceProvenance.CALCULATED)))
    }
}
