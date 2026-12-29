package com.example.domain.sms

import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import com.example.domain.engine.LedgerValidator
import com.example.domain.engine.SmsInsightEngine
import com.example.domain.engine.SmsMessage
import com.example.domain.engine.TransactionParserEngine
import java.security.MessageDigest
import java.util.Locale

enum class SmsPermissionState {
    NOT_REQUESTED,
    CONSENT_DECLINED,
    PERMISSION_DENIED,
    PERMISSION_REVOKED,
    GRANTED
}

enum class SmsConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

enum class SmsRejectionReason {
    EMPTY_OR_MALFORMED,
    OVERSIZED_MESSAGE,
    NON_FINANCIAL_SENDER,
    OTP_MESSAGE,
    PROMOTIONAL_MESSAGE,
    MISSING_AMOUNT_OR_DIRECTION,
    UNSUPPORTED_FORMAT
}

/**
 * Isolated review candidate produced by SMS parsing.
 * Raw SMS bodies are intentionally omitted from [toString] and never written to the ledger.
 */
data class SmsReviewCandidate(
    val messageFingerprint: String,
    val adapterId: String,
    val bankName: String,
    val senderHeader: String,
    val amountPaise: Long,
    val direction: DetectionDirection,
    val merchant: String,
    val accountHint: String,
    val timestampMillis: Long,
    val availableBalancePaise: Long?,
    val confidencePercent: Int,
    val confidenceLevel: SmsConfidenceLevel,
    val suggestedCategoryId: String?,
    val duplicateOfTransactionId: String?,
    val requiresManualReview: Boolean
) {
    override fun toString(): String =
        "SmsReviewCandidate(adapter=$adapterId, bank=$bankName, dir=$direction, amountPaise=$amountPaise, " +
            "confidence=$confidencePercent%, dup=${duplicateOfTransactionId != null}, review=$requiresManualReview)"
}

sealed interface SmsParseOutcome {
    data class Parsed(val candidate: SmsReviewCandidate) : SmsParseOutcome
    data class Duplicate(val candidate: SmsReviewCandidate, val matchedFingerprintOrTxId: String) : SmsParseOutcome
    data class Ignored(val reason: SmsRejectionReason) : SmsParseOutcome
}

interface BankSmsParserAdapter {
    val adapterId: String
    val bankName: String
    fun supports(senderHeader: String, bankForSender: String?): Boolean
    fun parse(
        sanitizedBody: String,
        senderHeader: String,
        bankName: String,
        timestampMillis: Long,
        categories: List<CategoryEntity>
    ): SmsReviewCandidate?
}

/**
 * Sanitizes untrusted SMS text and delegates parsing to bank-specific adapters with a generic fallback.
 * Strictly isolated from database writes: callers MUST obtain explicit user approval via
 * [toApprovedTransaction] before inserting into the financial ledger.
 */
class SmsParserPipeline(
    private val adapters: List<BankSmsParserAdapter> = defaultAdapters(),
    private val fallbackAdapter: BankSmsParserAdapter = GenericBankSmsAdapter()
) {

    fun parse(
        message: SmsMessage,
        categories: List<CategoryEntity>,
        existingTransactions: List<TransactionEntity> = emptyList(),
        seenMessageFingerprints: Set<String> = emptySet()
    ): SmsParseOutcome {
        val rawBody = message.body
        if (rawBody.isBlank() || rawBody.length < 10) {
            return SmsParseOutcome.Ignored(SmsRejectionReason.EMPTY_OR_MALFORMED)
        }
        if (rawBody.length > MAX_SMS_LENGTH) {
            return SmsParseOutcome.Ignored(SmsRejectionReason.OVERSIZED_MESSAGE)
        }

        val senderHeader = SmsInsightEngine.normalizeHeader(message.sender)
            ?: return SmsParseOutcome.Ignored(SmsRejectionReason.NON_FINANCIAL_SENDER)

        val bankName = SmsInsightEngine.bankForSender(message.sender)
            ?: return SmsParseOutcome.Ignored(SmsRejectionReason.NON_FINANCIAL_SENDER)

        val sanitized = sanitize(rawBody)
        val lower = sanitized.lowercase(Locale.ROOT)

        if (isOtpMessage(lower)) {
            return SmsParseOutcome.Ignored(SmsRejectionReason.OTP_MESSAGE)
        }
        if (isPromotionalMessage(lower)) {
            return SmsParseOutcome.Ignored(SmsRejectionReason.PROMOTIONAL_MESSAGE)
        }

        val fingerprint = fingerprint(senderHeader, sanitized, message.timestampMillis)
        val adapter = adapters.firstOrNull { it.supports(senderHeader, bankName) } ?: fallbackAdapter

        val parsed = runCatching {
            adapter.parse(sanitized, senderHeader, bankName, message.timestampMillis, categories)
                ?: if (adapter !== fallbackAdapter) {
                    fallbackAdapter.parse(sanitized, senderHeader, bankName, message.timestampMillis, categories)
                } else {
                    null
                }
        }.getOrNull() ?: return SmsParseOutcome.Ignored(SmsRejectionReason.MISSING_AMOUNT_OR_DIRECTION)

        if (fingerprint in seenMessageFingerprints) {
            return SmsParseOutcome.Duplicate(
                candidate = parsed.copy(messageFingerprint = fingerprint, requiresManualReview = true),
                matchedFingerprintOrTxId = fingerprint
            )
        }

        val parsedForDup = com.example.domain.engine.ParsedTransactionResult(
            amountPaise = parsed.amountPaise,
            direction = parsed.direction,
            merchant = parsed.merchant,
            accountHint = parsed.accountHint,
            availableBalancePaise = parsed.availableBalancePaise,
            confidencePercent = parsed.confidencePercent,
            suggestedCategoryId = parsed.suggestedCategoryId,
            notes = ""
        )
        val dupTxId = TransactionParserEngine.findDuplicateTransactionId(
            parsed = parsedForDup,
            timestampMillis = message.timestampMillis,
            existingTransactions = existingTransactions
        )

        val confidenceLevel = confidenceLevelOf(parsed.confidencePercent)
        val requiresReview = confidenceLevel != SmsConfidenceLevel.HIGH || dupTxId != null ||
            parsed.suggestedCategoryId == null || adapter === fallbackAdapter

        val finalized = parsed.copy(
            messageFingerprint = fingerprint,
            confidencePercent = if (dupTxId != null) (parsed.confidencePercent - 20).coerceAtLeast(35) else parsed.confidencePercent,
            confidenceLevel = if (dupTxId != null) SmsConfidenceLevel.LOW else confidenceLevel,
            duplicateOfTransactionId = dupTxId,
            requiresManualReview = requiresReview
        )

        return if (dupTxId != null) {
            SmsParseOutcome.Duplicate(finalized, dupTxId)
        } else {
            SmsParseOutcome.Parsed(finalized)
        }
    }

    /**
     * Converts a user-reviewed and explicitly approved candidate into a validated ledger transaction.
     * Unapproved or ambiguous candidates must never call this automatically.
     */
    fun toApprovedTransaction(
        candidate: SmsReviewCandidate,
        userApproved: Boolean,
        overrideCategoryId: String? = candidate.suggestedCategoryId,
        overrideMerchant: String = candidate.merchant,
        accountId: String? = null,
        creditCardId: String? = null
    ): TransactionEntity {
        require(userApproved) { "SMS candidates require explicit user approval before entering the ledger." }
        val tx = TransactionEntity(
            amountPaise = candidate.amountPaise,
            type = if (candidate.direction == DetectionDirection.CREDIT) {
                TransactionType.INCOME.name
            } else {
                TransactionType.EXPENSE.name
            },
            timestampMillis = candidate.timestampMillis,
            accountId = accountId,
            creditCardId = creditCardId,
            categoryId = overrideCategoryId,
            merchant = overrideMerchant.ifBlank { candidate.bankName },
            source = TransactionSource.SMS_INBOX.name,
            status = TransactionStatus.CONFIRMED.name,
            isReviewed = true,
            notes = "Approved SMS (${candidate.adapterId}, ${candidate.accountHint})"
        )
        LedgerValidator.requireValidTransaction(tx)
        return tx
    }

    companion object {
        const val MAX_SMS_LENGTH = 2_000
        const val HIGH_CONFIDENCE_THRESHOLD = 90
        const val MEDIUM_CONFIDENCE_THRESHOLD = 70

        private val otpPatterns = listOf(
            "otp", "one time password", "one-time password", "verification code",
            "login code", "do not share", "valid for", "2fa"
        )

        private val promoPatterns = listOf(
            "apply now", "pre-approved", "pre-qualified", "offer expires",
            "win ", "cashback offer", "instant discount", "convert to emi",
            "smartemi", "voucher", "congratulations", "get loan", "click here"
        )

        fun defaultAdapters(): List<BankSmsParserAdapter> = listOf(
            NamedBankSmsAdapter("hdfc", "HDFC Bank", setOf("HDFCBK", "HDFCBN", "HDFCCC")),
            NamedBankSmsAdapter("icici", "ICICI Bank", setOf("ICICIT", "ICICIB", "ICICIO", "ICICIC")),
            NamedBankSmsAdapter("sbi", "State Bank of India", setOf("SBIINB", "SBIUPI", "CBSSBI", "ATMSBI", "SBIPSG", "SBYONO", "SBIBNK", "SBMSMS", "SBINB", "SBIN")),
            NamedBankSmsAdapter("sbi_card", "SBI Card", setOf("SBICRD", "MYSBIC", "SBICGV", "SBICSV")),
            NamedBankSmsAdapter("axis", "Axis Bank", setOf("AXISBK", "AXISBN", "AXISCC")),
            NamedBankSmsAdapter("kotak", "Kotak Mahindra Bank", setOf("KOTAKB", "KMBLBK")),
            NamedBankSmsAdapter("idfc_first", "IDFC FIRST Bank", setOf("IDFCFB", "IDFCBK"))
        )

        fun sanitize(raw: String): String =
            raw.replace(Regex("[\\p{Cntrl}&&[^\n\t ]]"), " ")
                .replace('\n', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()

        fun isOtpMessage(lower: String): Boolean =
            otpPatterns.any { lower.contains(it) }

        fun isPromotionalMessage(lower: String): Boolean =
            promoPatterns.any { lower.contains(it) }

        fun confidenceLevelOf(score: Int): SmsConfidenceLevel = when {
            score >= HIGH_CONFIDENCE_THRESHOLD -> SmsConfidenceLevel.HIGH
            score >= MEDIUM_CONFIDENCE_THRESHOLD -> SmsConfidenceLevel.MEDIUM
            else -> SmsConfidenceLevel.LOW
        }

        /** Deterministic SHA-256 fingerprint using sender, normalized text, and 5-minute bucket. */
        fun fingerprint(senderHeader: String, sanitizedBody: String, timestampMillis: Long): String {
            val bucket = timestampMillis / (5L * 60L * 1000L)
            val material = "${senderHeader.uppercase(Locale.ROOT)}|${sanitizedBody.lowercase(Locale.ROOT)}|$bucket"
            val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

internal class NamedBankSmsAdapter(
    override val adapterId: String,
    override val bankName: String,
    private val headerPrefixes: Set<String>
) : BankSmsParserAdapter {
    override fun supports(senderHeader: String, bankForSender: String?): Boolean =
        bankForSender == bankName || headerPrefixes.any { senderHeader.startsWith(it) }

    override fun parse(
        sanitizedBody: String,
        senderHeader: String,
        bankName: String,
        timestampMillis: Long,
        categories: List<CategoryEntity>
    ): SmsReviewCandidate? {
        val parsed = TransactionParserEngine.parseText(sanitizedBody, bankName, categories) ?: return null
        val score = parsed.confidencePercent.coerceIn(45, 98)
        return SmsReviewCandidate(
            messageFingerprint = "",
            adapterId = adapterId,
            bankName = bankName,
            senderHeader = senderHeader,
            amountPaise = parsed.amountPaise,
            direction = parsed.direction,
            merchant = parsed.merchant,
            accountHint = parsed.accountHint,
            timestampMillis = timestampMillis,
            availableBalancePaise = parsed.availableBalancePaise,
            confidencePercent = score,
            confidenceLevel = SmsParserPipeline.confidenceLevelOf(score),
            suggestedCategoryId = parsed.suggestedCategoryId,
            duplicateOfTransactionId = null,
            requiresManualReview = score < SmsParserPipeline.HIGH_CONFIDENCE_THRESHOLD
        )
    }
}

internal class GenericBankSmsAdapter : BankSmsParserAdapter {
    override val adapterId: String = "generic_fallback"
    override val bankName: String = "Unknown Bank"

    override fun supports(senderHeader: String, bankForSender: String?): Boolean = true

    override fun parse(
        sanitizedBody: String,
        senderHeader: String,
        bankName: String,
        timestampMillis: Long,
        categories: List<CategoryEntity>
    ): SmsReviewCandidate? {
        val parsed = TransactionParserEngine.parseText(sanitizedBody, bankName, categories) ?: return null
        // Unknown-format fallback always caps confidence below HIGH so it routes to user review.
        val cappedScore = parsed.confidencePercent.coerceAtMost(79)
        return SmsReviewCandidate(
            messageFingerprint = "",
            adapterId = adapterId,
            bankName = bankName,
            senderHeader = senderHeader,
            amountPaise = parsed.amountPaise,
            direction = parsed.direction,
            merchant = parsed.merchant,
            accountHint = parsed.accountHint,
            timestampMillis = timestampMillis,
            availableBalancePaise = parsed.availableBalancePaise,
            confidencePercent = cappedScore,
            confidenceLevel = SmsParserPipeline.confidenceLevelOf(cappedScore),
            suggestedCategoryId = parsed.suggestedCategoryId,
            duplicateOfTransactionId = null,
            requiresManualReview = true
        )
    }
}
