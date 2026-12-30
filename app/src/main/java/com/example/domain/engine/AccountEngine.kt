package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType

data class AccountLedgerEntry(
    val transaction: TransactionEntity,
    val signedDeltaPaise: Long,
    val runningBalancePaise: Long
)

data class AccountReconciliationResult(
    val accountId: String,
    val calculatedBalancePaise: Long,
    val reportedBalancePaise: Long,
    val discrepancyPaise: Long
) {
    val isReconciled: Boolean get() = discrepancyPaise == 0L
}

/**
 * Pure-domain Account Engine using exact integer paise math.
 * Balances are always derived from openingBalance + confirmed ledger deltas + reconciliationOffset.
 */
object AccountEngine {

    /**
     * Exact signed effect of a single transaction on [accountId].
     * Credit card purchases do not touch bank account balances directly.
     */
    fun signedEffectOnAccountPaise(accountId: String, tx: TransactionEntity): Long {
        if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) return 0L
        val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: return 0L
        return when (type) {
            TransactionType.INCOME, TransactionType.REFUND ->
                if (tx.accountId == accountId && tx.creditCardId == null) tx.amountPaise else 0L
            TransactionType.EXPENSE ->
                if (tx.accountId == accountId && tx.creditCardId == null) -tx.amountPaise else 0L
            TransactionType.TRANSFER -> {
                var effect = 0L
                if (tx.accountId == accountId) effect -= tx.amountPaise
                if (tx.destinationAccountId == accountId) effect += tx.amountPaise
                effect
            }
            TransactionType.ADJUSTMENT ->
                if (tx.accountId == accountId) tx.amountPaise else 0L
            TransactionType.REVERSAL -> 0L
        }
    }

    /** Historical balance of [account] including only confirmed transactions on or before [asOfMillis]. */
    fun balanceAsOfMillis(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        asOfMillis: Long
    ): Long {
        val delta = transactions
            .filter { it.timestampMillis <= asOfMillis }
            .sumOf { signedEffectOnAccountPaise(account.id, it) }
        return account.openingBalancePaise + delta + account.reconciliationOffsetPaise
    }

    /**
     * Builds the account transaction history with exact running balances ordered oldest -> newest
     * internally and returned newest-first by default for display.
     */
    fun accountLedgerWithRunningBalances(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        searchQuery: String = "",
        startMillis: Long? = null,
        endMillis: Long? = null,
        newestFirst: Boolean = true
    ): List<AccountLedgerEntry> {
        val relevant = transactions
            .filter { !it.isDeleted && (it.accountId == account.id || it.destinationAccountId == account.id) }
            .sortedWith(compareBy<TransactionEntity> { it.timestampMillis }.thenBy { it.createdAt }.thenBy { it.id })

        var running = account.openingBalancePaise + account.reconciliationOffsetPaise
        val entries = relevant.map { tx ->
            val delta = signedEffectOnAccountPaise(account.id, tx)
            running += delta
            AccountLedgerEntry(
                transaction = tx,
                signedDeltaPaise = delta,
                runningBalancePaise = running
            )
        }

        val query = searchQuery.trim()
        val filtered = entries.filter { entry ->
            val tx = entry.transaction
            val inStart = startMillis == null || tx.timestampMillis >= startMillis
            val inEnd = endMillis == null || tx.timestampMillis <= endMillis
            val matchesQuery = query.isEmpty() ||
                tx.merchant.contains(query, ignoreCase = true) ||
                tx.description.contains(query, ignoreCase = true) ||
                tx.notes.contains(query, ignoreCase = true)
            inStart && inEnd && matchesQuery
        }

        return if (newestFirst) filtered.asReversed() else filtered
    }

    /**
     * Balance at the end of each of the last [months] months, oldest first; the last one is today's balance.
     * Months before the account was first used are left out instead of repeating its opening balance.
     */
    fun monthlyClosingBalances(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        months: Int = 6
    ): List<Pair<String, Long>> {
        val own = transactions.filter { !it.isDeleted && (it.accountId == account.id || it.destinationAccountId == account.id) }
        val firstMonth = DateUtils.monthKeyFromMillis(minOf(own.minOfOrNull { it.timestampMillis } ?: nowMillis, account.createdAt))
        val current = DateUtils.currentMonthKey(nowMillis)
        return (months - 1 downTo 0).map { DateUtils.shiftMonthKey(current, -it) }
            .filter { it >= firstMonth || it == current }
            .map { key ->
                key to if (key == current) AccountingEngine.computeAccountBalancePaise(account, own)
                else balanceAsOfMillis(account, own, DateUtils.monthBounds(key).second)
            }
    }

    /**
     * Detects discrepancies between the calculated ledger balance and an external statement/reported balance.
     * Never silently overwrites transaction history.
     */
    fun reconcileStatementBalance(
        account: AccountEntity,
        transactions: List<TransactionEntity>,
        reportedBalancePaise: Long,
        asOfMillis: Long = System.currentTimeMillis()
    ): AccountReconciliationResult {
        val calculated = balanceAsOfMillis(account, transactions, asOfMillis)
        return AccountReconciliationResult(
            accountId = account.id,
            calculatedBalancePaise = calculated,
            reportedBalancePaise = reportedBalancePaise,
            discrepancyPaise = reportedBalancePaise - calculated
        )
    }
}
