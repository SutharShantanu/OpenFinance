package com.example.platform.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import com.example.core.security.EncryptedReceiptMeta
import com.example.core.security.KeystoreCryptoManager
import com.example.core.security.OfbakArchiveManager
import com.example.core.security.OfbakException
import com.example.core.security.ReceiptCryptoManager
import com.example.data.local.entity.BackupAttachment
import com.example.data.local.entity.BackupGroup
import com.example.data.local.entity.OpenFinanceBackupPayload
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.BackupRestoreSummary
import com.example.data.repository.FinanceRepository
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One backup this phone made. The file itself is the truth; this is what we know about it. */
@Serializable
data class BackupEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val location: String,
    val place: String,
    val createdAtMillis: Long,
    val sizeBytes: Long = 0L,
    val records: Int = 0,
    val documents: Int = 0,
    val sha256: String = "",
    val automatic: Boolean = false,
    val leftOut: List<BackupGroup> = emptyList(),
    val verifiedAtMillis: Long? = null,
    /** Set when the backup didn't finish or a later check failed. */
    val problem: String? = null
)

@Serializable
data class BackupConfig(
    /** A folder the user granted, or null for the app's own storage. */
    val folderUri: String? = null,
    val folderName: String = "",
    /** 0 = off, otherwise days between automatic backups to this phone. */
    val everyDays: Int = 0,
    val include: List<BackupGroup> = BackupGroup.entries,
    val history: List<BackupEntry> = emptyList(),
    /** Why the last automatic backup failed, until one works again. */
    val automaticProblem: String? = null,
    /** Reminders to make a backup, all off until the user turns them on. */
    val remindEveryDays: Int = 0,
    val remindAfterEntries: Boolean = false,
    val remindAfterPayslips: Boolean = false
) {
    fun encode(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String?): BackupConfig = raw?.let { runCatching { json.decodeFromString<BackupConfig>(it) }.getOrNull() } ?: BackupConfig()
    }
}

enum class BackupStage(val label: String) { READING("Reading your records"), ENCRYPTING("Encrypting"), WRITING("Writing the file"), VERIFYING("Reading it back to check") }

/** A failure in words the user can act on. */
class BackupProblem(message: String, cause: Throwable? = null) : Exception(message, cause)

sealed interface BackupTarget {
    /** The app's own storage. Goes away when the app is uninstalled. */
    data object App : BackupTarget
    data class Folder(val uri: Uri, val name: String) : BackupTarget
    /** A file the user just created in the system picker. */
    data class Document(val uri: Uri, val name: String) : BackupTarget
}

/** An archive opened in memory. Nothing in the app has changed yet. */
class OpenedBackup(val createdAtMillis: Long, val payload: OpenFinanceBackupPayload, val differences: List<RecordDifference>) {
    val canReplace: Boolean get() = !payload.recordsLeftOut
    fun count(kind: DifferenceKind): Int = differences.count { it.kind == kind }
    val conflicts: List<RecordDifference> get() = differences.filter { it.kind == DifferenceKind.PHONE_NEWER || it.kind == DifferenceKind.BACKUP_NEWER }
}

enum class DifferenceKind { SAME, ONLY_IN_BACKUP, ONLY_ON_PHONE, PHONE_NEWER, BACKUP_NEWER }

/** One record compared by id. [phone] and [backup] are short descriptions for the user to choose between. */
data class RecordDifference(val id: String, val type: String, val title: String, val kind: DifferenceKind, val phone: String = "", val backup: String = "")

/**
 * Encrypted backups on this phone: writes, checks, lists and restores `.ofbak` files.
 * A backup counts as done only after the written file was read back, matched and opened with the password.
 */
class LocalBackups(
    private val context: Context,
    private val repo: FinanceRepository,
    private val prefs: UserPreferencesRepository,
    private val seal: (ByteArray) -> ByteArray = KeystoreCryptoManager::encryptBytes,
    private val unseal: (ByteArray) -> ByteArray? = KeystoreCryptoManager::decryptBytes,
    private val freeBytes: (File) -> Long = { it.usableSpace }
) {
    private val resolver get() = context.contentResolver
    private val vault = if (prefs.isDecoy) "_2" else ""
    private val appDir get() = File(context.filesDir, "backups$vault").apply { mkdirs() }
    private val payslipDir get() = File(context.filesDir, "payslips_local")
    private val safetyFile get() = File(context.filesDir, "before_restore$vault.bin")

    fun appFreeBytes(): Long = freeBytes(context.filesDir)

    /** Documents that would go into a backup now, with their size. */
    suspend fun documentUsage(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val files = payslipFiles() + receiptFiles()
        files.size to files.sumOf { it.second.length() }
    }

    private suspend fun payslipFiles(): List<Pair<String, File>> =
        repo.payslipRecords.first().mapNotNull { r -> r.localFilePath?.let(::File)?.takeIf(File::exists)?.let { r.id to it } }

    private suspend fun receiptFiles(): List<Pair<String, File>> = repo.transactions.first().mapNotNull { it.receiptUri }.distinct()
        .filter(ReceiptCryptoManager::isEncryptedReceiptUri).mapNotNull { uri -> ReceiptCryptoManager.storedFile(context, uri)?.let { ReceiptCryptoManager.extractAttachmentId(uri) to it } }

    /** Files that can't be read are left out and counted, never silently dropped. */
    private suspend fun attachments(): Pair<List<BackupAttachment>, Int> {
        var unreadable = 0
        val names = repo.payslipRecords.first().associate { it.id to it.localFileName }
        val slips = payslipFiles().mapNotNull { (id, file) ->
            runCatching { BackupAttachment(BackupAttachment.PAYSLIP, id, names[id].orEmpty(), "application/pdf", encode(file.readBytes())) }.getOrElse { unreadable++; null }
        }
        val receipts = receiptFiles().mapNotNull { (id, file) ->
            val opened = runCatching { unseal(file.readBytes())?.let(ReceiptCryptoManager::unpackEnvelope) }.getOrNull()
            if (opened == null) { unreadable++; null } else BackupAttachment(BackupAttachment.RECEIPT, id, opened.first.displayName, opened.first.mimeType, encode(opened.second))
        }
        return (slips + receipts) to unreadable
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    suspend fun payload(include: Set<BackupGroup>): Pair<OpenFinanceBackupPayload, Int> {
        val (files, unreadable) = if (BackupGroup.DOCUMENTS in include) attachments() else emptyList<BackupAttachment>() to 0
        return repo.backupPayload().copy(attachments = files, settings = prefs.backupSettings()).only(include) to unreadable
    }

    suspend fun create(
        password: String,
        target: BackupTarget,
        include: Set<BackupGroup>,
        automatic: Boolean = false,
        onStage: (BackupStage) -> Unit = {}
    ): BackupEntry = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val name = (target as? BackupTarget.Document)?.name ?: "OpenFinance_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date(now))}.ofbak"
        val place = when (target) { BackupTarget.App -> "App storage"; is BackupTarget.Folder -> target.name; is BackupTarget.Document -> "Chosen file" }
        var written: String? = null
        try {
            OfbakArchiveManager.validatePasswordPair(password, password)
            onStage(BackupStage.READING)
            val (payload, unreadable) = payload(include)
            coroutineContext.ensureActive()
            onStage(BackupStage.ENCRYPTING)
            val archive = repo.encryptBackup(payload, password)
            if (target == BackupTarget.App && freeBytes(context.filesDir) < archive.size * 2L)
                throw BackupProblem("Not enough free space. The backup needs ${readableSize(archive.size.toLong())}. Nothing was saved.")
            coroutineContext.ensureActive()
            onStage(BackupStage.WRITING)
            written = write(target, name, archive)
            coroutineContext.ensureActive()
            onStage(BackupStage.VERIFYING)
            val entry = BackupEntry(
                name = name, location = written, place = place, createdAtMillis = now, sizeBytes = archive.size.toLong(), records = payload.recordCount,
                documents = payload.attachments.size, sha256 = sha256(archive), automatic = automatic, leftOut = payload.leftOut,
                problem = if (unreadable > 0) "$unreadable document${if (unreadable == 1) "" else "s"} could not be read and ${if (unreadable == 1) "is" else "are"} not in this backup." else null
            )
            check(entry, password)
            val done = entry.copy(verifiedAtMillis = System.currentTimeMillis())
            prefs.updateBackupConfig { it.copy(history = (listOf(done) + it.history).take(HISTORY)) }
            done
        } catch (e: Throwable) {
            withContext(NonCancellable) { written?.let { delete(it) } }
            throw if (e is CancellationException) e else explain(e)
        }
    }

    /** Written under a temporary name first, so a half-written file never looks like a backup. */
    private fun write(target: BackupTarget, name: String, bytes: ByteArray): String = when (target) {
        BackupTarget.App -> {
            val part = File(appDir, "$name.part")
            try {
                part.writeBytes(bytes)
                val file = File(appDir, name)
                check(part.renameTo(file)) { "The backup could not be moved into place." }
                file.path
            } finally {
                part.delete()
            }
        }
        is BackupTarget.Folder -> {
            val parent = DocumentsContract.buildDocumentUriUsingTree(target.uri, DocumentsContract.getTreeDocumentId(target.uri))
            val part = DocumentsContract.createDocument(resolver, parent, MIME, "$name.part") ?: throw BackupProblem("The folder refused a new file. Choose it again.")
            try {
                put(part, bytes)
                (runCatching { DocumentsContract.renameDocument(resolver, part, name) }.getOrNull() ?: part).toString()
            } catch (e: Throwable) {
                runCatching { DocumentsContract.deleteDocument(resolver, part) }
                throw e
            }
        }
        is BackupTarget.Document -> { put(target.uri, bytes); target.uri.toString() }
    }

    private fun put(uri: Uri, bytes: ByteArray) =
        (resolver.openOutputStream(uri, "wt") ?: throw BackupProblem("The file could not be opened for writing.")).use { it.write(bytes) }

    fun read(location: String): ByteArray = try {
        if (location.startsWith("/")) File(location).readBytes()
        else (resolver.openInputStream(Uri.parse(location)) ?: throw BackupProblem("The backup file could not be opened.")).use { it.readBytes() }
    } catch (e: Throwable) {
        throw explain(e)
    }

    /** Opens the stored file with [password] and compares it with what was written. */
    private suspend fun check(entry: BackupEntry, password: String): OpenFinanceBackupPayload {
        val bytes = read(entry.location)
        if (entry.sha256.isNotEmpty() && sha256(bytes) != entry.sha256) throw BackupProblem("The file has changed since it was saved. Don't rely on it.")
        val payload = repo.decryptBackup(bytes, password)
        if (payload.recordCount != entry.records || payload.attachments.size != entry.documents) throw BackupProblem("The file doesn't hold what was saved. Don't rely on it.")
        return payload
    }

    suspend fun verify(entry: BackupEntry, password: String): BackupEntry = withContext(Dispatchers.IO) {
        val result = runCatching { check(entry, password) }
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        val explained = error?.let(::explain)
        // A wrong password says nothing about the file.
        if (error is OfbakException.WrongPasswordOrTampered && runCatching { sha256(read(entry.location)) == entry.sha256 }.getOrDefault(false))
            throw BackupProblem("That password doesn't open this backup. The file itself is unchanged.")
        val updated = if (explained == null) entry.copy(verifiedAtMillis = System.currentTimeMillis(), problem = null) else entry.copy(problem = explained.message)
        prefs.updateBackupConfig { c -> c.copy(history = c.history.map { if (it.id == entry.id) updated else it }) }
        if (explained != null) throw explained
        updated
    }

    /** Whether the file is still where it was. */
    fun exists(entry: BackupEntry): Boolean = if (entry.location.startsWith("/")) File(entry.location).exists() else runCatching {
        resolver.query(Uri.parse(entry.location), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    private fun delete(location: String): Boolean =
        if (location.startsWith("/")) File(location).delete() else runCatching { DocumentsContract.deleteDocument(resolver, Uri.parse(location)) }.getOrDefault(false)

    /** Deletes the files and forgets them. Files that can't be deleted stay in the list. Returns how many went. */
    suspend fun remove(entries: List<BackupEntry>): Int = withContext(Dispatchers.IO) {
        val gone = entries.filter { delete(it.location) || !exists(it) }.map { it.id }.toSet()
        prefs.updateBackupConfig { c -> c.copy(history = c.history.filterNot { it.id in gone }) }
        gone.size
    }

    /** Reads an `.ofbak`, a legacy `.pwbackup` or a plain JSON export and compares it with this phone. */
    suspend fun open(bytes: ByteArray, password: String?): OpenedBackup = withContext(Dispatchers.IO) {
        try {
            val payload = if (OfbakArchiveManager.isOfbakArchive(bytes)) repo.decryptBackup(bytes, password.orEmpty())
            else {
                val text = String(bytes, Charsets.UTF_8)
                if (needsPassword(bytes)) repo.parseBackup(com.example.core.security.BackupCryptoManager.decryptBackup(text, password.orEmpty())) else repo.parseBackup(text)
            }
            OpenedBackup(payload.exportedAtMillis, payload, repo.compareWithPhone(payload))
        } catch (e: Throwable) {
            throw if (e is CancellationException) e else explain(e)
        }
    }

    fun needsPassword(bytes: ByteArray): Boolean =
        OfbakArchiveManager.isOfbakArchive(bytes) || DriveBackup.isEncryptedEnvelopePayload(String(bytes, Charsets.UTF_8))

    /**
     * Restores an opened backup. This phone's data is saved first, so [undoRestore] can bring it back.
     * The records change in one database transaction that is rolled back if anything doesn't match the backup.
     */
    suspend fun restore(backup: OpenedBackup, replace: Boolean, useBackupFor: Set<String> = emptySet(), keepPhoneFor: Set<String> = emptySet()): RestoreResult = withContext(Dispatchers.IO) {
        try {
            val (current, _) = payload(BackupGroup.entries.toSet())
            val sealed = seal(repo.backupJson(current).toByteArray())
            if (freeBytes(context.filesDir) < sealed.size * 2L) throw BackupProblem("Not enough free space to keep a safety copy first. Nothing was changed.")
            val part = File(safetyFile.path + ".part").apply { writeBytes(sealed) }
            check(part.renameTo(safetyFile)) { "The safety copy could not be saved." }
            withContext(NonCancellable) { apply(backup.payload, replace, useBackupFor, keepPhoneFor) }
        } catch (e: Throwable) {
            throw if (e is CancellationException) e else explain(e)
        }
    }

    private suspend fun apply(payload: OpenFinanceBackupPayload, replace: Boolean, useBackupFor: Set<String>, keepPhoneFor: Set<String>, exact: Boolean = false): RestoreResult {
        val summary = repo.restorePayload(payload, replace, useBackupFor, keepPhoneFor)
        prefs.restoreSettings(payload.settings, replace, clearMissing = exact)
        // Records deleted after this backup are back, so messages that arrived since it was made count again.
        if (prefs.preferences.first().ignoreMessagesUntilMillis > payload.exportedAtMillis) prefs.setIgnoreMessagesUntil(payload.exportedAtMillis)
        // A merge never overwrites a file this phone still has, unless the user picked the backup's version.
        val present = if (replace) emptySet() else (payslipFiles() + receiptFiles()).map { it.first }.toSet() - useBackupFor
        val wanted = payload.attachments.filter { it.id !in present }
        val failed = wanted.count { !restoreFile(it) }
        return RestoreResult(summary, wanted.size - failed, failed)
    }

    private suspend fun restoreFile(a: BackupAttachment): Boolean = runCatching {
        if (!a.id.matches(Regex("[A-Za-z0-9\\-_]+"))) return false
        val bytes = Base64.decode(a.dataBase64, Base64.NO_WRAP)
        when (a.kind) {
            BackupAttachment.PAYSLIP -> {
                val file = File(payslipDir.apply { mkdirs() }, "${a.id}.pdf").apply { writeBytes(bytes) }
                // The stored path belongs to the phone that made the backup.
                repo.setPayslipFile(a.id, file.path)
            }
            BackupAttachment.RECEIPT -> ReceiptCryptoManager.storeWithId(context, a.id, EncryptedReceiptMeta(a.name, a.mimeType), bytes, seal)
            else -> return false
        }
        true
    }.getOrDefault(false)

    fun undoAvailableSince(): Long? = safetyFile.takeIf { it.exists() }?.lastModified()

    /** Puts back everything as it was before the last restore. */
    suspend fun undoRestore(): RestoreResult = withContext(Dispatchers.IO) {
        try {
            val plain = unseal(safetyFile.readBytes()) ?: throw BackupProblem("The safety copy can't be opened on this phone any more.")
            withContext(NonCancellable) { apply(repo.parseBackup(String(plain)), true, emptySet(), emptySet(), exact = true).also { safetyFile.delete() } }
        } catch (e: Throwable) {
            throw if (e is CancellationException) e else explain(e)
        }
    }

    fun forgetUndo() { safetyFile.delete() }

    /** Automatic run: backs up when due and keeps the newest [KEEP_AUTOMATIC] automatic files. Null when nothing was due. */
    suspend fun runScheduled(password: String?, now: Long = System.currentTimeMillis(), force: Boolean = false): BackupEntry? {
        val config = prefs.backupConfig.first()
        if (config.everyDays <= 0 && !force) return null
        val last = config.history.filter { it.verifiedAtMillis != null }.maxOfOrNull { it.createdAtMillis } ?: 0L
        // Half a day of slack, so a daily check doesn't slip to every other day.
        if (!force && now - last < config.everyDays * DAY - DAY / 2) return null
        val made = try {
            if (password == null) throw BackupProblem("Automatic backups need a saved passphrase.")
            create(password, targetOf(config), config.include.toSet(), automatic = true)
        } catch (e: BackupProblem) {
            prefs.updateBackupConfig { it.copy(automaticProblem = e.message) }
            throw e
        }
        prefs.updateBackupConfig { it.copy(automaticProblem = null) }
        val old = prefs.backupConfig.first().history.filter { it.automatic }.sortedByDescending { it.createdAtMillis }.drop(KEEP_AUTOMATIC)
        if (old.isNotEmpty()) remove(old)
        return made
    }

    companion object {
        const val KEEP_AUTOMATIC = 5
        fun targetOf(config: BackupConfig): BackupTarget = config.folderUri?.let { BackupTarget.Folder(Uri.parse(it), config.folderName) } ?: BackupTarget.App

        private const val HISTORY = 60
        private const val DAY = 86_400_000L
        private const val MIME = "application/octet-stream"

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun readableSize(bytes: Long): String = when {
            bytes >= 1L shl 30 -> "%.1f GB".format(Locale.ROOT, bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> "%.1f MB".format(Locale.ROOT, bytes / (1L shl 20).toDouble())
            bytes >= 1024 -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }

        /** Turns any failure into one the user can act on. */
        fun explain(e: Throwable): BackupProblem {
            if (e is BackupProblem) return e
            val chain = generateSequence(e) { it.cause }.take(6).toList()
            val text = chain.joinToString(" ") { it.message.orEmpty() }
            return BackupProblem(
                when {
                    chain.any { it is OutOfMemoryError } -> "This is too large for the phone's memory. Leave out documents and try again."
                    e is OfbakException.WrongPasswordOrTampered -> "The password is wrong, or the file is damaged."
                    e is OfbakException.UnsupportedSchema -> "This backup comes from a newer version of OpenFinance. Update the app first."
                    e is OfbakException.MalformedArchive || e is OfbakException.UnsupportedFormat || e is OfbakException.UnsupportedKdf -> "This backup file is damaged or incomplete."
                    e is OfbakException -> e.message ?: "The backup could not be opened."
                    chain.any { it is SecurityException } -> "Access to that folder or file was withdrawn. Choose it again."
                    listOf("ENOSPC", "No space left", "not enough space").any { text.contains(it, ignoreCase = true) } -> "The storage is full. Free some space and try again."
                    chain.any { it is java.io.FileNotFoundException } -> "The file or folder isn't there any more."
                    chain.any { it is kotlinx.serialization.SerializationException } -> "This isn't an OpenFinance backup, or it is damaged."
                    else -> e.message ?: "Something went wrong."
                }, e
            )
        }
    }
}

data class RestoreResult(val summary: BackupRestoreSummary, val documents: Int, val documentsFailed: Int)
