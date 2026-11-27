package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.AccountEntity
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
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
    val nextDueDateMillis: Long
)

data class MonthlyCashFlowSummary(
    val monthKey: String,
    val incomePaise: Long,
    val expensePaise: Long,
    val savingsPaise: Long,
    val savingsRatePercent: Int
)

object AccountingEngine {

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
     * Computes net confirmed budget spend for a month, subtracting confirmed refunds
     * (matching categoryId for category budgets via linked original transaction, or all refunds for overall budgets).
     */
    fun computeMonthlyBudgetSpentPaise(
        budget: BudgetEntity,
        monthTransactions: List<TransactionEntity>,
        txById: Map<String, TransactionEntity>
    ): Long {
        var gross = 0L
        var refunds = 0L
        for (tx in monthTransactions) {
            if (tx.isDeleted || tx.status != TransactionStatus.CONFIRMED.name) continue
            when (tx.type) {
                TransactionType.EXPENSE.name -> {
                    if (budget.categoryId == null || tx.categoryId == budget.categoryId) {
                        gross += tx.amountPaise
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
            if (cycleBoundary != null && tx.timestampMillis <= cycleBoundary) continue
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
        val totalOutstanding = max(
            0L,
            statementRemaining + unbilled + card.manualOutstandingAdjustmentPaise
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
            nextDueDateMillis = DateUtils.nextOccurrenceForDayOfMonth(card.dueDayOfMonth, nowMillis)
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
