package com.example.domain.engine

import com.example.core.util.MoneyFormatter
import java.util.Calendar
import java.util.Locale

/** One SMS from the device inbox. */
data class SmsMessage(val sender: String, val body: String, val timestampMillis: Long)

data class SmsBankAccount(
    val bankName: String,
    val digits: String,
    val balancePaise: Long?,
    val balanceAtMillis: Long,
    val lastSeenMillis: Long
)

data class SmsCreditCard(
    val bankName: String,
    val last4: String,
    val availableLimitPaise: Long? = null,
    val availableLimitAtMillis: Long = 0L,
    val creditLimitPaise: Long? = null,
    val statementTotalDuePaise: Long? = null,
    val statementMinDuePaise: Long? = null,
    val statementDateMillis: Long? = null,
    val dueDateMillis: Long? = null,
    /** Payments received after the latest statement. */
    val paymentsSinceStatementPaise: Long = 0L,
    /** Spends minus refunds after the latest statement. */
    val unbilledPaise: Long = 0L,
    /** Running owed balance: anchored to statement amounts, then + spends − payments − refunds (never below 0). */
    val runningBalancePaise: Long = 0L,
    val lastPaymentMillis: Long? = null,
    val lastPaymentPaise: Long = 0L,
    /** Timestamp of the statement message that began the active unbilled cycle. */
    val lastStatementCycleStartMillis: Long? = null,
    /** True when the bill is our sum of the cycle's spends (bank sent "statement generated" without an amount). */
    val statementEstimated: Boolean = false,
    val lastSeenMillis: Long = 0L
) {
    /** True when the bill amount came from a statement SMS rather than an estimate. */
    val hasStatement: Boolean get() = statementTotalDuePaise != null

    /** Best estimate of what is owed right now. */
    val outstandingPaise: Long
        get() = statementTotalDuePaise?.let {
            (it - paymentsSinceStatementPaise).coerceAtLeast(0L) + unbilledPaise
        } ?: runningBalancePaise
}

data class SmsEmi(
    val lender: String,
    val emiPaise: Long,
    val dueDayOfMonth: Int,
    val principalPaise: Long? = null,
    val tenureMonths: Int? = null,
    val startMillis: Long,
    val linkedCardLast4: String? = null,
    val lastSeenMillis: Long,
    /** False when the day comes from a payment confirmation instead of a due reminder. */
    val dueDayFromReminder: Boolean = true
)

data class SmsInsights(
    val accounts: List<SmsBankAccount>,
    val cards: List<SmsCreditCard>,
    val emis: List<SmsEmi>,
    /** Messages that describe a real money movement (for transaction detection). */
    val transactionMessages: List<SmsMessage>,
    /** Lender receipts can corroborate an existing bank debit; they are never posted as spending. */
    val paymentReceipts: List<SmsEmi> = emptyList()
)

/**
 * Turns raw Indian bank SMS into accounts, credit cards (bills / limits), and EMIs.
 * Pure Kotlin so it can be unit-tested against real message formats.
 */
object SmsInsightEngine {

    private data class BankHeader(val bank: String, val headers: List<String>)

    // Sender header (e.g. "JM-HDFCBK-S" -> "HDFCBK") to institution.
    private val bankHeaders = listOf(
        BankHeader("HDFC Bank", listOf("HDFCBK", "HDFCBN", "HDFCCC")),
        BankHeader("ICICI Bank", listOf("ICICIT", "ICICIB", "ICICIO", "ICICIC")),
        BankHeader("SBI Card", listOf("SBICRD", "MYSBIC", "SBICGV", "SBICSV")),
        BankHeader("State Bank of India", listOf("SBIINB", "SBIUPI", "CBSSBI", "ATMSBI", "SBIPSG", "SBYONO", "SBIBNK", "SBMSMS", "SBINB", "SBIN")),
        BankHeader("Axis Bank", listOf("AXISBK", "AXISBN", "AXISCC")),
        BankHeader("Kotak Mahindra Bank", listOf("KOTAKB", "KMBLBK")),
        BankHeader("IDFC FIRST Bank", listOf("IDFCFB", "IDFCBK")),
        BankHeader("Yes Bank", listOf("YESBNK", "YESBK")),
        BankHeader("IndusInd Bank", listOf("INDUSB", "INDBNK")),
        BankHeader("Punjab National Bank", listOf("PNBSMS", "PUNBNK")),
        BankHeader("Bank of Baroda", listOf("BOBSMS", "BOBTXN", "BARODA")),
        BankHeader("Canara Bank", listOf("CANBNK", "CNRBNK")),
        BankHeader("Union Bank of India", listOf("UBOIIN", "UNIONB")),
        BankHeader("Federal Bank", listOf("FEDBNK", "FEDFIB")),
        BankHeader("AU Small Finance Bank", listOf("AUBANK", "AUSFBL")),
        BankHeader("RBL Bank", listOf("RBLBNK", "RBLCRD")),
        BankHeader("Paytm Payments Bank", listOf("PAYTMB")),
        BankHeader("Airtel Payments Bank", listOf("AIRBNK")),
        BankHeader("OneCard", listOf("ONECRD")),
        BankHeader("CRED", listOf("CREDIN", "CRDSAI")),
        BankHeader("Propelld", listOf("PRPELL")),
        BankHeader("Bajaj Finance", listOf("BAJFIN", "BFLSMS"))
    )

    private val nonBankingLenders = setOf("CRED", "Propelld", "Bajaj Finance")

    private const val AMT = """([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private const val CUR = """(?:INR|Rs\.?|₹)\s*"""

    // "Your credit card bill for HDFC Bank XXXX-1234 has been generated. Total amount: INR 5,000.00 Due date: January 09, 2027"
    private val credBillRegex = Regex(
        """(?i)credit card bill for .{0,40}?[xX*]+-?([0-9]{4}) has been generated\..{0,20}?total amount:\s*$CUR$AMT\s*due date:\s*([a-z]{3,9})\s+([0-9]{1,2}),?\s+([0-9]{4})"""
    )

    private val otpRegex = Regex("""(?i)\b(otp|one time password|verification code)\b""")
    private val promoOrNoise = Regex(
        """(?i)\b(convert|smartemi|easyemi|emi options|voucher|cashback|offer|pre-?approved|pre-?qualified|""" +
            """apply now|congratulations|congrats|instant discount|requesting payment|will be debited|not debited|""" +
            """declined|has failed|is failed|failed due|mandate|e-mandate|logged in|login)\b"""
    )

    private val balanceRegex = Regex(
        """(?i)(?:(?:avl\.?|available|updated|current|total|clear|closing)\s*bal(?:ance)?(?:\s*(?:is|:|of))?(?:\s+(?:(?!\b(?:INR|Rs\.?|₹|debited|credited|spent|paid|withdrawn)\b)[^.\r\n₹]){0,55}?\s)?|balance\s*(?:as\s+(?:of|on)\s*\S+(?:\s+is)?|is|of|:))\s*$CUR$AMT|(?i)(?:avl\.?|available|updated|current|total|clear|closing)?\s*bal(?:ance)?\s*(?:is|:|=)\s*(?![0-9]{1,2}\s*[-/]\s*[0-9]|[0-9]{1,2}\s*(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\b)(?:$CUR)?$AMT"""
    )
    private val availLimitRegex = Regex("""(?i)(?:avl\.?|available)\s*(?:credit\s*)?limit\s*(?:is|:|of)?\s*(?:$CUR)?$AMT""")
    private val creditLimitRegex = Regex("""(?i)credit limit.{0,120}?\bto\s*$CUR$AMT""")
    private val totalDueRegex = Regex("""(?i)total\s*(?:amt\.?|amount|bal\.?|balance)?\s*dues?\s*(?:of|is|[:=\-])?\s*$CUR$AMT|total of\s*$CUR$AMT""")
    private val minDueRegex = Regex("""(?i)min(?:imum)?\.?\s*(?:amt\.?|amount)?\s*(?:due)?\s*(?:of|is|[:=\-])?\s*$CUR$AMT""")
    private val dueDateRegex = Regex(
        """(?i)(?:payable by|due by|due on|due date(?: is)?|pay by)\s*[:=\-]?\s*([0-9]{1,2})[-/ ]([A-Za-z]{3,9}|[0-9]{1,2})[-/ ,]*([0-9]{2,4})"""
    )
    private val statementDateRegex = Regex("""(?i)(?:dated|statement\s*date\s*[:=\-]?)\s*([0-9]{1,2})[-/ ]([A-Za-z]{3,9}|[0-9]{1,2})[-/ ,]*([0-9]{2,4})""")
    private val cardDigitsRegex = Regex(
        """(?i)(?:card|cc)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:no\.?\s*)?:?\s*(?:[0-9]{4,6}(?:[ -]?[0-9]{2})?[ -]*)?(?:[xX*#-]+\s*)*([0-9]{2,4})(?![xX*0-9])\b"""
    )
    private val accountDigitsRegex = Regex(
        """(?i)\b(?:a/c|acct|account|acc|ac)\.?\s*(?:no\.?\s*)?:?\s*[0-9]{0,2}[xX*]*\s*([0-9]{3,6})\b|\b[0-9]{0,2}[xX*]{2,}([0-9]{3,4})\b"""
    )
    private val anyAmount = Regex("""(?i)$CUR$AMT|(?:debited|credited)\s+by\s+$AMT""")
    private val statementRegex = Regex("""(?i)statement|total\s*(?:amt|amount|bal|balance)?\s*dues?|total of\s*(?:rs|inr)|min\.?\s*amt\s*due""")
    private val emiNoticeRegex = Regex("""(?i)\bemi\b|\bloan\b|flexipay""")
    private val cardPaymentRegex = Regex(
        """(?i)(?:payment.{0,80}?(?:received|credited|processed|updated|realis(?:ed|ation)|posted|settled).{0,80}?card|(?:received|credited|thank you for).{0,60}?payment.{0,80}?card|credited.{0,30}?(?:to|in)\s+your.{0,60}?card)"""
    )

    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** "JM-HDFCBK-S" -> "HDFCBK". Null for phone numbers and promotional (-P) senders. */
    fun normalizeHeader(sender: String): String? {
        val s = sender.trim().uppercase(Locale.ROOT)
        if (s.isEmpty() || s.startsWith("+") || s.all { it.isDigit() }) return null
        if (s.endsWith("-P")) return null
        val parts = s.split("-")
        return if (parts.size >= 2 && parts[0].length == 2) parts[1] else parts[0]
    }

    fun bankForSender(sender: String): String? {
        val header = normalizeHeader(sender) ?: return null
        return bankHeaders.firstOrNull { bh -> bh.headers.any { header.startsWith(it) } }?.bank
    }

    /** Extracts the balance amount from a bank message; null when no balance phrase is present. */
    fun extractBalancePaise(text: String): Long? {
        val body = text.replace('\n', ' ')
        return balanceRegex.find(body)
            ?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
            ?.takeIf { it.isNotBlank() }
            ?.let(MoneyFormatter::parseRupeesToPaise)
    }

    /** True when the SMS records an actual money movement worth turning into a transaction. */
    fun isTransactional(msg: SmsMessage): Boolean {
        val bank = bankForSender(msg.sender) ?: return false
        if (bank in nonBankingLenders) return false
        val body = msg.body
        if (otpRegex.containsMatchIn(body) || promoOrNoise.containsMatchIn(body)) return false
        if (statementRegex.containsMatchIn(body) || emiNoticeRegex.containsMatchIn(body) || cardPaymentRegex.containsMatchIn(body)) return false
        if (!anyAmount.containsMatchIn(body)) return false
        val lower = body.lowercase(Locale.ROOT)
        return listOf("debited", "credited", "spent", "withdrawn", "paid", "sent", "received", "refunded", "txn ", "transfer", "thank you for using")
            .any { lower.contains(it) }
    }

    private enum class CardEventKind { SPEND, REFUND, PAYMENT }
    private data class CardEvent(val ts: Long, val kind: CardEventKind, val amountPaise: Long)

    fun analyze(messages: List<SmsMessage>): SmsInsights {
        val accounts = linkedMapOf<String, SmsBankAccount>()
        val cards = linkedMapOf<String, SmsCreditCard>()
        val cardEvents = mutableMapOf<String, MutableList<CardEvent>>()
        val emis = mutableListOf<SmsEmi>()
        val txMessages = mutableListOf<SmsMessage>()

        // The live receiver can hand over a message the inbox already holds; drop near-identical repeats.
        val unique = mutableListOf<SmsMessage>()
        for (m in messages.sortedBy { it.timestampMillis }) {
            val dup = unique.asReversed().takeWhile { m.timestampMillis - it.timestampMillis <= 10 * 60_000L }
                .any { it.sender == m.sender && it.body == m.body }
            if (!dup) unique += m
        }

        for (msg in unique) {
            val bank = bankForSender(msg.sender) ?: continue
            val body = msg.body.replace('\n', ' ')
            val lower = body.lowercase(Locale.ROOT)
            if (otpRegex.containsMatchIn(body)) continue

            parseEmi(bank, body, msg.timestampMillis)?.let { emis += it }
            if (bank == "CRED") {
                // CRED texts the bill of cards added there, sometimes before the bank does. Only for cards already known.
                credBillRegex.find(body)?.let { m ->
                    val key = cards.keys.filter { it.endsWith("|${m.groupValues[1]}") }.singleOrNull() ?: return@let
                    val due = parseDate(m.groupValues[4], m.groupValues[3], m.groupValues[5]) ?: return@let
                    // CRED leaves out the statement date; a month after the last one is right unless that is far from this text.
                    val dated = cards.getValue(key).statementDateMillis?.let { com.example.core.util.DateUtils.addMonths(it, 1) }
                        ?.takeIf { msg.timestampMillis - it in 0L..(10L * 24 * 3_600_000L) } ?: msg.timestampMillis
                    val fmt = java.text.SimpleDateFormat("dd/MM/yyyy", Locale.ROOT)
                    val bill = "Credit Card Statement dated ${fmt.format(java.util.Date(dated))}. " +
                        "Total Amt Due Rs ${m.groupValues[2]}; Payable by ${fmt.format(java.util.Date(due))}"
                    cards[key] = applyCardMessage(cards.getValue(key), bill, bill.lowercase(Locale.ROOT), msg.timestampMillis, cardEvents.getOrPut(key) { mutableListOf() })
                }
            }
            if (bank in nonBankingLenders) continue
            if (promoOrNoise.containsMatchIn(body)) continue
            val transactional = isTransactional(msg)

            if (isCreditCardMessage(bank, body)) {
                val digits = cardDigitsRegex.find(body)?.groupValues?.get(1)
                val key = digits?.let { resolveCardKey(cards, bank, it) }
                if (key != null) {
                    val current = cards[key] ?: SmsCreditCard(bankName = bank, last4 = key.substringAfter('|'))
                    val events = cardEvents.getOrPut(key) { mutableListOf() }
                    cards[key] = applyCardMessage(current, body, lower, msg.timestampMillis, events)
                }
                if (transactional) txMessages += msg
                continue
            }

            if (!lower.contains("debit card")) {
                val digits = accountDigitsRegex.find(body.replace(Regex("""(?i)cust(?:omer)?\s*id\s*\S+"""), ""))?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }?.takeLast(4)
                if (digits != null && digits.length >= 3) {
                    // "XX321" and "XXXXXXXX4321" are the same account; "XX321" fits neither when 4321 and 9321 both exist.
                    val known = accounts.filterValues { it.bankName == bank && AccountMatcher.sameDigits(it.digits, digits) }.keys
                    if (known.size > 1) {
                        if (transactional) txMessages += msg
                        continue
                    }
                    val key = known.singleOrNull() ?: "$bank|$digits"
                    val prev = accounts[key]
                    val bal = balanceRegex.find(body)?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
                        ?.takeIf { it.isNotBlank() }?.let(MoneyFormatter::parseRupeesToPaise)
                    accounts[key] = SmsBankAccount(
                        bankName = bank,
                        digits = listOfNotNull(prev?.digits, digits).maxByOrNull { it.length } ?: digits,
                        balancePaise = bal ?: prev?.balancePaise,
                        balanceAtMillis = if (bal != null) msg.timestampMillis else prev?.balanceAtMillis ?: 0L,
                        lastSeenMillis = msg.timestampMillis
                    )
                }
            }
            if (transactional) txMessages += msg
        }

        // A UPI app of one bank can report another bank's account ("SBI UPI User, ur A/cX1234");
        // that app never states a balance, so banks that do are real owners. Without any, keep the most recent.
        val dedupedAccounts = accounts.values
            .groupBy { it.digits.takeLast(4) }
            .flatMap { (_, same) -> same.filter { it.balancePaise != null }.ifEmpty { listOf(same.maxBy { it.lastSeenMillis }) } }

        // A statement whose due date passed long ago says nothing about today's bill (the bank stopped
        // sending SMS statements); fall back to spends since the last payment.
        val latest = unique.lastOrNull()?.timestampMillis ?: 0L
        val freshCards = cards.values.map { c ->
            val due = c.dueDateMillis
            if (due != null && latest - due > 25L * 24 * 3_600_000L) {
                c.copy(
                    statementTotalDuePaise = null,
                    statementMinDuePaise = null,
                    dueDateMillis = null,
                    lastStatementCycleStartMillis = null,
                    statementEstimated = false
                )
            } else c
        }

        return SmsInsights(
            accounts = dedupedAccounts,
            cards = freshCards,
            emis = dedupeEmis(emis),
            transactionMessages = txMessages,
            paymentReceipts = emis.filter { !it.dueDayFromReminder }
        )
    }

    private fun isCreditCardMessage(bank: String, body: String): Boolean {
        val lower = body.lowercase(Locale.ROOT)
        if (lower.contains("debit card")) return false
        if (bank == "SBI Card" || lower.contains("credit card") || lower.contains("block cc") || lower.contains("cardmember")) return true
        if (availLimitRegex.containsMatchIn(body)) return true
        val mentionsCard = cardDigitsRegex.containsMatchIn(body)
        return mentionsCard && !Regex("""(?i)\b(a/c|acct|savings\s+account|bank\s+account)\b""").containsMatchIn(body)
    }

    private fun money(s: String?): Long? = s?.takeIf { it.isNotBlank() }?.let(MoneyFormatter::parseRupeesToPaise)

    private fun isSameCalendarDay(aMillis: Long, bMillis: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = aMillis }
        val cb = Calendar.getInstance().apply { timeInMillis = bMillis }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    private fun endOfCalendarDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    private fun applyCardMessage(
        card: SmsCreditCard,
        body: String,
        lower: String,
        ts: Long,
        events: MutableList<CardEvent> = mutableListOf()
    ): SmsCreditCard {
        var c = card.copy(lastSeenMillis = ts)
        money(availLimitRegex.find(body)?.groupValues?.get(1))?.let { c = c.copy(availableLimitPaise = it, availableLimitAtMillis = ts) }
        money(creditLimitRegex.find(body)?.groupValues?.get(1))?.let { c = c.copy(creditLimitPaise = it) }

        // HDFC: "Statement Generated: For HDFC Bank Credit Card XX1111" with no amount.
        // Do not overwrite an exact email/SMS statement from the same cycle.
        if (Regex("""(?i)statement generated""").containsMatchIn(body) && !totalDueRegex.containsMatchIn(body)) {
            val anchor = c.statementDateMillis ?: c.lastStatementCycleStartMillis
            if (!c.statementEstimated && c.statementTotalDuePaise != null &&
                anchor != null && ts - anchor in 0L..(23L * 24 * 3_600_000L)
            ) {
                return c
            }
            return c.copy(
                statementTotalDuePaise = c.runningBalancePaise,
                statementMinDuePaise = null,
                statementDateMillis = ts,
                dueDateMillis = ts + 19L * 24 * 3_600_000L,
                lastStatementCycleStartMillis = ts,
                paymentsSinceStatementPaise = 0L,
                unbilledPaise = 0L,
                statementEstimated = true
            )
        }

        val totalMatch = totalDueRegex.find(body)
        val total = totalMatch?.let { m -> money(m.groupValues[1].ifBlank { m.groupValues[2] }) }
        if (total != null) {
            val explicitStmtDate = statementDateRegex.find(body)?.let { parseDate(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
            val stmtDate = explicitStmtDate ?: ts
            val parsedDueDate = dueDateRegex.find(body)?.let { parseDate(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
            val priorAnchor = c.statementDateMillis ?: c.lastStatementCycleStartMillis
            val sameStmtDate = explicitStmtDate != null && c.statementDateMillis != null &&
                kotlin.math.abs(explicitStmtDate - c.statementDateMillis) <= 2L * 24 * 3_600_000L
            val sameDueDate = parsedDueDate != null && c.dueDateMillis != null &&
                kotlin.math.abs(parsedDueDate - c.dueDateMillis) <= 2L * 24 * 3_600_000L && !c.statementEstimated
            val sameAmountWithinCycle = c.statementTotalDuePaise == total &&
                priorAnchor != null &&
                ts - priorAnchor in 0L..(24L * 24 * 3_600_000L)
            val sameCycleReminder = c.statementTotalDuePaise != null &&
                ((sameStmtDate && !c.statementEstimated) || (sameDueDate && c.statementTotalDuePaise == total) || sameAmountWithinCycle)
            if (sameCycleReminder) {
                return c.copy(
                    statementMinDuePaise = c.statementMinDuePaise ?: money(minDueRegex.find(body)?.groupValues?.get(1)),
                    dueDateMillis = c.dueDateMillis ?: parsedDueDate
                )
            }
            // If an email statement arrived 1-3 days after statement close, keep spends/payments that occurred after close.
            val cycleCutoff = when {
                explicitStmtDate != null -> {
                    val prevStart = c.lastStatementCycleStartMillis
                    if (prevStart != null && isSameCalendarDay(prevStart, explicitStmtDate)) prevStart
                    else minOf(ts, endOfCalendarDay(explicitStmtDate))
                }
                else -> ts
            }
            var postPayments = 0L
            var postUnbilled = 0L
            for (ev in events) {
                if (ev.ts <= cycleCutoff) continue
                when (ev.kind) {
                    CardEventKind.PAYMENT -> postPayments += ev.amountPaise
                    CardEventKind.SPEND -> postUnbilled += ev.amountPaise
                    CardEventKind.REFUND -> postUnbilled = (postUnbilled - ev.amountPaise).coerceAtLeast(0L)
                }
            }
            return c.copy(
                statementTotalDuePaise = total,
                statementMinDuePaise = money(minDueRegex.find(body)?.groupValues?.get(1)),
                statementDateMillis = stmtDate,
                dueDateMillis = parsedDueDate,
                lastStatementCycleStartMillis = cycleCutoff,
                paymentsSinceStatementPaise = postPayments,
                unbilledPaise = postUnbilled,
                runningBalancePaise = (total - postPayments).coerceAtLeast(0L) + postUnbilled,
                statementEstimated = false
            )
        }
        val amount = anyAmount.find(body)?.let { m -> money(m.groupValues[1].ifBlank { m.groupValues[2] }) } ?: return c
        return when {
            // Banks often send two SMS for one payment; ignore a same-amount repeat within 2 days.
            cardPaymentRegex.containsMatchIn(body) && c.lastPaymentPaise == amount &&
                ts - (c.lastPaymentMillis ?: 0L) <= 2 * 24 * 3_600_000L -> c
            cardPaymentRegex.containsMatchIn(body) -> {
                events += CardEvent(ts, CardEventKind.PAYMENT, amount)
                c.copy(
                    lastPaymentPaise = amount,
                    paymentsSinceStatementPaise = c.paymentsSinceStatementPaise + amount,
                    runningBalancePaise = (c.runningBalancePaise - amount).coerceAtLeast(0L),
                    lastPaymentMillis = ts
                )
            }
            lower.contains("refund") || lower.contains("reversed") || lower.contains("reversal") -> {
                events += CardEvent(ts, CardEventKind.REFUND, amount)
                c.copy(
                    unbilledPaise = (c.unbilledPaise - amount).coerceAtLeast(0L),
                    runningBalancePaise = (c.runningBalancePaise - amount).coerceAtLeast(0L)
                )
            }
            emiNoticeRegex.containsMatchIn(body) -> c
            Regex("""(?i)\b(spent|txn|debited|purchase|charged)\b|thank you for using""").containsMatchIn(body) -> {
                events += CardEvent(ts, CardEventKind.SPEND, amount)
                c.copy(
                    unbilledPaise = c.unbilledPaise + amount,
                    runningBalancePaise = c.runningBalancePaise + amount
                )
            }
            else -> c
        }
    }

    private fun dayOf(ts: Long, plusDays: Int = 0): Int =
        Calendar.getInstance().apply { timeInMillis = ts; add(Calendar.DAY_OF_MONTH, plusDays) }.get(Calendar.DAY_OF_MONTH)

    private fun parseEmi(bank: String, body: String, ts: Long): SmsEmi? {
        if (Regex("""(?i)pre-?approved|pre-?qualified|\bapply\b|convert|unlock|loan of rs|lowest|starts from|balance transfer""").containsMatchIn(body)) return null

        // "Flexipay EMI booking ... processed successfully ... Amount: Rs. 9000 Tenure: 9 months EMI: Rs. 1050.5"
        Regex("""(?i)amount:?\s*$CUR$AMT\s*tenure:?\s*([0-9]{1,3})\s*months?\s*emi:?\s*$CUR$AMT""").find(body)?.let { m ->
            if (!body.contains("processed successfully", ignoreCase = true) && !body.contains("booked", ignoreCase = true)) return null
            return SmsEmi(
                lender = if (body.contains("flexipay", true)) "$bank Flexipay" else "$bank EMI",
                emiPaise = money(m.groupValues[3]) ?: return null,
                dueDayOfMonth = dayOf(ts),
                principalPaise = money(m.groupValues[1]),
                tenureMonths = m.groupValues[2].toIntOrNull(),
                startMillis = ts,
                linkedCardLast4 = cardDigitsRegex.find(body)?.groupValues?.get(1),
                lastSeenMillis = ts
            )
        }

        // "EMI of INR 1,500 towards your CRED cash EMI is due tomorrow"
        Regex("""(?i)emi of\s*$CUR$AMT(?:\s*towards your\s+(.+?)\s+emi)?\s*is due\s*(tomorrow|today|in\s+([0-9]{1,2})\s+days?)?""").find(body)?.let { m ->
            val amount = money(m.groupValues[1]) ?: return null
            val daysAhead = m.groupValues[4].toIntOrNull() ?: if (m.groupValues[3].equals("tomorrow", true)) 1 else 0
            val dueDay = dayOf(ts, daysAhead)
            val product = m.groupValues[2].trim().ifBlank { bank }
            return SmsEmi(product.replaceFirstChar { it.uppercase() }, amount, dueDay, startMillis = ts, lastSeenMillis = ts)
        }

        // "payment of Loan EMI Rs.5000 has been received" / "payment of 750.00 towards your loan ..."
        Regex("""(?i)payment of\s*(?:loan\s*emi\s*)?(?:$CUR)?$AMT\s*(?:has been received|towards your loan)""").find(body)?.let { m ->
            if (body.contains("card", ignoreCase = true)) return null // card bill payment, not a loan
            val amount = money(m.groupValues[1]) ?: return null
            if (!Regex("""(?i)confirm receipt|has been received|successfully processed""").containsMatchIn(body) ||
                Regex("""(?i)failed|unsuccessful|reversed|pending|refund""").containsMatchIn(body)) return null
            val lender = when {
                body.contains("propelld", true) -> "Propelld"
                bank == "CRED" -> "CRED cash"
                else -> bank
            }
            return SmsEmi(lender, amount, dayOf(ts), startMillis = ts, lastSeenMillis = ts, dueDayFromReminder = false)
        }
        return null
    }

    // ponytail: EMIs with the same amount (±₹1) are treated as one loan; a lender-side loan id would be exact.
    private fun dedupeEmis(all: List<SmsEmi>): List<SmsEmi> {
        val result = mutableListOf<SmsEmi>()
        for (e in all) {
            val idx = result.indexOfFirst { kotlin.math.abs(it.emiPaise - e.emiPaise) <= 100L }
            if (idx < 0) {
                result += e
                continue
            }
            val old = result[idx]
            val base = if (old.tenureMonths != null) old else if (e.tenureMonths != null) e else old
            val dueSource = when {
                base.tenureMonths != null -> base
                e.dueDayFromReminder || !old.dueDayFromReminder -> e
                else -> old
            }
            result[idx] = base.copy(
                startMillis = minOf(old.startMillis, e.startMillis),
                lastSeenMillis = maxOf(old.lastSeenMillis, e.lastSeenMillis),
                dueDayOfMonth = dueSource.dueDayOfMonth,
                dueDayFromReminder = dueSource.dueDayFromReminder
            )
        }
        return result
    }

    /** Cards keyed "Bank|last4". A short mask ("ending XX54") attaches to the known card ending in those digits. */
    private fun resolveCardKey(cards: Map<String, SmsCreditCard>, bank: String, digits: String): String? {
        if (digits.length == 4) return "$bank|$digits"
        return cards.keys.firstOrNull { it.startsWith("$bank|") && it.endsWith(digits) }
    }

    private fun parseDate(d: String, m: String, y: String): Long? {
        val day = d.toIntOrNull() ?: return null
        val month = m.toIntOrNull()
            ?: (monthNames.indexOf(m.lowercase(Locale.ROOT).take(3)) + 1).takeIf { it > 0 }
            ?: return null
        val year = y.toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: return null
        return Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }.timeInMillis
    }
}
