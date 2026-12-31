package com.example.core.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {

    // Made per call: SimpleDateFormat isn't thread-safe and would keep the time zone the app started in.
    private val monthKeyFormat get() = SimpleDateFormat("yyyy-MM", Locale.US)
    private val monthLabelFormat get() = SimpleDateFormat("MMMM yyyy", Locale.US)
    private val shortMonthFormat get() = SimpleDateFormat("MMM yyyy", Locale.US)
    private val shortDateFormat get() = SimpleDateFormat("dd MMM yyyy", Locale.US)
    private val dayMonthFormat get() = SimpleDateFormat("dd MMM", Locale.US)
    private val dateTimeFormat get() = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
    private val timeOnlyFormat get() = SimpleDateFormat("hh:mm a", Locale.US)

    fun currentMonthKey(nowMillis: Long = System.currentTimeMillis()): String {
        return monthKeyFromMillis(nowMillis)
    }

    fun shiftMonthKey(monthKey: String, offsetMonths: Int): String {
        val cal = calendarFromMonthKey(monthKey)
        cal.add(Calendar.MONTH, offsetMonths)
        return monthKeyFormat.format(cal.time)
    }

    fun formatMonthLabel(monthKey: String): String {
        val cal = calendarFromMonthKey(monthKey)
        return monthLabelFormat.format(cal.time)
    }

    fun formatShortMonth(monthKey: String): String {
        val cal = calendarFromMonthKey(monthKey)
        return shortMonthFormat.format(cal.time)
    }

    fun monthBounds(monthKey: String): Pair<Long, Long> {
        val cal = calendarFromMonthKey(monthKey)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val end = cal.timeInMillis - 1L
        return start to end
    }

    fun daysInMonth(monthKey: String): Int {
        val cal = calendarFromMonthKey(monthKey)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstDayOfWeekOffset(monthKey: String): Int {
        val cal = calendarFromMonthKey(monthKey)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        // Sunday = 0 .. Saturday = 6
        return cal.get(Calendar.DAY_OF_WEEK) - 1
    }

    fun dayOfMonth(millis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.DAY_OF_MONTH)
    }

    fun monthKeyFromMillis(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return "%04d-%02d".format(Locale.US, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatShortDate(millis: Long): String = shortDateFormat.format(Date(millis))

    /** yyyy-MM-dd in the phone's time zone. */
    fun isoDay(millis: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    /** Local midnight of a yyyy-MM-dd day, or null when it isn't a real one. */
    fun isoDayToMillis(day: String): Long? = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(day)?.time
    }.getOrNull()?.takeIf { isoDay(it) == day }

    fun formatDayMonth(millis: Long): String = dayMonthFormat.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun formatFriendlyDateTime(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val calTarget = Calendar.getInstance().apply { timeInMillis = millis }
        val sameYear = calNow.get(Calendar.YEAR) == calTarget.get(Calendar.YEAR)
        val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calTarget.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> "Today, ${timeOnlyFormat.format(Date(millis))}"
            sameYear && dayDiff == 1 -> "Yesterday, ${timeOnlyFormat.format(Date(millis))}"
            else -> dateTimeFormat.format(Date(millis))
        }
    }

    /** Midnight at the start of the local day that holds [millis]. */
    fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun nextOccurrenceForDayOfMonth(dayOfMonth: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val clampedCurrent = dayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        if (cal.get(Calendar.DAY_OF_MONTH) > clampedCurrent) {
            cal.add(Calendar.MONTH, 1)
        }
        val clampedTarget = dayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.DAY_OF_MONTH, clampedTarget)
        return cal.timeInMillis
    }

    fun addMonths(millis: Long, months: Int): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        cal.add(Calendar.MONTH, months)
        return cal.timeInMillis
    }

    /** Material date pickers speak UTC midnights; these two convert to and from the local day. */
    fun localDayToUtc(millis: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = millis }
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /** The picked day in local time: at midnight, or at the time of day of [timeOf]. */
    fun utcDayToLocal(utcMillis: Long, timeOf: Long? = null): Long {
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
        return Calendar.getInstance().apply {
            if (timeOf != null) timeInMillis = timeOf else clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun daysUntil(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = targetMillis - nowMillis
        return (diff / (24L * 60L * 60L * 1000L)).toInt()
    }

    private fun calendarFromMonthKey(monthKey: String): Calendar {
        val parsed = try {
            monthKeyFormat.parse(monthKey)
        } catch (_: Exception) {
            null
        }
        return Calendar.getInstance().apply {
            time = parsed ?: Date()
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
