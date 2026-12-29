package com.example.domain.engine

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.core.security.OfbakException
import com.example.core.util.DateUtils
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.DetectionStatus
import com.example.data.local.entity.SalaryRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.ui.screens.activity.ActivityFilterState
import com.example.ui.screens.activity.TransactionSortOption
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class TransactionEngineSprint1Test {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun editAndDeleteRecalculateAccountAndCardBalancesAtomically(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val now = System.currentTimeMillis()
            val monthKey = DateUtils.currentMonthKey(now)
            val bank = AccountEntity(id = "acc-1", name = "HDFC", openingBalancePaise = 100_000_00L)
            val card = CreditCardEntity(
                id = "card-1",
                bankName = "HDFC",
                nickname = "Millennia",
                lastFourDigits = "4821",
                creditLimitPaise = 200_000_00L
            )
            repo.saveAccount(bank)
            repo.saveCreditCard(card)

            val tx = TransactionEntity(
                id = "tx-buy",
                amountPaise = 5_000_00L,
                type = TransactionType.EXPENSE.name,
                accountId = "acc-1",
                merchant = "Grocery Store",
                timestampMillis = now
            )
            repo.saveTransaction(tx)
            assertEquals(95_000_00L, AccountingEngine.computeAccountBalancePaise(bank, db.dao().getTransactionsOnce()))
            assertEquals(5_000_00L, AccountingEngine.computeMonthlyCashFlow(monthKey, db.dao().getTransactionsOnce()).expensePaise)

            // Edit amount to ₹8,000
            val stored = db.dao().getTransactionById("tx-buy")!!
            repo.saveTransaction(stored.copy(amountPaise = 8_000_00L))
            assertEquals(92_000_00L, AccountingEngine.computeAccountBalancePaise(bank, db.dao().getTransactionsOnce()))
            assertEquals(8_000_00L, AccountingEngine.computeMonthlyCashFlow(monthKey, db.dao().getTransactionsOnce()).expensePaise)

            // Move to credit card purchase: bank restored, card outstanding increases, monthly expense unchanged
            val edited = db.dao().getTransactionById("tx-buy")!!
            repo.saveTransaction(edited.copy(accountId = null, creditCardId = "card-1"))
            val afterMove = db.dao().getTransactionsOnce()
            assertEquals(100_000_00L, AccountingEngine.computeAccountBalancePaise(bank, afterMove))
            assertEquals(8_000_00L, AccountingEngine.computeCreditCardSummary(card, afterMove, now).currentOutstandingPaise)
            assertEquals(8_000_00L, AccountingEngine.computeMonthlyCashFlow(monthKey, afterMove).expensePaise)

            // Delete softly: card outstanding and expense return to 0
            repo.deleteTransactionSoft(db.dao().getTransactionById("tx-buy")!!)
            val afterDelete = db.dao().getTransactionsOnce()
            assertEquals(0L, AccountingEngine.computeCreditCardSummary(card, afterDelete, now).currentOutstandingPaise)
            assertEquals(0L, AccountingEngine.computeMonthlyCashFlow(monthKey, afterDelete).expensePaise)
        } finally {
            db.close()
        }
    }

    @Test
    fun smsIngestionUsesPipelineRejectsOtpAndRedactsRawBody(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val now = System.currentTimeMillis()

            // OTP must be rejected completely
            val otp = repo.ingestRawTextDetection(
                rawSource = TransactionSource.SMS_INBOX,
                sourceLabel = "JM-HDFCBK-S",
                rawText = "123456 is your OTP for INR 9,999 purchase. Do not share.",
                timestampMillis = now
            )
            assertNull(otp)

            // Promo must be rejected completely
            val promo = repo.ingestRawTextDetection(
                rawSource = TransactionSource.SMS_INBOX,
                sourceLabel = "JM-HDFCBK-S",
                rawText = "Pre-approved loan of Rs 5,00,000! Apply now before offer expires.",
                timestampMillis = now
            )
            assertNull(promo)

            // Valid debit SMS goes through adapter pipeline and omits raw body from stored notes
            val ambiguous = repo.ingestRawTextDetection(
                rawSource = TransactionSource.SMS_INBOX,
                sourceLabel = "JM-HDFCBK-S",
                rawText = "INR 1,500.00 debited from A/c XX4821 via UPI to RAVI KUMAR. Avl Bal INR 98,500.00",
                timestampMillis = now
            )
            assertNotNull(ambiguous)
            assertEquals(150_000L, ambiguous!!.amountPaise)
            assertEquals(DetectionStatus.PENDING.name, ambiguous.status)
            assertFalse("Raw SMS body leaked into notes: ${ambiguous.notes}", ambiguous.notes.contains("98,500.00"))
            assertTrue(ambiguous.notes.contains("Adapter: hdfc"))
            // Ambiguous transaction MUST NOT be auto-posted into the ledger
            assertTrue(db.dao().getTransactionsOnce().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun separateEpfAndEpsBucketsPersistAccuratelyInRoomV7(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            val record = SalaryRecordEntity(
                id = "sal-epf-v7",
                employerName = "Acme India",
                designation = "SDE",
                effectiveDateMillis = System.currentTimeMillis(),
                monthlyGrossPaise = 150_000_00L,
                fixedCompensationPaise = 1_800_000_00L,
                variableCompensationPaise = 0L,
                annualCtcPaise = 1_800_000_00L,
                actualInHandPaise = 128_200_00L,
                deductionsPaise = 20_000_00L,
                pfContributionPaise = 1_800_00L,
                employeeEpfPaise = 1_800_00L,
                employerEpfPaise = 550_00L,
                epsPaise = 1_250_00L
            )
            repo.saveSalaryRecord(record)
            val loaded = db.dao().getSalaryRecordsOnce().single()
            assertEquals(1_800_00L, loaded.employeeEpfPaise)
            assertEquals(550_00L, loaded.employerEpfPaise)
            assertEquals(1_250_00L, loaded.epsPaise)
            val rec = LedgerValidator.reconcileSalary(loaded)
            assertTrue(rec.isReconciled)
            assertEquals(1_800_00L, rec.totalEmployerRetirementPaise)
        } finally {
            db.close()
        }
    }

    @Test
    fun ofbakReplaceAndMergeWorkAtomicallyAndRejectWrongPassword(): Unit = runBlocking {
        val db = OpenFinanceDatabase.buildInMemory(context())
        val prefs = UserPreferencesRepository(context(), isDecoy = true)
        try {
            val repo = FinanceRepository(db.dao(), prefs, db)
            repo.saveAccount(AccountEntity(id = "a1", name = "Initial", openingBalancePaise = 10_000_00L))
            val archive = repo.exportOfbakArchive("strong-pass-123", "strong-pass-123")

            val wrong = runCatching { repo.previewOfbakRestore(archive, "bad-password") }
            assertTrue(wrong.exceptionOrNull() is OfbakException.WrongPasswordOrTampered)

            val preview = repo.previewOfbakRestore(archive, "strong-pass-123")
            assertEquals(1, preview.accountCount)
            assertEquals(1, preview.conflictingAccountCount)

            val summary = repo.restoreFromOfbakArchive(archive, "strong-pass-123", replaceExisting = true)
            assertTrue(summary.replaced)
            assertEquals("Initial", db.dao().getAccountsOnce().single().name)
        } finally {
            db.close()
        }
    }

    @Test
    fun activityFilterStateSupportsSourceFilterAndSorting(): Unit = runBlocking {
        val filter = ActivityFilterState(
            sourceFilter = TransactionSource.SMS_INBOX,
            sortOption = TransactionSortOption.AMOUNT_DESC
        )
        assertEquals(TransactionSource.SMS_INBOX, filter.sourceFilter)
        assertEquals(TransactionSortOption.AMOUNT_DESC, filter.sortOption)
        assertNotEquals(filter, ActivityFilterState())
    }

    @Test
    fun offlineStitchFontsAreBundledInResources() {
        val res = context().resources
        assertTrue(res.openRawResource(R.font.albert_sans).use { it.available() > 10_000 })
        assertTrue(res.openRawResource(R.font.commissioner).use { it.available() > 10_000 })
        assertTrue(res.openRawResource(R.font.source_code_pro).use { it.available() > 10_000 })
    }
}
