package com.example.core.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object MoneyFormatter {

    /**
     * Parses a user-entered rupee amount (e.g. "1,250.50" or "1000") into exact minor units (paise).
     * Uses BigDecimal to avoid floating-point drift.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            bd.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun parsePositiveRupeesToPaise(input: String): Long? =
        parseRupeesToPaise(input)?.takeIf { it > 0L }

    fun parseNonNegativeRupeesToPaise(input: String): Long? =
        parseRupeesToPaise(input)?.takeIf { it >= 0L }

    fun formatPaise(
        paise: Long,
        masked: Boolean = false,
        showPlusSign: Boolean = false,
        includeDecimalWhenWhole: Boolean = false
    ): String {
        if (masked) return "₹ •••••"
        val isNegative = paise < 0
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val remPaise = (absPaise % 100).toInt()

        val formattedInt = formatIndianNumber(rupees)
        val decimalPart = if (remPaise != 0 || includeDecimalWhenWhole) {
            ".%02d".format(remPaise)
        } else {
            ""
        }

        val prefix = when {
            isNegative -> "-₹"
            showPlusSign && paise > 0 -> "+₹"
            else -> "₹"
        }
        return "$prefix$formattedInt$decimalPart"
    }

    fun formatCompactPaise(paise: Long, masked: Boolean = false): String {
        if (masked) return "₹ •••"
        val isNegative = paise < 0
        val absRupees = abs(paise) / 100.0
        val prefix = if (isNegative) "-₹" else "₹"
        return when {
            absRupees >= 10_000_000 -> "$prefix%.2fCr".format(absRupees / 10_000_000.0)
            absRupees >= 100_000 -> "$prefix%.2fL".format(absRupees / 100_000.0)
            absRupees >= 1_000 -> "$prefix%.1fK".format(absRupees / 1_000.0)
            else -> formatPaise(paise, masked = false)
        }
    }

    fun paiseToEditableString(paise: Long): String {
        val absPaise = abs(paise)
        val rupees = absPaise / 100
        val rem = absPaise % 100
        return if (rem == 0L) rupees.toString() else "$rupees.%02d".format(rem)
    }

    private fun formatIndianNumber(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.takeLast(3)
        val rest = str.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in rest.length - 1 downTo 0) {
            sb.append(rest[i])
            count++
            if (count % 2 == 0 && i != 0) {
                sb.append(',')
            }
        }
        return sb.reverse().toString() + "," + lastThree
    }
}
