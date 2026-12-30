package com.example.ui.screens.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.OfbakArchiveManager
import com.example.data.local.entity.BackupGroup
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.platform.backup.BackupConfig
import com.example.platform.backup.BackupEntry
import com.example.platform.backup.BackupStage
import com.example.platform.backup.BackupTarget
import com.example.platform.backup.LocalBackups
import com.example.platform.backup.OpenedBackup
import com.example.platform.backup.RecordDifference
import com.example.platform.backup.DifferenceKind
import com.example.platform.backup.RestoreResult
import com.example.platform.schedule.ScheduledTask
import com.example.platform.schedule.TaskScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    val result: RestoreResult? = null
) {
    fun usesBackup(d: RecordDifference): Boolean = choices[d.id] ?: (d.kind == DifferenceKind.BACKUP_NEWER)
}

class DataViewModel(
    private val repo: FinanceRepository,
    private val prefs: UserPreferencesRepository,
    private val backups: LocalBackups,
    private val scheduler: TaskScheduler? = null,
    private val refreshWidgets: suspend () -> Unit = {}
) : ViewModel() {
    val config: StateFlow<BackupConfig> = prefs.backupConfig.stateIn(viewModelScope, SharingStarted.Eagerly, BackupConfig())
    val preferences: StateFlow<UserPreferences> = prefs.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())
    /** A saved passphrase long enough for an .ofbak file. */
    val savedPassphrase: StateFlow<Boolean> = prefs.preferences.map { it.hasDriveBackupPassphrase && savedOrNull() != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val contents = MutableStateFlow<Contents?>(null)
    val creating = MutableStateFlow(CreateState())
    val restoring = MutableStateFlow(RestoreState())
    val checking = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    private var createJob: Job? = null
    private var openJob: Job? = null

    init { refresh() }

    private suspend fun savedOrNull() = withContext(Dispatchers.IO) { prefs.getDriveBackupPassphrase()?.takeIf { it.length >= OfbakArchiveManager.MIN_PASSWORD_LENGTH } }

    fun refresh() {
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

    fun choose(context: Context, uri: Uri) = load(
        runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: "Backup file"
    ) { backups.read(uri.toString()) }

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

    fun forgetUndo() { backups.forgetUndo(); refresh() }
}
