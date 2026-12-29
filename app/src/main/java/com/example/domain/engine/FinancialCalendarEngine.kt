package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.BudgetEntity
import com.example.data.local.entity.LoanEntity
import com.example.data.local.entity.PersonDebtEntity
import com.example.data.local.entity.RecurringPaymentEntity
import com.example.data.local.entity.SavingsGoalEntity
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.isSettled
import com.example.data.local.entity.remainingPaise
import java.util.Calendar
import java.util.TimeZone

enum class CalendarEventKind(val label: String) {
    EMI("Loan EMI"),
    CREDIT_CARD_DUE("Card due"),
    RECURRING_EXPENSE("Recurring bill"),
    RECURRING_INCOME("Recurring income"),
    GOAL_DEADLINE("Goal milestone"),
    BUDGET_BOUNDARY("Budget period"),
    IOU_DUE("IOU due")
}

data class FinancialCalendarEvent(
    val dedupeKey: String,
    val kind: CalendarEventKind,
    val sourceId: String,
    val title: String,
    val amountPaise: Long?,
    val dueMillis: Long,
    val isOverdue: Boolean,
    val isEstimated: Boolean = false
)

/**
 * Unified, deduplicated Financial Calendar aggregator.
 * Never mutates balances or creates duplicate events when a loan, card, or recurring item already supplies one.
 */
object FinancialCalendarEngine {

    fun buildEvents(
        loans: List<LoanEntity> = emptyList(),
        cards: List<CreditCardSummary> = emptyList(),
        recurring: List<RecurringPaymentEntity> = emptyList(),
        goals: List<SavingsGoalEntity> = emptyList(),
        budgets: List<BudgetEntity> = emptyList(),
        personDebts: List<PersonDebtEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<FinancialCalendarEvent> {
        val seenKeys = mutableSetOf<String>()
        val events = mutableListOf<FinancialCalendarEvent>()

        fun dayKey(millis: Long): String {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
            return "%04d-%02d-%02d".format(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun addUnique(event: FinancialCalendarEvent) {
            if (seenKeys.add(event.dedupeKey)) events += event
        }

        // Loan EMIs (skip closed/foreclosed & card EMIs billed inside card statements)
        for (loan in loans.filter {
            !it.isDeleted && it.loanType != com.example.data.local.entity.LoanType.CREDIT_CARD_EMI.name
        }) {
            val status = LoanEngine.resolveStatus(loan, nowMillis)
            if (status == LoanStatus.CLOSED || status == LoanStatus.FORECLOSED) continue
            val nextInst = loan.nextUnmatchedInstallment ?: continue
            val due = loan.installmentDate(nextInst)
            addUnique(
                FinancialCalendarEvent(
                    dedupeKey = "EMI:${loan.id}:${dayKey(due)}",
                    kind = CalendarEventKind.EMI,
                    sourceId = loan.id,
                    title = "${loan.name} EMI #$nextInst",
                    amountPaise = loan.emiAmountPaise,
                    dueMillis = due,
                    isOverdue = due < nowMillis
                )
            )
        }

        // Credit card due dates
        for (cardSum in cards.filter { !it.card.isDeleted && !it.card.isArchived }) {
            val amount = if (cardSum.statementDuePaise > 0L) cardSum.statementDuePaise else cardSum.unbilledPaise
            if (amount <= 0L) continue
            val due = cardSum.nextDueDateMillis
            addUnique(
                FinancialCalendarEvent(
                    dedupeKey = "CARD:${cardSum.card.id}:${dayKey(due)}",
                    kind = CalendarEventKind.CREDIT_CARD_DUE,
                    sourceId = cardSum.card.id,
                    title = "${cardSum.card.bankName} ••${cardSum.card.lastFourDigits} due",
                    amountPaise = amount,
                    dueMillis = due,
                    isOverdue = due < nowMillis,
                    isEstimated = cardSum.statementDuePaise <= 0L
                )
            )
        }

        // Active recurring expenses & income
        for (rec in recurring.filter { !it.isDeleted && it.isActive }) {
            val kind = if (rec.type == TransactionType.INCOME.name) {
                CalendarEventKind.RECURRING_INCOME
            } else CalendarEventKind.RECURRING_EXPENSE
            addUnique(
                FinancialCalendarEvent(
                    dedupeKey = "REC:${rec.id}:${dayKey(rec.nextDueDateMillis)}",
                    kind = kind,
                    sourceId = rec.id,
                    title = rec.title,
                    amountPaise = rec.amountPaise,
                    dueMillis = rec.nextDueDateMillis,
                    isOverdue = rec.nextDueDateMillis < nowMillis && kind == CalendarEventKind.RECURRING_EXPENSE
                )
            )
        }

        // Savings goal deadlines
        for (goal in goals.filter { !it.isDeleted && !it.isCompleted }) {
            addUnique(
                FinancialCalendarEvent(
                    dedupeKey = "GOAL:${goal.id}:${dayKey(goal.deadlineMillis)}",
                    kind = CalendarEventKind.GOAL_DEADLINE,
                    sourceId = goal.id,
                    title = "${goal.name} target",
                    amountPaise = (goal.targetAmountPaise - goal.savedAmountPaise).coerceAtLeast(0L),
                    dueMillis = goal.deadlineMillis,
                    isOverdue = goal.deadlineMillis < nowMillis
                )
            )
        }

        // Budget period end boundaries
        for (budget in budgets.filter { !it.isDeleted }) {
            val (_, end) = DateUtils.monthBounds(budget.monthKey)
            addUnique(
                FinancialCalendarEvent(
                    dedupeKey = "BUDGET:${budget.id}:${dayKey(end)}",
                    kind = CalendarEventKind.BUDGET_BOUNDARY,
                    sourceId = budget.id,
                    title = "${budget.name} ends",
                    amountPaise = budget.limitPaise + budget.rolloverCarriedPaise,
                    dueMillis = end,
                    isOverdue = false
                )
            )
        }

        // Unsettled IOUs with due dates
        for (debt in personDebts.filter { !it.isDeleted && !it.isSettled && it.dueMillis != null }) {
            val due = debt.dueMillis!!
            addUnique(
                FinancialCalendarEvent(
                    dedupeKey = "IOU:${debt.id}:${dayKey(due)}",
                    kind = CalendarEventKind.IOU_DUE,
                    sourceId = debt.id,
                    title = "${debt.personName} (${debt.direction.lowercase()})",
                    amountPaise = debt.remainingPaise,
                    dueMillis = due,
                    isOverdue = due < nowMillis
                )
            )
        }

        return events.sortedBy { it.dueMillis }
    }

    fun filterForMonth(
        events: List<FinancialCalendarEvent>,
        monthKey: String,
        kinds: Set<CalendarEventKind>? = null
    ): List<FinancialCalendarEvent> {
        val (start, end) = DateUtils.monthBounds(monthKey)
        return events.filter { it.dueMillis in start..end && (kinds == null || it.kind in kinds) }
    }
}
