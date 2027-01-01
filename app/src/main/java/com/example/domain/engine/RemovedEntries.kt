package com.example.domain.engine

import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.LoanType
import com.example.data.local.entity.PaymentMethod
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSource
import kotlin.math.abs

/** An entry or loan that the message or statement sync of version 1.0.52 and older may have deleted. */
data class RemovedEntry(
    val id: String, val title: String, val description: String, val amountPaise: Long, val atMillis: Long, val accountId: String?, val creditCardId: String?,
    val removedAtMillis: Long, val isLoan: Boolean, val hasReceipt: Boolean,
    /** The record itself shows that the sync deleted it. False means it looks the same as one the user deleted. */
    val certain: Boolean,
    /** Something in use now that may be the same payment or loan. */
    val twin: String?
)

/**
 * Finds what the two old sync faults may have deleted. Deleted rows are kept in the database, so they can come back.
 *
 * The sync wrote one and the same millisecond into every row it changed in a run. A deleted entry with the exact time of a
 * live entry that only the sync changes was deleted by that run. A card plan keeps the time of the run that made it, which
 * proves the same for a loan. Two deleted entries with one time prove nothing: deleting several at once does that too.
 */
object RemovedEntries {
    private const val DAY = 86_400_000L
    private val installment = Regex(""" EMI #\d+$""")

    /** [deletedByUser] are ids whose deletion the user's own action logged. [fixedAtMillis] is when this phone got the corrected sync; 0 when unknown. */
    fun find(transactions: List<TransactionEntity>, loans: List<LoanEntity>, deletedByUser: Set<String> = emptySet(), fixedAtMillis: Long = 0L): List<RemovedEntry> {
        fun candidate(id: String, deleted: Boolean, demo: Boolean, at: Long) = deleted && !demo && id !in deletedByUser && (fixedAtMillis == 0L || at < fixedAtMillis)
        val live = transactions.filter { !it.isDeleted }
        val scanned = live.filter { it.source == TransactionSource.SMS_INBOX.name }.map { it.updatedAt }.toSet()
        val entries = transactions.filter { t ->
            candidate(t.id, t.isDeleted, t.isDemoData, t.updatedAt) && t.source == TransactionSource.MANUAL.name &&
                (t.description == "Recurring payment" || t.paymentMethod == PaymentMethod.AUTO_DEBIT.name && installment.containsMatchIn(t.description))
        }.map { t ->
            val twin = live.filter { it.type == t.type && it.amountPaise == t.amountPaise && abs(it.timestampMillis - t.timestampMillis) <= 3 * DAY }.minByOrNull { abs(it.timestampMillis - t.timestampMillis) }
            RemovedEntry(
                t.id, t.merchant.ifBlank { t.description }, t.description, t.amountPaise, t.timestampMillis, t.accountId, t.creditCardId, t.updatedAt, isLoan = false,
                hasReceipt = !t.receiptUri.isNullOrBlank(), certain = t.updatedAt in scanned, twin = twin?.let { it.merchant.ifBlank { it.description } }
            )
        }
        val plans = loans.filter { it.id.startsWith("ccemi-") }
        val typed = loans.mapNotNull { l ->
            if (!candidate(l.id, l.isDeleted, l.isDemoData, l.updatedAt) || l.loanType != LoanType.CREDIT_CARD_EMI.name || l.id.startsWith("ccemi-") || l.id.startsWith("smsemi-")) return@mapNotNull null
            val same = plans.filter { abs(it.originalPrincipalPaise - l.originalPrincipalPaise) <= 10_000 }
            if (same.isEmpty()) return@mapNotNull null
            RemovedEntry(
                l.id, l.name, l.lender, l.originalPrincipalPaise, l.startDateMillis, l.linkedAccountId, null, l.updatedAt, isLoan = true, hasReceipt = false,
                // The message scan named its own loans like this. Such a copy was rightly replaced by the plan.
                certain = l.name != "${l.lender} EMI" && plans.any { it.createdAt == l.updatedAt || it.updatedAt == l.updatedAt },
                twin = same.firstOrNull { !it.isDeleted }?.name
            )
        }
        return (entries + typed).sortedWith(compareByDescending<RemovedEntry> { it.certain }.thenByDescending { it.atMillis })
    }
}
