package com.example.domain.engine

import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import kotlin.math.abs

data class RefundMatchCandidate(
    val expense: TransactionEntity,
    val reason: String,
    val score: Int
)

/**
 * Ranks original expenses that a refund or friend repayment likely belongs to (supports 1-to-many
 * partial repayments linked via `TransactionEntity.linkedTransactionId`).
 */
object RefundMatcher {

    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun suggestOriginalExpenses(
        creditTx: TransactionEntity,
        allTransactions: List<TransactionEntity>,
        windowDays: Int = 30
    ): List<RefundMatchCandidate> {
        if (creditTx.amountPaise <= 0L) return emptyList()
        val minMillis = creditTx.timestampMillis - windowDays * DAY_MS
        val creditMerchant = normalize(creditTx.merchant)

        val linkedByExpense = allTransactions
            .filter { !it.isDeleted && it.id != creditTx.id && !it.linkedTransactionId.isNullOrBlank() }
            .groupBy { it.linkedTransactionId!! }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        return allTransactions
            .filter {
                !it.isDeleted &&
                    it.id != creditTx.id &&
                    it.type == TransactionType.EXPENSE.name &&
                    it.timestampMillis in minMillis..creditTx.timestampMillis
            }
            .mapNotNull { exp ->
                val alreadyLinked = linkedByExpense[exp.id] ?: 0L
                val remaining = (exp.amountPaise - alreadyLinked).coerceAtLeast(0L)
                val expMerchant = normalize(exp.merchant)
                val sameMerchant = creditMerchant.isNotEmpty() && expMerchant.isNotEmpty() &&
                    (creditMerchant.contains(expMerchant) || expMerchant.contains(creditMerchant))
                val exactAmount = abs(exp.amountPaise - creditTx.amountPaise) <= 100L
                val exactRemaining = remaining > 0L && abs(remaining - creditTx.amountPaise) <= 100L
                val partialSplit = remaining >= creditTx.amountPaise && exp.amountPaise > creditTx.amountPaise

                var score = 0
                val reasons = mutableListOf<String>()
                if (sameMerchant) { score += 50; reasons += "Same merchant" }
                if (exactAmount) { score += 45; reasons += "Exact amount" }
                else if (exactRemaining) { score += 40; reasons += "Matches remaining" }
                else if (partialSplit && isCleanSplit(exp.amountPaise, creditTx.amountPaise)) {
                    score += 30; reasons += "Even split"
                }
                if (score == 0) return@mapNotNull null
                val daysAgo = ((creditTx.timestampMillis - exp.timestampMillis) / DAY_MS).coerceAtLeast(0L)
                score += (15 - (daysAgo / 2).toInt()).coerceAtLeast(0)
                RefundMatchCandidate(exp, reasons.joinToString(" · "), score)
            }
            .sortedByDescending { it.score }
            .take(5)
    }

    /** True when the credit is roughly 1/2, 1/3, 1/4, 1/5, or a multiple thereof of the original expense. */
    private fun isCleanSplit(totalPaise: Long, sharePaise: Long): Boolean {
        if (sharePaise <= 0L || totalPaise <= sharePaise) return false
        val ratio = totalPaise.toDouble() / sharePaise.toDouble()
        return (2..6).any { n -> abs(ratio - n) < 0.05 || abs(ratio - n / 2.0) < 0.05 }
    }

    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()

    /** Total already linked (refunds + shared-cost repayments) against [expenseId]. */
    fun totalLinkedAgainst(expenseId: String, allTransactions: List<TransactionEntity>): Pair<Int, Long> {
        val matches = allTransactions.filter { !it.isDeleted && it.linkedTransactionId == expenseId }
        return matches.size to matches.sumOf { it.amountPaise }
    }
}
