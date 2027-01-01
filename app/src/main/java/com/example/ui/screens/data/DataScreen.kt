package com.example.ui.screens.data

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.DeleteGroup
import com.example.domain.engine.ReportKind
import com.example.platform.backup.BackupTarget
import com.example.platform.backup.LocalBackups
import com.example.ui.components.StitchSubHeader
import com.example.ui.components.StitchTextAction

private val TITLES = mapOf(
    "" to "Backup & data", "create" to "Create backup", "include" to "Backup data", "destination" to "Backup destination", "password" to "Encryption setup",
    "progress" to "Creating backup", "history" to "Backup history", "backup" to "Backup details", "files" to "Manage backup files", "storage" to "Backup storage",
    "preferences" to "Backup preferences", "schedule" to "Scheduled backups", "reminders" to "Backup reminders", "inventory" to "Review stored information", "security" to "Backup security", "recovery" to "Recovery information", "restore" to "Restore & recovery", "select" to "Select backup",
    "unlock" to "Unlock archive", "preview" to "Restore preview", "conflicts" to "Resolve conflicts", "confirm" to "Confirm restore", "restoring" to "Restoring data",
    "import" to "Data import", "importFile" to "File analysis", "importColumns" to "Column mapping", "importCheck" to "Import validation", "importDuplicates" to "Duplicate review",
    "importConfirm" to "Confirm import", "importDone" to "Importing records", "importHistory" to "Import history", "importRecord" to "Import details",
    "reports" to "Financial reports", "export" to "Data export", "exportFormat" to "Export options", "exportScope" to "Export scope", "exportFile" to "Export preview",
    "personal" to "Personal data", "usage" to "Storage & data usage", "documents" to "Document vault", "cache" to "Clear temporary files", "cleanup" to "Storage cleanup", "diagnostics" to "Data & diagnostics",
    "delete" to "Delete financial records", "deleteConfirm" to "Confirm deletion", "reset" to "Reset OpenFinance", "resetConfirm" to "Confirm reset", "removed" to "Removed entries"
)

/** Things the settings screen still owns. */
class DataActions(
    val exportLegacy: () -> Unit = {},
    val openDrive: () -> Unit = {},
    val message: (String) -> Unit = {}
)

/** Backup, restore, import and export. Pages are a back stack of "name" or "name:id"; [start] opens one directly. */
@Composable
fun DataScreen(viewModel: DataViewModel, reports: ReportsViewModel, onBack: (() -> Unit)?, actions: DataActions, modifier: Modifier = Modifier, start: String = "") {
    val context = LocalContext.current
    val config by viewModel.config.collectAsStateWithLifecycle()
    val contents by viewModel.contents.collectAsStateWithLifecycle()
    val creating by viewModel.creating.collectAsStateWithLifecycle()
    val restore by viewModel.restoring.collectAsStateWithLifecycle()
    val import by viewModel.importing.collectAsStateWithLifecycle()
    val imports by viewModel.importHistory.collectAsStateWithLifecycle()
    val targets by viewModel.importTargets.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val reportData by reports.data.collectAsStateWithLifecycle()
    val export by reports.export.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val removed by viewModel.removed.collectAsStateWithLifecycle()
    val restored by viewModel.restoredEntries.collectAsStateWithLifecycle()
    val saved by viewModel.savedPassphrase.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) { message?.let { actions.message(it); viewModel.message.value = null } }
    // Folder access can be withdrawn in Android's settings while this screen is in the background.
    var folderOk by remember { mutableStateOf(true) }
    LifecycleResumeEffect(config.folderUri) {
        folderOk = viewModel.hasFolderAccess(context, config)
        viewModel.refresh()
        reports.refresh()
        onPauseOrDispose { }
    }

    var stack by rememberSaveable { mutableStateOf(if (start.isEmpty()) listOf("") else listOf("", start)) }
    val pages = rememberSaveableStateHolder()
    val here = stack.last()
    val go = { page: String -> stack = ArrayList(stack + page) }
    val replace = { page: String -> stack = ArrayList(stack.dropLast(1) + page) }
    val home = { stack = arrayListOf("") }
    val name = here.substringBefore(':')
    val arg = here.substringAfter(':', "")
    val busy = name == "progress" && creating.stage != null || name == "restoring" && restore.restoring || name == "importDone" && import.busy || name == "deleteConfirm" && deleted == false
    com.example.ui.components.KeepUnlocked(busy)
    val pop: () -> Unit = {
        when {
            busy -> actions.message(when (name) { "progress" -> "Cancel the backup first."; "importDone" -> "Wait until the import is done."; "deleteConfirm" -> "Wait until the deletion is done."; else -> "Wait until the restore is done." })
            name == "progress" || name == "restoring" -> { viewModel.closeRestore(); home() }
            name == "deleteConfirm" && deleted == true -> { viewModel.closeDeleted(); home() }
            name == "importDone" -> { viewModel.closeImport(); home() }
            name == "exportFile" -> { reports.close(); stack = if (export.savedAs != null) arrayListOf("") else ArrayList(stack.dropLast(1)) }
            stack.size > 1 -> stack = ArrayList(stack.dropLast(1))
        }
    }
    BackHandler(enabled = stack.size > 1, onBack = pop)
    // The opened archive and any typed password live in memory only, so after a restart these pages start over.
    LaunchedEffect(here, restore.opened, restore.name, creating, import, export) {
        when {
            name == "exportFile" && !export.busy && export.ready == null && export.error == null -> stack = arrayListOf("", "export")
            name in setOf("importFile", "importColumns", "importCheck", "importDuplicates", "importConfirm", "importDone") && import.name.isEmpty() -> stack = arrayListOf("", "import")
            name in setOf("preview", "conflicts", "confirm") && restore.opened == null && !restore.restoring && restore.result == null -> stack = arrayListOf("", "restore")
            name == "unlock" && restore.name.isEmpty() -> stack = arrayListOf("", "restore")
            name == "unlock" && restore.opened != null -> replace("preview")
            name == "progress" && creating == CreateState() -> home()
            name == "restoring" && restore == RestoreState() -> home()
        }
    }

    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? -> if (uri != null) viewModel.useFolder(context, uri) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) { viewModel.choose(context, uri); go("unlock") }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) { viewModel.openImport(context, uri); if (name == "importFile") replace("importFile") else go("importFile") }
    }
    // Some file apps label a CSV as plain text or as unknown data.
    val pickCsv = { csv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) }
    val saveExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? -> if (uri != null) reports.save(context, uri) }
    var oneFile by rememberSaveable { mutableStateOf(false) }
    var waiting by remember { mutableStateOf<Pair<String?, Boolean>?>(null) }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val w = waiting
        waiting = null
        if (uri != null && w == null) actions.message("Android closed the app while you chose. Start the backup again.")
        else if (uri != null && w != null) {
            viewModel.create(w.first, BackupTarget.Document(uri, "OpenFinance backup"), w.second)
            replace("progress")
        }
    }
    val begin = { password: String?, remember: Boolean ->
        if (oneFile) {
            waiting = password to remember
            document.launch("OpenFinance_${com.example.core.util.DateUtils.isoDay(System.currentTimeMillis())}.ofbak")
        } else {
            viewModel.create(password, LocalBackups.targetOf(config), remember)
            replace("progress")
        }
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("data_screen")) {
        StitchSubHeader(
            title = when {
                name == "progress" && creating.result != null -> "Backup verification"
                name == "progress" && creating.error != null -> "Backup stopped"
                name == "deleteConfirm" && deleted == true -> "Records deleted"
                name == "report" -> ReportKind.valueOf(arg.substringBefore(':')).title
                name == "exportFile" && export.savedAs != null -> "Export complete"
                name == "exportFile" && export.busy -> "Exporting data"
                name == "importDone" && import.result != null -> "Import complete"
                name == "importDone" && import.error != null -> "Import stopped"
                name == "restoring" && restore.result != null -> "Restore complete"
                name == "restoring" && restore.error != null -> "Restore stopped"
                else -> TITLES[name] ?: "Backup & data"
            },
            onBack = if (stack.size > 1) pop else onBack
        ) {
            when (name) {
                "" -> StitchTextAction("Preferences", { go("preferences") }, testTag = "backup_preferences")
                "import" -> StitchTextAction("History", { go("importHistory") })
                "history" -> StitchTextAction("New backup", { go("create") })
            }
        }
        pages.SaveableStateProvider(here) {
            when (name) {
                "" -> BackupOverviewPage(config, contents, folderOk, go, actions, viewModel::undoRestore, viewModel::forgetUndo) { go("restoring") }
                "create" -> CreateBackupPage(config, contents, folderOk, oneFile, saved, go)
                "include" -> IncludePage(config, contents, viewModel::setIncluded, pop)
                "destination" -> DestinationPage(config, contents, folderOk, oneFile, { oneFile = false; viewModel.useAppStorage() }, { oneFile = false }, { oneFile = false; folder.launch(null) }, { oneFile = true }, pop)
                "password" -> PasswordPage(saved, begin)
                "progress" -> ProgressPage(creating, viewModel::cancelCreate, { replace("create") }, home)
                "history" -> HistoryPage(config, contents, go)
                "backup" -> config.history.firstOrNull { it.id == arg }.let { entry ->
                    BackupDetailsPage(entry, contents, saved, checking == arg, { viewModel.verify(entry!!, it) }, { viewModel.choose(entry!!); go("unlock") }, { viewModel.remove(listOf(entry!!)); pop() })
                }
                "files" -> ManageFilesPage(config, contents, viewModel::remove)
                "storage" -> BackupStoragePage(config, contents, folderOk, go)
                "preferences" -> BackupPreferencesPage(config, contents, folderOk, go)
                "schedule" -> SchedulePage(config, saved, viewModel::setCadence) { go("security") }
                "security" -> BackupSecurityPage(saved, { go("recovery") }, viewModel::savePassphrase)
                "recovery" -> RecoveryInfoPage(config, { go("backup:$it") }) { go("security") }
                "restore" -> RestoreOverviewPage(contents, go, viewModel::undoRestore) { go("restoring") }
                "select" -> SelectBackupPage(config, contents, { viewModel.choose(it); go("unlock") }) { file.launch(arrayOf("*/*")) }
                "unlock" -> UnlockPage(restore, viewModel::unlock) { file.launch(arrayOf("*/*")) }
                "preview" -> RestorePreviewPage(restore, viewModel::setReplace, go)
                "conflicts" -> ConflictsPage(restore, viewModel::choose) { go("confirm") }
                "confirm" -> ConfirmRestorePage(restore, prefs.hideBalances, viewModel::previewBalances, { viewModel.restore(); replace("restoring") }) { viewModel.closeRestore(); home() }
                "reminders" -> RemindersPage(config, viewModel::setReminder)
                "inventory" -> InventoryPage(reportData?.records, usage, prefs, { go("export") }, pop)
                "personal" -> PersonalDataPage(usage, prefs, go, (removed?.size ?: 0) + restored, viewModel::readMessagesAgain)
                "removed" -> RemovedEntriesPage(removed, restored, targets, prefs.hideBalances, viewModel::removedSeen, viewModel::restoreRemoved, viewModel::undoRestoreRemoved)
                "usage" -> StorageUsagePage(usage, config, contents, go)
                "documents" -> DocumentsPage(usage, go)
                "cache" -> ClearCachePage(usage, { viewModel.clearCache(); pop() }, pop)
                "cleanup" -> CleanupPage(usage, viewModel::deleteLeftovers, pop)
                "diagnostics" -> DiagnosticsPage(health, checking == "database", prefs, contents, usage, viewModel::checkDatabase)
                "delete" -> DeleteRecordsPage({ go("deleteConfirm:" + it.joinToString(",") { g -> g.name }) }) { go("create") }
                "deleteConfirm" -> if (deleted == true) DeletedPage("TRANSACTIONS" in arg, { viewModel.closeDeleted(); stack = arrayListOf("", it) }) { viewModel.closeDeleted(); home() }
                else {
                    val groups = arg.split(',').map(DeleteGroup::valueOf)
                    TypedConfirmPage("DELETE", "Delete these records?", groups.map { it.title }, "Delete permanently", deleted == false, { viewModel.deleteRecords(groups.toSet()) }) { home() }
                }
                "reset" -> ResetPage(contents, config, { go("resetConfirm") }, home)
                "resetConfirm" -> TypedConfirmPage("RESET", "Erase everything in OpenFinance?", listOf("All records and documents", "App lock, settings and permissions", "Backups kept in app storage"), "Erase and close", false, viewModel::reset, home)
                "reports" -> ReportsOverviewPage(reportData, prefs.hideBalances, go)
                "report" -> ReportPage(ReportKind.valueOf(arg.substringBefore(':')), arg.substringAfter(':'), reportData, prefs.hideBalances) { s, f -> reports.prepare(s, f); go("exportFile") }
                "export" -> ExportOverviewPage(go, actions)
                "exportFormat" -> ExportFormatPage(export, { f -> reports.change { it.copy(format = f) } }) { go("exportScope") }
                "exportScope" -> ExportScopePage(export, reportData, reports::change) { reports.prepareRecords(); go("exportFile") }
                "exportFile" -> ExportFilePage(export, { saveExport.launch(export.ready!!.name) }) { reports.close(); home() }
                "import" -> ImportOverviewPage(imports, pickCsv, { go("restore") }) { go("importHistory") }
                "importFile" -> ImportFilePage(import, targets, viewModel::setImportPlan, viewModel::setImportTarget, pickCsv, { go("importColumns") }) { viewModel.checkImport(); go("importCheck") }
                "importColumns" -> ImportColumnsPage(import, viewModel::setImportPlan, pop)
                "importCheck" -> ImportCheckPage(import, prefs.hideBalances, go)
                "importDuplicates" -> ImportDuplicatesPage(import, prefs.hideBalances, viewModel::wantDuplicate) { go("importConfirm") }
                "importConfirm" -> ImportConfirmPage(import, prefs.hideBalances, { viewModel.runImport(); replace("importDone") }) { viewModel.closeImport(); home() }
                "importDone" -> ImportDonePage(import, prefs.hideBalances, { go("importRecord:${import.result?.batch}") }) { viewModel.closeImport(); home() }
                "importHistory" -> ImportHistoryPage(imports, go)
                "importRecord" -> ImportRecordPage(imports.firstOrNull { it.batch == arg }, viewModel::undoImport)
                "restoring" -> RestoringPage(restore) { viewModel.closeRestore(); home() }
            }
        }
    }
}
