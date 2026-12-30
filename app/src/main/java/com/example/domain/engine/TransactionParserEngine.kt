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
        "otp", "one time password", "verification code",
        "login code", "apply now", "pre-approved", "pre-qualified", "win ", "offer expires",
        "convert rs", "smartemi", "will be debited", "not debited", "declined", "requesting payment",
        "mandate is successfully", "mandate created", "statement is sent", "statement generated", "total amt due"
    )

    private val debitKeywords = listOf(
        "debited", "spent", "paid", "sent", "withdrawn", "purchase",
        "charged", "deducted", "txn of", "payment of", "autopay",
        // HDFC card alerts: "Txn Rs.656.00 On HDFC Bank Card 1234 At ... by UPI ..." / "Thank you for using..."
        "txn rs", "txn inr", "thank you for using"
    )

    private val creditKeywords = listOf(
        "credited", "received", "deposited", "refund", "cashback",
        "reversed", "salary", "added to"
    )

    private val amountRegex = Regex(
        """(?i)(?:INR|RS\.?|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|(?:debited|credited)\s+by\s+([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val balanceRegex = Regex(
        """(?i)(?:(?:avl\.?|available|updated|current|total|clear|closing)\s*bal(?:ance)?(?:\s*(?:is|:|of))?(?:\s+(?:(?!\b(?:INR|Rs\.?|₹|debited|credited|spent|paid|withdrawn)\b)[^.\r\n₹]){0,55}?\s)?|balance\s+(?:as\s+(?:of|on)\s*\S+(?:\s+is)?|is|of|:))\s*(?:INR|RS\.?|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|(?i)(?:Avl\.?\s*Bal|Available\s*Bal(?:ance)?|Updated\s*Bal(?:ance)?)\s*(?:is|:|=)\s*(?![0-9]{1,2}\s*[-/]\s*[0-9]|[0-9]{1,2}\s*(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\b)([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val accountHintRegex = Regex(
        """(?i)(?:card|cc)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?:?\s*(?:[0-9]{4,6}(?:[ -]?[0-9]{2})?[ -]*)?(?:[xX*#-]+\s*)*([0-9]{2,4})(?![xX*0-9])\b|(?:a/c|acct|account|acc)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?:?\s*[0-9]{0,2}[xX*#]*\s*([0-9]{3,4})\b|[xX*]{2,}([0-9]{3,4})\b"""
    )

    // Ordered from most to least specific; first hit wins.
    private val merchantRegexes = listOf(
        Regex("""(?i)\bfor\s+UPI-[0-9]+-([A-Za-z0-9][A-Za-z0-9 &._@*'-]{1,40}?)(?:\.|\s+To\b|$)"""),
        Regex("""(?i);\s*([A-Za-z0-9][A-Za-z0-9 &._'-]{1,40}?)\s+credited"""),
        Regex("""(?i)\btrf to\s+([A-Za-z0-9 &._'-]{2,40}?)\s+Ref"""),
        Regex("""(?i)\bat\s+([A-Za-z0-9*@][A-Za-z0-9 &._@*'-]{1,40}?)(?:\s+(?:on|by|via|ref|avl|limit)\b|\.\s|\.$|$)"""),
        Regex("""(?i)\bon\s+([A-Za-z*@][A-Za-z0-9 &._@*'-]{1,40}?)(?:\s+(?:on|by|via|ref|avl|limit)\b|\.\s|\.$|$)"""),
        Regex("""(?i)\b(?:to|towards)\s+([A-Za-z0-9][A-Za-z0-9 &._@'-]{1,40}?)(?:\s+(?:on|upi|ref|via)\b|\.\s|\.$|$)"""),
        Regex("""(?i)\b(?:from|by)\s+([A-Za-z][A-Za-z0-9 &._'-]{1,40}?)(?:\s+(?:on|upi|ref|via|in)\b|\.\s|\.|$)""")
    )
    private val merchantStopWords = Regex("""(?i)^(your|you|a/c|acct|account|card|hdfc bank|icici bank|sbi|rs|inr|upi|the|date)\b""")
    private val upiVpaRegex = Regex("""(?i)\b[a-z0-9][a-z0-9._-]{1,}@[a-z][a-z0-9.-]{1,}\b""")
    private fun vpasAfter(words: String, text: String): List<String> =
        Regex("""(?i)\b(?:$words)\s+(?:(?:vpa|upi\s*id)\s*[:\-]?\s*)?([a-z0-9][a-z0-9._-]{1,}@[a-z][a-z0-9.-]{1,})\b""")
            .findAll(text).map { it.groupValues[1].lowercase() }.filter(PayeeRuleEngine::isVpa).distinct().toList()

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
        val amountText = amountMatch.groupValues[1].ifBlank { amountMatch.groupValues[2] }
        val amountPaise = MoneyFormatter.parseRupeesToPaise(amountText) ?: return null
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

        val accountHint = accountHintRegex.find(normalized)
            ?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] } }
            ?.takeIf { it.isNotBlank() }
            ?.let { "XX$it" } ?: ""

        val availableBal = balanceRegex.find(normalized)
            ?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
            ?.takeIf { it.isNotBlank() }
            ?.let { MoneyFormatter.parseRupeesToPaise(it) }

        val rawMerchant = merchantRegexes.asSequence()
            .flatMap { r -> r.findAll(normalized).map { it.groupValues[1] } }
            .map { it.trim().replace(Regex("""\s+"""), " ").trimStart('*').trimEnd('.', ',', '-', ' ') }
            .firstOrNull {
                it.length >= 2 && (it.any { c -> c.isLetter() } || it.contains('@')) &&
                    !merchantStopWords.containsMatchIn(it)
            }
            ?: sourceLabel
        val merchant = rawMerchant.ifBlank { sourceLabel }
        // The payee is after "to" when money goes out and after "from"/"by" when it comes in. The other
        // side is the user's own UPI ID: learning a rule for it would match every payment they make.
        val payeeSide = if (direction == DetectionDirection.DEBIT) "to|towards" else "from|by"
        val ownSide = if (direction == DetectionDirection.DEBIT) "from" else "to|towards"
        val payeeVpas = vpasAfter(payeeSide, normalized).ifEmpty {
            val own = vpasAfter(ownSide, normalized)
            upiVpaRegex.findAll(normalized).map { it.value.lowercase() }.filter(PayeeRuleEngine::isVpa)
                .filterNot { it in own }.distinct().toList().takeIf { it.size == 1 }.orEmpty()
        }

        // Confidence scoring per PRD thresholds: High 90-100, Medium 70-89, Low <70
        var confidence = 65
        if (hasDebit xor hasCredit) confidence += 15
        if (accountHint.isNotEmpty()) confidence += 10
        if (merchant.isNotBlank() && merchant != sourceLabel) confidence += 6
        if (availableBal != null) confidence += 4
        confidence = confidence.coerceIn(45, 98)

        val suggestedCat = suggestCategoryForText(merchant, lower, direction == DetectionDirection.CREDIT, categories)

        val notes = buildString {
            append("Parsed from $sourceLabel")
            payeeVpas.forEach { append(" • UPI ID: $it") }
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
            // A statement row has only a day. It names its account, so another account's equal payment isn't taken for it.
            val sameStatementDay = tx.source == TransactionSource.CSV_IMPORT.name && com.example.core.util.DateUtils.isoDay(tx.timestampMillis) == com.example.core.util.DateUtils.isoDay(timestampMillis) &&
                (merchantOverlap || parsed.accountHint.takeLast(3).let { it.length == 3 && tx.description.endsWith(it) })
            sameAmount && sameDirection && (sameStatementDay || withinWindow && (merchantOverlap || parsed.accountHint.isNotEmpty()))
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

    /**
     * Matches clear merchant/SMS category keywords and returns null when unsure,
     * rather than forcing unknown debits/credits into Food or Salary.
     */
    fun suggestCategoryForText(
        merchant: String,
        fullLower: String,
        isCredit: Boolean,
        categories: List<CategoryEntity>
    ): CategoryEntity? {
        val active = categories.filter { !it.isArchived }
        val text = "$merchant $fullLower".lowercase()
        if (isCredit) {
            return when {
                text.contains("epfo") || text.contains("provident fund") ->
                    active.firstOrNull { it.id == "cat_pf" }
                text.contains("salary") || text.contains("payroll") || text.contains("stipend") ->
                    active.firstOrNull { it.id == "cat_salary" || it.name.contains("Salary", true) }
                text.contains("refund") || text.contains("cashback") || text.contains("reversed") || text.contains("reversal") ->
                    active.firstOrNull { it.id == "cat_refund" || it.name.contains("Refund", true) }
                text.contains("interest") || text.contains("dividend") ->
                    active.firstOrNull { it.id == "cat_interest" || it.name.contains("Interest", true) }
                else -> null
            }
        }
        val keywordMap = listOf(
            listOf("blinkit", "zepto", "bigbasket", "instamart", "dmart", "grocer", "supermarket", "dairy") to "Groceries",
            listOf("swiggy", "zomato", "restaurant", "cafe", "bistro", "eatsure", "eatclub", "bakery", "dominos", "pizza", "burger", "kfc", "mcdonald", "starbucks", "food") to "Food",
            listOf("uber", "ola", "rapido", "metro", "dmrc", "irctc", "petrol", "fuel", "shell", "hpcl", "bpcl", "iocl", "fastag", "parking", "toll") to "Transport",
            listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "tatacliq", "mall", "decathlon") to "Shopping",
            listOf("airtel", "jio", "vodafone", "bsnl", "bescom", "electricity", "broadband", "netflix", "spotify", "youtube", "hotstar", "recharge", "bill", "gas", "water") to "Bills",
            listOf("rent", "landlord", "nobroker", "society", "maintenance") to "Housing",
            listOf("apollo", "pharmeasy", "1mg", "netmeds", "hospital", "clinic", "pharmacy", "diagnostic", "doctor") to "Health",
            listOf("emi", "loan", "bajaj", "propelld", "flexipay") to "EMI",
            listOf("bookmyshow", "pvr", "inox", "cinema", "movie", "steam", "playstation") to "Entertainment",
            listOf("makemytrip", "goibibo", "cleartrip", "indigo", "air india", "vistara", "akasa", "hotel", "flight", "airbnb") to "Travel",
            listOf("insurance", "lic", "acko", "policybazaar", "hdfc ergo", "star health") to "Insurance",
            listOf("salon", "cult", "urban company", "spa") to "Personal Care",
            listOf("zerodha", "groww", "upstox", "mutual fund", "sip", "ppf", "nps") to "Investments"
        )
        for ((keywords, targetCat) in keywordMap) {
            if (keywords.any { text.contains(it) }) {
                active.firstOrNull { it.name.contains(targetCat, ignoreCase = true) }?.let { return it }
            }
        }
        return null
    }
}
