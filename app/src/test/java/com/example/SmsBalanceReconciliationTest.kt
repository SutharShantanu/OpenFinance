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
            id = "sms-test-hdfc",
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
                id = "sms-test-hdfc",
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
                accountId = "sms-test-hdfc",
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

    @Test
    fun hdfcSharedLimitUnrestrictedLinkingAndYearInReviewMerchantExclusion() = runBlocking {
        repo.ensureDefaultCategories()
        val acct = AccountEntity(
            id = "sms-test-hdfc",
            name = "HDFC Bank ••1423",
            institution = "HDFC Bank",
            lastFourDigits = "1423",
            openingBalancePaise = 5_000_000L
        )
        db.dao().upsertAccount(acct)
        // Stale lower estimate on 2462 should be replaced by shared 48k limit when both cards exist.
        db.dao().upsertCreditCard(
            CreditCardEntity(id = "c-2462", bankName = "HDFC Bank", nickname = "••2462", lastFourDigits = "2462", creditLimitPaise = 3_259_350L)
        )
        db.dao().upsertCreditCard(
            CreditCardEntity(id = "c-8510", bankName = "HDFC Bank", nickname = "••8510", lastFourDigits = "8510", creditLimitPaise = 4_800_000L)
        )
        val stmt = SmsMessage(
            "AD-HDFCBK-S",
            "Credit Card XX8510 Statement dated 20/11/2026. Total Amt Due Rs 595.00; Min Amt Due Rs 200.00; Payable by 10/12/2026. Credit limit set to Rs 48000.00. (from e-mail statement)",
            now - 15 * 86_400_000L
        )
        val pay8510 = SmsMessage(
            "AD-HDFCBK-S",
            "DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 595.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 8510 ON 03-12-2026.YOUR AVAILABLE LIMIT IS RS. 9206.86",
            now - 4 * 86_400_000L
        )
        val spend2462 = SmsMessage(
            "JM-HDFCBK-S",
            "Thank you for using your HDFC Bank Credit Card ending 2462 for Rs. 23386.64 at RETAIL on 28-11-26. Avl Limit: Rs. 9206.86",
            now - 8 * 86_400_000L
        )
        val spend8510 = SmsMessage(
            "JM-HDFCBK-S",
            "Spent Rs.15406.50 On HDFC Bank Card 8510 At SHOP On 29-11-26",
            now - 7 * 86_400_000L
        )
        repo.syncFromSms(listOf(stmt, pay8510, spend2462, spend8510), now)

        val cards = db.dao().getCreditCardsOnce().associateBy { it.lastFourDigits }
        assertEquals(4_800_000L, cards.getValue("2462").creditLimitPaise)
        assertEquals(4_800_000L, cards.getValue("8510").creditLimitPaise)

        // Unrestricted manual payment linking: even a pre-flagged TRANSFER with a larger amount can link.
        val transferBigger = TransactionEntity(
            id = "tx-pay-more",
            amountPaise = 2_000_000L,
            type = TransactionType.TRANSFER.name,
            accountId = "sms-test-hdfc",
            destinationAccountId = "acct-other",
            merchant = "CRED BBPS",
            timestampMillis = now - 2 * 86_400_000L
        )
        db.dao().upsertTransaction(transferBigger)
        val ok = repo.linkCardBillPayment("c-2462", "HDFC Bank ••2462", transferBigger)
        assertEquals(true, ok)

        // Year in Review topMerchants must exclude loan EMIs ("NACH trxn ...") and CC bill payments.
        // The year of the entries below, not of the day the test runs.
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val year = cal.get(java.util.Calendar.YEAR)
        val emiTx = TransactionEntity(
            id = "tx-nach",
            amountPaise = 6_670_000L,
            type = TransactionType.EXPENSE.name,
            categoryId = "cat_emi",
            merchant = "NACH trxn ACH/PRP739878/ICIC703030925201",
            timestampMillis = now
        )
        val realMerchantTx = TransactionEntity(
            id = "tx-amazon",
            amountPaise = 1_500_000L,
            type = TransactionType.EXPENSE.name,
            categoryId = "cat_shopping",
            merchant = "Amazon",
            timestampMillis = now
        )
        val review = com.example.domain.engine.ReportEngine.buildYearInReview(
            year = year,
            accounts = listOf(acct),
            cards = cards.values.toList(),
            loans = emptyList(),
            transactions = listOf(emiTx, realMerchantTx, transferBigger),
            categories = com.example.data.repository.DemoDataSeeder.defaultCategories(),
            splits = emptyList(),
            goals = emptyList(),
            investments = emptyList(),
            personDebts = emptyList()
        )
        assertEquals("Amazon", review.topMerchants.single().merchant)
    }

    @Test
    fun matchesUnlinkedBharatConnectPaymentToRoundedCardStatement() = checkBharatConnectPayment(preLinked = false)

    // The phone had the payment already filed on the card as spend, which hid it from matching (105% used).
    @Test
    fun matchesBharatConnectPaymentAlreadyFiledOnTheCard() = checkBharatConnectPayment(preLinked = true)

    private fun checkBharatConnectPayment(preLinked: Boolean) = runBlocking {
        val stmtAt = now - 25 * 24 * 3_600_000L
        val payAt = now - 15 * 24 * 3_600_000L
        val spendAt = now - 5 * 24 * 3_600_000L

        db.dao().upsertAccount(
            AccountEntity(
                id = "acct-icici",
                name = "ICICI Bank ••3926",
                type = AccountType.SAVINGS.name,
                institution = "ICICI Bank",
                lastFourDigits = "3926",
                openingBalancePaise = 50_000_00L
            )
        )
        db.dao().upsertCreditCard(
            CreditCardEntity(
                id = "card-2554",
                bankName = "SBI Card",
                nickname = "••2554",
                lastFourDigits = "2554",
                creditLimitPaise = 78_000_00L
            )
        )

        val messages = listOf(
            SmsMessage(
                "AD-MYSBIC-S",
                "E-statement of SBI Credit Card ending XX54 dated 23/11/2026 has been mailed. " +
                    "Total Amt Due Rs 16587; Min Amt Due Rs 16586; Payable by 13/12/2026.",
                stmtAt
            ),
            SmsMessage(
                "AD-ICICIT-S",
                "ICICI Bank Acct XX926 debited for Rs 16586.76 on 03-Dec-26; Bharat Connect credited. UPI:113733334988.",
                payAt
            ),
            SmsMessage(
                "JX-SBICRD-S",
                "Rs.12,360.00 spent on your SBI Credit Card ending 2554 at EXAMPLE STORE on 14/12/26.",
                spendAt
            )
        )

        repo.syncFromSms(messages, now)
        if (preLinked) {
            val pay = db.dao().getTransactionsOnce().single { it.amountPaise == 16_586_76L }
            db.dao().upsertTransaction(pay.copy(type = TransactionType.EXPENSE.name, creditCardId = "card-2554",
                isCreditCardBillPayment = false, paymentTarget = null))
            repo.syncFromSms(messages, now)
        }

        val card = db.dao().getCreditCardsOnce().single { it.lastFourDigits == "2554" }
        val summary = AccountingEngine.computeCreditCardSummary(card, db.dao().getTransactionsOnce(), now)
        assertEquals(0L, summary.statementDuePaise)
        assertEquals(12_360_00L, summary.currentOutstandingPaise)
    }
}
