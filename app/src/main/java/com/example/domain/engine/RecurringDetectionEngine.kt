package com.example.domain.engine

import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class DetectedRecurringCandidate(
    val key: String,
    val title: String,
    val frequency: RecurrenceFrequency,
    val estimatedAmountPaise: Long,
    val nextDueMillis: Long,
    val occurrences: Int,
    val categoryId: String?,
    val accountId: String?
)

data class SubscriptionPriceAlert(
    val key: String,
    val title: String,
    val previousAmountPaise: Long,
    val latestAmountPaise: Long,
    val deltaPaise: Long,
    val percentChange: Int,
    val latestTimestampMillis: Long
)

object RecurringDetectionEngine {

    private const val DAY_MS = 86_400_000L

    fun normalizeMerchant(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9 ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun detectRecurringCandidates(
        transactions: List<TransactionEntity>,
        existingRecurring: List<RecurringPaymentEntity>,
        dismissedKeys: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<DetectedRecurringCandidate> {
        val existingNames = existingRecurring
            .filter { !it.isDeleted }
            .map { normalizeMerchant(it.title) }
            .filter { it.isNotEmpty() }
            .toSet()

        val cutoff = nowMillis - 190L * DAY_MS
        val grouped = transactions
            .filter {
                !it.isDeleted &&
                    it.status == TransactionStatus.CONFIRMED.name &&
                    it.type == TransactionType.EXPENSE.name &&
                    it.timestampMillis >= cutoff &&
                    it.merchant.isNotBlank()
            }
            .groupBy { normalizeMerchant(it.merchant) }
            .filterKeys { key ->
                key.length >= 3 &&
                    key !in dismissedKeys &&
                    existingNames.none { it.contains(key) || key.contains(it) }
            }

        val candidates = mutableListOf<DetectedRecurringCandidate>()
        for ((key, txs) in grouped) {
            if (txs.size < 2) continue
            val sorted = txs.sortedBy { it.timestampMillis }
            val gapsDays = sorted.zipWithNext { a, b ->
                ((b.timestampMillis - a.timestampMillis) / DAY_MS).toInt()
            }.filter { it >= 5 }
            if (gapsDays.isEmpty()) continue

            val avgGap = gapsDays.average()
            val freq = when {
                avgGap in 5.5..9.0 -> RecurrenceFrequency.WEEKLY
                avgGap in 25.0..35.0 -> RecurrenceFrequency.MONTHLY
                avgGap in 80.0..100.0 -> RecurrenceFrequency.QUARTERLY
                else -> continue
            }

            // Require moderate stability in gaps if 3+ samples exist.
            if (gapsDays.size >= 2 && gapsDays.any { abs(it - avgGap) > maxOf(7.0, avgGap * 0.35) }) continue

            val amounts = sorted.map { it.amountPaise }
            val medianAmount = amounts.sorted()[amounts.size / 2]
            val withinBand = amounts.count { abs(it - medianAmount) <= maxOf(50_00L, (medianAmount * 0.25).toLong()) }
            if (withinBand < 2) continue

            val latest = sorted.last()
            val stepDays = when (freq) {
                RecurrenceFrequency.WEEKLY -> 7L
                RecurrenceFrequency.MONTHLY -> 30L
                RecurrenceFrequency.QUARTERLY -> 91L
                RecurrenceFrequency.YEARLY -> 365L
            }
            var nextDue = latest.timestampMillis + stepDays * DAY_MS
            while (nextDue < nowMillis) nextDue += stepDays * DAY_MS

            candidates += DetectedRecurringCandidate(
                key = key,
                title = latest.merchant.trim(),
                frequency = freq,
                estimatedAmountPaise = latest.amountPaise,
                nextDueMillis = nextDue,
                occurrences = sorted.size,
                categoryId = latest.categoryId,
                accountId = latest.accountId
            )
        }
        return candidates.sortedByDescending { it.occurrences }
    }

    private fun samePrice(charges: List<TransactionEntity>, pricePaise: Long): Boolean =
        charges.isNotEmpty() && charges.all { abs(it.amountPaise - pricePaise) <= pricePaise / 50L }

    /**
     * Detects meaningful price increases (>= ₹10 and >= 3%) on fixed-price payments: every earlier
     * charge was the same amount. Rides, food orders and metered bills vary each time, so they never count.
     */
    fun detectPriceChanges(
        transactions: List<TransactionEntity>,
        existingRecurring: List<RecurringPaymentEntity>,
        dismissedAlertKeys: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<SubscriptionPriceAlert> {
        val cutoff = nowMillis - 120L * DAY_MS
        val confirmedExpenses = transactions
            .filter {
                !it.isDeleted &&
                    it.status == TransactionStatus.CONFIRMED.name &&
                    it.type == TransactionType.EXPENSE.name &&
                    it.timestampMillis >= cutoff &&
                    it.merchant.isNotBlank()
            }
        val byNormMerchant = confirmedExpenses.groupBy { normalizeMerchant(it.merchant) }
        val alerts = mutableListOf<SubscriptionPriceAlert>()

        for (r in existingRecurring.filter { !it.isDeleted && it.isActive }) {
            val rk = normalizeMerchant(r.title)
            if (rk.length < 3) continue
            val matches = byNormMerchant.entries
                .firstOrNull { (k, _) -> k == rk || k.contains(rk) || rk.contains(k) }
                ?.value
                ?.sortedBy { it.timestampMillis }
                .orEmpty()
            val latest = matches.lastOrNull() ?: continue
            val baseline = r.amountPaise
            if (baseline <= 0L || !samePrice(matches.dropLast(1), baseline)) continue
            val delta = latest.amountPaise - baseline
            val pct = ((delta * 100.0) / baseline).roundToInt()
            if (delta >= 10_00L && pct >= 3) {
                val alertKey = "rec_${r.id}_${latest.amountPaise}"
                if (alertKey !in dismissedAlertKeys) {
                    alerts += SubscriptionPriceAlert(
                        key = alertKey,
                        title = r.title,
                        previousAmountPaise = baseline,
                        latestAmountPaise = latest.amountPaise,
                        deltaPaise = delta,
                        percentChange = pct,
                        latestTimestampMillis = latest.timestampMillis
                    )
                }
            }
        }

        // Also flag price hikes in repeated auto-detected charges not yet added as RecurringPaymentEntity.
        val recurringKeys = existingRecurring.filter { !it.isDeleted }.map { normalizeMerchant(it.title) }.toSet()
        for ((norm, txs) in byNormMerchant) {
            if (txs.size < 3 || recurringKeys.any { it.contains(norm) || norm.contains(it) }) continue
            val sorted = txs.sortedBy { it.timestampMillis }
            val prev = sorted[sorted.size - 2]
            val latest = sorted.last()
            val gaps = sorted.zipWithNext { a, b -> ((b.timestampMillis - a.timestampMillis) / DAY_MS).toInt() }
            if (gaps.any { it !in 25..35 } && gaps.any { it !in 6..8 }) continue
            if (!samePrice(sorted.dropLast(1), prev.amountPaise)) continue
            val delta = latest.amountPaise - prev.amountPaise
            val pct = if (prev.amountPaise > 0L) ((delta * 100.0) / prev.amountPaise).roundToInt() else 0
            if (delta >= 10_00L && pct in 3..60) {
                val alertKey = "tx_${norm}_${latest.id}"
                if (alertKey !in dismissedAlertKeys) {
                    alerts += SubscriptionPriceAlert(
                        key = alertKey,
                        title = latest.merchant.trim(),
                        previousAmountPaise = prev.amountPaise,
                        latestAmountPaise = latest.amountPaise,
                        deltaPaise = delta,
                        percentChange = pct,
                        latestTimestampMillis = latest.timestampMillis
                    )
                }
            }
        }

        return alerts.sortedByDescending { it.latestTimestampMillis }
    }
}
