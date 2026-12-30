package com.example.domain.engine

import java.util.Locale

data class WhatsAppBankBalance(
    val bankName: String,
    val accountDigits: String,
    val balancePaise: Long
)

/**
 * Parses balance replies that banks send through their official WhatsApp accounts.
 * Pure Kotlin and deliberately conservative: only a bank title plus a non-transactional
 * balance phrase is accepted, and the result is only a candidate until the user confirms it.
 */
object WhatsAppBalanceParser {

    private val bankAliases = mapOf(
        "hdfc bank" to "HDFC Bank",
        "hdfc" to "HDFC Bank",
        "icici bank" to "ICICI Bank",
        "icici" to "ICICI Bank",
        "sbi card" to "SBI Card",
        "state bank of india" to "State Bank of India",
        "state bank" to "State Bank of India",
        "sbi" to "State Bank of India",
        "axis bank" to "Axis Bank",
        "axis" to "Axis Bank",
        "kotak mahindra bank" to "Kotak Mahindra Bank",
        "kotak bank" to "Kotak Mahindra Bank",
        "idfc first bank" to "IDFC FIRST Bank",
        "idfc bank" to "IDFC FIRST Bank",
        "yes bank" to "Yes Bank",
        "indusind bank" to "IndusInd Bank",
        "punjab national bank" to "Punjab National Bank",
        "pnb" to "Punjab National Bank",
        "bank of baroda" to "Bank of Baroda",
        "canara bank" to "Canara Bank",
        "union bank of india" to "Union Bank of India",
        "federal bank" to "Federal Bank",
        "au small finance bank" to "AU Small Finance Bank",
        "rbl bank" to "RBL Bank",
        "paytm payments bank" to "Paytm Payments Bank",
        "airtel payments bank" to "Airtel Payments Bank"
    )

    // "HDFC Bank Official", "ICICI Bank Ltd" etc. are still the same verified sender.
    private val titleSuffixes = setOf("official", "business", "ltd", "limited", "alerts", "support", "india")

    private val movementRegex = Regex(
        """(?i)\b(?:debited|credited|spent|withdrawn|deposited|purchase|refund(?:ed)?|reversed|txn|paid\s+to|sent\s+to|received\s+from)\b"""
    )
    private val nonDepositRegex = Regex(
        """(?i)\b(?:credit\s+card|card\s+(?:no\.?|ending|xx)|card\s+[x*]{2,}|loan|outstanding|total\s+(?:amt\.?|amount)\s+due|minimum\s+due|min\.?\s+amt\.?\s+due|emi|credit\s+limit|available\s+(?:credit\s+)?limit)\b"""
    )
    private val otpRegex = Regex("""(?i)\b(?:otp|one\s+time\s+password|verification\s+code)\b""")

    private val accountDigitsRegex = Regex(
        """(?i)(?:\b(?:a/c|acct|account|acc)\.?\s*(?:no\.?\s*)?(?::|#|-)?\s*(?:(?:ending|ends)\s+(?:(?:with|in)\s+)?|[0-9]{0,2}[xX*]+\s*)?([0-9]{3,6})\b|\b[xX*]{2,}([0-9]{3,4})\b)"""
    )

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Canonical bank name for a WhatsApp chat title, or null when it is not a known bank. */
    fun bankForTitle(title: String): String? {
        var normalized = normalize(title)
        if (normalized.isBlank()) return null
        bankAliases[normalized]?.let { return it }
        val tokens = normalized.split(' ').toMutableList()
        while (tokens.size > 1 && tokens.last() in titleSuffixes) {
            tokens.removeAt(tokens.lastIndex)
            normalized = tokens.joinToString(" ")
            bankAliases[normalized]?.let { return it }
        }
        return null
    }

    /** True when two institution labels refer to the same bank (e.g. "SBI" and "State Bank of India"). */
    fun bankNamesMatch(first: String, second: String): Boolean {
        val a = bankForTitle(first)
        val b = bankForTitle(second)
        if (a != null && b != null) return a == b
        val na = normalize(first)
        val nb = normalize(second)
        // "Bank" alone names no bank, and names are compared as whole words.
        if (na.isBlank() || nb.isBlank() || na == "bank" || nb == "bank") return false
        return " $na ".contains(" $nb ") || " $nb ".contains(" $na ")
    }

    fun parse(title: String, messageText: String): WhatsAppBankBalance? {
        val bank = bankForTitle(title) ?: return null
        val body = messageText.trim().replace('\n', ' ')
        if (body.length < 8) return null
        if (otpRegex.containsMatchIn(body)) return null
        if (movementRegex.containsMatchIn(body)) return null
        if (nonDepositRegex.containsMatchIn(body)) return null
        val balancePaise = SmsInsightEngine.extractBalancePaise(body) ?: return null
        if (balancePaise <= 0L) return null
        val digits = accountDigitsRegex.find(body)
            ?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
            ?.takeLast(4)
            .orEmpty()
        return WhatsAppBankBalance(
            bankName = bank,
            accountDigits = digits,
            balancePaise = balancePaise
        )
    }
}
