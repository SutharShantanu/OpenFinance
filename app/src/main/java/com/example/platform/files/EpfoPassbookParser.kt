package com.example.platform.files

import android.content.Context
import com.example.core.security.KeystoreCryptoManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class EpfoPassbookEntry(
    val wageMonth: String,
    val monthKey: String,
    val date: String,
    val type: String, // "CR" or "DR"
    val epfWagesPaise: Long,
    val epsWagesPaise: Long,
    val employeePaise: Long,
    val employerPaise: Long,
    val pensionPaise: Long,
    val isWithdrawal: Boolean
) {
    val totalContributionPaise: Long get() = employeePaise + employerPaise + pensionPaise
    val epfAdditionPaise: Long get() = employeePaise + employerPaise
}

/**
 * Parsed EPFO Member Passbook PDF summary (financial figures only).
 * Privacy: UAN, Member ID, Member Name, and Date of Birth are intentionally excluded.
 */
data class EpfoPassbookData(
    val employerName: String,
    val financialYear: String,
    val employeeBalancePaise: Long,
    val employerBalancePaise: Long,
    val pensionBalancePaise: Long,
    val totalContributionsEmployeePaise: Long,
    val totalContributionsEmployerPaise: Long,
    val totalContributionsPensionPaise: Long,
    val totalWithdrawalsPaise: Long,
    val entries: List<EpfoPassbookEntry>,
    val importedAtMillis: Long = System.currentTimeMillis()
) {
    val epfCorpusPaise: Long get() = employeeBalancePaise + employerBalancePaise
    val totalWithPensionPaise: Long get() = employeeBalancePaise + employerBalancePaise + pensionBalancePaise
    val contributions: List<EpfoPassbookEntry> get() = entries.filter { !it.isWithdrawal }
    val latestContribution: EpfoPassbookEntry? get() = contributions.maxByOrNull { it.monthKey }
    val earliestContribution: EpfoPassbookEntry? get() = contributions.minByOrNull { it.monthKey }
    val latestEpfWagePaise: Long get() = latestContribution?.epfWagesPaise ?: 0L
    val earliestEpfWagePaise: Long get() = earliestContribution?.epfWagesPaise ?: 0L
    val latestMonthlyEmployeePaise: Long get() = latestContribution?.employeePaise ?: 0L
    val latestMonthlyEmployerPaise: Long get() = latestContribution?.employerPaise ?: 0L
    val latestMonthlyPensionPaise: Long get() = latestContribution?.pensionPaise ?: 0L
}

object EpfoPassbookParser {

    private const val CACHE_FILE = "epfo_passbook_v1.enc"

    private val fyRx = Regex("""(?i)EPF\s+Passbook\s*\[\s*Financial\s+Year\s*[-–]\s*(\d{4}-\d{4})\s*\]""")
    private val employerRx = Regex("""(?i)Establishment\s+ID/Name\s+[A-Z0-9]+\s*/\s*([^\r\n]+)""")
    private val closingRx = Regex("""(?i)Closing\s+Balance\s+as\s+on\s+\d{2}/\d{2}/\d{4}\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)""")
    private val totalContribRx = Regex("""(?i)Total\s+Contributions\s+for\s+the\s+year\s*\[\s*\d{4}\s*\]\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)""")
    private val totalWithdrawRx = Regex("""(?i)Total\s+Withdrawals\s+for\s+the\s+year\s*\[\s*\d{4}\s*\]\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)""")
    private val obRx = Regex("""(?i)OB\s+Int\.\s+Updated\s+upto\s+\d{2}/\d{2}/\d{4}\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)""")

    // Matches a row starting with optional whitespace + "Apr-2026 01-04-2026 CR|DR",
    // handling both PDFBox layout-mode (empty particulars inline) and wrapped particulars.
    private val entryRowSingleLineRx = Regex(
        """(?m)^\s*([A-Z][a-z]{2}-\d{4})\s+(\d{2}-\d{2}-\d{4})\s+(CR|DR)\b[^\r\n]*?\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)\s*$"""
    )
    private val entryRowWrappedRx = Regex(
        """(?m)^\s*([A-Z][a-z]{2}-\d{4})\s+(\d{2}-\d{2}-\d{4})\s+(CR|DR)\s+([\s\S]{0,120}?)\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)\s+([\d,]+)\s*$"""
    )

    private fun rupeesToPaise(raw: String): Long =
        (raw.replace(",", "").trim().toLongOrNull() ?: 0L) * 100L

    private fun toMonthKey(wageMonth: String): String = runCatching {
        val parsed = SimpleDateFormat("MMM-yyyy", Locale.ENGLISH).parse(wageMonth) ?: return@runCatching wageMonth
        SimpleDateFormat("yyyy-MM", Locale.ROOT).format(parsed)
    }.getOrDefault(wageMonth)

    fun parse(rawText: String): EpfoPassbookData? {
        val normalized = rawText.replace('\u00A0', ' ').replace("\r\n", "\n")
        val closingMatch = closingRx.find(normalized)
        val obMatch = obRx.find(normalized)

        val singleMatches = entryRowSingleLineRx.findAll(normalized).toList()
        val entries = if (singleMatches.isNotEmpty()) {
            singleMatches.map { m ->
                val wageMonth = m.groupValues[1]
                val date = m.groupValues[2]
                val type = m.groupValues[3].uppercase(Locale.ROOT)
                val epfWage = rupeesToPaise(m.groupValues[4])
                val epsWage = rupeesToPaise(m.groupValues[5])
                val emp = rupeesToPaise(m.groupValues[6])
                val empr = rupeesToPaise(m.groupValues[7])
                val pen = rupeesToPaise(m.groupValues[8])
                EpfoPassbookEntry(
                    wageMonth = wageMonth,
                    monthKey = toMonthKey(wageMonth),
                    date = date,
                    type = type,
                    epfWagesPaise = epfWage,
                    epsWagesPaise = epsWage,
                    employeePaise = emp,
                    employerPaise = empr,
                    pensionPaise = pen,
                    isWithdrawal = type == "DR"
                )
            }
        } else {
            entryRowWrappedRx.findAll(normalized).map { m ->
                val wageMonth = m.groupValues[1]
                val date = m.groupValues[2]
                val type = m.groupValues[3].uppercase(Locale.ROOT)
                val particulars = m.groupValues[4]
                val epfWage = rupeesToPaise(m.groupValues[5])
                val epsWage = rupeesToPaise(m.groupValues[6])
                val emp = rupeesToPaise(m.groupValues[7])
                val empr = rupeesToPaise(m.groupValues[8])
                val pen = rupeesToPaise(m.groupValues[9])
                EpfoPassbookEntry(
                    wageMonth = wageMonth,
                    monthKey = toMonthKey(wageMonth),
                    date = date,
                    type = type,
                    epfWagesPaise = epfWage,
                    epsWagesPaise = epsWage,
                    employeePaise = emp,
                    employerPaise = empr,
                    pensionPaise = pen,
                    isWithdrawal = type == "DR" || particulars.contains("CLAIM", ignoreCase = true)
                )
            }.toList()
        }

        if (closingMatch == null && entries.isEmpty()) return null

        val empBal = closingMatch?.let { rupeesToPaise(it.groupValues[1]) }
            ?: ((obMatch?.let { rupeesToPaise(it.groupValues[1]) } ?: 0L) +
                entries.sumOf { if (it.isWithdrawal) -it.employeePaise else it.employeePaise })
        val emprBal = closingMatch?.let { rupeesToPaise(it.groupValues[2]) }
            ?: ((obMatch?.let { rupeesToPaise(it.groupValues[2]) } ?: 0L) +
                entries.sumOf { if (it.isWithdrawal) -it.employerPaise else it.employerPaise })
        val penBal = closingMatch?.let { rupeesToPaise(it.groupValues[3]) }
            ?: ((obMatch?.let { rupeesToPaise(it.groupValues[3]) } ?: 0L) +
                entries.sumOf { if (it.isWithdrawal) -it.pensionPaise else it.pensionPaise })

        val totalC = totalContribRx.find(normalized)
        val totalW = totalWithdrawRx.find(normalized)

        val contribEmp = totalC?.let { rupeesToPaise(it.groupValues[1]) }
            ?: entries.filter { !it.isWithdrawal }.sumOf { it.employeePaise }
        val contribEmpr = totalC?.let { rupeesToPaise(it.groupValues[2]) }
            ?: entries.filter { !it.isWithdrawal }.sumOf { it.employerPaise }
        val contribPen = totalC?.let { rupeesToPaise(it.groupValues[3]) }
            ?: entries.filter { !it.isWithdrawal }.sumOf { it.pensionPaise }
        val withdrawn = totalW?.let {
            rupeesToPaise(it.groupValues[1]) + rupeesToPaise(it.groupValues[2]) + rupeesToPaise(it.groupValues[3])
        } ?: entries.filter { it.isWithdrawal }.sumOf { it.employeePaise + it.employerPaise + it.pensionPaise }

        val employer = employerRx.find(normalized)?.groupValues?.get(1)?.trim().orEmpty()
        val fy = fyRx.find(normalized)?.groupValues?.get(1)?.trim().orEmpty()

        return EpfoPassbookData(
            employerName = employer,
            financialYear = fy,
            employeeBalancePaise = empBal.coerceAtLeast(0L),
            employerBalancePaise = emprBal.coerceAtLeast(0L),
            pensionBalancePaise = penBal.coerceAtLeast(0L),
            totalContributionsEmployeePaise = contribEmp,
            totalContributionsEmployerPaise = contribEmpr,
            totalContributionsPensionPaise = contribPen,
            totalWithdrawalsPaise = withdrawn,
            entries = entries
        )
    }

    internal fun toJson(data: EpfoPassbookData): String {
        val arr = JSONArray()
        data.entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("wm", e.wageMonth)
                    .put("mk", e.monthKey)
                    .put("d", e.date)
                    .put("t", e.type)
                    .put("ew", e.epfWagesPaise)
                    .put("psw", e.epsWagesPaise)
                    .put("emp", e.employeePaise)
                    .put("empr", e.employerPaise)
                    .put("pen", e.pensionPaise)
                    .put("w", e.isWithdrawal)
            )
        }
        return JSONObject()
            .put("org", data.employerName)
            .put("fy", data.financialYear)
            .put("eb", data.employeeBalancePaise)
            .put("rb", data.employerBalancePaise)
            .put("pb", data.pensionBalancePaise)
            .put("ce", data.totalContributionsEmployeePaise)
            .put("cr", data.totalContributionsEmployerPaise)
            .put("cp", data.totalContributionsPensionPaise)
            .put("tw", data.totalWithdrawalsPaise)
            .put("at", data.importedAtMillis)
            .put("entries", arr)
            .toString()
    }

    internal fun fromJson(json: String): EpfoPassbookData? = runCatching {
        val o = JSONObject(json)
        val arr = o.optJSONArray("entries") ?: JSONArray()
        val entries = (0 until arr.length()).map { i ->
            val e = arr.getJSONObject(i)
            EpfoPassbookEntry(
                wageMonth = e.getString("wm"),
                monthKey = e.getString("mk"),
                date = e.optString("d"),
                type = e.optString("t", "CR"),
                epfWagesPaise = e.optLong("ew"),
                epsWagesPaise = e.optLong("psw"),
                employeePaise = e.optLong("emp"),
                employerPaise = e.optLong("empr"),
                pensionPaise = e.optLong("pen"),
                isWithdrawal = e.optBoolean("w")
            )
        }
        EpfoPassbookData(
            employerName = o.optString("org"),
            financialYear = o.optString("fy"),
            employeeBalancePaise = o.optLong("eb"),
            employerBalancePaise = o.optLong("rb"),
            pensionBalancePaise = o.optLong("pb"),
            totalContributionsEmployeePaise = o.optLong("ce"),
            totalContributionsEmployerPaise = o.optLong("cr"),
            totalContributionsPensionPaise = o.optLong("cp"),
            totalWithdrawalsPaise = o.optLong("tw"),
            entries = entries,
            importedAtMillis = o.optLong("at")
        )
    }.getOrNull()

    fun save(context: Context, data: EpfoPassbookData) {
        val encrypted = KeystoreCryptoManager.encryptBytes(toJson(data).toByteArray(Charsets.UTF_8))
        File(context.applicationContext.filesDir, CACHE_FILE).writeBytes(encrypted)
    }

    fun load(context: Context): EpfoPassbookData? = runCatching {
        val f = File(context.applicationContext.filesDir, CACHE_FILE)
        if (!f.exists()) return@runCatching null
        val plain = KeystoreCryptoManager.decryptBytes(f.readBytes()) ?: return@runCatching null
        fromJson(String(plain, Charsets.UTF_8))
    }.getOrNull()

    fun clear(context: Context) {
        File(context.applicationContext.filesDir, CACHE_FILE).delete()
    }
}
