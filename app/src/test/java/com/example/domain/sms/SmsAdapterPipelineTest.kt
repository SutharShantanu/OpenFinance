package com.example.domain.sms

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.DemoDataSeeder
import com.example.domain.engine.SmsMessage
import kotlinx.coroutines.flow.first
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
class SmsAdapterPipelineTest {

    private val pipeline = SmsParserPipeline()
    private val categories = DemoDataSeeder.defaultCategories()

    @Test
    fun parsesValidDebitMessageViaBankAdapter() {
        val msg = SmsMessage(
            sender = "JM-HDFCBK-S",
            body = "INR 1,245.50 debited from A/c XX4821 via UPI to Swiggy. Avl Bal: INR 42,310.50",
            timestampMillis = 1_750_000_000_000L
        )
        val outcome = pipeline.parse(msg, categories)
        assertTrue(outcome is SmsParseOutcome.Parsed)
        val candidate = (outcome as SmsParseOutcome.Parsed).candidate
        assertEquals("hdfc", candidate.adapterId)
        assertEquals(DetectionDirection.DEBIT, candidate.direction)
        assertEquals(124_550L, candidate.amountPaise)
        assertEquals("XX4821", candidate.accountHint)
        assertEquals(4_231_050L, candidate.availableBalancePaise)
        // Raw message body must never leak into toString()
        assertFalse(candidate.toString().contains("42,310.50"))
    }

    @Test
    fun parsesValidCreditMessage() {
        val msg = SmsMessage(
            sender = "AD-ICICIB",
            body = "Your ICICI Bank A/c XX9876 is credited with INR 95,000.00 on 01-Dec-26 by TechCorp Salary. Avl Bal INR 1,45,000.00",
            timestampMillis = 1_750_000_000_000L
        )
        val outcome = pipeline.parse(msg, categories)
        assertTrue(outcome is SmsParseOutcome.Parsed)
        val candidate = (outcome as SmsParseOutcome.Parsed).candidate
        assertEquals("icici", candidate.adapterId)
        assertEquals(DetectionDirection.CREDIT, candidate.direction)
        assertEquals(9_500_000L, candidate.amountPaise)
        assertEquals("XX9876", candidate.accountHint)
    }

    @Test
    fun unsupportedBankUsesFallbackAndRequiresManualReview() {
        val msg = SmsMessage(
            sender = "AX-PAYTMB",
            body = "Rs.250.00 paid at Local Store from A/c XX1122.",
            timestampMillis = 1_750_000_000_000L
        )
        val outcome = pipeline.parse(msg, categories)
        assertTrue(outcome is SmsParseOutcome.Parsed)
        val candidate = (outcome as SmsParseOutcome.Parsed).candidate
        assertEquals("generic_fallback", candidate.adapterId)
        assertTrue(candidate.confidencePercent < SmsParserPipeline.HIGH_CONFIDENCE_THRESHOLD)
        assertTrue(candidate.requiresManualReview)
    }

    @Test
    fun rejectsMalformedAndOversizedMessagesSafely() {
        val empty = pipeline.parse(SmsMessage("AD-HDFCBK", "", 1000L), categories)
        assertEquals(SmsParseOutcome.Ignored(SmsRejectionReason.EMPTY_OR_MALFORMED), empty)

        val giant = pipeline.parse(SmsMessage("AD-HDFCBK", "A".repeat(SmsParserPipeline.MAX_SMS_LENGTH + 50), 1000L), categories)
        assertEquals(SmsParseOutcome.Ignored(SmsRejectionReason.OVERSIZED_MESSAGE), giant)

        val noAmount = pipeline.parse(SmsMessage("AD-HDFCBK", "Thank you for banking with us today.", 1000L), categories)
        assertEquals(SmsParseOutcome.Ignored(SmsRejectionReason.MISSING_AMOUNT_OR_DIRECTION), noAmount)

        val controlChars = pipeline.parse(SmsMessage("AD-HDFCBK", "\u0000\u0007\u001Bbad\u0000text", 1000L), categories)
        assertTrue(controlChars is SmsParseOutcome.Ignored)
    }

    @Test
    fun rejectsOtpAndPromotionalMessages() {
        val otp = pipeline.parse(
            SmsMessage("AD-HDFCBK", "482910 is your OTP for INR 5,000 transaction. Do not share.", 1000L),
            categories
        )
        assertEquals(SmsParseOutcome.Ignored(SmsRejectionReason.OTP_MESSAGE), otp)

        val promo = pipeline.parse(
            SmsMessage("AD-HDFCBK", "Pre-approved personal loan of Rs 5,00,000! Apply now before offer expires.", 1000L),
            categories
        )
        assertEquals(SmsParseOutcome.Ignored(SmsRejectionReason.PROMOTIONAL_MESSAGE), promo)

        val promoSender = pipeline.parse(
            SmsMessage("AD-HDFCBK-P", "Rs 500 debited from your account at Store.", 1000L),
            categories
        )
        assertEquals(SmsParseOutcome.Ignored(SmsRejectionReason.NON_FINANCIAL_SENDER), promoSender)
    }

    @Test
    fun detectsDuplicateMessageFingerprintAndDuplicateTransaction() {
        val ts = 1_750_000_000_000L
        val msg = SmsMessage(
            sender = "JM-HDFCBK-S",
            body = "INR 500.00 debited from A/c XX4821 via UPI to Zomato.",
            timestampMillis = ts
        )
        val first = pipeline.parse(msg, categories) as SmsParseOutcome.Parsed
        val dupMsg = pipeline.parse(msg, categories, seenMessageFingerprints = setOf(first.candidate.messageFingerprint))
        assertTrue(dupMsg is SmsParseOutcome.Duplicate)

        val existingTx = TransactionEntity(
            id = "tx-dup",
            amountPaise = 50_000L,
            type = TransactionType.EXPENSE.name,
            merchant = "Zomato",
            timestampMillis = ts - 30_000L
        )
        val dupTx = pipeline.parse(msg, categories, existingTransactions = listOf(existingTx))
        assertTrue(dupTx is SmsParseOutcome.Duplicate)
        assertEquals("tx-dup", (dupTx as SmsParseOutcome.Duplicate).matchedFingerprintOrTxId)
    }

    @Test
    fun blocksUnapprovedLedgerInsertionAndRequiresExplicitUserApproval() {
        val msg = SmsMessage(
            sender = "AD-SBIINB",
            body = "INR 2,000.00 debited from A/c XX5678 to ASHA RAO via UPI.",
            timestampMillis = 1_750_000_000_000L
        )
        val candidate = (pipeline.parse(msg, categories) as SmsParseOutcome.Parsed).candidate
        // Ambiguous merchant with no category MUST require manual review
        assertTrue(candidate.requiresManualReview)

        // Calling without explicit approval throws
        val rejected = runCatching { pipeline.toApprovedTransaction(candidate, userApproved = false) }
        assertTrue(rejected.isFailure)

        // Once explicitly approved by the user, converts to a valid reviewed ledger transaction
        val approved = pipeline.toApprovedTransaction(candidate, userApproved = true, accountId = "acc-1")
        assertEquals(200_000L, approved.amountPaise)
        assertEquals(TransactionType.EXPENSE.name, approved.type)
        assertTrue(approved.isReviewed)
    }

    @Test
    fun smsConsentDefaultsFalseAndCanBeRevoked(): Unit = runBlocking {
        val prefs = UserPreferencesRepository(ApplicationProvider.getApplicationContext(), isDecoy = true)
        assertFalse(prefs.preferences.first().smsConsentGranted)
        prefs.setSmsConsentGranted(true)
        assertTrue(prefs.preferences.first().smsConsentGranted)
        prefs.setSmsConsentGranted(false)
        assertFalse(prefs.preferences.first().smsConsentGranted)
    }
}
