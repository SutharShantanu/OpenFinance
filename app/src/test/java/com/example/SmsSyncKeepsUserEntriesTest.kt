package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.CardEmi
import com.example.domain.engine.CardEmiPlan
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A bank message sync must never remove or rewrite what the user entered, whatever it is called and whenever it was made. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SmsSyncKeepsUserEntriesTest {
    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private val now = 1_798_800_000_000L
    private val day = 86_400_000L
    private val legacy = 1_790_000_000_000L // before the builds that stopped inventing entries

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        repo = FinanceRepository(db.dao(), UserPreferencesRepository(context), db)
        runBlocking { db.dao().upsertAccount(AccountEntity(id = "acc", name = "HDFC", institution = "HDFC Bank", lastFourDigits = "4821")) }
    }

    @After fun tearDown() = db.close()

    private fun entry(id: String, description: String, created: Long, amount: Long = 5_000_00L, at: Long = now - 30 * day) = TransactionEntity(
        id = id, amountPaise = amount, timestampMillis = at, accountId = "acc", merchant = "Car loan", description = description,
        paymentMethod = PaymentMethod.AUTO_DEBIT.name, categoryId = "cat_emi", notes = "mine", createdAt = created, updatedAt = created
    )

    private fun debit(rupees: String, at: Long, payee: String = "CARLOAN") =
        SmsMessage("AD-HDFCBK-S", "Rs.$rupees debited from A/c XX4821 on 01-01-27 to UPI $payee. Avl Bal Rs.9000", at)

    private suspend fun transactions() = db.dao().getTransactionsOnce().filter { !it.isDeleted }

    @Test fun `entries with the words of old builds survive every sync unchanged`() = runBlocking {
        val typed = listOf(
            entry("old-rec", "Recurring payment", legacy), entry("new-rec", "Recurring payment", now),
            entry("old-emi", "Car Loan EMI #3", legacy), entry("new-emi", "Car Loan EMI #3", now),
            entry("changed", "EMI #3, paid late", now)
        )
        typed.forEach { db.dao().upsertTransaction(it) }
        repeat(3) { repo.syncFromSms(listOf(debit("431.00", now - day, "SHOP")), now) }
        val after = transactions().associateBy { it.id }
        typed.forEach { assertEquals(it, after[it.id]) }
        assertEquals("the message is posted once", 1, after.values.count { it.source == TransactionSource.SMS_INBOX.name })
    }

    @Test fun `an empty sync changes nothing`() = runBlocking {
        val typed = entry("e", "Recurring payment", legacy)
        db.dao().upsertTransaction(typed)
        repo.syncFromSms(emptyList(), now)
        assertEquals(listOf(typed), transactions())
    }

    @Test fun `a bank debit that may be the typed instalment waits for review`() = runBlocking {
        val typed = entry("e", "Car Loan EMI #3", now, at = now - 2 * day)
        db.dao().upsertTransaction(typed)
        val message = debit("5000.00", now - day)
        repeat(2) { repo.syncFromSms(listOf(message, message), now) }
        assertEquals("nothing counted twice, nothing removed", listOf(typed), transactions())
        val waiting = db.dao().getDetectionsOnce().single()
        assertEquals(DetectionStatus.PENDING.name, waiting.status)
        assertEquals("e", waiting.matchedDuplicateTxId)

        // Skipped once, it doesn't come back.
        db.dao().upsertDetection(waiting.copy(status = DetectionStatus.DISMISSED.name))
        repo.syncFromSms(listOf(message), now)
        assertEquals(DetectionStatus.DISMISSED.name, db.dao().getDetectionsOnce().single().status)
        assertEquals(listOf(typed), transactions())
    }

    @Test fun `partial matches are posted as before and leave the typed entry alone`() = runBlocking {
        val typed = entry("e", "Recurring payment", legacy, at = now - 20 * day)
        db.dao().upsertTransaction(typed)
        val grocery = entry("g", "Weekly shop", now, amount = 700_00L, at = now - 2 * day).copy(paymentMethod = PaymentMethod.UPI.name, merchant = "Market")
        db.dao().upsertTransaction(grocery)
        repo.syncFromSms(listOf(debit("5000.00", now - day), debit("4999.00", now - 20 * day), debit("700.00", now - day, "OTHER")), now)
        val after = transactions()
        assertTrue(typed in after && grocery in after)
        assertEquals("other day, other amount, ordinary purchase", 3, after.count { it.source == TransactionSource.SMS_INBOX.name })
    }

    @Test fun `recurring payments and loans the user made stay`() = runBlocking {
        val rent = RecurringPaymentEntity(id = "r", title = "EMI #3", amountPaise = 5_000_00L, nextDueDateMillis = now + day)
        val loan = LoanEntity(id = "l", name = "Car Loan EMI #3", lender = "HDFC Bank", originalPrincipalPaise = 1_00_000_00L, interestRateBps = 900, emiAmountPaise = 5_000_00L, startDateMillis = legacy, tenureMonths = 24)
        db.dao().upsertRecurringPayment(rent)
        db.dao().upsertLoan(loan)
        repeat(2) { repo.syncFromSms(listOf(debit("5000.00", now - day)), now) }
        assertEquals(rent, db.dao().getRecurringPaymentsOnce().single { it.id == "r" })
        assertEquals(loan.copy(installmentPayments = null), db.dao().getLoansOnce().single { it.id == "l" }.copy(installmentPayments = null))
    }

    @Test fun `a statement plan replaces the scan's own copy but never a typed loan`() = runBlocking {
        db.dao().upsertCreditCard(CreditCardEntity(id = "c", bankName = "HDFC Bank", nickname = "card", lastFourDigits = "8510", creditLimitPaise = 1_00_000_00L))
        val typed = LoanEntity(id = "typed", name = "Phone EMI", lender = "HDFC Bank ••8510", loanType = LoanType.CREDIT_CARD_EMI.name, originalPrincipalPaise = 9_000_00L, interestRateBps = 0, emiAmountPaise = 1_000_00L, startDateMillis = now - 30 * day, tenureMonths = 9)
        db.dao().upsertLoan(typed)
        val booked = SmsMessage("AD-HDFCBK-S", "Flexipay EMI booking on your Credit Card ending 8510 processed successfully. Amount: Rs. 9000 Tenure: 9 months EMI: Rs. 1050.50", now - day)
        repo.syncFromSms(listOf(booked), now)
        val scanned = db.dao().getLoansOnce().single { it.id != "typed" }
        assertEquals(900_000L, scanned.originalPrincipalPaise)

        val plan = CardEmi("8510", "8510-2026-12-9", "Phone", CardEmiPlan("Phone", 9, "2026-12", 8, 1_050_50L, 8_000_00L, 9_000_00L), 9_000_00L)
        repo.syncCardEmis(listOf(plan))
        val loans = db.dao().getLoansOnce().associateBy { it.id }
        assertFalse("typed loan stays", loans.getValue("typed").isDeleted)
        assertTrue("the scan's copy goes", loans[scanned.id]?.isDeleted ?: true)
        assertTrue(loans.keys.any { it.startsWith("ccemi-") })
    }
}
