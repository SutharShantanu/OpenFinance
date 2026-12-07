package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.TransactionType
import java.util.Calendar

enum class BillKind(val label: String) { CARD("Card bill"), EMI("EMI"), BILL("Bill") }

data class BillItem(
    val key: String,
    val title: String,
    val kind: BillKind,
    val amountPaise: Long,
    val dueMillis: Long,
    /** True when the amount is a projection (next card bill from current unbilled spends). */
    val estimated: Boolean = false,
    val recurring: RecurringPaymentEntity? = null,
    val loan: LoanEntity? = null,
    val card: CreditCardSummary? = null
)

data class BillMonths(val thisMonth: List<BillItem>, val nextMonth: List<BillItem>) {
    val thisMonthTotalPaise get() = thisMonth.sumOf { it.amountPaise }
    val nextMonthTotalPaise get() = nextMonth.sumOf { it.amountPaise }
}

/** Splits every bill (recurring, card, EMI) into this calendar month and next. */
object BillPlanner {

    fun group(
        recurring: List<RecurringPaymentEntity>,
        cards: List<CreditCardSummary>,
        loans: List<LoanEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): BillMonths {
        val items = mutableListOf<BillItem>()

        for (r in recurring.filter { it.isActive && !it.isDeleted && it.type == TransactionType.EXPENSE.name }) {
            val freq = runCatching { RecurrenceFrequency.valueOf(r.frequency) }.getOrDefault(RecurrenceFrequency.MONTHLY)
            val kind = if (Regex("""(?i)\bemi\b""").containsMatchIn(r.title)) BillKind.EMI else BillKind.BILL
            items += BillItem("r-${r.id}", r.title, kind, r.amountPaise, r.nextDueDateMillis, recurring = r)
            when (freq) {
                RecurrenceFrequency.MONTHLY ->
                    items += BillItem("r-${r.id}-n", r.title, kind, r.amountPaise, addMonths(r.nextDueDateMillis, 1), recurring = r)
                RecurrenceFrequency.WEEKLY -> for (w in 1..8) {
                    items += BillItem("r-${r.id}-w$w", r.title, kind, r.amountPaise, r.nextDueDateMillis + w * 7 * DAY, recurring = r)
                }
                else -> Unit
            }
        }

        val activeCardEmis = loans.filter {
            !it.isDeleted && it.paidInstallments < it.tenureMonths &&
                it.loanType == com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name
        }
        for (cs in cards.filter { !it.card.isDeleted }) {
            val name = "${cs.card.bankName} ••${cs.card.lastFourDigits}".trim()
            if (cs.statementDuePaise > 0) {
                items += BillItem("c-${cs.card.id}", name, BillKind.CARD, cs.statementDuePaise, cs.nextDueDateMillis, card = cs)
            }
            val emiEstimate = activeCardEmis
                .filter { it.lender.endsWith("••${cs.card.lastFourDigits}") }
                .sumOf { it.emiAmountPaise }
            val nextBillEstimate = cs.unbilledPaise + emiEstimate
            // Next cycle's statement isn't generated yet: spends since the statement + card EMIs are the estimate.
            if (nextBillEstimate > 0) {
                items += BillItem("c-${cs.card.id}-n", name, BillKind.CARD, nextBillEstimate, addMonths(cs.nextDueDateMillis, 1), estimated = true, card = cs)
            }
        }

        // Card EMIs are billed inside the card statement above, so they aren't separate bills.
        for (l in loans.filter {
            !it.isDeleted && it.paidInstallments < it.tenureMonths && it.loanType != com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name
        }) {
            val title = if (l.name.contains("EMI", true)) l.name else "${l.name} EMI"
            val dues = if (l.installmentPayments != null) {
                l.upcomingInstallments(nowMillis).take(2).map(l::installmentDate).toList()
            } else {
                val first = DateUtils.nextOccurrenceForDayOfMonth(l.paymentDayOfMonth, nowMillis)
                listOf(first, addMonths(first, 1)).take((l.tenureMonths - l.paidInstallments).coerceAtMost(2))
            }
            dues.forEachIndexed { i, due ->
                val key = if (i == 0) "l-${l.id}" else "l-${l.id}-n"
                items += BillItem(key, title, BillKind.EMI, l.emiAmountPaise, due, loan = l)
            }
        }

        val thisKey = monthIndex(nowMillis)
        // Overdue items (due before now, still listed) stay under this month so they aren't missed.
        val grouped = items.groupBy { if (it.dueMillis < nowMillis) thisKey else monthIndex(it.dueMillis) }
        return BillMonths(
            thisMonth = grouped[thisKey].orEmpty().sortedBy { it.dueMillis },
            nextMonth = grouped[thisKey + 1].orEmpty().sortedBy { it.dueMillis }
        )
    }

    private const val DAY = 86_400_000L

    private fun monthIndex(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.let { it.get(Calendar.YEAR) * 12 + it.get(Calendar.MONTH) }

    private fun addMonths(millis: Long, n: Int): Long =
        Calendar.getInstance().apply { timeInMillis = millis; add(Calendar.MONTH, n) }.timeInMillis
}
