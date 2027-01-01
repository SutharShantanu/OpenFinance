package com.example.ui.screens.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.OfbakArchiveManager
import com.example.data.local.DatabaseHealthStatus
import com.example.data.local.entity.BackupGroup
import com.example.data.local.entity.DeleteGroup
import com.example.data.local.entity.ImportRecord
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.domain.engine.CsvFile
import com.example.domain.engine.CsvPlan
import com.example.domain.engine.CsvStatementEngine
import com.example.domain.engine.ImportRow
import com.example.platform.backup.BackupConfig
import com.example.platform.backup.BackupEntry
import com.example.platform.backup.BackupProblem
import com.example.platform.backup.BackupStage
import com.example.platform.backup.BackupTarget
import com.example.platform.backup.LocalBackups
import com.example.platform.backup.OpenedBackup
import com.example.platform.backup.RecordDifference
import com.example.platform.backup.DifferenceKind
import com.example.platform.backup.RestoreResult
import com.example.platform.files.AppStorage
import com.example.platform.files.StorageUsage
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.TaskScheduler
import com.example.ui.components.shortLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a backup would hold right now. */
data class Contents(
    val records: Map<BackupGroup, Int>,
    val documents: Int,
    val documentBytes: Long,
    val recordBytes: Long,
    val freeBytes: Long,
    val undoSince: Long?,
    val missing: Set<String>
) {
    fun recordsIn(groups: Collection<BackupGroup>): Int = groups.sumOf { records[it] ?: 0 }
    /** Documents are stored as text inside the archive, which adds a third. */
    fun sizeOf(groups: Collection<BackupGroup>): Long = recordBytes + if (BackupGroup.DOCUMENTS in groups) documentBytes * 4 / 3 else 0L
}

data class CreateState(val stage: BackupStage? = null, val result: BackupEntry? = null, val error: String? = null)

/** From choosing a file until the restore is done. [opened] stays in memory only. */
data class RestoreState(
    val name: String = "",
    val file: ByteArray? = null,
    val locked: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val opened: OpenedBackup? = null,
    val replace: Boolean = false,
    /** Record id to "use the backup's version". Records not in here keep the newer version. */
    val choices: Map<String, Boolean> = emptyMap(),
    val restoring: Boolean = false,
    /** Account balances the restore would change: name, before, after. Null until worked out. */
    val balances: List<Triple<String, Long, Long>>? = null,
    val result: RestoreResult? = null
) {
    fun usesBackup(d: RecordDifference): Boolean = choices[d.id] ?: (d.kind == DifferenceKind.BACKUP_NEWER)
}

/** Where imported rows go. Neither id means the review queue. */
data class ImportTarget(val label: String, val accountId: String? = null, val cardId: String? = null)

data class ImportState(
    val name: String = "",
    val bytes: Int = 0,
    val file: CsvFile? = null,
    val plan: CsvPlan? = null,
    val target: ImportTarget? = null,
    val rows: List<ImportRow> = emptyList(),
    /** Lines of duplicates the user wants anyway. */
    val wanted: Set<Int> = emptySet(),
    val busy: Boolean = false,
    val error: String? = null,
    val balances: Pair<Long, Long>? = null,
    val result: ImportRecord? = null
) {
    val problems: List<ImportRow> get() = rows.filter { it.error != null }
    val duplicates: List<ImportRow> get() = rows.filter { it.duplicate != null }
    val chosen: List<ImportRow> get() = rows.filter { it.error == null && (it.duplicate == null || it.line in wanted) }
}

class DataViewModel(
    private val repo: FinanceRepository,
    private val prefs: UserPreferencesRepository,
    private val backups: LocalBackups,
    private val storage: AppStorage,
    private val scheduler: TaskScheduler? = null,
    private val refreshWidgets: suspend () -> Unit = {}
) : ViewModel() {
    val config: StateFlow<BackupConfig> = prefs.backupConfig.stateIn(viewModelScope, SharingStarted.Eagerly, BackupConfig())
    val preferences: StateFlow<UserPreferences> = prefs.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())
    /** A saved passphrase long enough for an .ofbak file. */
    val savedPassphrase: StateFlow<Boolean> = prefs.preferences.map { it.hasDriveBackupPassphrase && savedOrNull() != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val usage = MutableStateFlow<StorageUsage?>(null)
    val contents = MutableStateFlow<Contents?>(null)
    val creating = MutableStateFlow(CreateState())
    val restoring = MutableStateFlow(RestoreState())
    val checking = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    /** Entries an old sync fault may have deleted; null until read. */
    val removed = MutableStateFlow<List<com.example.domain.engine.RemovedEntry>?>(null)
    val restoredEntries: StateFlow<Int> = prefs.restoredEntries.map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    private var createJob: Job? = null
    private var openJob: Job? = null

    init { refresh() }

    private suspend fun savedOrNull() = withContext(Dispatchers.IO) { prefs.getDriveBackupPassphrase()?.takeIf { it.length >= OfbakArchiveManager.MIN_PASSWORD_LENGTH } }

    fun refresh() {
        measure()
        viewModelScope.launch(Dispatchers.IO) { removed.value = repo.removedEntries() }
        viewModelScope.launch(Dispatchers.IO) {
            val all = repo.backupPayload()
            val total = all.recordCount
            val everything = BackupGroup.entries.toSet()
            val counts = listOf(BackupGroup.PLANS, BackupGroup.SALARY, BackupGroup.WEALTH).associateWith { total - all.only(everything - it).recordCount }
            val (documents, bytes) = backups.documentUsage()
            contents.value = Contents(
                counts + (BackupGroup.CORE to total - counts.values.sum()), documents, bytes, repo.backupJson(all).length.toLong(), backups.appFreeBytes(), backups.undoAvailableSince(),
                prefs.backupConfig.first().history.filterNot(backups::exists).map { it.id }.toSet()
            )
        }
    }

    private fun save(change: (BackupConfig) -> BackupConfig) { viewModelScope.launch { prefs.updateBackupConfig(change) } }

    fun setIncluded(group: BackupGroup, on: Boolean) = save { c -> c.copy(include = BackupGroup.entries.filter { if (it == group) on || it == BackupGroup.CORE else it in c.include }) }

    /** Keeps access to a folder from the system picker, across restarts. */
    fun useFolder(context: Context, uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            .onSuccess {
                val name = android.provider.DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifBlank { "Chosen folder" }
                save { it.copy(folderUri = uri.toString(), folderName = name) }
            }
            .onFailure { message.value = "That folder can't be kept. Choose another one." }
    }

    fun useAppStorage() = save { it.copy(folderUri = null, folderName = "") }

    fun hasFolderAccess(context: Context, config: BackupConfig): Boolean =
        config.folderUri == null || context.contentResolver.persistedUriPermissions.any { it.uri.toString() == config.folderUri && it.isWritePermission }

    fun setCadence(days: Int) {
        viewModelScope.launch {
            prefs.updateBackupConfig { it.copy(everyDays = days, automaticProblem = null) }
            scheduler?.setEnabled(ScheduledTask.LOCAL_BACKUP, days > 0)
        }
    }

    fun setReminder(change: (BackupConfig) -> BackupConfig) = save(change)

    fun savePassphrase(value: String) {
        viewModelScope.launch {
            message.value = runCatching { prefs.saveDriveBackupPassphrase(value) }.fold({ "Passphrase saved on this phone." }, { it.message })
        }
    }

    /** [password] null means the saved one. */
    fun create(password: String?, target: BackupTarget, remember: Boolean) {
        if (createJob?.isActive == true) return
        creating.value = CreateState(BackupStage.READING)
        createJob = viewModelScope.launch {
            try {
                val secret = password ?: savedOrNull() ?: error("The saved passphrase can't be read. Type it instead.")
                val made = backups.create(secret, target, prefs.backupConfig.first().include.toSet()) { stage -> creating.value = CreateState(stage) }
                if (remember && password != null) runCatching { prefs.saveDriveBackupPassphrase(password) }.onFailure { message.value = it.message }
                creating.value = CreateState(result = made)
                refresh()
            } catch (e: CancellationException) {
                creating.value = CreateState(error = "Cancelled. No backup was saved.")
            } catch (e: Exception) {
                creating.value = CreateState(error = LocalBackups.explain(e).message)
            }
        }
    }

    fun cancelCreate() { createJob?.cancel() }

    fun verify(entry: BackupEntry, password: String?) {
        if (checking.value != null) return
        checking.value = entry.id
        viewModelScope.launch {
            message.value = try {
                backups.verify(entry, password ?: savedOrNull() ?: error("The saved passphrase can't be read. Type it instead."))
                "Checked. All ${entry.records} records open and match."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { LocalBackups.explain(e).message }
            checking.value = null
        }
    }

    fun remove(entries: List<BackupEntry>) {
        viewModelScope.launch {
            val gone = backups.remove(entries)
            message.value = if (gone == entries.size) "Deleted $gone backup file${if (gone == 1) "" else "s"}." else "Deleted $gone of ${entries.size}. The others can't be reached; check folder access."
            refresh()
        }
    }

    // Restore

    fun choose(entry: BackupEntry) = load(entry.name) { backups.read(entry.location) }

    private fun displayName(context: Context, uri: Uri) =
        runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: "Chosen file"

    fun choose(context: Context, uri: Uri) = load(displayName(context, uri)) { backups.read(uri.toString()) }

    private fun load(name: String, read: () -> ByteArray) {
        openJob?.cancel()
        restoring.value = RestoreState(name = name, busy = true)
        openJob = viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { read() }
                val locked = backups.needsPassword(bytes)
                restoring.update { it.copy(file = bytes, locked = locked, busy = false) }
                if (!locked) unlock(null)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                restoring.update { it.copy(busy = false, error = LocalBackups.explain(e).message) }
            }
        }
    }

    fun unlock(password: String?) {
        val bytes = restoring.value.file ?: return
        restoring.update { it.copy(busy = true, error = null) }
        openJob = viewModelScope.launch {
            try {
                val opened = backups.open(bytes, password)
                restoring.update { it.copy(busy = false, opened = opened) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                restoring.update { it.copy(busy = false, error = LocalBackups.explain(e).message) }
            }
        }
    }

    fun setReplace(on: Boolean) = restoring.update { it.copy(replace = on && it.opened?.canReplace == true) }
    fun choose(difference: RecordDifference, useBackup: Boolean) = restoring.update { it.copy(choices = it.choices + (difference.id to useBackup)) }

    fun previewBalances() {
        val s = restoring.value
        val opened = s.opened ?: return
        restoring.update { it.copy(balances = null) }
        viewModelScope.launch(Dispatchers.Default) {
            val changed = repo.balancesAfterRestore(opened.payload, s.replace, s.choices.filterValues { it }.keys, s.choices.filterValues { !it }.keys)
            restoring.update { if (it.opened === opened) it.copy(balances = changed) else it }
        }
    }

    fun restore() {
        val s = restoring.value
        val opened = s.opened ?: return
        if (s.restoring) return
        run { backups.restore(opened, s.replace, s.choices.filterValues { it }.keys, s.choices.filterValues { !it }.keys) }
    }

    fun undoRestore() {
        restoring.value = RestoreState()
        run { backups.undoRestore() }
    }

    private fun run(work: suspend () -> RestoreResult) {
        restoring.update { it.copy(restoring = true, error = null) }
        viewModelScope.launch {
            try {
                val result = work()
                restoring.update { RestoreState(name = it.name, replace = it.replace, result = result) }
                runCatching { refreshWidgets() }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                restoring.update { it.copy(restoring = false, error = LocalBackups.explain(e).message) }
            }
            refresh()
        }
    }

    fun closeRestore() {
        if (restoring.value.restoring) return
        openJob?.cancel()
        restoring.value = RestoreState()
    }

    // Import

    val importing = MutableStateFlow(ImportState())
    val importHistory: StateFlow<List<ImportRecord>> = prefs.importHistory.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val importTargets: StateFlow<List<ImportTarget>> = combine(repo.accounts, repo.creditCards) { accounts, cards ->
        accounts.filter { !it.isArchived }.map { ImportTarget(it.shortLabel(), accountId = it.id) } +
            cards.filter { !it.isArchived }.map { ImportTarget("${it.bankName} card ••${it.lastFourDigits}", cardId = it.id) } + ImportTarget("Decide per entry, in Activity review")
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private var importJob: Job? = null

    fun openImport(context: Context, uri: Uri) {
        importJob?.cancel()
        importing.value = ImportState(name = displayName(context, uri), busy = true)
        importJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val bytes = (context.contentResolver.openInputStream(uri) ?: error("The file could not be opened.")).use { it.readBytes() }
                val file = readStatement(bytes)
                val plan = CsvStatementEngine.guess(file)
                importing.update { it.copy(file = file, plan = plan, bytes = bytes.size, busy = false) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                importing.update { it.copy(busy = false, error = LocalBackups.explain(e).message) }
            }
        }
    }

    fun setImportPlan(plan: CsvPlan) = importing.update { it.copy(plan = plan) }
    fun setImportTarget(target: ImportTarget) = importing.update { it.copy(target = target) }
    fun wantDuplicate(line: Int, on: Boolean) = importing.update { it.copy(wanted = if (on) it.wanted + line else it.wanted - line) }

    /** Reads every row with the chosen columns and looks for entries that are already here. */
    fun checkImport() {
        val s = importing.value
        val file = s.file ?: return
        val plan = s.plan ?: return
        importing.update { it.copy(busy = true, rows = emptyList(), wanted = emptySet()) }
        importJob = viewModelScope.launch(Dispatchers.Default) {
            val rows = repo.markCsvDuplicates(CsvStatementEngine.rows(file, plan), s.target?.accountId, s.target?.cardId)
            importing.update { it.copy(busy = false, rows = rows) }
        }
    }

    fun runImport() {
        val s = importing.value
        val target = s.target ?: return
        if (s.busy) return
        importing.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val batch = "csv" + java.util.UUID.randomUUID().toString().take(8)
                val before = target.accountId?.let { repo.accountBalances()[it] }
                val added = withContext(NonCancellable) {
                    val n = repo.importCsvRows(s.chosen, target.accountId, target.cardId, batch)
                    val record = ImportRecord(batch, s.name, System.currentTimeMillis(), target.label, n, s.duplicates.count { it.line !in s.wanted },
                        s.problems.take(100).map { "Line ${it.line}: ${it.error}" }, s.problems.size)
                    prefs.updateImportHistory { listOf(record) + it }
                    record
                }
                val after = target.accountId?.let { repo.accountBalances()[it] }
                importing.update { ImportState(name = it.name, result = added, balances = if (before != null && after != null) before to after else null) }
                runCatching { refreshWidgets() }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                importing.update { it.copy(busy = false, error = "Nothing was imported. ${LocalBackups.explain(e).message}") }
            }
        }
    }

    fun undoImport(record: ImportRecord) {
        viewModelScope.launch {
            message.value = try {
                val n = repo.undoCsvImport(record.batch)
                prefs.updateImportHistory { all -> all.map { if (it.batch == record.batch) it.copy(undone = true) else it } }
                runCatching { refreshWidgets() }
                "Removed ${plural(n, "entry", "entries")} from this import."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { "Not undone. ${LocalBackups.explain(e).message}" }
        }
    }

    fun closeImport() {
        if (importing.value.busy && importing.value.rows.isNotEmpty()) return
        importJob?.cancel()
        importing.value = ImportState()
    }

    // Storage and deletion

    val health = MutableStateFlow<DatabaseHealthStatus?>(null)
    /** Null when idle, false while working, true when done. */
    val deleted = MutableStateFlow<Boolean?>(null)

    private fun measure() { viewModelScope.launch { usage.value = storage.usage() } }

    fun clearCache() { viewModelScope.launch { message.value = "Freed ${size(storage.clearCache())}."; measure() } }
    fun deleteLeftovers() { viewModelScope.launch { message.value = "Freed ${size(storage.deleteLeftovers())}."; measure() } }
    fun checkDatabase() {
        if (checking.value != null) return
        checking.value = "database"
        viewModelScope.launch { health.value = storage.checkDatabase(); checking.value = null }
    }

    fun deleteRecords(groups: Set<DeleteGroup>) {
        if (deleted.value == false) return
        deleted.value = false
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { storage.delete(groups) }
                deleted.value = true
                runCatching { refreshWidgets() }
            } catch (e: Exception) {
                deleted.value = null
                message.value = "Not deleted. ${LocalBackups.explain(e).message}"
            }
            refresh()
        }
    }

    fun removedSeen() { viewModelScope.launch { prefs.setRemovedEntriesSeen() } }
    fun restoreRemoved(ids: Set<String>) { viewModelScope.launch { change("restored") { val n = withContext(NonCancellable) { repo.restoreRemoved(ids) }; "Restored ${plural(n, "entry", "entries")}. Balances are recalculated." } } }
    fun undoRestoreRemoved() {
        viewModelScope.launch {
            change("undone") {
                val (gone, kept) = withContext(NonCancellable) { repo.undoRestoreRemoved() }
                "${plural(gone, "entry", "entries")} removed again." + if (kept > 0) " ${plural(kept, "entry", "entries")} changed since then and ${if (kept == 1) "stays" else "stay"}." else ""
            }
        }
    }
    private suspend fun change(what: String, action: suspend () -> String) {
        message.value = try { action().also { runCatching { refreshWidgets() } } } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; "Not $what. ${LocalBackups.explain(e).message}" }
        refresh()
    }

    fun closeDeleted() { if (deleted.value == true) deleted.value = null }
    fun readMessagesAgain() { viewModelScope.launch { prefs.setIgnoreMessagesUntil(0L); message.value = "Bank messages are read in full at the next sync." } }
    fun reset() { if (!storage.reset()) message.value = "Not available in this profile." }

    fun forgetUndo() { backups.forgetUndo(); refresh() }
}

/** Turns a statement file into rows, or says in words why it can't. */
internal fun readStatement(bytes: ByteArray): CsvFile {
    fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
    if (bytes.size > 10_000_000) throw BackupProblem("This file is larger than 10 MB. Export a shorter period.")
    if (starts(0x50, 0x4B) || starts(0xD0, 0xCF)) throw BackupProblem("This is an Excel file. Open it in a spreadsheet app and save it as CSV first.")
    if (starts(0x25, 0x50, 0x44, 0x46)) throw BackupProblem("This is a PDF. Download the statement as CSV from your bank.")
    val text = when {
        starts(0xFF, 0xFE) || starts(0xFE, 0xFF) -> String(bytes, Charsets.UTF_16)
        else -> String(bytes, Charsets.UTF_8).takeIf { '\uFFFD' !in it } ?: String(bytes, java.nio.charset.Charset.forName("windows-1252"))
    }
    return CsvStatementEngine.read(text)?.takeIf { it.rows.isNotEmpty() } ?: throw BackupProblem("No rows found. Choose a CSV file with one transaction per line.")
}
