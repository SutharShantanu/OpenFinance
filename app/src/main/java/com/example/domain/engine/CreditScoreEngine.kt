package com.example.domain.engine

import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject

@Serializable
data class CreditScoreEntry(
    val id: String,
    val score: Int,
    val bureau: String, // CIBIL, Equifax, Experian, CRIF, OneScore
    val recordedAtMillis: Long,
    val source: String = "manual" // "manual" or "pdf"
)

data class CreditFactor(
    val label: String,
    val value: String,
    val status: String, // "Excellent", "Good", "Watch", "High"
    val weightHint: String
)

data class CreditHealthSnapshot(
    val utilizationPercent: Int,
    val totalUsedPaise: Long,
    val totalLimitPaise: Long,
    val activeCards: Int,
    val activeLoans: Int,
    val factors: List<CreditFactor>
)

object CreditScoreEngine {

    val BUREAUS = listOf("CIBIL", "Equifax", "Experian", "CRIF", "OneScore")

    fun bandFor(score: Int): String = when {
        score >= 780 -> "Excellent"
        score >= 730 -> "Good"
        score >= 680 -> "Fair"
        score > 0 -> "Needs work"
        else -> "Not logged"
    }

    /** Extracts a 300–900 credit score & bureau name from a CIBIL / Equifax / Experian / OneScore PDF's text. */
    fun parseScoreFromPdfText(text: String, nowMillis: Long = System.currentTimeMillis()): CreditScoreEntry? {
        if (text.isBlank()) return null
        val lower = text.lowercase()
        val bureau = when {
            lower.contains("transunion") || lower.contains("cibil") -> "CIBIL"
            lower.contains("equifax") -> "Equifax"
            lower.contains("experian") -> "Experian"
            lower.contains("crif") || lower.contains("high mark") -> "CRIF"
            lower.contains("onescore") -> "OneScore"
            else -> "CIBIL"
        }
        val patterns = listOf(
            Regex("""(?i)(?:cibil|credit|equifax|experian|crif|control)\s*(?:transunion\s*)?(?:bureau\s*)?score\s*[:\-]?\s*([3-9][0-9]{2})\b"""),
            Regex("""(?i)score\s*(?:value|is)?\s*[:\-]\s*([3-9][0-9]{2})\b""")
        )
        val score = patterns.firstNotNullOfOrNull { p ->
            p.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 300..900 }
        } ?: return null
        return CreditScoreEntry(
            id = "pdf_${bureau}_${nowMillis}",
            score = score,
            bureau = bureau,
            recordedAtMillis = nowMillis,
            source = "pdf"
        )
    }

    /** Computes live credit-score factors directly from on-device cards and loans. */
    fun evaluateFactors(
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): CreditHealthSnapshot {
        val activeCards = cards.filter { !it.isDeleted }
        val activeLoans = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }
        val totalLimit = activeCards.sumOf { it.creditLimitPaise.coerceAtLeast(0L) }
        val totalUsed = activeCards.sumOf { c ->
            val cardOut = AccountingEngine.computeCreditCardSummary(c, transactions, nowMillis).currentOutstandingPaise
            val emiBlocked = activeLoans
                .filter { it.loanType == "CREDIT_CARD_EMI" && it.lender.endsWith("••${c.lastFourDigits}") }
                .sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
            cardOut + emiBlocked
        }
        val utilPct = if (totalLimit > 0L) ((totalUsed * 100L) / totalLimit).toInt().coerceIn(0, 999) else 0
        val paidEmis = loans.filter { !it.isDeleted }.sumOf { it.paidInstallments }
        val oldestMillis = listOfNotNull(
            activeCards.minOfOrNull { it.createdAt },
            loans.filter { !it.isDeleted }.minOfOrNull { it.startDateMillis }
        ).minOrNull() ?: nowMillis
        val ageMonths = (((nowMillis - oldestMillis).coerceAtLeast(0L)) / (30L * 24L * 60L * 60L * 1000L)).toInt()

        val utilStatus = when {
            totalLimit <= 0L -> "Good"
            utilPct < 30 -> "Excellent"
            utilPct < 50 -> "Good"
            utilPct < 75 -> "Watch"
            else -> "High"
        }
        val mixStatus = when {
            activeCards.size + activeLoans.size in 2..6 -> "Excellent"
            activeCards.size + activeLoans.size >= 1 -> "Good"
            else -> "Fair"
        }
        val factors = listOf(
            CreditFactor(
                label = "Credit utilization",
                value = if (totalLimit > 0L) "$utilPct%" else "Add limits",
                status = utilStatus,
                weightHint = "High impact · aim under 30%"
            ),
            CreditFactor(
                label = "Payment history",
                value = "$paidEmis EMI(s) paid",
                status = if (paidEmis > 0) "Good" else "Fair",
                weightHint = "High impact · always pay on time"
            ),
            CreditFactor(
                label = "Credit mix",
                value = "${activeCards.size} card(s) · ${activeLoans.size} loan(s)",
                status = mixStatus,
                weightHint = "Medium impact · balanced mix helps"
            ),
            CreditFactor(
                label = "Tracked history",
                value = if (ageMonths >= 12) "${ageMonths / 12}y ${ageMonths % 12}m" else "${ageMonths}m",
                status = if (ageMonths >= 24) "Good" else "Fair",
                weightHint = "Medium impact · grows with time"
            )
        )
        return CreditHealthSnapshot(
            utilizationPercent = utilPct,
            totalUsedPaise = totalUsed,
            totalLimitPaise = totalLimit,
            activeCards = activeCards.size,
            activeLoans = activeLoans.size,
            factors = factors
        )
    }

    /** What-if simulator: new utilization % after paying [paydownPaise]. */
    fun simulateUtilization(totalUsedPaise: Long, totalLimitPaise: Long, paydownPaise: Long): Int {
        if (totalLimitPaise <= 0L) return 0
        val remaining = (totalUsedPaise - paydownPaise.coerceAtLeast(0L)).coerceAtLeast(0L)
        return ((remaining * 100L) / totalLimitPaise).toInt().coerceIn(0, 999)
    }

    fun encodeEntries(entries: List<CreditScoreEntry>): String {
        val arr = JSONArray()
        entries.sortedByDescending { it.recordedAtMillis }.take(36).forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("score", e.score)
                    .put("bureau", e.bureau)
                    .put("at", e.recordedAtMillis)
                    .put("src", e.source)
            )
        }
        return arr.toString()
    }

    fun decodeEntries(raw: String): List<CreditScoreEntry> = runCatching {
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val score = o.optInt("score", 0)
            if (score !in 300..900) return@mapNotNull null
            CreditScoreEntry(
                id = o.optString("id").ifBlank { "cs-$i" },
                score = score,
                bureau = o.optString("bureau").ifBlank { "CIBIL" },
                recordedAtMillis = o.optLong("at", 0L),
                source = o.optString("src").ifBlank { "manual" }
            )
        }.sortedByDescending { it.recordedAtMillis }
    }.getOrDefault(emptyList())
}
