package com.example.domain.engine

import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import kotlin.math.abs

/** [defaultCategoryId] must be one of the built-in categories; a test checks every kind. */
enum class IncomeSourceKind(val label: String, val defaultCategoryId: String) {
    SALARY("Salary", "cat_salary"),
    FREELANCE("Freelance", "cat_freelance"),
    BUSINESS("Business", "cat_freelance"),
    RENTAL("Rental", "cat_other_income"),
    INTEREST("Interest", "cat_interest"),
    DIVIDENDS("Dividends", "cat_interest"),
    BONUS("Bonus", "cat_freelance"),
    REIMBURSEMENT("Reimbursement", "cat_refund"),
    OTHER("Other Income", "cat_other_income")
}

enum class IncomeEntryStatus(val label: String) {
    EXPECTED("Expected"),
    PARTIAL("Partial"),
    RECEIVED("Received"),
    OVERDUE("Overdue"),
    CANCELLED("Cancelled")
}

data class IncomeEntryEvaluation(
    val id: String,
    val sourceId: String,
    val periodKey: String,
    val expectedAmountPaise: Long,
    val receivedAmountPaise: Long,
    val remainingPaise: Long,
    val effectiveStatus: IncomeEntryStatus,
    val isCountedInCashBalance: Boolean
)

data class IncomePeriodSummary(
    val totalExpectedPaise: Long,
    val totalReceivedPaise: Long,
    val totalPendingPaise: Long,
    val overdueCount: Int,
    val partialCount: Int,
    val receivedCount: Int
)

/**
 * Pure domain logic for unified income streams (expected vs received).
 * Financial invariant: EXPECTED / OVERDUE entries never affect account balances or actual income.
 */
object IncomeEngine {

    private const val DUPLICATE_WINDOW_MILLIS = 3L * 86_400_000L

    fun resolveStatus(
        storedStatus: String,
        expectedAmountPaise: Long,
        receivedAmountPaise: Long,
        expectedDateMillis: Long,
        nowMillis: Long
    ): IncomeEntryStatus {
        if (storedStatus == IncomeEntryStatus.CANCELLED.name) return IncomeEntryStatus.CANCELLED
        if (receivedAmountPaise >= expectedAmountPaise && expectedAmountPaise > 0L) {
            return IncomeEntryStatus.RECEIVED
        }
        if (receivedAmountPaise > 0L) {
            return IncomeEntryStatus.PARTIAL
        }
        return if (expectedDateMillis in 1 until nowMillis) {
            IncomeEntryStatus.OVERDUE
        } else {
            IncomeEntryStatus.EXPECTED
        }
    }

    fun evaluateEntry(
        id: String,
        sourceId: String,
        periodKey: String,
        storedStatus: String,
        expectedAmountPaise: Long,
        receivedAmountPaise: Long,
        expectedDateMillis: Long,
        nowMillis: Long
    ): IncomeEntryEvaluation {
        val status = resolveStatus(
            storedStatus = storedStatus,
            expectedAmountPaise = expectedAmountPaise,
            receivedAmountPaise = receivedAmountPaise,
            expectedDateMillis = expectedDateMillis,
            nowMillis = nowMillis
        )
        val remaining = (expectedAmountPaise - receivedAmountPaise).coerceAtLeast(0L)
        return IncomeEntryEvaluation(
            id = id,
            sourceId = sourceId,
            periodKey = periodKey,
            expectedAmountPaise = expectedAmountPaise,
            receivedAmountPaise = receivedAmountPaise,
            remainingPaise = remaining,
            effectiveStatus = status,
            isCountedInCashBalance = receivedAmountPaise > 0L
        )
    }

    fun summarize(evaluations: List<IncomeEntryEvaluation>): IncomePeriodSummary {
        val active = evaluations.filter { it.effectiveStatus != IncomeEntryStatus.CANCELLED }
        val expected = active.sumOf { it.expectedAmountPaise }
        val received = active.sumOf { it.receivedAmountPaise }
        val pending = active.sumOf { it.remainingPaise }
        return IncomePeriodSummary(
            totalExpectedPaise = expected,
            totalReceivedPaise = received,
            totalPendingPaise = pending,
            overdueCount = active.count { it.effectiveStatus == IncomeEntryStatus.OVERDUE },
            partialCount = active.count { it.effectiveStatus == IncomeEntryStatus.PARTIAL },
            receivedCount = active.count { it.effectiveStatus == IncomeEntryStatus.RECEIVED }
        )
    }

    fun validateSource(name: String, expectedAmountPaise: Long, expectedDay: Int): List<String> {
        val errors = mutableListOf<String>()
        if (name.isBlank()) errors += "Income source name is required."
        if (expectedAmountPaise < 0L) errors += "Expected amount cannot be negative."
        if (expectedDay !in 1..31) errors += "Expected day of month must be between 1 and 31."
        return errors
    }

    fun validateReceipt(amountPaise: Long): List<String> =
        if (amountPaise <= 0L) listOf("Received payment amount must be positive.") else emptyList()

    /**
     * Detects likely duplicate INCOME transactions imported from SMS/Gmail/manual entry
     * before creating a new transaction for a received income entry.
     */
    fun findPotentialDuplicateTransaction(
        existingTransactions: List<TransactionEntity>,
        amountPaise: Long,
        timestampMillis: Long,
        accountId: String?
    ): TransactionEntity? {
        return existingTransactions.firstOrNull { tx ->
            !tx.isDeleted &&
                tx.type == TransactionType.INCOME.name &&
                tx.amountPaise == amountPaise &&
                abs(tx.timestampMillis - timestampMillis) <= DUPLICATE_WINDOW_MILLIS &&
                (accountId.isNullOrBlank() || tx.accountId.isNullOrBlank() || tx.accountId == accountId)
        }
    }
}
