package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType

/** One expense, or the part of it that belongs to one category. */
data class SpendingEntry(val tx: TransactionEntity, val paise: Long, val recurring: Boolean)

data class PayeeSpending(val payee: String, val paise: Long, val count: Int, val recurring: Boolean) {
    val averagePaise: Long get() = paise / count
}

/** What a month's spending consists of. The entries are the ones [AccountingEngine.computeMonthlyCashFlow] counts, so totals agree. */
object SpendingEngine {

    fun entries(monthKey: String, transactions: List<TransactionEntity>): List<SpendingEntry> {
        val live = transactions.filter { it.countsAsSpending() }
        val (start, end) = DateUtils.monthBounds(monthKey)
        val (from) = DateUtils.monthBounds(DateUtils.shiftMonthKey(monthKey, -3))
        // Paid in at least two of the three months before, for about the same amount.
        val before = live.filter { it.timestampMillis in from until start && it.merchant.isNotBlank() }.groupBy { it.merchant.trim().lowercase() }
        return live.filter { it.timestampMillis in start..end }.sortedByDescending { it.amountPaise }.map { tx ->
            val linked = tx.paymentTarget.orEmpty().let { it.startsWith("bill:") || it.startsWith("loan:") }
            val same = before[tx.merchant.trim().lowercase()].orEmpty().filter { kotlin.math.abs(it.amountPaise - tx.amountPaise) * 10 <= tx.amountPaise }
            SpendingEntry(tx, tx.amountPaise, linked || same.map { DateUtils.monthKeyFromMillis(it.timestampMillis) }.distinct().size >= 2)
        }
    }

    /** Entries of one category, with split purchases counted by their part. */
    fun inCategory(entries: List<SpendingEntry>, categoryId: String?, splits: List<TransactionSplitEntity>): List<SpendingEntry> {
        val byTx = splits.filter { !it.isDeleted }.groupBy { it.transactionId }
        return entries.mapNotNull { e ->
            AccountingEngine.expenseAllocations(e.tx, byTx).filter { it.first == categoryId }.sumOf { it.second }.takeIf { it > 0 }?.let { e.copy(paise = it) }
        }.sortedByDescending { it.paise }
    }

    fun byPayee(entries: List<SpendingEntry>): List<PayeeSpending> = entries.groupBy { it.tx.merchant.trim().ifBlank { "No payee" } }
        .map { (payee, list) -> PayeeSpending(payee, list.sumOf { it.paise }, list.size, list.all { it.recurring }) }.sortedByDescending { it.paise }

    /** Sums of days 1–7, 8–14 and so on; the last week is whatever the month has left. */
    fun weekly(daily: List<Pair<Int, Long>>): List<Long> = daily.groupBy { (it.first - 1) / 7 }.toSortedMap().values.map { w -> w.sumOf { it.second } }

    private fun TransactionEntity.countsAsSpending() = !isDeleted && status == TransactionStatus.CONFIRMED.name && type == TransactionType.EXPENSE.name && categoryId !in AccountingEngine.TRANSFER_ONLY_CATEGORIES
}
