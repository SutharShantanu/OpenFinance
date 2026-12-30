package com.example.domain.engine

import com.example.core.util.DateUtils
import com.example.data.local.entity.SalaryRecordEntity
import java.util.Calendar
import kotlin.math.abs

/**
 * Which month a salary credit pays for. Each salary record says whether it is paid in the month worked or in the
 * following month, and applies from its own start month, so a new record leaves earlier months as they were.
 * Without a record the pay is taken to arrive around the 3rd of the following month.
 */
class PaySchedule(records: List<SalaryRecordEntity> = emptyList()) {

    private class Rule(val from: String, val payDay: Int, val sameMonth: Boolean)

    private val rules = records.filter { !it.isDeleted && !it.isArchived }.sortedByDescending { it.effectiveDateMillis }
        .map { Rule(DateUtils.monthKeyFromMillis(it.effectiveDateMillis), it.payDayOfMonth, it.paidInSameMonth) }

    /** The rule for a month worked. Months before the first record follow the usual default. */
    private fun ruleFor(month: String): Rule = rules.firstOrNull { it.from <= month } ?: DEFAULT

    private fun Rule.workedMonth(millis: Long): String {
        val month = DateUtils.monthKeyFromMillis(millis)
        // Pay due on the last days of a month can slip into the first days of the next.
        val slipped = sameMonth && payDay >= 28 && DateUtils.dayOfMonth(millis) <= WINDOW
        return if (sameMonth && !slipped) month else DateUtils.shiftMonthKey(month, -1)
    }

    /**
     * When the schedule changes, a month can hold credits for two months: the last pay of the old rule and the first
     * of the new one. The rule whose pay day is nearer decides.
     */
    private fun ruleOf(millis: Long): Rule {
        val fitting = (rules + DEFAULT).filter { ruleFor(it.workedMonth(millis)) === it }
        return fitting.minByOrNull { distance(millis, it) } ?: rules.firstOrNull() ?: DEFAULT
    }

    private fun distance(millis: Long, rule: Rule): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        if (rule.sameMonth && rule.payDay >= 28 && day <= WINDOW) return day
        return abs(day - rule.payDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
    }

    fun workedMonth(millis: Long): String = ruleOf(millis).workedMonth(millis)

    /** Within a few days of the pay day; other credits are treated as variable pay. */
    fun isPayDay(millis: Long): Boolean = distance(millis, ruleOf(millis)) <= WINDOW

    fun expectedPayDateMillis(workedMonth: String): Long? = ruleFor(workedMonth).let {
        SalaryReconciliationEngine.expectedPayDateMillis(workedMonth, it.payDay, it.sameMonth)
    }

    /** "around day 25 of the same month", for explanations. */
    fun describe(workedMonth: String): String = ruleFor(workedMonth).let { "around day ${it.payDay} of the ${if (it.sameMonth) "same" else "next"} month" }

    private companion object {
        const val WINDOW = 3
        val DEFAULT = Rule(from = "", payDay = 3, sameMonth = false)
    }
}
