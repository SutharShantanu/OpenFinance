package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.remainingPaise
import com.example.data.local.entity.DebtDirection
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionSplitEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import kotlin.math.max

data class AccountBalanceSummary(
    val account: AccountEntity,
    val balancePaise: Long
)

data class CreditCardSummary(
    val card: CreditCardEntity,
    val unbilledPaise: Long,
    val currentOutstandingPaise: Long,
    val utilizationPercent: Int,
    val nextDueDateMillis: Long,
    val statementDuePaise: Long = currentOutstandingPaise
) {
    /** The last bill is settled and a month has passed since it, so a new one is out that the app hasn't received. */
    fun awaitingBill(nowMillis: Long = System.currentTimeMillis()): Boolean =
        statementDuePaise <= 0L && currentOutstandingPaise > 0L &&
            card.lastStatementMillis?.let { DateUtils.addMonths(it, 1) <= nowMillis } == true
}

/** Latest INR balances read from Splitup, kept so totals work offline. [updatedMillis] 0 = never read. */
data class SplitupTotals(val owedPaise: Long = 0L, val owePaise: Long = 0L, val updatedMillis: Long = 0L)

data class DebtPosition(
    val cashPaise: Long,
    val lentPaise: Long,
    val cardDebtPaise: Long,
    val loansLeftPaise: Long,
    val borrowedPaise: Long
) {
    val savingsPaise get() = cashPaise + lentPaise
    val debtPaise get() = cardDebtPaise + loansLeftPaise + borrowedPaise
    val netPaise get() = savingsPaise - debtPaise
    /** Share of debt your savings could pay off today (100 = fully covered). */
    val coveragePercent get() = if (debtPaise <= 0L) 100 else ((savingsPaise * 100) / debtPaise).toInt()
}

data class MonthlyCashFlowSummary(
    val monthKey: String,
    val incomePaise: Long,
    val expensePaise: Long,
    val savingsPaise: Long,
    val savingsRatePercent: Int
)

object AccountingEngine {
    /** Money lent, borrowed, settled or moved to PF: neither income nor spending. */
    val TRANSFER_ONLY_CATEGORIES = setOf("cat_lent", "cat_borrowed", "cat_settlement", "cat_pf")


    /**
     * Resolves the effective category of a REFUND transaction by inheriting the original
     * linked expense's categoryId when available, falling back to the refund's categoryId.
     */
    fun effectiveRefundCategoryId(
        refundTx: TransactionEntity,
        txById: Map<String, TransactionEntity>
    ): String? {
        val linked = refundTx.linkedTransactionId?.let { txById[it] }
        return linked?.categoryId ?: refundTx.categoryId
    }

    /**
     * Resolves `(categoryId, amountPaise)` allocations for an expense transaction, honoring any active
     * split lines while preserving unallocated remainder on `tx.categoryId` if splits sum to less.
     */
    fun expenseAllocations(
        tx: TransactionEntity,
        splitsByTxId: Map<String, List<TransactionSplitEntity>>
    ): List<Pair<String?, Long>> {
        val txSplits = splitsByTxId[tx.id].orEmpty().filter { !it.isDeleted && it.amountPaise > 0L }
        if (txSplits.isEmpty()) return listOf(tx.categoryId to tx.amountPaise)
        val allocated = mutableListOf<Pair<String?, Long>>()
        var remaining = tx.amountPaise
        for (split in txSplits) {
            val take = minOf(split.amountPaise, remaining)
            if (take > 0L) {
                allocated += split.categoryId to take
                remaining -= take
            }
            if (remaining <= 0L) break
        }
        if (remaining > 0L) {
            allocated += tx.categoryId to remaining
        }
        return allocated
    }

    /**
     * Computes net confirmed budget spend for a month, subtracting confirmed refunds
     * (matching categoryId for category budgets via linked original transaction, or all refunds for overall budgets)
     * and honoring category split lines when provided.
     */
    fun computeMonthlyBudgetSpentPaise(
        budget: BudgetEntity,
        monthTransactions: List<TransactionEntity>,
        txById: Map<String, TransactionEntity>,
        splits: List<TransactionSplitEntity> = emptyList()
    ): Long {
        val splitsByTxId = if (splits.isEmpty()) emptyMap() else splits.filter { !it.isDeleted }.groupBy { it.transactionId }
        var gross = 0L
        var refunds = 0L
        for (tx in monthTransactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            when (tx.type) {
                TransactionType.EXPENSE.name -> {
                    for ((catId, amt) in expenseAllocations(tx, splitsByTxId)) {
                        if (budget.categoryId == null || catId == budget.categoryId) {
                            gross += amt
                        }
                    }
                }
                TransactionType.REFUND.name -> {
                    val effectiveCat = effectiveRefundCategoryId(tx, txById)
                    if (budget.categoryId == null || effectiveCat == budget.categoryId) {
                        refunds += tx.amountPaise
                    }
                }
            }
        }
        return max(0L, gross - refunds)
    }

    /**
     * Computes an account's exact balance in minor units (paise):
     * openingBalance + inflows - outflows + reconciliationOffset.
     * Credit card purchases do NOT deduct from bank accounts directly until a bill payment transfer is recorded.
     */
    fun computeAccountBalancePaise(
        account: AccountEntity,
        transactions: List<TransactionEntity>
    ): Long {
        var delta = 0L
        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: continue

            when (type) {
                TransactionType.INCOME, TransactionType.REFUND -> {
                    if (tx.accountId == account.id && tx.creditCardId == null) {
                        delta += tx.amountPaise
                    }
                }
                TransactionType.EXPENSE -> {
                    if (tx.accountId == account.id && tx.creditCardId == null) {
                        delta -= tx.amountPaise
                    }
                }
                TransactionType.TRANSFER -> {
                    if (tx.accountId == account.id) delta -= tx.amountPaise
                    if (tx.destinationAccountId == account.id) delta += tx.amountPaise
                }
                TransactionType.ADJUSTMENT -> {
                    if (tx.accountId == account.id) delta += tx.amountPaise
                }
                TransactionType.REVERSAL -> {
                    // Reversed transactions do not contribute to balance
                }
            }
        }
        return account.openingBalancePaise + delta + account.reconciliationOffsetPaise
    }

    fun computeCreditCardSummary(
        card: CreditCardEntity,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): CreditCardSummary {
        var unbilled = 0L
        var paymentsAfterStatement = 0L
        val cycleBoundary = card.lastStatementMillis
        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.creditCardId != card.id) continue
            val isExplicitLinkedBillPayment = tx.type == TransactionType.TRANSFER.name &&
                tx.isCreditCardBillPayment && tx.paymentTarget == "card:${card.id}"
            if (cycleBoundary != null && tx.timestampMillis <= cycleBoundary && !isExplicitLinkedBillPayment) continue
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: continue
            when (type) {
                TransactionType.EXPENSE -> unbilled += tx.amountPaise
                TransactionType.REFUND -> unbilled = max(0L, unbilled - tx.amountPaise)
                TransactionType.TRANSFER -> {
                    if (tx.isCreditCardBillPayment) {
                        paymentsAfterStatement += tx.amountPaise
                    }
                }
                else -> {}
            }
        }
        val statementRemaining = max(0L, card.statementBalancePaise - paymentsAfterStatement)
        val overpayment = max(0L, paymentsAfterStatement - card.statementBalancePaise)
        val totalOutstanding = max(
            0L,
            statementRemaining + max(0L, unbilled - overpayment) + card.manualOutstandingAdjustmentPaise
        )
        val utilization = if (card.creditLimitPaise > 0L) {
            ((totalOutstanding * 100L) / card.creditLimitPaise).toInt().coerceIn(0, 999)
        } else {
            0
        }
        return CreditCardSummary(
            card = card,
            unbilledPaise = unbilled,
            currentOutstandingPaise = totalOutstanding,
            utilizationPercent = utilization,
            nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(card.dueDayOfMonth, nowMillis),
            statementDuePaise = statementRemaining
        )
    }

    /**
     * Monthly income and expense per strict PRD accounting rules:
     * - Internal transfers and CC bill payments excluded from income/expense
     * - Credit card purchases count as expenses
     * - Refunds reduce expenses (if linked or general refund)
     * - Reversals and Pending transactions excluded from confirmed spending
     */
    fun computeMonthlyCashFlow(
        monthKey: String,
        transactions: List<TransactionEntity>
    ): MonthlyCashFlowSummary {
        val (start, end) = DateUtils.monthBounds(monthKey)
        var income = 0L
        var grossExpense = 0L
        var refunds = 0L

        for (tx in transactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            if (tx.timestampMillis !in start..end) continue
            if (tx.categoryId in TRANSFER_ONLY_CATEGORIES) continue
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: continue
            when (type) {
                TransactionType.INCOME -> income += tx.amountPaise
                TransactionType.EXPENSE -> grossExpense += tx.amountPaise
                TransactionType.REFUND -> refunds += tx.amountPaise
                TransactionType.TRANSFER, TransactionType.REVERSAL, TransactionType.ADJUSTMENT -> {}
            }
        }

        val netExpense = max(0L, grossExpense - refunds)
        val savings = income - netExpense
        val savingsRate = if (income > 0L) {
            ((savings * 100L) / income).toInt().coerceIn(-100, 100)
        } else {
            0
        }
        return MonthlyCashFlowSummary(
            monthKey = monthKey,
            incomePaise = income,
            expensePaise = netExpense,
            savingsPaise = savings,
            savingsRatePercent = savingsRate
        )
    }

    /**
     * Money lent out (still to come back) and money borrowed (still to repay), from the lending
     * categories: a debit in Money Lent is lent out, a credit in Money Lent or Settlement is it
     * coming back; a credit in Money Borrowed is borrowed, a debit in Money Borrowed or Settlement
     * repays it.
     * Splitup balances are added on top: the user confirmed Money Lent entries are separate from Splitup.
     * Repayments recorded on a person's IOU are left out: the IOU keeps its own remaining amount.
     * ponytail: Settlement credits reduce lent first; per-person matching needs a counterparty field.
     */
    fun lendingPositions(transactions: List<TransactionEntity>, splitup: SplitupTotals = SplitupTotals()): Pair<Long, Long> {
        val live = transactions.filter { !it.isDeleted && it.status != TransactionStatus.REVERSED.name && it.paymentTarget?.startsWith("iou:") != true }
        fun sum(cats: Set<String>, income: Boolean) = live.filter {
            it.categoryId in cats && (it.type == TransactionType.INCOME.name) == income
        }.sumOf { it.amountPaise }
        val lent = (sum(setOf("cat_lent"), income = false) - sum(setOf("cat_lent", "cat_settlement"), income = true)).coerceAtLeast(0L)
        val borrowed = (sum(setOf("cat_borrowed"), income = true) - sum(setOf("cat_borrowed", "cat_settlement"), income = false)).coerceAtLeast(0L)
        return (lent + splitup.owedPaise) to (borrowed + splitup.owePaise)
    }

    /** [lendingPositions] plus what is left on each person's IOU. An entry an IOU was made from counts once, in the IOU. */
    fun lendingPositions(transactions: List<TransactionEntity>, personDebts: List<PersonDebtEntity>, splitup: SplitupTotals): Pair<Long, Long> {
        val open = personDebts.filter { !it.isDeleted }
        val linked = open.mapNotNull { it.linkedTransactionId }.toSet()
        val (lent, borrowed) = lendingPositions(transactions.filter { it.id !in linked }, splitup)
        fun left(d: DebtDirection) = open.filter { it.direction == d.name }.sumOf { it.remainingPaise }
        return (lent + left(DebtDirection.LENT)) to (borrowed + left(DebtDirection.BORROWED))
    }

    /** What you have (bank + cash, plus money lent out) against what you owe (cards, loans, money borrowed). */
    fun debtPosition(
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>,
        splitup: SplitupTotals = SplitupTotals(),
        personDebts: List<PersonDebtEntity> = emptyList()
    ): DebtPosition {
        val cash = accounts.filter { !it.isDeleted && !it.isArchived }.sumOf { computeAccountBalancePaise(it, transactions) }.coerceAtLeast(0L)
        val card = cards.filter { !it.isDeleted }.sumOf { computeCreditCardSummary(it, transactions).currentOutstandingPaise }
        val loanLeft = loans.filter { !it.isDeleted && it.paidInstallments < it.tenureMonths }.sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }
        val (lent, borrowed) = lendingPositions(transactions, personDebts, splitup)
        return DebtPosition(cash, lent, card, loanLeft, borrowed)
    }

    fun computeNetWorthPaise(
        accounts: List<AccountEntity>,
        cards: List<CreditCardEntity>,
        loans: List<LoanEntity>,
        transactions: List<TransactionEntity>
    ): Long {
        val totalAssets = accounts
            .filter { !it.isDeleted && !it.isArchived }
            .sumOf { computeAccountBalancePaise(it, transactions) }

        val totalCardDebt = cards
            .filter { !it.isDeleted }
            .sumOf { computeCreditCardSummary(it, transactions).currentOutstandingPaise }

        val totalLoanDebt = loans
            .filter { !it.isDeleted }
            .sumOf { LoanEmiCalculator.effectiveOutstandingPaise(it) }

        return totalAssets - totalCardDebt - totalLoanDebt
    }
}
