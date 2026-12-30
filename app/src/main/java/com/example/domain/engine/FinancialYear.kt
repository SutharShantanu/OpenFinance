package com.example.domain.engine

import com.example.core.util.DateUtils

/**
 * Indian financial year: 1 April of [startYear] through 31 March of the next year.
 * Works on yyyy-MM month keys, which are taken in the phone's own time zone, so a payment at 00:10 on
 * 1 April belongs to the new year and one at 23:50 on 31 March to the old one.
 */
data class FinancialYear(val startYear: Int) : Comparable<FinancialYear> {
    val label: String get() = "FY $startYear–%02d".format((startYear + 1) % 100)

    /** April to March. */
    val monthKeys: List<String>
        get() = (4..12).map { "%04d-%02d".format(startYear, it) } + (1..3).map { "%04d-%02d".format(startYear + 1, it) }

    val previous: FinancialYear get() = FinancialYear(startYear - 1)

    operator fun contains(monthKey: String): Boolean = ofMonth(monthKey) == this

    override fun compareTo(other: FinancialYear): Int = startYear.compareTo(other.startYear)

    companion object {
        /** Null when [monthKey] is not a yyyy-MM month. */
        fun ofMonth(monthKey: String): FinancialYear? {
            if (!Regex("""\d{4}-(0[1-9]|1[0-2])""").matches(monthKey)) return null
            val year = monthKey.take(4).toInt()
            return FinancialYear(if (monthKey.takeLast(2).toInt() >= 4) year else year - 1)
        }

        fun ofMillis(millis: Long): FinancialYear = ofMonth(DateUtils.monthKeyFromMillis(millis))!!

        /** Years that have a record, newest first, always including the current one. */
        fun available(monthKeys: Collection<String>, nowMillis: Long = System.currentTimeMillis()): List<FinancialYear> =
            (monthKeys.mapNotNull(::ofMonth) + ofMillis(nowMillis)).distinct().sortedDescending()
    }
}
