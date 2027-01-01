package com.example.platform.files

import android.app.ActivityManager
import android.content.Context
import com.example.core.security.ReceiptCryptoManager
import com.example.data.local.DatabaseHealthStatus
import com.example.data.local.DatabaseIntegrityChecker
import com.example.data.local.OpenFinanceDatabase
import com.example.data.local.entity.DeleteGroup
import com.example.data.repository.FinanceRepository
import com.example.platform.backup.LocalBackups
import com.example.platform.email.GmailStatements
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class StoredDocument(val title: String, val detail: String, val bytes: Long)

data class StorageUsage(
    val database: Long, val documents: Long, val backups: Long, val mail: Long, val settings: Long, val cache: Long, val free: Long,
    val payslips: List<StoredDocument>, val receipts: List<StoredDocument>, val driveSlips: Int,
    /** Files no record points to any more. */
    val leftovers: List<File>
) {
    val total: Long get() = database + documents + backups + mail + settings + cache
    val leftoverBytes: Long get() = leftovers.sumOf { it.length() }
}

/** What OpenFinance keeps on this phone, and removing it. */
class AppStorage(private val context: Context, private val repo: FinanceRepository, private val database: OpenFinanceDatabase, private val backups: LocalBackups, private val isDecoy: Boolean = false) {
    private val files get() = context.filesDir
    private val payslipDir get() = File(files, "payslips_local")
    private val receiptDir get() = File(files, "encrypted_receipts")
    private val driveDir get() = File(files, "salary_slips")

    private fun size(f: File): Long = if (f.isDirectory) f.listFiles().orEmpty().sumOf(::size) else f.length()

    suspend fun usage(now: Long = System.currentTimeMillis()): StorageUsage = withContext(Dispatchers.IO) {
        val payslips = repo.payslipRecords.first().mapNotNull { r -> r.localFilePath?.let(::File)?.takeIf(File::exists)?.let { r to it } }
        val receipts = repo.transactions.first().mapNotNull { tx -> tx.receiptUri?.takeIf(ReceiptCryptoManager::isEncryptedReceiptUri)?.let { ReceiptCryptoManager.storedFile(context, it) }?.let { tx to it } }
        val all = repo.backupPayload()
        // Deleted records are included, since they can still come back through a restore or an undo.
        val used = all.payslipRecords.mapNotNull { it.localFilePath?.let(::File)?.name }.toSet() + all.transactions.mapNotNull { it.receiptUri?.let(ReceiptCryptoManager::extractAttachmentId)?.plus(".enc") }
        val backupBytes = files.listFiles().orEmpty().filter { it.name.startsWith("backups") || it.name.startsWith("before_restore") }.sumOf(::size)
        // In a decoy session only its own documents count. The sizes would give away that there is another profile.
        val own = payslips.sumOf { it.second.length() } + receipts.sumOf { it.second.length() }
        val documents = if (isDecoy) own else listOf(payslipDir, receiptDir, driveDir).sumOf(::size)
        val settings = size(File(files, "datastore")) + size(File(context.dataDir(), "shared_prefs"))
        StorageUsage(
            database = if (isDecoy) 0L else context.getDatabasePath("x").parentFile?.let(::size) ?: 0L, documents = documents, backups = if (isDecoy) size(File(files, "backups_2")) else backupBytes,
            mail = if (isDecoy) 0L else (size(files) - backupBytes - documents - size(File(files, "datastore"))).coerceAtLeast(0), settings = settings,
            cache = size(context.cacheDir) + (context.externalCacheDir?.let(::size) ?: 0L), free = backups.appFreeBytes(),
            payslips = payslips.map { (r, f) -> StoredDocument(r.monthKey, r.employerName, f.length()) },
            receipts = receipts.map { (tx, f) -> StoredDocument(tx.merchant.ifBlank { "Receipt" }, com.example.core.util.DateUtils.formatShortDate(tx.timestampMillis), f.length()) },
            driveSlips = if (isDecoy) 0 else driveDir.listFiles().orEmpty().size,
            // The other profile's records aren't visible from the decoy one, so nothing may look unused there.
            leftovers = if (isDecoy) emptyList() else (payslipDir.listFiles().orEmpty().toList() + receiptDir.listFiles().orEmpty()).filter { it.isFile && it.name !in used && now - it.lastModified() > DAY }
        )
    }

    private fun Context.dataDir() = File(applicationInfo.dataDir)

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        listOfNotNull(context.cacheDir, context.externalCacheDir).flatMap { it.listFiles().orEmpty().toList() }.sumOf { f -> size(f).takeIf { f.deleteRecursively() } ?: 0L }
    }

    /** Looks again right before deleting, so a file that came into use meanwhile stays. */
    suspend fun deleteLeftovers(): Long = withContext(Dispatchers.IO) { usage().leftovers.sumOf { f -> f.length().takeIf { f.delete() } ?: 0L } }

    /** Deletes the chosen records with their files. Backup files stay; the copy kept for undoing a restore goes, since it holds the same records. */
    suspend fun delete(chosen: Set<DeleteGroup>) = withContext(Dispatchers.IO) {
        repo.deleteRecords(chosen)
        backups.forgetUndo()
        if (chosen.any { it == DeleteGroup.TRANSACTIONS || it == DeleteGroup.ACCOUNTS || it == DeleteGroup.DOCUMENTS }) { if (!isDecoy) receiptDir.deleteRecursively(); ReceiptCryptoManager.previewDir(context).deleteRecursively() }
        if (!isDecoy && (DeleteGroup.SALARY in chosen || DeleteGroup.DOCUMENTS in chosen)) { payslipDir.deleteRecursively(); driveDir.deleteRecursively() }
        if (!isDecoy && DeleteGroup.SALARY in chosen) EpfoPassbookParser.clear(context)
        if (!isDecoy && DeleteGroup.ACCOUNTS in chosen) GmailStatements.clearCache(context)
    }

    suspend fun checkDatabase(): DatabaseHealthStatus = withContext(Dispatchers.IO) { DatabaseIntegrityChecker.check(database) }

    /** Android erases everything the app stored, its keys and its permissions, and closes it. */
    fun reset(): Boolean = !isDecoy && (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()

    private companion object { const val DAY = 86_400_000L }
}
