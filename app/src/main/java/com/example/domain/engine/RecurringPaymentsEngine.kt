package com.example.domain.engine

import com.example.data.local.entity.RecurrenceFrequency
import com.example.data.local.entity.RecurringPaymentEntity
import java.util.Calendar

/**
 * Pure-domain Recurring Payments Scheduler.
 * Handles month-end clamping (Jan 31 -> Feb 28/29), leap years, and idempotency keys so
 * scheduled executions never create duplicate ledger transactions.
 */
object RecurringPaymentsEngine {

    /** Deterministic idempotency key binding a schedule execution to a specific due date. */
    fun executionKey(scheduleId: String, dueDateMillis: Long): String {
        val dayKey = Calendar.getInstance().apply { timeInMillis = dueDateMillis }.let {
            "%04d-%02d-%02d".format(
                it.get(Calendar.YEAR),
                it.get(Calendar.MONTH) + 1,
                it.get(Calendar.DAY_OF_MONTH)
            )
        }
        return "bill:$scheduleId@$dayKey"
    }

    /** Advances [currentMillis] by one cycle, clamping day-of-month to handle month-ends & leap years. */
    fun advanceDueDate(
        currentMillis: Long,
        frequency: RecurrenceFrequency,
        anchorDayOfMonth: Int? = null
    ): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        val targetDay = anchorDayOfMonth ?: cal.get(Calendar.DAY_OF_MONTH)
        when (frequency) {
            RecurrenceFrequency.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
            RecurrenceFrequency.MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 1)
                cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            RecurrenceFrequency.QUARTERLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 3)
                cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            RecurrenceFrequency.YEARLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.YEAR, 1)
                cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
        }
        return cal.timeInMillis
    }

    /** Convenience overload using the schedule's stored frequency string. */
    fun nextDueDate(payment: RecurringPaymentEntity, anchorDayOfMonth: Int? = null): Long {
        val freq = runCatching { RecurrenceFrequency.valueOf(payment.frequency) }
            .getOrDefault(RecurrenceFrequency.MONTHLY)
        return advanceDueDate(payment.nextDueDateMillis, freq, anchorDayOfMonth)
    }

    /** Returns upcoming dates for [count] cycles starting from [payment.nextDueDateMillis]. */
    fun previewSchedule(payment: RecurringPaymentEntity, count: Int = 6): List<Long> {
        if (!payment.isActive || payment.isDeleted || count <= 0) return emptyList()
        val freq = runCatching { RecurrenceFrequency.valueOf(payment.frequency) }
            .getOrDefault(RecurrenceFrequency.MONTHLY)
        val anchorDay = Calendar.getInstance().apply { timeInMillis = payment.nextDueDateMillis }.get(Calendar.DAY_OF_MONTH)
        val out = mutableListOf<Long>()
        var cursor = payment.nextDueDateMillis
        repeat(count) {
            out += cursor
            cursor = advanceDueDate(cursor, freq, anchorDay)
        }
        return out
    }
}
