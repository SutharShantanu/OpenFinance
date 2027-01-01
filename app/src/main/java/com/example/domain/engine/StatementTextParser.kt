package com.example.domain.engine

import com.example.core.util.MoneyFormatter
import java.util.Locale

/** Bill figures pulled out of a credit-card statement PDF's text. */
data class ParsedStatement(
    val last4: String,
    val totalDuePaise: Long,
    val minDuePaise: Long?,
    val dueDate: Triple<Int, Int, Int>?, // day, month, year
    val statementDate: Triple<Int, Int, Int>?,
    val creditLimitPaise: Long? = null
)

/** Closing balance from a bank-account statement. */
data class ParsedAccountStatement(
    val last4: String,
    val closingBalancePaise: Long,
    val periodEnd: Triple<Int, Int, Int>
)

/**
 * Reads e-mailed card statements (PDF text) and re-expresses them as a statement "SMS", so the
 * same [SmsInsightEngine] card model (statement − payments + spends since) handles both sources.
 */
object StatementTextParser {

    // Sender-domain fragment to an SMS header the engine already maps to the same bank name.
    // Sender-domain fragment to an SMS header the engine already maps to the same bank name.
    // Matches old and new (.bank.in) domains, e.g. icicibank.com and icici.bank.in.
    private val domainHeaders = listOf(
        "sbicard" to "SBICRD",
        "icici" to "ICICIT",
        "hdfc" to "HDFCBK",
        "axis" to "AXISBK",
        "kotak" to "KOTAKB",
        "idfc" to "IDFCFB",
        "yesbank" to "YESBNK",
        "yes.bank" to "YESBNK",
        "indusind" to "INDUSB",
        "aubank" to "AUBANK",
        "au.bank" to "AUBANK",
        "rbl" to "RBLBNK",
        "federal" to "FEDBNK",
        "onecard" to "ONECRD"
    )

    fun headerForSender(from: String): String? {
        val f = from.lowercase(Locale.ROOT).substringAfterLast('@')
        return domainHeaders.firstOrNull { f.contains(it.first) }?.let { "AD-${it.second}-S" }
    }

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private const val DATE =
        """([0-9]{1,2}[-/. ][0-9]{1,2}[-/. ][0-9]{2,4}|[0-9]{1,2}[-/ ]?[A-Za-z]{3,9}[-/ ,]*[0-9]{2,4}|[A-Za-z]{3,9} [0-9]{1,2},? [0-9]{4})"""
    private val dateToken = Regex(DATE)

    private val totalLabel = Regex("""(?i)total\s*(?:amount|amt\.?|bal\.?|balance)?\s*(?:dues?|payable)|total\s*dues\b""")
    private val minLabel = Regex("""(?i)min(?:imum)?\.?\s*(?:amount|amt\.?)?\s*(?:due|payable)""")
    private val dueDateLabel = Regex("""(?i)payment\s*due\s*date|due\s*date|pay(?:able)?\s*by""")
    private val creditLimitLabel = Regex("""(?i)credit\s*limit""")
    private val hdfcLimitRow = Regex("""(?:C|₹|Rs\.?)\s*([0-9][0-9,]*(?:\.[0-9]{2})?)\s+(?:C|₹|Rs\.?)\s*[0-9][0-9,]*(?:\.[0-9]{2})?\s+(?:C|₹|Rs\.?)\s*[0-9][0-9,]*(?:\.[0-9]{2})?""")
    private val valueBesideLabel = Regex("""(?i)^[\s:]*(?:inr|rs\.?|₹)\s*([0-9][0-9,]*\.[0-9]{2})\s*$""")
    private val stmtDateLabel = Regex("""(?i)statement\s*(?:date|generation date|generated on)""")
    private val maskedCardRegex = Regex(
        """(?i)\b[1-9][0-9]{3,5}(?:[ -]?[0-9]{2})?[ -]?(?:[xX*]{2,}[ -]?){1,4}[xX*0-9]{0,4}[ -]?([0-9]{4})\b|(?:[xX*]{4}\s){3}[xX*]{0,2}([0-9]{2,4})\b|card\s*(?:no|number)\.?\s*:?\s*[0-9xX* -]{4,}([0-9]{4})"""
    )

    private val creditSuffix = Regex("""(?i)^cr(?:\b|\.)""")

    /**
     * Statement summaries are tables: a row of labels, then a row of values. A label ending its row
     * (e.g. HDFC "... = TOTAL AMOUNT DUE") takes the row's last value; otherwise the first.
     * Only the first page's header area is read, so T&C examples further down never match.
     */
    private fun amountAfter(lines: List<String>, label: Regex): Long? {
        for ((i, line) in lines.withIndex()) {
            val m = label.find(line) ?: continue
            val rest = line.substring(m.range.last + 1)
            val strippedRest = rest.replace(Regex("""(?i)\b(?:inr|rs\.?|cr|dr)\b|[₹`()]"""), "")
            amountToken.find(rest)?.takeIf { rest.substring(0, it.range.first).none(Char::isLetter) }
                ?.let { tok ->
                    val afterTok = rest.substring(tok.range.last + 1).trimStart()
                    if (creditSuffix.containsMatchIn(afterTok)) return 0L
                    return paise(tok.value.removePrefix("-"))?.let { if (tok.value.startsWith("-")) 0L else it }
                }
            val labelEndsRow = strippedRest.none(Char::isLetter)
            val row = lines.drop(i + 1).take(6).firstOrNull { amountToken.containsMatchIn(it) } ?: continue
            val values = amountToken.findAll(row).toList()
            val chosen = if (labelEndsRow) values.last() else values.first()
            val afterVal = row.substring(chosen.range.last + 1).trimStart()
            if (creditSuffix.containsMatchIn(afterVal)) return 0L
            val v = chosen.value
            return paise(v.removePrefix("-"))?.let { if (v.startsWith("-")) -it else it }
        }
        return null
    }

    /** Only for labels that lead their row ("Credit Limit ... Available Credit ..."), where the first value is theirs. */
    private fun firstColumnAmount(lines: List<String>, label: Regex): Long? {
        for ((i, line) in lines.withIndex()) {
            val m = label.find(line) ?: continue
            if (line.substring(0, m.range.first).any(Char::isLetter)) continue
            // "Credit limit INR 1,50,000.00": the amount is right there, and the next row belongs to another label.
            valueBesideLabel.find(line.substring(m.range.last + 1))?.let { return paise(it.groupValues[1]) }
            if (line.substring(m.range.last + 1).none(Char::isLetter)) continue
            for (row in lines.drop(i + 1).take(5)) {
                val match = amountToken.find(row) ?: continue
                return paise(match.value)
            }
            continue
        }
        return null
    }

    private fun dateAfter(lines: List<String>, label: Regex): Triple<Int, Int, Int>? {
        for ((i, line) in lines.withIndex()) {
            val m = label.find(line) ?: continue
            // Amounts like "20.00 13" would otherwise read as dates.
            val candidates = listOf(line.substring(m.range.last + 1)) + lines.drop(i + 1).take(3)
            for (c in candidates) {
                dateToken.findAll(c.replace(amountToken, " ")).firstNotNullOfOrNull { date(it.value) }?.let { return it }
            }
        }
        return null
    }

    // Some ICICI PDF summary fonts map ₹ → '`' and digits 1..9,0 → X,Y,Z,A..G in extracted text.
    private val glyphEncodedAmount = Regex("""`[A-GXYZ0-9,]*[A-GXYZ][A-GXYZ0-9,]*\.[A-GXYZ0-9]{2}\b""")

    /** Decodes rupee tokens emitted with ICICI's shifted summary-font glyph mapping (`X..Z,A..G` -> `1..9,0`). */
    internal fun decodeRupeeGlyphAmounts(text: String): String =
        glyphEncodedAmount.replace(text) { m ->
            buildString(m.value.length) {
                for (ch in m.value) {
                    append(
                        when (ch) {
                            'X' -> '1'; 'Y' -> '2'; 'Z' -> '3'
                            'A' -> '4'; 'B' -> '5'; 'C' -> '6'
                            'D' -> '7'; 'E' -> '8'; 'F' -> '9'; 'G' -> '0'
                            else -> ch
                        }
                    )
                }
            }
        }

    /** True when sender, subject, or PDF header identifies a credit-card statement (must never fall back to account parsing). */
    fun isCreditCardStatement(from: String, subject: String, text: String): Boolean {
        val localPart = from.lowercase(Locale.ROOT).substringBefore('@')
        if (localPart.contains("credit_card") || localPart.contains("creditcard") || localPart.contains("ccstatement")) {
            return true
        }
        if (from.lowercase(Locale.ROOT).contains("sbicard")) return true
        if (subject.contains("credit card", ignoreCase = true)) return true
        return Regex("""(?i)\bcredit\s+card\s+statement\b""").containsMatchIn(text.take(2500))
    }

    /** Non-PII structural diagnostic for why a PDF failed to parse. */
    fun diagnose(text: String): String {
        val lines = decodeRupeeGlyphAmounts(text).replace('\u00a0', ' ').lines().map { it.replace(Regex("""[ \t]+"""), " ") }
        val headLines = lines.take(120)
        val head = headLines.joinToString("\n")
        val hasTotalLabel = totalLabel.containsMatchIn(head)
        val totalVal = amountAfter(headLines, totalLabel)
        val hasCard = maskedCardRegex.containsMatchIn(head)
        val hasAcct = accountNoRegex.containsMatchIn(lines.joinToString("\n"))
        val hasPeriod = periodEndRegex.containsMatchIn(lines.joinToString("\n"))
        return "lines=${lines.size} totalLabel=$hasTotalLabel totalOk=${totalVal != null} cardOk=$hasCard acctOk=$hasAcct periodOk=$hasPeriod"
    }

    fun parse(text: String): ParsedStatement? {
        val lines = decodeRupeeGlyphAmounts(text).replace('\u00a0', ' ').lines().map { it.replace(Regex("""[ \t]+"""), " ") }.take(120)
        val head = lines.joinToString("\n")
        val total = amountAfter(lines, totalLabel)?.coerceAtLeast(0L) ?: return null
        val card = maskedCardRegex.find(head)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() } ?: return null
        return ParsedStatement(
            last4 = card,
            totalDuePaise = total,
            minDuePaise = amountAfter(lines, minLabel),
            dueDate = dateAfter(lines, dueDateLabel),
            statementDate = dateAfter(lines, stmtDateLabel),
            creditLimitPaise = firstColumnAmount(lines, creditLimitLabel)
                // ponytail: HDFC prints limits as a bare "C48,000 C32,818 C0" row (₹ extracted as "C"); other odd layouts fall back to SMS.
                ?: lines.firstNotNullOfOrNull { hdfcLimitRow.matchEntire(it.trim())?.groupValues?.get(1) }?.let(::paise)
        )
    }

    private val accountNoRegex = Regex("""(?i)(?:a/c|account)\s*(?:no|number)?\.?\s*:?\s*[0-9xX*]*?([0-9]{4})\b""")
    private val periodEndRegex = Regex("""(?i)(?:statement\s*(?:from|period)|for the period|from)\s*:?\s*$DATE\s*(?:to|-)\s*:?\s*$DATE""")
    private val balanceLabel = Regex("""(?i)closing\s*bal(?:ance)?|account\s*balance""")
    private val amountToken = Regex("""-?[0-9][0-9,]*\.[0-9]{2}""")

    /** Savings/current account statement: last 4 of account, closing balance, period end. */
    fun parseAccount(text: String): ParsedAccountStatement? {
        val lines = text.replace('\u00a0', ' ').lines().map { it.replace(Regex("""[ \t]+"""), " ") }
        val t = lines.joinToString("\n")
        val last4 = accountNoRegex.find(t)?.groupValues?.get(1) ?: return null
        val end = periodEndRegex.find(t)?.groupValues?.get(2)?.let(::date) ?: return null
        // Prefer the last summary row whose label ends the row ("... Credits Closing Bal"), not the
        // transaction table header that also says "Closing Balance".
        val summaryIdx = lines.indexOfLast { l -> balanceLabel.find(l)?.let { m -> l.substring(m.range.last + 1).none(Char::isLetter) } == true }
        val bal = if (summaryIdx >= 0) amountAfter(lines.drop(summaryIdx), balanceLabel) else amountAfter(lines, balanceLabel)
        return ParsedAccountStatement(last4, bal ?: return null, end)
    }

    /** Account statement as a balance "SMS" stamped at the period's last moment (local time). */
    fun toSms(s: ParsedAccountStatement, from: String): SmsMessage? {
        val header = headerForSender(from) ?: return null
        val ts = java.util.Calendar.getInstance().apply {
            clear()
            set(s.periodEnd.third, s.periodEnd.second - 1, s.periodEnd.first, 23, 59, 59)
        }.timeInMillis
        val d = "%02d/%02d/%04d".format(s.periodEnd.first, s.periodEnd.second, s.periodEnd.third)
        val sign = if (s.closingBalancePaise < 0) "-" else ""
        return SmsMessage(header, "A/c XX${s.last4} Balance as of $d Rs $sign${rupees(kotlin.math.abs(s.closingBalancePaise))} (from e-mail statement)", ts)
    }

    /** The statement as a message [SmsInsightEngine] already understands. */
    fun toSms(s: ParsedStatement, from: String, receivedMillis: Long): SmsMessage? {
        val header = headerForSender(from) ?: return null
        fun d(x: Triple<Int, Int, Int>) = "%02d/%02d/%04d".format(x.first, x.second, x.third)
        val body = buildString {
            append("Credit Card XX${s.last4} Statement")
            s.statementDate?.let { append(" dated ${d(it)}") }
            append(". Total Amt Due Rs ${rupees(s.totalDuePaise)}")
            s.minDuePaise?.let { append("; Min Amt Due Rs ${rupees(it)}") }
            s.dueDate?.let { append("; Payable by ${d(it)}") }
            s.creditLimitPaise?.let { append(". Credit limit set to Rs ${rupees(it)}") }
            append(". (from e-mail statement)")
        }
        return SmsMessage(header, body, receivedMillis)
    }

    /** Chips for the password-recipe builder: token to label. */
    val templateTokens = listOf(
        "{name4}" to "name4",
        "{NAME4}" to "NAME4",
        "{Name4}" to "Name4",
        "{DDMM}" to "DDMM",
        "{DDMMYY}" to "DDMMYY",
        "{DDMMYYYY}" to "DDMMYYYY",
        "{last4}" to "Last 4 digits"
    )

    /** Known default recipes per bank SMS-header code: card statement, account statement. */
    val presetTemplates = mapOf(
        "ICICIT" to ("{name4}{DDMM}" to "{name4}{DDMM}"),
        "HDFCBK" to ("{NAME4}{last4}" to "{NAME4}{DDMM}"),
        "SBICRD" to ("{DDMMYYYY}{last4}" to "{DDMMYYYY}{last4}"),
        "AXISBK" to ("{NAME4}{DDMM}" to "{NAME4}{DDMM}"),
        "KOTAKB" to ("{name4}{DDMM}" to "{NAME4}{DDMM}")
    )

    /** Fills a recipe like "{NAME4}{last4}" for one card/account. Unknown text stays literal. */
    fun resolveTemplate(template: String, name: String, dobDdMmYyyy: String, last4: String): String {
        val n4 = name.trim().split(Regex("""\s+""")).firstOrNull().orEmpty().filter { it.isLetter() }.take(4)
        val lower = n4.lowercase(Locale.ROOT)
        val dob = dobDdMmYyyy.filter { it.isDigit() }
        return template
            .replace("{name4}", lower)
            .replace("{NAME4}", n4.uppercase(Locale.ROOT))
            .replace("{Name4}", lower.replaceFirstChar { it.uppercase() })
            .replace("{DDMMYYYY}", dob)
            .replace("{DDMMYY}", if (dob.length == 8) dob.take(4) + dob.takeLast(2) else dob)
            .replace("{DDMM}", dob.take(4))
            .replace("{last4}", last4)
    }

    /**
     * Indian banks lock statements with name/DOB/card based passwords. Try the common shapes
     * (e.g. ICICI: name4 + DDMM, SBI Card: DDMMYYYY + last4, HDFC: NAME4 + DDMM or last4).
     */
    fun passwordCandidates(name: String, dobDdMmYyyy: String, cardLast4s: Collection<String>): List<String> {
        val first = name.trim().split(Regex("""\s+""")).firstOrNull().orEmpty().filter { it.isLetter() }
        val n4 = first.take(4)
        val dob = dobDdMmYyyy.filter { it.isDigit() }
        val ddmm = dob.take(4)
        val ddmmyy = if (dob.length == 8) dob.take(4) + dob.takeLast(2) else dob
        val lower = n4.lowercase(Locale.ROOT)
        val names = listOf(lower, n4.uppercase(Locale.ROOT), lower.replaceFirstChar { it.uppercase() })
            .filter { it.isNotEmpty() }.distinct()
        val out = linkedSetOf("")
        for (n in names) {
            out += n + ddmm
            out += n + ddmmyy
            out += n + dob
            cardLast4s.forEach { out += n + it }
        }
        cardLast4s.forEach { out += dob + it; out += ddmm + it }
        out += dob
        out += ddmmyy
        return out.filter { it.isEmpty() || it.length >= 4 }
    }

    private fun paise(s: String): Long? = MoneyFormatter.parseRupeesToPaise(s.replace(",", ""))

    private fun rupees(p: Long) = "%d.%02d".format(p / 100, p % 100)

    private fun date(raw: String): Triple<Int, Int, Int>? {
        val s = raw.trim().lowercase(Locale.ROOT)
        Regex("""^([0-9]{1,2})[-/. ]([0-9]{1,2})[-/. ]([0-9]{2,4})$""").find(s)?.let { m ->
            return Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), year(m.groupValues[3]))
        }
        Regex("""^([0-9]{1,2})[-/ ]?([a-z]{3,9})[-/ ,]*([0-9]{2,4})$""").find(s)?.let { m ->
            val mo = months.indexOf(m.groupValues[2].take(3)).takeIf { it >= 0 } ?: return null
            return Triple(m.groupValues[1].toInt(), mo + 1, year(m.groupValues[3]))
        }
        Regex("""^([a-z]{3,9}) ([0-9]{1,2}),? ([0-9]{4})$""").find(s)?.let { m ->
            val mo = months.indexOf(m.groupValues[1].take(3)).takeIf { it >= 0 } ?: return null
            return Triple(m.groupValues[2].toInt(), mo + 1, m.groupValues[3].toInt())
        }
        return null
    }

    private fun year(y: String) = y.toInt().let { if (it < 100) 2000 + it else it }
}
