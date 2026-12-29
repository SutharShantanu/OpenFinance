package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import kotlin.math.max

data class CreditCardStatement(
    val cardId: String,
    val cycleStartMillis: Long,
    val cycleEndMillis: Long,
    val dueDateMillis: Long,
    val openingBalancePaise: Long,
    val purchasesPaise: Long,
    val refundsPaise: Long,
    val feesAndInterestPaise: Long,
    val paymentsPaise: Long,
    val closingBalancePaise: Long,
    val minimumDuePaise: Long,
    val totalDuePaise: Long,
    val unbilledPaise: Long,
    val availableCreditPaise: Long,
    val isOverLimit: Boolean
)

/**
 * Pure-domain Credit Card Statement & Utilization Engine using exact integer paise / BigDecimal.
 * Card purchases count as expenses; bank-to-card repayments are TRANSFER entries and never double-count.
 */
object CreditCardEngine {

    private val feeCategoryIds = setOf("cat_fees", "cat_bank_fees", "cat_interest_paid")
    private val feeKeywords = Regex("""(?i)\b(annual fee|joining fee|late fee|finance charge|interest charge|gst on fee|overlimit fee|markup fee)\b""")

    /** Minimum due convention: 5% of positive closing balance, floored at ₹100 (10,000 paise), capped at closing balance. */
    fun computeMinimumDuePaise(closingBalancePaise: Long): Long {
        if (closingBalancePaise <= 0L) return 0L
        val fivePercent = BigDecimal(closingBalancePaise)
            .multiply(BigDecimal(5))
            .divide(BigDecimal(100), 0, RoundingMode.HALF_UP)
            .longValueExact()
        return minOf(closingBalancePaise, max(fivePercent, 10_000L))
    }

    /** Computes available credit from limit and total outstanding (never negative when floored for UI if desired). */
    fun computeAvailableCreditPaise(creditLimitPaise: Long, totalOutstandingPaise: Long): Long =
        creditLimitPaise - totalOutstandingPaise

    /** True when a transaction is a fee/interest charge rather than a regular purchase. */
    fun isFeeOrInterest(tx: TransactionEntity): Boolean =
        tx.type == TransactionType.EXPENSE.name && (
            tx.categoryId in feeCategoryIds || feeKeywords.containsMatchIn("${tx.merchant} ${tx.description} ${tx.notes}")
        )

    /**
     * Generates a single deterministic statement cycle covering `[cycleStartMillis, cycleEndMillis]`.
     * All confirmed non-deleted card transactions are classified cleanly without double-counting.
     */
    fun generateStatement(
        card: CreditCardEntity,
        transactions: List<TransactionEntity>,
        cycleStartMillis: Long,
        cycleEndMillis: Long,
        openingBalancePaise: Long = card.statementBalancePaise,
        nowMillis: Long = cycleEndMillis
    ): CreditCardStatement {
        require(cycleEndMillis >= cycleStartMillis) { "Statement end must be on or after start." }
        var purchases = 0L
        var refunds = 0L
        var feesAndInterest = 0L
        var payments = 0L
        var unbilled = 0L

        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.creditCardId != card.id) continue
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: continue

            when {
                tx.timestampMillis in cycleStartMillis..cycleEndMillis -> when (type) {
                    TransactionType.EXPENSE -> {
                        if (isFeeOrInterest(tx)) feesAndInterest += tx.amountPaise
                        else purchases += tx.amountPaise
                    }
                    TransactionType.REFUND -> refunds += tx.amountPaise
                    TransactionType.TRANSFER -> if (tx.isCreditCardBillPayment) payments += tx.amountPaise
                    TransactionType.ADJUSTMENT -> feesAndInterest += tx.amountPaise
                    else -> {}
                }
                tx.timestampMillis > cycleEndMillis && tx.timestampMillis <= nowMillis -> when (type) {
                    TransactionType.EXPENSE -> unbilled += tx.amountPaise
                    TransactionType.REFUND -> unbilled = max(0L, unbilled - tx.amountPaise)
                    TransactionType.TRANSFER -> if (tx.isCreditCardBillPayment) payments += tx.amountPaise
                    else -> {}
                }
            }
        }

        val closing = max(0L, openingBalancePaise + purchases + feesAndInterest - refunds - payments)
        val totalOutstanding = max(0L, closing + unbilled + card.manualOutstandingAdjustmentPaise)
        val available = computeAvailableCreditPaise(card.creditLimitPaise, totalOutstanding)
        val dueDate = DateUtils.nextOccurrenceForDayOfMonth(card.dueDayOfMonth, cycleEndMillis)

        return CreditCardStatement(
            cardId = card.id,
            cycleStartMillis = cycleStartMillis,
            cycleEndMillis = cycleEndMillis,
            dueDateMillis = dueDate,
            openingBalancePaise = openingBalancePaise,
            purchasesPaise = purchases,
            refundsPaise = refunds,
            feesAndInterestPaise = feesAndInterest,
            paymentsPaise = payments,
            closingBalancePaise = closing,
            minimumDuePaise = computeMinimumDuePaise(closing),
            totalDuePaise = closing,
            unbilledPaise = unbilled,
            availableCreditPaise = available,
            isOverLimit = totalOutstanding > card.creditLimitPaise && card.creditLimitPaise > 0L
        )
    }

    /** Generates the most recent [months] historical statements chronologically from oldest to newest. */
    fun generateHistoricalStatements(
        card: CreditCardEntity,
        transactions: List<TransactionEntity>,
        months: Int = 6,
        nowMillis: Long = System.currentTimeMillis()
    ): List<CreditCardStatement> {
        if (months <= 0) return emptyList()
        val endAnchor = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, card.billingDayOfMonth.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
            if (timeInMillis > nowMillis) add(Calendar.MONTH, -1)
        }.timeInMillis

        val result = mutableListOf<CreditCardStatement>()
        var opening = 0L
        for (i in months - 1 downTo 0) {
            val cycleEnd = DateUtils.addMonths(endAnchor, -i)
            val cycleStart = DateUtils.addMonths(cycleEnd, -1) + 1L
            val stmt = generateStatement(
                card = card,
                transactions = transactions,
                cycleStartMillis = cycleStart,
                cycleEndMillis = cycleEnd,
                openingBalancePaise = opening,
                nowMillis = cycleEnd
            )
            result += stmt
            opening = stmt.closingBalancePaise
        }
        return result
    }

    /** True when an identical confirmed repayment for [cardId] and [amountPaise] already exists within ±24h. */
    fun hasDuplicateRepayment(
        cardId: String,
        amountPaise: Long,
        timestampMillis: Long,
        existingTransactions: List<TransactionEntity>
    ): Boolean {
        val window = 24L * 60L * 60L * 1000L
        return existingTransactions.any { tx ->
            !tx.isDeleted &&
                tx.status == TransactionStatus.CONFIRMED.name &&
                tx.type == TransactionType.TRANSFER.name &&
                tx.isCreditCardBillPayment &&
                tx.creditCardId == cardId &&
                tx.amountPaise == amountPaise &&
                kotlin.math.abs(tx.timestampMillis - timestampMillis) <= window
        }
    }
}
