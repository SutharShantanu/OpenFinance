package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionStatus
import com.example.data.local.entity.TransactionType
import java.util.Calendar
import kotlin.math.abs

internal const val DAY_MILLIS = 86_400_000L

fun TransactionEntity.isConfirmedDebit(): Boolean =
    !isDeleted && status == TransactionStatus.CONFIRMED.name && amountPaise > 0 &&
        creditCardId == null && destinationAccountId == null && !isCreditCardBillPayment &&
        (type == TransactionType.EXPENSE.name || type == TransactionType.TRANSFER.name)

fun TransactionEntity.canLinkPayment(): Boolean = paymentTarget.isNullOrEmpty() && isConfirmedDebit()

fun LoanEntity.installmentDate(number: Int): Long = Calendar.getInstance().apply {
    timeInMillis = DateUtils.addMonths(startDateMillis, number - 1)
    set(Calendar.DAY_OF_MONTH, paymentDayOfMonth.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Only assign a period automatically when the debit is close to a single scheduled date. */
fun LoanEntity.installmentNear(timestamp: Long): Int? {
    fun monthIndex(millis: Long): Int = Calendar.getInstance().run {
        timeInMillis = millis
        get(Calendar.YEAR) * 12 + get(Calendar.MONTH)
    }
    val month = monthIndex(timestamp) - monthIndex(startDateMillis) + 1
    return (month - 1..month + 1).singleOrNull {
        it in 1..tenureMonths && abs(installmentDate(it) - timestamp) <= 12 * DAY_MILLIS
    }
}

fun LoanEntity.withPayments(rows: List<TransactionEntity>): LoanEntity {
    // Card statement plans and sample loans have their own installment records.
    if (id.startsWith("ccemi-") || id.startsWith("demo_loan_") || isDemoData) return this
    val payments = mutableMapOf<Int, TransactionEntity>()
    // Explicit links win over inferred dates. A duplicate receipt cannot fill a different period.
    for (tx in rows.sortedWith(compareBy<TransactionEntity> { it.paymentInstallment == null }
        .thenBy { it.timestampMillis }.thenBy { it.id })) {
        if (tx.paymentTarget != "loan:$id") continue
        val manuallyLinked = tx.paymentInstallment != null && !tx.isDeleted && tx.amountPaise > 0
        if (!manuallyLinked && !tx.isConfirmedDebit()) continue
        val number = tx.paymentInstallment ?: installmentNear(tx.timestampMillis) ?: continue
        if (number in 1..tenureMonths && number !in payments) payments[number] = tx
    }
    // Stored count is the user's starting point ("N EMIs were already paid when I added this loan");
    // linked debits extend it. A debit can therefore never reduce the user's stated progress.
    val paidThrough = maxOf(paidInstallments.coerceIn(0, tenureMonths), payments.keys.maxOrNull() ?: 0)
    return copy(paidInstallments = paidThrough, installmentPayments = payments)
}

/** Require a lender receipt, one matching loan and one bank debit. Amount alone is insufficient. */
internal object EmiReceiptMatcher {
    private val generic = setOf("bank", "cash", "loan", "loans", "finance", "financial", "credit", "payment", "limited")
    private val words = Regex("[a-z0-9]+")
    private fun names(text: String) = words.findAll(text.lowercase()).map { it.value }
        .filter { it.length >= 3 && it !in generic }.toSet()

    fun samePayee(receipt: SmsEmi, merchant: String): Boolean =
        names(receipt.lender).intersect(names(merchant)).isNotEmpty()

    fun nearReceipt(receipt: SmsEmi, debitMillis: Long): Boolean =
        receipt.lastSeenMillis - debitMillis in 0..7 * DAY_MILLIS

    fun matchingLoan(receipt: SmsEmi, loans: List<LoanEntity>, debit: TransactionEntity): LoanEntity? =
        loans.singleOrNull { loan ->
            loan.installmentPayments != null && loan.emiAmountPaise == receipt.emiPaise &&
                samePayee(receipt, "${loan.name} ${loan.lender}") &&
                (loan.linkedAccountId == null || loan.linkedAccountId == debit.accountId) &&
                loan.installmentNear(debit.timestampMillis) != null
        }
}

fun LoanEntity.upcomingInstallments(now: Long): Sequence<Int> {
    val today = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return (1..tenureMonths).asSequence().filter { !isInstallmentPaid(it) && installmentDate(it) >= today }
}
