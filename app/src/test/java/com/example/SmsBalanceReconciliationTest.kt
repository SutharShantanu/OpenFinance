package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.AccountType
import com.example.data.local.entity.BalanceProvenance
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.AccountingEngine
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SmsBalanceReconciliationTest {

    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private val now = 1_796_500_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = FinanceRepository(db.dao(), UserPreferencesRepository(context), db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun latestSmsBalanceOverridesStaleReconciledProvenance() = runBlocking {
        val account = AccountEntity(
            id = "acct-hdfc",
            name = "HDFC Bank ••1423",
            type = AccountType.SAVINGS.name,
            institution = "HDFC Bank",
            lastFourDigits = "1423",
            openingBalancePaise = 0L,
            balanceProvenance = BalanceProvenance.RECONCILED.name,
            updatedAt = now
        )
        db.dao().upsertAccount(account)
        val creditAt = now - 2 * 3_600_000L
        val balanceAt = now - 3_600_000L
        val messages = listOf(
            SmsMessage(
                "JX-HDFCBK-S",
                "HDFC Bank: Rs. 750.00 credited to a/c XXXXXX1423 on 02-12-26 by a/c linked to VPA " +
                    "test@oksbi (UPI Ref No 333380587986).",
                creditAt
            ),
            SmsMessage(
                "AD-HDFCBK-S",
                "Update: Available Balance in HDFC Bank A/c XX1423 as on 02-Dec-26 is INR 12,345.50",
                balanceAt
            )
        )

        repo.syncFromSms(messages, now)

        val synced = db.dao().getAccountsOnce().single { it.lastFourDigits == "1423" }
        assertEquals(BalanceProvenance.DISCOVERED.name, synced.balanceProvenance)
        assertEquals(
            1_234_550L,
            AccountingEngine.computeAccountBalancePaise(synced, db.dao().getTransactionsOnce())
        )
    }

    @Test
    fun movesLegacyCardSpendOffTheBankAccountOnceTheCardIsKnown() = runBlocking {
        val cardSpendAt = now - 24 * 3_600_000L
        db.dao().upsertAccount(
            AccountEntity(
                id = "acct-hdfc",
                name = "HDFC Bank ••1423",
                type = AccountType.SAVINGS.name,
                institution = "HDFC Bank",
                lastFourDigits = "1423",
                openingBalancePaise = 0L,
                balanceProvenance = BalanceProvenance.DISCOVERED.name
            )
        )
        db.dao().upsertCreditCard(
            CreditCardEntity(
                id = "card-8510",
                bankName = "HDFC Bank",
                nickname = "••8510",
                lastFourDigits = "8510",
                creditLimitPaise = 0L
            )
        )
        db.dao().upsertTransaction(
            TransactionEntity(
                id = "legacy-card-spend",
                amountPaise = 59_500L,
                type = TransactionType.EXPENSE.name,
                timestampMillis = cardSpendAt,
                accountId = "acct-hdfc",
                merchant = "HDFC Bank",
                source = TransactionSource.SMS_INBOX.name,
                isReviewed = false
            )
        )
        db.dao().upsertDetection(
            DetectionRecordEntity(
                id = "legacy-detection",
                rawSource = TransactionSource.SMS_INBOX.name,
                sourceLabel = "HDFC Bank",
                amountPaise = 59_500L,
                direction = DetectionDirection.DEBIT.name,
                merchant = "HDFC Bank",
                accountHint = "XX8510",
                timestampMillis = cardSpendAt,
                confidencePercent = 90,
                status = DetectionStatus.APPROVED.name
            )
        )
        val cardSms = SmsMessage(
            "JM-HDFCBK-S",
            "Spent Rs.595 On HDFC Bank Card 8510 At FLIPKART On 01-12-26 Avl bal: Rs.0.19 " +
                "Not you? Call 18002586161",
            cardSpendAt
        )

        repo.syncFromSms(listOf(cardSms), now)

        val fixed = db.dao().getTransactionsOnce().single { it.id == "legacy-card-spend" }
        assertNull(fixed.accountId)
        assertEquals("card-8510", fixed.creditCardId)
    }
}
