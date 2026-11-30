package com.example.domain.engine

import com.example.core.util.MoneyFormatter

/** One EMI plan running on a credit card, as a statement lists it. */
data class CardEmiPlan(
    val product: String,
    val tenure: Int,
    /** "yyyy-MM" the plan was booked. */
    val bookedMonthKey: String,
    val pending: Int,
    val emiPaise: Long,
    val outstandingPaise: Long,
    /** Original amount, when the statement shows it (ICICI does; SBI shows only what's left). */
    val principalPaise: Long?,
    /** Day of month the plan was booked; each instalment falls on it. Null when not printed (SBI). */
    val bookedDay: Int? = null,
    /** Principal part of this bill's instalment when [outstandingPaise] still includes it (SBI). */
    val billedPrincipalPaise: Long? = null
)

/** A purchase the statement marks as converted to EMI, so a plan can carry the merchant's name. */
data class EmiPurchase(val name: String, val amountPaise: Long)

/** What one card statement says about EMIs. */
data class StatementEmis(val last4: String, val millis: Long, val plans: List<CardEmiPlan>, val purchases: List<EmiPurchase>)

/** A plan still running on a card, per that card's latest statement. */
data class CardEmi(val last4: String, val key: String, val name: String, val plan: CardEmiPlan, val principalPaise: Long)

/**
 * Reads the EMI tables of card statements.
 * ponytail: SBI Card and ICICI layouts only; other banks' EMIs still come from SMS. Add a row regex per bank.
 */
object CardEmiParser {
    private const val AMT = """[\d,]+\.\d{2}"""
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    // ICICI: "Merchant EMI 01/01/2026 01/06/2026 6 12,000.00 3 6,100.00 2,050.00"
    private val iciciRow = Regex("""^(.*?(?:EMI|Loan).*?)\s+(\d{2})/(\d{2})/(\d{4})\s+\d{2}/\d{2}/\d{4}\s+(\d{1,3})\s+($AMT)\s+(\d{1,3})\s+($AMT)\s+($AMT)\s*$""", RegexOption.IGNORE_CASE)

    // SBI Card: "MERCHANT EMI(6 MONTHS)(Jan.'26) Jul 26 9000.00 2000.00(1800.00+200.00)"
    //       or "NORMAL LOAN - 9 MONTHS(Jan.'26) Oct 26 24000.00 3000.00(2600.00+400.00)"
    private val sbiRow = Regex("""^(.+?)[\s(\-]*(\d{1,3}) MONTHS\)?\s*\(([A-Za-z]{3})\.?'(\d{2})\)\s+[A-Za-z]{3}\s+\d{2}\s+($AMT)\s+($AMT)\(($AMT)\+""", RegexOption.IGNORE_CASE)

    // SBI Card instalment line: "23 Jan 26 FP EMI 02/06(EXCL TAX 10.00) 2,000.00 M"
    private val sbiInstalment = Regex("""\bEMI\s+(\d{1,2})/(\d{1,2})\b.*?($AMT)\s*M\b""", RegexOption.IGNORE_CASE)

    // Converted purchase: "04 Jan 26 #PG*SOME STORE  CITY (Pay in EMIs) 24,000.66 D"
    private val converted = Regex("""^\d{2} [A-Za-z]{3} \d{2}\s+#(.+?)\s{2,}.*?($AMT)\s*D\s*$""")

    fun parse(text: String): List<CardEmiPlan> {
        val lines = text.lines().map { it.trim() }
        val icici = lines.mapNotNull { line ->
            val g = iciciRow.find(line)?.groupValues ?: return@mapNotNull null
            CardEmiPlan(
                product = g[1].trim(),
                tenure = g[5].toInt(),
                bookedMonthKey = "${g[4]}-${g[3]}",
                pending = g[7].toInt(),
                emiPaise = paise(g[9]) ?: return@mapNotNull null,
                outstandingPaise = paise(g[8]) ?: return@mapNotNull null,
                principalPaise = paise(g[6]),
                bookedDay = g[2].toInt()
            )
        }
        if (icici.isNotEmpty()) return icici

        // SBI: the instalment number billed this cycle sits on its own line, matched by EMI amount.
        val billed = lines.mapNotNull { l -> sbiInstalment.find(l)?.groupValues?.let { g -> paise(g[3])?.let { it to g[1].toInt() } } }.toMap()
        return lines.mapNotNull { line ->
            val g = sbiRow.find(line)?.groupValues ?: return@mapNotNull null
            val month = months.indexOf(g[3].lowercase()) + 1
            if (month == 0) return@mapNotNull null
            val tenure = g[2].toInt()
            val emi = paise(g[6]) ?: return@mapNotNull null
            val paid = billed[emi] ?: return@mapNotNull null
            CardEmiPlan(
                product = g[1].trim().trimEnd('-', '(', ' '),
                tenure = tenure,
                bookedMonthKey = "20${g[4]}-%02d".format(month),
                pending = (tenure - paid).coerceAtLeast(0),
                emiPaise = emi,
                outstandingPaise = paise(g[5]) ?: return@mapNotNull null,
                principalPaise = null,
                billedPrincipalPaise = paise(g[7])
            )
        }
    }

    fun purchases(text: String): List<EmiPurchase> = text.lines().mapNotNull { line ->
        val g = converted.find(line.trim())?.groupValues ?: return@mapNotNull null
        // "PG*SOME STORE" -> "SOME STORE": the part before * is the payment gateway.
        EmiPurchase(g[1].substringAfter('*').trim(), paise(g[2]) ?: return@mapNotNull null)
    }

    /**
     * Running plans per card from its latest statement. Plans without an original amount (SBI) use
     * the largest balance any statement showed; the name comes from the converted purchase of that amount.
     */
    fun active(statements: List<StatementEmis>): List<CardEmi> =
        statements.groupBy { it.last4 }.flatMap { (last4, card) ->
            val latest = card.maxBy { it.millis }
            latest.plans.map { plan ->
                fun same(o: CardEmiPlan) = o.bookedMonthKey == plan.bookedMonthKey && o.tenure == plan.tenure && o.product == plan.product &&
                    (plan.principalPaise == null || o.principalPaise == plan.principalPaise)
                val principal = plan.principalPaise
                    ?: card.flatMap { it.plans }.filter(::same).maxOf { it.outstandingPaise }
                // ponytail: ₹100 tolerance between purchase and plan amount (SBI rounds off paise).
                val name = card.flatMap { it.purchases }.firstOrNull { kotlin.math.abs(it.amountPaise - principal) <= 10_000 }?.name
                    ?: plan.product
                val tag = plan.principalPaise?.toString() ?: plan.product.lowercase().filter { it.isLetterOrDigit() }
                CardEmi(last4, "$last4-${plan.bookedMonthKey}-${plan.tenure}-$tag", name, plan, principal)
            }
        }

    private fun paise(s: String): Long? = MoneyFormatter.parseRupeesToPaise(s.replace(",", ""))
}
