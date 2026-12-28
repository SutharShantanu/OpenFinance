package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BankFeeType(val label: String) {
    ANNUAL_FEE("Annual / renewal fee"),
    LATE_FEE("Late payment fee"),
    INTEREST("Interest / finance charge"),
    GST_ON_FEE("GST on interest/fee"),
    OVERLIMIT("Overlimit fee"),
    FOREX_MARKUP("Forex markup fee"),
    SURCHARGE("Convenience / surcharge"),
    ACCOUNT_PENALTY("Bank penalty / fee")
}

data class DetectedBankFee(
    val transaction: TransactionEntity,
    val type: BankFeeType,
    val bankName: String,
    val accountLabel: String,
    val last4: String,
    val isCard: Boolean,
    val monthKey: String
)

data class BankFeeGroup(
    val groupKey: String,
    val bankName: String,
    val accountLabel: String,
    val last4: String,
    val isCard: Boolean,
    val monthKey: String,
    val totalPaise: Long,
    val fees: List<DetectedBankFee>
) {
    val monthName: String
        get() = runCatching {
            val inFmt = SimpleDateFormat("yyyy-MM", Locale.ENGLISH)
            val outFmt = SimpleDateFormat("MMMM", Locale.ENGLISH)
            outFmt.format(inFmt.parse(monthKey) ?: Date())
        }.getOrDefault(monthKey)

    val topReason: String
        get() = fees.groupBy { it.type }.maxByOrNull { (_, list) -> list.sumOf { it.transaction.amountPaise } }?.key?.label
            ?: "Bank charge"
}

/**
 * Detects hidden bank and credit-card fees/charges (annual fee, late fee, finance charge,
 * IGST-CI@18%, forex markup, convenience surcharges, min-balance/ATM/bounce penalties) across
 * confirmed expense transactions with conservative false-positive guards.
 */
object BankFeeDetector {

    private data class FeeRule(val type: BankFeeType, val regex: Regex)

    private val feeRules = listOf(
        FeeRule(BankFeeType.ANNUAL_FEE, Regex("""(?i)\b(?:annual|renewal|joining|card)\s*(?:card\s*)?(?:fee|charge|charges)\b|^\s*(?:annual\s*|card\s*)*membership\s*fee\b""")),
        FeeRule(BankFeeType.LATE_FEE, Regex("""(?i)\b(?:late\s*payment|late\s*fee|penal\s*(?:charge|fee|interest)|payment\s*default\s*fee)\b""")),
        FeeRule(BankFeeType.OVERLIMIT, Regex("""(?i)\bover[\s\-]?limit\s*(?:fee|charge|charges)?\b""")),
        FeeRule(BankFeeType.FOREX_MARKUP, Regex("""(?i)\b(?:forex\s*markup|cross[\s\-]?currency|foreign\s*currency\s*markup|dcc\s*fee|mark[\s\-]?up\s*fee)\b""")),
        FeeRule(BankFeeType.GST_ON_FEE, Regex("""(?i)\b(?:igst[\s\-]*ci|gst\s*on\s*(?:fee|interest|emi|charge|markup|late)|(?:igst|cgst|sgst)\s*@\s*18%?)\b""")),
        FeeRule(BankFeeType.INTEREST, Regex("""(?i)\b(?:interest\s*amount\s*amortization|finance\s*charge|revolving\s*interest|cash\s*advance\s*fee|emi\s*interest\s*charge)\b""")),
        FeeRule(BankFeeType.SURCHARGE, Regex("""(?i)\b(?:fuel\s*surcharge|rent\s*(?:payment\s*)?(?:fee|charge)|wallet\s*(?:load\s*)?(?:fee|charge)|convenience\s*fee|processing\s*fee|redemption\s*fee|surcharge\s*(?:on|fee))\b""")),
        FeeRule(BankFeeType.ACCOUNT_PENALTY, Regex("""(?i)\b(?:sms\s*(?:alert\s*)?charges?|non[\s\-]?maintenance|min(?:imum)?\s*bal(?:ance)?\s*(?:fee|charges?)|(?:mab|amb|qab)\s*charges?|atm\s*(?:usage|decline|fee|charges?)|(?:cheque|check|ecs|nach|si)\s*(?:bounce|return|dishonour|dishonor)\s*(?:fee|charges?)|bank\s*charges?|service\s*charges?)\b"""))
    )

    /** Only the payee name counts: notes and SMS text often mention fees that weren't charged. */
    fun classifyFee(merchant: String): BankFeeType? = feeRules.firstOrNull { it.regex.containsMatchIn(merchant) }?.type

    fun detectFees(
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        sinceMillis: Long = 0L
    ): List<DetectedBankFee> {
        val accountsById = accounts.associateBy { it.id }
        val cardsById = cards.associateBy { it.id }
        return transactions.asSequence()
            .filter { !it.isDeleted && it.status == TransactionStatus.CONFIRMED.name }
            .filter { it.type == TransactionType.EXPENSE.name && it.amountPaise > 0L }
            .filter { it.timestampMillis >= sinceMillis }
            .mapNotNull { tx ->
                val feeType = classifyFee(tx.merchant) ?: return@mapNotNull null
                val card = tx.creditCardId?.let(cardsById::get)
                // Paid from a bank account, an "annual fee" is usually a school, gym or society, not the bank.
                if (feeType == BankFeeType.ANNUAL_FEE && card == null && !tx.merchant.contains("card", ignoreCase = true)) return@mapNotNull null
                val acct = tx.accountId?.let(accountsById::get)
                val isCard = card != null
                val bankName = when {
                    card != null -> card.bankName
                    acct != null -> acct.institution.ifBlank { acct.name }
                    else -> "Bank"
                }
                val last4 = when {
                    card != null -> card.lastFourDigits.takeLast(4)
                    acct != null -> acct.lastFourDigits.takeLast(4)
                    else -> ""
                }
                val label = when {
                    card != null -> "${card.bankName} card${if (last4.isNotEmpty()) " ••$last4" else ""}"
                    acct != null -> "${acct.name}${if (last4.isNotEmpty()) " ••$last4" else ""}"
                    else -> bankName
                }
                DetectedBankFee(
                    transaction = tx,
                    type = feeType,
                    bankName = bankName,
                    accountLabel = label,
                    last4 = last4,
                    isCard = isCard,
                    monthKey = DateUtils.currentMonthKey(tx.timestampMillis)
                )
            }
            .sortedByDescending { it.transaction.timestampMillis }
            .toList()
    }

    /** Groups charges by card/account + month (matching CRED's statement-level charge alert). */
    fun groupBySourceAndMonth(fees: List<DetectedBankFee>): List<BankFeeGroup> = fees
        .groupBy { "${if (it.isCard) "card" else "acct"}_${it.last4.ifBlank { it.bankName }}_${it.monthKey}" }
        .map { (key, list) ->
            val first = list.first()
            BankFeeGroup(
                groupKey = key,
                bankName = first.bankName,
                accountLabel = first.accountLabel,
                last4 = first.last4,
                isCard = first.isCard,
                monthKey = first.monthKey,
                totalPaise = list.sumOf { it.transaction.amountPaise },
                fees = list
            )
        }
        .sortedByDescending { it.fees.maxOf { f -> f.transaction.timestampMillis } }

    /** Deterministic brand color (ARGB Int) + short badge label for circular notification icons. */
    fun bankBadgeStyle(bankName: String): Pair<String, Int> {
        val lower = bankName.lowercase(Locale.ROOT)
        return when {
            lower.contains("sbi") || lower.contains("state bank") -> "SBI" to 0xFF1A73E8.toInt()
            lower.contains("hdfc") -> "HDFC" to 0xFF004C8F.toInt()
            lower.contains("icici") -> "ICICI" to 0xFFE85D04.toInt()
            lower.contains("axis") -> "AXIS" to 0xFF97144D.toInt()
            lower.contains("kotak") -> "KOT" to 0xFFED1C24.toInt()
            lower.contains("amex") || lower.contains("american express") -> "AMEX" to 0xFF006FCF.toInt()
            lower.contains("idfc") -> "IDFC" to 0xFF9E1B32.toInt()
            lower.contains("indus") -> "IND" to 0xFF8C1D40.toInt()
            lower.contains("yes") -> "YES" to 0xFF005AA9.toInt()
            lower.contains("citi") -> "CITI" to 0xFF003B70.toInt()
            lower.contains("hsbc") -> "HSBC" to 0xFFDB0011.toInt()
            lower.contains("rbl") -> "RBL" to 0xFF213C7A.toInt()
            lower.contains("au ") || lower == "au" -> "AU" to 0xFF5D2A7A.toInt()
            lower.contains("federal") -> "FED" to 0xFF0054A6.toInt()
            lower.contains("bob") || lower.contains("baroda") -> "BOB" to 0xFFF26522.toInt()
            lower.contains("pnb") || lower.contains("punjab") -> "PNB" to 0xFFA20E37.toInt()
            else -> {
                val initials = bankName.split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "BK" }
                initials to 0xFF0D7377.toInt()
            }
        }
    }
}
