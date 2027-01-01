package com.example.platform.backup

import com.example.data.local.entity.PayslipRecordEntity
import com.example.data.local.entity.TransactionEntity
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Decides whether to remind the user to make a backup. It only reminds; it never makes one. */
object BackupReminder {
    const val ENTRIES = 50
    private const val DAY = 86_400_000L

    /** Newest backup that is known to be good, on this phone or in Drive. 0 = none. */
    fun lastGood(config: BackupConfig, lastDriveBackup: String): Long = maxOf(
        config.history.filter { it.verifiedAtMillis != null }.maxOfOrNull { it.createdAtMillis } ?: 0L,
        // Drive reports UTC, as in 2026-12-31T02:26:33.000Z.
        runCatching { SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(lastDriveBackup.take(16))!!.time }.getOrDefault(0L)
    )

    /**
     * Whether a week has passed since the reminder of [remindedAt], or a backup was made since. Half a day early
     * is fine, so that a daily check at a fixed time doesn't slip to the eighth day.
     */
    fun mayRemindAgain(remindedAt: Long, lastGood: Long, now: Long): Boolean =
        remindedAt == 0L || remindedAt > now || lastGood > remindedAt || now - remindedAt >= 7 * DAY - DAY / 2

    /** Why a backup is due, in words, or null. */
    fun reason(config: BackupConfig, lastDriveBackup: String, transactions: List<TransactionEntity>, payslips: List<PayslipRecordEntity>, now: Long = System.currentTimeMillis()): String? {
        if (transactions.isEmpty() && payslips.isEmpty()) return null
        val last = lastGood(config, lastDriveBackup)
        val days = (now - last) / DAY
        if (config.remindEveryDays > 0) {
            if (last == 0L) return "You have no backup yet."
            if (days >= config.remindEveryDays) return "Your last backup is $days days old."
        }
        if (config.remindAfterEntries) transactions.count { it.createdAt > last }.let { if (it >= ENTRIES) return "$it entries were added since your last backup." }
        if (config.remindAfterPayslips && payslips.any { it.localFilePath != null && it.createdAt > last }) return "A payslip was added since your last backup."
        return null
    }
}
