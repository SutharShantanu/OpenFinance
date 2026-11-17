package com.example.domain.engine

import com.example.core.util.MoneyFormatter
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.DetectionDirection
import com.example.data.local.entity.DetectionRecordEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import com.example.data.local.entity.TransactionType
import kotlin.math.abs

data class ParsedTransactionResult(
    val amountPaise: Long,
    val direction: DetectionDirection,
    val merchant: String,
    val accountHint: String,
    val availableBalancePaise: Long?,
    val confidencePercent: Int,
    val suggestedCategoryId: String?,
    val notes: String
)

object TransactionParserEngine {

    private val otpOrPromoKeywords = listOf(
        "otp", "one time password", "verification code", "do not share",
        "login code", "apply now", "pre-approved", "win ", "offer expires"
    )

    private val debitKeywords = listOf(
        "debited", "spent", "paid", "sent", "withdrawn", "purchase",
        "charged", "deducted", "txn of", "payment of", "autopay"
    )

    private val creditKeywords = listOf(
        "credited", "received", "deposited", "refund", "cashback",
        "reversed", "salary", "added to"
    )

    private val amountRegex = Regex(
        """(?i)(?:INR|RS\.?|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val balanceRegex = Regex(
        """(?i)(?:Avl\.?\s*Bal|Available\s*Bal(?:ance)?|Bal(?:ance)?)\s*(?:is|:)?\s*(?:INR|RS\.?|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val accountHintRegex = Regex(
        """(?i)(?:A/c|Acct|Account|Card|XX|x{2,4}|ending\s+(?:in\s+)?)\s*[xX*#]*([0-9]{4})"""
    )

    private val merchantAtRegex = Regex(
        """(?i)(?:to|at|towards|from|info[:\s]+UPI/[A-Z0-9]+/|VPA\s+)([A-Za-z0-9 &._-]{2,32})"""
    )

    fun parseText(
        rawText: String,
        sourceLabel: String,
        categories: List<CategoryEntity>
    ): ParsedTransactionResult? {
        val normalized = rawText.trim().replace("\n", " ")
        if (normalized.length < 8) return null

        val lower = normalized.lowercase()
        // Reject OTPs and promotional messages strictly
        if (otpOrPromoKeywords.any { lower.contains(it) }) return null

        val amountMatch = amountRegex.find(normalized) ?: return null
        val amountPaise = MoneyFormatter.parseRupeesToPaise(amountMatch.groupValues[1]) ?: return null
        if (amountPaise <= 0L) return null

        val hasDebit = debitKeywords.any { lower.contains(it) }
        val hasCredit = creditKeywords.any { lower.contains(it) }
        if (!hasDebit && !hasCredit) return null

        val direction = when {
            hasCredit && !hasDebit -> DetectionDirection.CREDIT
            hasDebit && !hasCredit -> DetectionDirection.DEBIT
            lower.indexOf("credited") in 0 until (lower.indexOf("debited").takeIf { it >= 0 } ?: Int.MAX_VALUE) ->
                DetectionDirection.CREDIT
            else -> DetectionDirection.DEBIT
        }

        val accountHint = accountHintRegex.find(normalized)?.groupValues?.getOrNull(1)
            ?.let { "XX$it" } ?: ""

        val availableBal = balanceRegex.find(normalized)?.groupValues?.getOrNull(1)
            ?.let { MoneyFormatter.parseRupeesToPaise(it) }

        val rawMerchant = merchantAtRegex.find(normalized)?.groupValues?.getOrNull(1)
            ?.trim()
            ?.replace(Regex("""\s+"""), " ")
            ?.trimEnd('.', ',', '-', ' ')
            ?: sourceLabel
        val merchant = rawMerchant.ifBlank { sourceLabel }

        // Confidence scoring per PRD thresholds: High 90-100, Medium 70-89, Low <70
        var confidence = 65
        if (hasDebit xor hasCredit) confidence += 15
        if (accountHint.isNotEmpty()) confidence += 10
        if (merchant.isNotBlank() && merchant != sourceLabel) confidence += 6
        if (availableBal != null) confidence += 4
        confidence = confidence.coerceIn(45, 98)

        val suggestedCat = suggestCategory(merchant, lower, direction, categories)

        val notes = buildString {
            append("Parsed from $sourceLabel")
            if (availableBal != null) {
                append(" • Avl Bal: ${MoneyFormatter.formatPaise(availableBal)}")
            }
        }

        return ParsedTransactionResult(
            amountPaise = amountPaise,
            direction = direction,
            merchant = merchant,
            accountHint = accountHint,
            availableBalancePaise = availableBal,
            confidencePercent = confidence,
            suggestedCategoryId = suggestedCat?.id,
            notes = notes
        )
    }

    fun findDuplicateTransactionId(
        parsed: ParsedTransactionResult,
        timestampMillis: Long,
        existingTransactions: List<TransactionEntity>,
        existingDetections: List<DetectionRecordEntity> = emptyList()
    ): String? {
        val windowMillis = 15L * 60L * 1000L // +/- 15 minutes
        val expectedTypes = if (parsed.direction == DetectionDirection.CREDIT) {
            setOf(TransactionType.INCOME.name, TransactionType.REFUND.name)
        } else {
            setOf(TransactionType.EXPENSE.name, TransactionType.TRANSFER.name)
        }

        // Never match on amount alone: require amount + direction + timestamp window + (merchant or account hint)
        val matchedTx = existingTransactions.firstOrNull { tx ->
            if (tx.isDeleted) return@firstOrNull false
            val sameAmount = tx.amountPaise == parsed.amountPaise
            val sameDirection = tx.type in expectedTypes
            val withinWindow = abs(tx.timestampMillis - timestampMillis) <= windowMillis
            val merchantOverlap = parsed.merchant.isNotBlank() && (
                tx.merchant.contains(parsed.merchant, ignoreCase = true) ||
                    parsed.merchant.contains(tx.merchant.takeIf { it.isNotBlank() } ?: "___", ignoreCase = true)
                )
            sameAmount && sameDirection && withinWindow && (merchantOverlap || parsed.accountHint.isNotEmpty())
        }
        if (matchedTx != null) return matchedTx.id

        val dupDetection = existingDetections.firstOrNull { det ->
            det.amountPaise == parsed.amountPaise &&
                det.direction == parsed.direction.name &&
                abs(det.timestampMillis - timestampMillis) <= windowMillis &&
                det.merchant.equals(parsed.merchant, ignoreCase = true)
        }
        return dupDetection?.id
    }

    fun buildDetectionRecord(
        rawSource: TransactionSource,
        sourceLabel: String,
        rawText: String,
        timestampMillis: Long,
        categories: List<CategoryEntity>,
        existingTransactions: List<TransactionEntity>,
        existingDetections: List<DetectionRecordEntity>
    ): DetectionRecordEntity? {
        val parsed = parseText(rawText, sourceLabel, categories) ?: return null
        val dupId = findDuplicateTransactionId(
            parsed = parsed,
            timestampMillis = timestampMillis,
            existingTransactions = existingTransactions,
            existingDetections = existingDetections
        )
        return DetectionRecordEntity(
            rawSource = rawSource.name,
            sourceLabel = sourceLabel,
            amountPaise = parsed.amountPaise,
            direction = parsed.direction.name,
            merchant = parsed.merchant,
            accountHint = parsed.accountHint,
            timestampMillis = timestampMillis,
            confidencePercent = if (dupId != null) (parsed.confidencePercent - 20).coerceAtLeast(40) else parsed.confidencePercent,
            suggestedCategoryId = parsed.suggestedCategoryId,
            matchedDuplicateTxId = dupId,
            notes = parsed.notes
        )
    }

    private fun suggestCategory(
        merchant: String,
        fullLower: String,
        direction: DetectionDirection,
        categories: List<CategoryEntity>
    ): CategoryEntity? {
        val text = "$merchant $fullLower".lowercase()
        if (direction == DetectionDirection.CREDIT) {
            return when {
                text.contains("salary") || text.contains("payroll") ->
                    categories.firstOrNull { it.name.contains("Salary", true) }
                text.contains("refund") ->
                    categories.firstOrNull { it.name.contains("Refund", true) || it.type == "INCOME" }
                else -> categories.firstOrNull { it.type == "INCOME" }
            }
        }
        val keywordMap = listOf(
            listOf("swiggy", "zomato", "restaurant", "cafe", "blinkit", "zepto", "bigbasket", "food") to "Food",
            listOf("uber", "ola", "rapido", "metro", "irctc", "petrol", "fuel", "shell", "hpcl") to "Transport",
            listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "mall") to "Shopping",
            listOf("airtel", "jio", "bescom", "electricity", "broadband", "netflix", "spotify", "recharge", "bill") to "Bills",
            listOf("rent", "landlord", "nobroker", "society", "maintenance") to "Housing",
            listOf("apollo", "pharmeasy", "1mg", "hospital", "clinic", "pharmacy") to "Health",
            listOf("emi", "loan", "bajaj", "hdfc loan") to "EMI"
        )
        for ((keywords, targetCat) in keywordMap) {
            if (keywords.any { text.contains(it) }) {
                categories.firstOrNull { it.name.contains(targetCat, ignoreCase = true) }?.let { return it }
            }
        }
        return categories.firstOrNull { it.type == "EXPENSE" }
    }
}
