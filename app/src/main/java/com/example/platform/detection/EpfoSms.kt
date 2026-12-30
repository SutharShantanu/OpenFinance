package com.example.platform.detection

import android.content.Context
import android.net.Uri

data class PfContribution(val monthKey: String, val amountPaise: Long, val atMillis: Long)
data class PfSnapshot(val balancePaise: Long?, val balanceAtMillis: Long?, val contributions: List<PfContribution>)

/**
 * EPFO SMS (sender ..EPFOHO..): the missed-call balance reply ("TOTAL BALANCE:12345") and the
 * monthly "Contribution of Rs. X for due month MMYYYY has been received" messages.
 */
object EpfoSms {
    /** Missed call from the UAN-registered mobile; EPFO replies by SMS with the balance. */
    const val MISSED_CALL_NUMBER = "9966044425"

    private val totalBalance = Regex("""(?i)total\s*balance\s*[:\-]?\s*(?:rs\.?\s*)?([\d,]+(?:\.\d+)?)""")
    private val passbookBalance = Regex("""(?i)balance[^.]{0,60}?\bis\s*rs\.?\s*([\d,]+(?:\.\d+)?)""")
    private val contribution = Regex("""(?i)contribution of rs\.?\s*([\d,]+(?:\.\d+)?)[^.]{0,40}?due month\s*(\d{2})[-/]?(\d{4})""")

    private fun paise(s: String) = com.example.core.util.MoneyFormatter.parseNonNegativeRupeesToPaise(s) ?: 0L

    /** [messages] = body to received-at millis, any order. */
    fun parse(messages: List<Pair<String, Long>>): PfSnapshot {
        val newestFirst = messages.sortedByDescending { it.second }
        val bal = newestFirst.firstNotNullOfOrNull { (body, at) ->
            (totalBalance.find(body) ?: passbookBalance.find(body))?.let { paise(it.groupValues[1]) to at }
        }
        val contributions = newestFirst.mapNotNull { (body, at) ->
            contribution.find(body)?.let { m ->
                PfContribution("${m.groupValues[3]}-${m.groupValues[2]}", paise(m.groupValues[1]), at)
            }
        }.distinctBy { it.monthKey }.sortedByDescending { it.monthKey }
        return PfSnapshot(bal?.first, bal?.second, contributions)
    }

    fun read(context: Context): PfSnapshot {
        if (!SmsInbox.hasPermission(context)) return PfSnapshot(null, null, emptyList())
        val out = mutableListOf<Pair<String, Long>>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://sms/inbox"), arrayOf("body", "date"),
                "address LIKE ?", arrayOf("%EPFO%"), "date DESC"
            )?.use { c ->
                while (c.moveToNext()) out += c.getString(0).orEmpty() to c.getLong(1)
            }
        }
        return parse(out)
    }
}
